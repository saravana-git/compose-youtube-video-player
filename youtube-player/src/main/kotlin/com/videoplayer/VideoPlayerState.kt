package com.videoplayer

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Reactive state holder and telemetry controller wrapping a Media3 [ExoPlayer] instance.
 *
 * Designed for inversion of control: host apps can construct and own [exoPlayer] (for custom
 * `DataSource.Factory` auth, codecs, DRM, PiP, or MediaSession) and pass it via
 * [rememberVideoPlayerState].
 */
@OptIn(UnstableApi::class)
@Stable
public class VideoPlayerState(
    public val exoPlayer: ExoPlayer,
    public val config: VideoPlayerConfig = VideoPlayerConfig(),
    private val coroutineScope: CoroutineScope? = null,
    private val ownsPlayer: Boolean = false,
    internal val prefetchCacheDataSourceFactory: CacheDataSource.Factory? = null,
) {
    public var playlist: List<VideoItem> by mutableStateOf(emptyList())
        private set

    public var currentIndex: Int by mutableIntStateOf(0)
        private set

    public val currentVideo: VideoItem?
        get() = playlist.getOrNull(currentIndex)

    public val hasNext: Boolean
        get() = currentIndex < playlist.lastIndex || exoPlayer.hasNextMediaItem()

    public val hasPrevious: Boolean
        get() = currentIndex > 0 || exoPlayer.hasPreviousMediaItem()

    public var isPlaying: Boolean by mutableStateOf(exoPlayer.isPlaying)
        internal set

    public var isBuffering: Boolean by mutableStateOf(false)
        internal set

    public var isEnded: Boolean by mutableStateOf(false)
        internal set

    /**
     * `true` once Media3 has rendered the first video frame for [currentIndex].
     * Resets to `false` atomically on every item transition so swiping between videos never
     * flashes a stale frame from the previous video.
     */
    public var isFirstFrameRendered: Boolean by mutableStateOf(false)
        internal set

    /**
     * `true` between a pager swipe settling and Media3 actually switching its active [MediaItem]
     * (particularly when a host app loads the next video asynchronously inside `onPageChanged`).
     * While `true`, `PlayerView` is withheld from the incoming page so the previous video can never render on it.
     */
    internal var awaitingMediaTransition: Boolean by mutableStateOf(false)
    internal var transitionPreviousMediaItem: MediaItem? = null
    internal var transitionPreviousMediaIndex: Int = -1

    public var errorMessage: String? by mutableStateOf(null)
        internal set

    public var currentPositionMs: Long by mutableLongStateOf(0L)
        internal set

    public var durationMs: Long by mutableLongStateOf(0L)
        internal set

    public var bufferedPositionMs: Long by mutableLongStateOf(0L)
        internal set

    public var playbackSpeed: Float by mutableFloatStateOf(config.defaultSpeed)
        internal set

    private var _isMuted: Boolean by mutableStateOf(false)
    public val isMuted: Boolean
        get() = _isMuted

    public var areControlsVisible: Boolean by mutableStateOf(true)
        private set

    public var isFullscreen: Boolean by mutableStateOf(false)
        private set

    /**
     * Normalized progress (`0f..1f`) while the user is swiping UP in portrait to enter fullscreen.
     */
    public var enterFullscreenDragProgress: Float by mutableFloatStateOf(0f)
        internal set

    /**
     * Normalized progress (`0f..1f`) while the user is swiping DOWN in fullscreen to exit fullscreen.
     */
    public var exitFullscreenDragProgress: Float by mutableFloatStateOf(0f)
        internal set

    public var isScrubbing: Boolean by mutableStateOf(false)
        internal set

    public var isSettingsSheetVisible: Boolean by mutableStateOf(false)
        private set

    public var currentQuality: VideoQualityOption by mutableStateOf(VideoQualityOption.Auto)
        private set

    public var availableQualities: List<VideoQualityOption> by mutableStateOf(listOf(VideoQualityOption.Auto))
        private set

    public var currentCaption: CaptionTrackOption by mutableStateOf(CaptionTrackOption.Off)
        private set

    public var availableCaptions: List<CaptionTrackOption> by mutableStateOf(listOf(CaptionTrackOption.Off))
        private set

    public val captionsEnabled: Boolean
        get() = !currentCaption.isOff

    internal var interactionNonce: Int by mutableIntStateOf(0)
        private set

    private var customQualitiesOverride: List<VideoQualityOption>? = null
    private var customCaptionsOverride: List<CaptionTrackOption>? = null
    private var lastVolumeBeforeMute: Float = 1f
    private var lastSelectedCaption: CaptionTrackOption? = null

    /**
     * Loads a playlist into [exoPlayer] and prepares gapless playback.
     */
    public fun setPlaylist(
        items: List<VideoItem>,
        startIndex: Int = 0,
        playWhenReady: Boolean = config.autoPlay,
    ) {
        playlist = items
        if (items.isEmpty()) {
            currentIndex = 0
            awaitingMediaTransition = false
            isFirstFrameRendered = false
            exoPlayer.clearMediaItems()
            return
        }
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        awaitingMediaTransition = false
        isFirstFrameRendered = false
        currentIndex = safeIndex
        errorMessage = null
        isEnded = false
        val mediaItems = items.map { it.toMediaItem() }
        exoPlayer.setMediaItems(mediaItems, safeIndex, 0L)
        exoPlayer.playWhenReady = playWhenReady
        exoPlayer.prepare()
        notifyUserInteraction()
    }

    /**
     * Marks an incoming page transition before invoking an external `onPageChanged` callback.
     * Pauses the previous video immediately and withholds surface attachment until Media3 actually
     * transitions to the new [MediaItem] (preventing the previous video from appearing during async loads).
     */
    internal fun markTransitionToIndex(index: Int) {
        if (index != currentIndex) {
            transitionPreviousMediaItem = exoPlayer.currentMediaItem
            transitionPreviousMediaIndex = exoPlayer.currentMediaItemIndex
            awaitingMediaTransition = true
            isFirstFrameRendered = false
            currentIndex = index
            errorMessage = null
            isEnded = false
            exoPlayer.pause()
        }
    }

    internal fun onExternalMediaChanged(mediaItem: MediaItem?, reason: Int) {
        if (awaitingMediaTransition) {
            val itemChanged = mediaItem !== transitionPreviousMediaItem ||
                exoPlayer.currentMediaItemIndex != transitionPreviousMediaIndex
            if (itemChanged) {
                awaitingMediaTransition = false
                transitionPreviousMediaItem = null
                transitionPreviousMediaIndex = -1
            }
        }
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
            isFirstFrameRendered = false
        }
        syncMediaItemIndex()
        syncProgressFromPlayer()
    }

    internal fun onRenderedFirstFrameCallback() {
        if (awaitingMediaTransition) return
        // Note: Media3 intentionally renders frame 0 and fires onRenderedFirstFrame() while
        // playbackState is still STATE_BUFFERING, before bufferForPlaybackMs completes.
        val itemMatches = exoPlayer.mediaItemCount <= 1 || exoPlayer.currentMediaItemIndex == currentIndex
        if (itemMatches) {
            isFirstFrameRendered = true
        }
    }

    /**
     * Switches playback to [index] without re-preparing an already-buffered Media3 queue
     * (preserving gapless pre-buffering for Shorts/queue swipes).
     */
    public fun playItemAt(index: Int, playWhenReady: Boolean = true) {
        val count = if (playlist.isNotEmpty()) playlist.size else exoPlayer.mediaItemCount
        if (index !in 0 until count) return
        val switchingItem = index != currentIndex || exoPlayer.currentMediaItemIndex != index
        awaitingMediaTransition = false
        if (switchingItem) {
            isFirstFrameRendered = false
        }
        currentIndex = index
        errorMessage = null
        isEnded = false
        exoPlayer.seekTo(index, 0L)
        exoPlayer.playWhenReady = playWhenReady
        if (exoPlayer.playbackState == Player.STATE_IDLE) {
            exoPlayer.prepare()
        }
        notifyUserInteraction()
    }

    public fun play() {
        if (isEnded) {
            replay()
            return
        }
        errorMessage = null
        exoPlayer.play()
        notifyUserInteraction()
    }

    public fun pause() {
        exoPlayer.pause()
        notifyUserInteraction()
    }

    public fun togglePlayPause() {
        when {
            errorMessage != null -> retry()
            isEnded -> replay()
            isPlaying -> pause()
            else -> play()
        }
    }

    public fun replay() {
        errorMessage = null
        isEnded = false
        exoPlayer.seekTo(0L)
        exoPlayer.playWhenReady = true
        exoPlayer.play()
        notifyUserInteraction()
    }

    public fun retry() {
        errorMessage = null
        isEnded = false
        exoPlayer.prepare()
        exoPlayer.play()
        notifyUserInteraction()
    }

    public fun seekTo(positionMs: Long) {
        val target = clampSeekPosition(positionMs, durationMs)
        currentPositionMs = target
        if (isEnded && target < durationMs) {
            isEnded = false
        }
        exoPlayer.seekTo(target)
        notifyUserInteraction()
    }

    /**
     * Seeks relatively by [deltaMs] (negative to rewind, positive to fast-forward).
     * Returns the clamped target timestamp in milliseconds.
     */
    public fun seekBy(deltaMs: Long): Long {
        val basePosition = if (isScrubbing) currentPositionMs else exoPlayer.currentPosition.coerceAtLeast(0L)
        val target = clampSeekPosition(basePosition + deltaMs, durationMs)
        currentPositionMs = target
        if (isEnded && target < durationMs) {
            isEnded = false
        }
        exoPlayer.seekTo(target)
        return target
    }

    public fun skipToNext(): Boolean {
        if (currentIndex < playlist.lastIndex) {
            playItemAt(currentIndex + 1)
            return true
        }
        if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
            notifyUserInteraction()
            return true
        }
        return false
    }

    public fun skipToPrevious(restartThresholdMs: Long = 3_000L): Boolean {
        val canGoPrevItem = currentIndex > 0 || exoPlayer.hasPreviousMediaItem()
        if (canGoPrevItem && exoPlayer.currentPosition <= restartThresholdMs) {
            if (currentIndex > 0) {
                playItemAt(currentIndex - 1)
            } else {
                exoPlayer.seekToPreviousMediaItem()
                notifyUserInteraction()
            }
            return true
        }
        if (exoPlayer.currentPosition > restartThresholdMs) {
            seekTo(0L)
            return true
        }
        if (canGoPrevItem) {
            if (currentIndex > 0) {
                playItemAt(currentIndex - 1)
            } else {
                exoPlayer.seekToPreviousMediaItem()
                notifyUserInteraction()
            }
            return true
        }
        return false
    }

    public fun setSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        playbackSpeed = safeSpeed
        exoPlayer.setPlaybackSpeed(safeSpeed)
        notifyUserInteraction()
    }

    public fun toggleMute(muted: Boolean) {
        if (muted == _isMuted) return
        if (muted) {
            val currentVol = exoPlayer.volume
            if (currentVol > 0f) lastVolumeBeforeMute = currentVol
            exoPlayer.volume = 0f
            _isMuted = true
        } else {
            exoPlayer.volume = lastVolumeBeforeMute.coerceIn(0.1f, 1f)
            _isMuted = false
        }
        notifyUserInteraction()
    }

    public fun toggleMute(): Unit = toggleMute(!_isMuted)

    /**
     * Selects a video quality option. Applies a Media3 [TrackSelectionOverride] for
     * player-discovered tracks and always invokes [customHandler] when supplied.
     */
    public fun selectQuality(
        quality: VideoQualityOption,
        customHandler: ((VideoQualityOption) -> Unit)? = null,
    ) {
        currentQuality = quality
        if (customQualitiesOverride == null) {
            val paramsBuilder = exoPlayer.trackSelectionParameters.buildUpon()
            if (quality.isAuto) {
                paramsBuilder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            } else {
                val trackGroups = exoPlayer.currentTracks.groups
                val group = trackGroups.getOrNull(quality.groupIndex)
                if (group != null && quality.trackIndex in 0 until group.length) {
                    paramsBuilder.setOverrideForType(
                        TrackSelectionOverride(group.mediaTrackGroup, listOf(quality.trackIndex)),
                    )
                }
            }
            exoPlayer.trackSelectionParameters = paramsBuilder.build()
        }
        customHandler?.invoke(quality)
        notifyUserInteraction()
    }

    /**
     * Selects a closed-caption / subtitle track option. Disables text tracks when [CaptionTrackOption.Off]
     * is chosen, or applies a Media3 [TrackSelectionOverride] for discovered tracks, and invokes [customHandler].
     */
    public fun selectCaption(
        option: CaptionTrackOption,
        customHandler: ((CaptionTrackOption) -> Unit)? = null,
    ) {
        currentCaption = option
        if (!option.isOff) {
            lastSelectedCaption = option
        }
        if (customCaptionsOverride == null) {
            val paramsBuilder = exoPlayer.trackSelectionParameters.buildUpon()
            if (option.isOff) {
                paramsBuilder
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            } else {
                paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                val trackGroups = exoPlayer.currentTracks.groups
                val group = trackGroups.getOrNull(option.groupIndex)
                if (group != null && option.trackIndex in 0 until group.length) {
                    paramsBuilder.setOverrideForType(
                        TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex)),
                    )
                }
            }
            exoPlayer.trackSelectionParameters = paramsBuilder.build()
        }
        customHandler?.invoke(option)
        notifyUserInteraction()
    }

    public fun toggleCaptions(customHandler: ((CaptionTrackOption) -> Unit)? = null) {
        if (captionsEnabled) {
            selectCaption(CaptionTrackOption.Off, customHandler)
        } else {
            val preferred = lastSelectedCaption?.takeIf { candidate ->
                availableCaptions.any { it.id == candidate.id }
            } ?: availableCaptions.firstOrNull { !it.isOff }

            if (preferred != null) {
                selectCaption(preferred, customHandler)
            }
        }
    }

    public fun showControls() {
        areControlsVisible = true
        notifyUserInteraction()
    }

    public fun hideControls() {
        areControlsVisible = false
    }

    public fun toggleControls() {
        if (areControlsVisible) {
            hideControls()
        } else {
            showControls()
        }
    }

    public fun notifyUserInteraction() {
        interactionNonce++
    }

    public fun enterFullscreen() {
        enterFullscreenDragProgress = 0f
        exitFullscreenDragProgress = 0f
        isFullscreen = true
        notifyUserInteraction()
    }

    public fun exitFullscreen() {
        enterFullscreenDragProgress = 0f
        exitFullscreenDragProgress = 0f
        isFullscreen = false
        notifyUserInteraction()
    }

    public fun toggleFullscreen() {
        enterFullscreenDragProgress = 0f
        exitFullscreenDragProgress = 0f
        isFullscreen = !isFullscreen
        notifyUserInteraction()
    }

    public fun openSettings() {
        isSettingsSheetVisible = true
        showControls()
    }

    public fun closeSettings() {
        isSettingsSheetVisible = false
        notifyUserInteraction()
    }

    internal fun setCustomOptions(
        qualities: List<VideoQualityOption>?,
        captions: List<CaptionTrackOption>?,
    ) {
        customQualitiesOverride = qualities
        customCaptionsOverride = captions

        if (qualities != null) {
            val merged = if (qualities.any { it.isAuto }) qualities else listOf(VideoQualityOption.Auto) + qualities
            availableQualities = merged
            if (merged.none { it.id == currentQuality.id }) {
                currentQuality = merged.first()
            }
        }
        if (captions != null) {
            val merged = if (captions.any { it.isOff }) captions else listOf(CaptionTrackOption.Off) + captions
            availableCaptions = merged
            if (merged.none { it.id == currentCaption.id }) {
                currentCaption = CaptionTrackOption.Off
            }
        }
    }

    internal fun syncProgressFromPlayer() {
        if (!isScrubbing) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        }
        bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
        val rawDuration = exoPlayer.duration
        durationMs = if (rawDuration != C.TIME_UNSET && rawDuration > 0L) rawDuration else 0L

        if (!isFirstFrameRendered &&
            !awaitingMediaTransition &&
            exoPlayer.playbackState == Player.STATE_READY &&
            exoPlayer.isPlaying &&
            (exoPlayer.mediaItemCount <= 1 || exoPlayer.currentMediaItemIndex == currentIndex)
        ) {
            val hasVideoTrack = exoPlayer.currentTracks.containsType(C.TRACK_TYPE_VIDEO)
            // Audio-only streams never fire onRenderedFirstFrame(); video streams get a 1.5s failsafe only.
            if (!hasVideoTrack || currentPositionMs > 1_500L) {
                isFirstFrameRendered = true
            }
        }
    }

    internal fun syncMediaItemIndex() {
        val playerIndex = exoPlayer.currentMediaItemIndex
        if (playlist.isEmpty() || playerIndex in playlist.indices) {
            currentIndex = playerIndex.coerceAtLeast(0)
        }
    }

    internal fun syncTracksFromPlayer(tracks: Tracks) {
        if (customQualitiesOverride == null) {
            val discoveredQualities = mutableListOf<VideoQualityOption>()
            val seenHeights = mutableSetOf<Int>()
            tracks.groups.forEachIndexed { groupIdx, group ->
                if (group.type == C.TRACK_TYPE_VIDEO) {
                    for (trackIdx in 0 until group.length) {
                        if (!group.isTrackSupported(trackIdx)) continue
                        val format = group.getTrackFormat(trackIdx)
                        val height = format.height
                        if (height > 0 && seenHeights.add(height)) {
                            discoveredQualities += VideoQualityOption(
                                id = "${groupIdx}_$trackIdx",
                                label = "${height}p",
                                height = height,
                                bitrate = format.bitrate.takeIf { it > 0 },
                                isAuto = false,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                            )
                        }
                    }
                }
            }
            discoveredQualities.sortByDescending { it.height ?: 0 }
            availableQualities = listOf(VideoQualityOption.Auto) + discoveredQualities
            if (availableQualities.none { it.id == currentQuality.id }) {
                currentQuality = VideoQualityOption.Auto
            }
        }

        if (customCaptionsOverride == null) {
            val discoveredCaptions = mutableListOf<CaptionTrackOption>()
            var activeCaption: CaptionTrackOption = CaptionTrackOption.Off
            val textDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

            tracks.groups.forEachIndexed { groupIdx, group ->
                if (group.type == C.TRACK_TYPE_TEXT) {
                    for (trackIdx in 0 until group.length) {
                        if (!group.isTrackSupported(trackIdx)) continue
                        val format = group.getTrackFormat(trackIdx)
                        val languageCode = format.language
                        val label = format.label
                            ?: languageCode?.let { Locale.forLanguageTag(it).displayLanguage }
                                ?.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
                            ?: "Track ${discoveredCaptions.size + 1}"

                        val option = CaptionTrackOption(
                            id = "${groupIdx}_$trackIdx",
                            label = label,
                            language = languageCode,
                            isOff = false,
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                        )
                        discoveredCaptions += option
                        if (!textDisabled && group.isTrackSelected(trackIdx)) {
                            activeCaption = option
                        }
                    }
                }
            }
            availableCaptions = listOf(CaptionTrackOption.Off) + discoveredCaptions
            currentCaption = activeCaption
        }
    }

    public fun release() {
        if (ownsPlayer) {
            exoPlayer.release()
        }
    }
}

private fun VideoItem.toMediaItem(): MediaItem {
    val builder = MediaItem.Builder()
        .setMediaId(id)
        .setUri(Uri.parse(mediaUri))

    if (!subtitleUri.isNullOrBlank()) {
        val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitleUri))
            .setMimeType(subtitleMimeType)
            .setLanguage(subtitleLanguage)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        builder.setSubtitleConfigurations(listOf(subtitleConfig))
    }

    return builder.build()
}

/**
 * Primary [rememberVideoPlayerState] overload for host apps supplying their own Media3 [ExoPlayer].
 *
 * The supplied [exoPlayer] is never released by this composable (preserving PiP, background playback,
 * custom `DataSource.Factory` auth, DRM, and navigation continuity). Pass [prefetchCacheDataSourceFactory]
 * here when using [com.videoplayer.screen.MultipleVideoPlayerScreen] or
 * [com.videoplayer.screen.VideoShortsPager] so the UI screens stay free of `@UnstableApi` parameters.
 */
@OptIn(UnstableApi::class)
@Composable
public fun rememberVideoPlayerState(
    exoPlayer: ExoPlayer,
    config: VideoPlayerConfig = VideoPlayerDefaults.config(),
    manageLifecycle: Boolean = false,
    prefetchCacheDataSourceFactory: CacheDataSource.Factory? = null,
    customQualities: List<VideoQualityOption>? = null,
    customCaptions: List<CaptionTrackOption>? = null,
): VideoPlayerState {
    val scope = rememberCoroutineScope()
    val state = remember(exoPlayer, config, prefetchCacheDataSourceFactory) {
        VideoPlayerState(
            exoPlayer = exoPlayer,
            config = config,
            coroutineScope = scope,
            ownsPlayer = false,
            prefetchCacheDataSourceFactory = prefetchCacheDataSourceFactory,
        )
    }

    LaunchedEffect(state, config.defaultSpeed) {
        if (config.defaultSpeed != 1.0f && exoPlayer.playbackParameters.speed == 1.0f) {
            state.setSpeed(config.defaultSpeed)
        }
    }

    AttachVideoPlayerEffects(
        state = state,
        config = config,
        manageLifecycle = manageLifecycle && config.pauseOnLifecycleStop,
        customQualities = customQualities,
        customCaptions = customCaptions,
    )

    return state
}

/**
 * Convenience [rememberVideoPlayerState] overload for playlist / multi-video playback.
 * Creates, manages, and releases an internal Media3 [ExoPlayer] (unless [externalPlayer] is supplied),
 * optionally configured with a custom [dataSourceFactory] and [prefetchCacheDataSourceFactory].
 */
@OptIn(UnstableApi::class)
@Composable
public fun rememberVideoPlayerState(
    items: List<VideoItem>,
    initialIndex: Int = 0,
    config: VideoPlayerConfig = VideoPlayerDefaults.config(),
    dataSourceFactory: DataSource.Factory? = null,
    externalPlayer: ExoPlayer? = null,
    prefetchCacheDataSourceFactory: CacheDataSource.Factory? = null,
    customQualities: List<VideoQualityOption>? = null,
    customCaptions: List<CaptionTrackOption>? = null,
): VideoPlayerState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cachedDataSourceFactory = remember(
        context,
        dataSourceFactory,
        config.enablePreCaching,
        externalPlayer,
        prefetchCacheDataSourceFactory,
    ) {
        prefetchCacheDataSourceFactory ?: if (externalPlayer == null && config.enablePreCaching) {
            VideoPlayerCache.createCachedDataSourceFactory(
                context = context.applicationContext,
                upstreamFactory = dataSourceFactory,
            )
        } else {
            null
        }
    }

    val state = remember(externalPlayer, dataSourceFactory, cachedDataSourceFactory, config) {
        val player = externalPlayer ?: ExoPlayer.Builder(context.applicationContext).apply {
            setLoadControl(
                VideoPlayerCache.createFastStartLoadControl(
                    bufferForPlaybackMs = config.bufferForPlaybackMs,
                ),
            )
            val effectiveFactory = cachedDataSourceFactory ?: dataSourceFactory
            if (effectiveFactory != null) {
                setMediaSourceFactory(DefaultMediaSourceFactory(effectiveFactory))
            }
        }.build()
        VideoPlayerState(
            exoPlayer = player,
            config = config,
            coroutineScope = scope,
            ownsPlayer = externalPlayer == null,
            prefetchCacheDataSourceFactory = cachedDataSourceFactory,
        )
    }

    LaunchedEffect(state, items, initialIndex) {
        if (items.isNotEmpty() && state.playlist != items) {
            state.setPlaylist(items = items, startIndex = initialIndex, playWhenReady = config.autoPlay)
            if (config.defaultSpeed != 1.0f) {
                state.setSpeed(config.defaultSpeed)
            }
        }
    }

    // Background neighbor pre-caching: after the current video begins loading, prefetch the
    // leading bytes of next (+1, +2) and previous (-1) videos into the shared LRU disk cache.
    LaunchedEffect(
        cachedDataSourceFactory,
        state.playlist,
        state.currentIndex,
        config.enablePreCaching,
        config.prefetchBytesPerVideo,
    ) {
        val factory = cachedDataSourceFactory ?: return@LaunchedEffect
        if (!config.enablePreCaching || state.playlist.size <= 1) return@LaunchedEffect
        delay(200L)
        VideoPlayerCache.prefetchPlaylistNeighbors(
            items = state.playlist,
            currentIndex = state.currentIndex,
            cacheDataSourceFactory = factory,
            prefetchBytesPerVideo = config.prefetchBytesPerVideo,
        )
    }

    AttachVideoPlayerEffects(
        state = state,
        config = config,
        manageLifecycle = externalPlayer == null && config.pauseOnLifecycleStop,
        customQualities = customQualities,
        customCaptions = customCaptions,
    )

    return state
}

/**
 * Convenience [rememberVideoPlayerState] overload for playing a single [VideoItem].
 */
@OptIn(UnstableApi::class)
@Composable
public fun rememberVideoPlayerState(
    video: VideoItem,
    config: VideoPlayerConfig = VideoPlayerDefaults.config(),
    dataSourceFactory: DataSource.Factory? = null,
    externalPlayer: ExoPlayer? = null,
    customQualities: List<VideoQualityOption>? = null,
    customCaptions: List<CaptionTrackOption>? = null,
): VideoPlayerState {
    val singleItemList = remember(video) { listOf(video) }
    return rememberVideoPlayerState(
        items = singleItemList,
        initialIndex = 0,
        config = config,
        dataSourceFactory = dataSourceFactory,
        externalPlayer = externalPlayer,
        customQualities = customQualities,
        customCaptions = customCaptions,
    )
}

/**
 * Convenience [rememberVideoPlayerState] overload for playing a single direct [videoUrl].
 */
@OptIn(UnstableApi::class)
@Composable
public fun rememberVideoPlayerState(
    videoUrl: String,
    title: String = "",
    subtitle: String = "",
    thumbnailUri: String? = null,
    subtitleUri: String? = null,
    config: VideoPlayerConfig = VideoPlayerDefaults.config(),
    dataSourceFactory: DataSource.Factory? = null,
): VideoPlayerState {
    val item = remember(videoUrl, title, subtitle, thumbnailUri, subtitleUri) {
        VideoItem(
            id = videoUrl,
            title = title,
            subtitle = subtitle,
            mediaUri = videoUrl,
            thumbnailUri = thumbnailUri,
            subtitleUri = subtitleUri,
        )
    }
    return rememberVideoPlayerState(
        video = item,
        config = config,
        dataSourceFactory = dataSourceFactory,
    )
}

@Composable
private fun AttachVideoPlayerEffects(
    state: VideoPlayerState,
    config: VideoPlayerConfig,
    manageLifecycle: Boolean,
    customQualities: List<VideoQualityOption>?,
    customCaptions: List<CaptionTrackOption>?,
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state, customQualities, customCaptions) {
        state.setCustomOptions(customQualities, customCaptions)
    }

    DisposableEffect(state) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                state.isPlaying = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                state.isBuffering = playbackState == Player.STATE_BUFFERING
                state.isEnded = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_ENDED) {
                    state.showControls()
                }
                state.syncProgressFromPlayer()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                state.onExternalMediaChanged(mediaItem, reason)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (state.awaitingMediaTransition) {
                    val currentItem = state.exoPlayer.currentMediaItem
                    val currentPlayerIndex = state.exoPlayer.currentMediaItemIndex
                    if (currentItem !== state.transitionPreviousMediaItem ||
                        currentPlayerIndex != state.transitionPreviousMediaIndex
                    ) {
                        state.awaitingMediaTransition = false
                        state.transitionPreviousMediaItem = null
                        state.transitionPreviousMediaIndex = -1
                        state.isFirstFrameRendered = false
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                state.onRenderedFirstFrameCallback()
            }

            override fun onTracksChanged(tracks: Tracks) {
                state.syncTracksFromPlayer(tracks)
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                state.playbackSpeed = playbackParameters.speed
            }

            override fun onPlayerError(error: PlaybackException) {
                state.errorMessage = error.localizedMessage ?: "Playback failed. Tap to retry."
                state.isBuffering = false
                state.awaitingMediaTransition = false
                state.isFirstFrameRendered = true
                state.showControls()
            }
        }

        state.exoPlayer.addListener(listener)
        state.isPlaying = state.exoPlayer.isPlaying
        state.isBuffering = state.exoPlayer.playbackState == Player.STATE_BUFFERING
        state.isEnded = state.exoPlayer.playbackState == Player.STATE_ENDED
        state.isFirstFrameRendered = state.exoPlayer.playbackState == Player.STATE_READY &&
            state.exoPlayer.currentPosition > 0L
        state.playbackSpeed = state.exoPlayer.playbackParameters.speed
        state.syncTracksFromPlayer(state.exoPlayer.currentTracks)
        state.syncProgressFromPlayer()

        onDispose {
            state.exoPlayer.removeListener(listener)
            state.release()
        }
    }

    DisposableEffect(lifecycleOwner, state, manageLifecycle) {
        var resumeOnStart = false
        val observer = LifecycleEventObserver { _, event ->
            if (!manageLifecycle) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    resumeOnStart = state.exoPlayer.playWhenReady && state.isPlaying
                    state.exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (resumeOnStart) {
                        state.exoPlayer.play()
                        resumeOnStart = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(state, state.isPlaying, state.isBuffering, state.isScrubbing) {
        while (true) {
            state.syncProgressFromPlayer()
            delay(if (state.isPlaying) 250L else 500L)
        }
    }

    LaunchedEffect(
        state.areControlsVisible,
        state.isPlaying,
        state.isBuffering,
        state.isEnded,
        state.isScrubbing,
        state.isSettingsSheetVisible,
        state.interactionNonce,
        config.autoHideControlsTimeoutMs,
    ) {
        val shouldAutoHide = state.areControlsVisible &&
            state.isPlaying &&
            !state.isBuffering &&
            !state.isEnded &&
            !state.isScrubbing &&
            !state.isSettingsSheetVisible &&
            state.errorMessage == null

        if (shouldAutoHide && config.autoHideControlsTimeoutMs > 0L) {
            delay(config.autoHideControlsTimeoutMs)
            state.hideControls()
        }
    }
}
