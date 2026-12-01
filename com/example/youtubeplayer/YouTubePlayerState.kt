package com.example.youtubeplayer

import android.net.Uri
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
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * State holder and controller wrapping a Media3 [ExoPlayer] instance with
 * YouTube-style playback, playlist, controls auto-hide, track selection, and fullscreen state.
 */
@Stable
class YouTubePlayerState(
    val exoPlayer: ExoPlayer,
    val config: YouTubePlayerConfig = YouTubePlayerConfig(),
    private val ownsPlayer: Boolean = true,
) {
    var playlist: List<YouTubeVideoItem> by mutableStateOf(emptyList())
        private set

    var currentIndex: Int by mutableIntStateOf(0)
        private set

    val currentVideo: YouTubeVideoItem?
        get() = playlist.getOrNull(currentIndex)

    val hasNext: Boolean
        get() = currentIndex < playlist.lastIndex

    val hasPrevious: Boolean
        get() = currentIndex > 0

    var isPlaying: Boolean by mutableStateOf(false)
        internal set

    var isBuffering: Boolean by mutableStateOf(false)
        internal set

    var isEnded: Boolean by mutableStateOf(false)
        internal set

    var errorMessage: String? by mutableStateOf(null)
        internal set

    var currentPositionMs: Long by mutableLongStateOf(0L)
        internal set

    var bufferedPositionMs: Long by mutableLongStateOf(0L)
        internal set

    var durationMs: Long by mutableLongStateOf(0L)
        internal set

    var playbackSpeed: Float by mutableFloatStateOf(1.0f)
        internal set

    private var _isMuted: Boolean by mutableStateOf(false)
    val isMuted: Boolean
        get() = _isMuted

    var isFullscreen: Boolean by mutableStateOf(false)
        private set

    /**
     * Normalized progress (`0f..1f`) while the user is swiping UP in portrait to enter fullscreen.
     */
    var enterFullscreenDragProgress: Float by mutableFloatStateOf(0f)
        internal set

    /**
     * Normalized progress (`0f..1f`) while the user is swiping DOWN in fullscreen to exit fullscreen.
     */
    var exitFullscreenDragProgress: Float by mutableFloatStateOf(0f)
        internal set

    var isControlsVisible: Boolean by mutableStateOf(true)
        private set

    var isScrubbing: Boolean by mutableStateOf(false)
        internal set

    var isSettingsSheetVisible: Boolean by mutableStateOf(false)
        private set

    var availableQualities: List<VideoQualityOption> by mutableStateOf(listOf(VideoQualityOption.Auto))
        private set

    var selectedQuality: VideoQualityOption by mutableStateOf(VideoQualityOption.Auto)
        private set

    var availableCaptions: List<CaptionTrackOption> by mutableStateOf(listOf(CaptionTrackOption.Off))
        private set

    var selectedCaption: CaptionTrackOption by mutableStateOf(CaptionTrackOption.Off)
        private set

    val captionsEnabled: Boolean
        get() = !selectedCaption.isOff

    internal var interactionNonce: Int by mutableIntStateOf(0)
        private set

    private var customQualitiesOverride: List<VideoQualityOption>? = null
    private var customCaptionsOverride: List<CaptionTrackOption>? = null
    private var lastVolumeBeforeMute: Float = 1f
    private var lastSelectedCaption: CaptionTrackOption? = null

    /**
     * Loads a new playlist into the underlying [ExoPlayer].
     */
    fun setPlaylist(
        items: List<YouTubeVideoItem>,
        startIndex: Int = 0,
        playWhenReady: Boolean = config.autoPlay,
    ) {
        playlist = items
        if (items.isEmpty()) {
            currentIndex = 0
            exoPlayer.clearMediaItems()
            return
        }
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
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
     * Plays a specific video index within the current [playlist].
     */
    fun playItemAt(index: Int, playWhenReady: Boolean = true) {
        if (index !in playlist.indices) return
        currentIndex = index
        errorMessage = null
        isEnded = false
        exoPlayer.seekTo(index, 0L)
        exoPlayer.playWhenReady = playWhenReady
        exoPlayer.prepare()
        notifyUserInteraction()
    }

    fun play() {
        if (isEnded) {
            replay()
            return
        }
        errorMessage = null
        exoPlayer.play()
        notifyUserInteraction()
    }

    fun pause() {
        exoPlayer.pause()
        notifyUserInteraction()
    }

    fun togglePlayPause() {
        when {
            errorMessage != null -> retry()
            isEnded -> replay()
            isPlaying -> pause()
            else -> play()
        }
    }

    fun replay() {
        errorMessage = null
        isEnded = false
        exoPlayer.seekTo(0L)
        exoPlayer.playWhenReady = true
        exoPlayer.play()
        notifyUserInteraction()
    }

    fun retry() {
        errorMessage = null
        isEnded = false
        exoPlayer.prepare()
        exoPlayer.play()
        notifyUserInteraction()
    }

    fun seekTo(positionMs: Long) {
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
    fun seekBy(deltaMs: Long): Long {
        val basePosition = if (isScrubbing) currentPositionMs else exoPlayer.currentPosition.coerceAtLeast(0L)
        val target = clampSeekPosition(basePosition + deltaMs, durationMs)
        currentPositionMs = target
        if (isEnded && target < durationMs) {
            isEnded = false
        }
        exoPlayer.seekTo(target)
        return target
    }

    /**
     * Skips to the next item in [playlist] when available.
     */
    fun skipToNext(): Boolean {
        if (!hasNext) return false
        playItemAt(currentIndex + 1)
        return true
    }

    /**
     * Mirrors YouTube's previous-track behaviour:
     * - If there is a previous item and the player is within the first 3 seconds, goes to the previous item.
     * - If the player is past 3 seconds and there is no previous item (or user wants restart), restarts at 0:00.
     * - If there is a previous item, skips to it cleanly when [restartThresholdMs] is exceeded or directly.
     */
    fun skipToPrevious(restartThresholdMs: Long = 3_000L): Boolean {
        if (hasPrevious && exoPlayer.currentPosition <= restartThresholdMs) {
            playItemAt(currentIndex - 1)
            return true
        }
        if (exoPlayer.currentPosition > restartThresholdMs) {
            seekTo(0L)
            return true
        }
        if (hasPrevious) {
            playItemAt(currentIndex - 1)
            return true
        }
        return false
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        playbackSpeed = safeSpeed
        exoPlayer.setPlaybackSpeed(safeSpeed)
        notifyUserInteraction()
    }

    fun setMuted(muted: Boolean) {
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

    fun toggleMute() = setMuted(!isMuted)

    /**
     * Selects a video quality option. Applies a Media3 [TrackSelectionOverride] for
     * player-discovered tracks and always notifies [customHandler] when provided.
     */
    fun selectQuality(
        option: VideoQualityOption,
        customHandler: ((VideoQualityOption) -> Unit)? = null,
    ) {
        selectedQuality = option
        if (customQualitiesOverride == null) {
            val paramsBuilder = exoPlayer.trackSelectionParameters.buildUpon()
            if (option.isAuto) {
                paramsBuilder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            } else {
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

    /**
     * Selects a closed-caption / subtitle track option. Disables text tracks when [CaptionTrackOption.Off]
     * is chosen, or applies a Media3 [TrackSelectionOverride] for discovered tracks, and invokes [customHandler].
     */
    fun selectCaption(
        option: CaptionTrackOption,
        customHandler: ((CaptionTrackOption) -> Unit)? = null,
    ) {
        selectedCaption = option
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

    /**
     * Quick toggle used by the top-bar CC icon button.
     */
    fun toggleCaptions(customHandler: ((CaptionTrackOption) -> Unit)? = null) {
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

    fun showControls() {
        isControlsVisible = true
        notifyUserInteraction()
    }

    fun hideControls() {
        isControlsVisible = false
    }

    fun toggleControls() {
        if (isControlsVisible) {
            hideControls()
        } else {
            showControls()
        }
    }

    fun notifyUserInteraction() {
        interactionNonce++
    }

    fun enterFullscreen() {
        enterFullscreenDragProgress = 0f
        exitFullscreenDragProgress = 0f
        isFullscreen = true
        notifyUserInteraction()
    }

    fun exitFullscreen() {
        enterFullscreenDragProgress = 0f
        exitFullscreenDragProgress = 0f
        isFullscreen = false
        notifyUserInteraction()
    }

    fun toggleFullscreen() {
        enterFullscreenDragProgress = 0f
        exitFullscreenDragProgress = 0f
        isFullscreen = !isFullscreen
        notifyUserInteraction()
    }

    fun openSettings() {
        isSettingsSheetVisible = true
        showControls()
    }

    fun closeSettings() {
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
            if (merged.none { it.id == selectedQuality.id }) {
                selectedQuality = merged.first()
            }
        }
        if (captions != null) {
            val merged = if (captions.any { it.isOff }) captions else listOf(CaptionTrackOption.Off) + captions
            availableCaptions = merged
            if (merged.none { it.id == selectedCaption.id }) {
                selectedCaption = CaptionTrackOption.Off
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
    }

    internal fun syncMediaItemIndex() {
        val playerIndex = exoPlayer.currentMediaItemIndex
        if (playerIndex in playlist.indices) {
            currentIndex = playerIndex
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
            if (availableQualities.none { it.id == selectedQuality.id }) {
                selectedQuality = VideoQualityOption.Auto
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
            selectedCaption = activeCaption
        }
    }

    fun release() {
        if (ownsPlayer) {
            exoPlayer.release()
        }
    }
}

private fun YouTubeVideoItem.toMediaItem(): MediaItem {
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
 * Creates and remembers a [YouTubePlayerState] wired to a Media3 [ExoPlayer] instance,
 * automatic lifecycle pause/resume, progress polling, track discovery, and controls auto-hide.
 *
 * Pass [externalPlayer] if you manage [ExoPlayer] outside Compose (e.g. in a ViewModel or MediaSession);
 * externally provided players are never released by this composable.
 */
@Composable
fun rememberYouTubePlayerState(
    items: List<YouTubeVideoItem>,
    initialIndex: Int = 0,
    config: YouTubePlayerConfig = YouTubePlayerConfig(),
    externalPlayer: ExoPlayer? = null,
    customQualities: List<VideoQualityOption>? = null,
    customCaptions: List<CaptionTrackOption>? = null,
): YouTubePlayerState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val state = remember(externalPlayer, config) {
        val player = externalPlayer ?: ExoPlayer.Builder(context.applicationContext).build()
        YouTubePlayerState(
            exoPlayer = player,
            config = config,
            ownsPlayer = externalPlayer == null,
        )
    }

    // Apply optional external quality/caption lists whenever they change.
    LaunchedEffect(state, customQualities, customCaptions) {
        state.setCustomOptions(customQualities, customCaptions)
    }

    // Load or update playlist when item list changes.
    LaunchedEffect(state, items, initialIndex) {
        if (items.isNotEmpty() && state.playlist != items) {
            state.setPlaylist(items = items, startIndex = initialIndex, playWhenReady = config.autoPlay)
        }
    }

    // Attach ExoPlayer listener & release owned player on disposal.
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
                state.syncMediaItemIndex()
                state.syncProgressFromPlayer()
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
                state.showControls()
            }
        }

        state.exoPlayer.addListener(listener)
        state.isPlaying = state.exoPlayer.isPlaying
        state.isBuffering = state.exoPlayer.playbackState == Player.STATE_BUFFERING
        state.isEnded = state.exoPlayer.playbackState == Player.STATE_ENDED
        state.playbackSpeed = state.exoPlayer.playbackParameters.speed
        state.syncProgressFromPlayer()

        onDispose {
            state.exoPlayer.removeListener(listener)
            state.release()
        }
    }

    // Pause on background/stop and optionally restore playing state on resume.
    DisposableEffect(lifecycleOwner, state, config.pauseOnLifecycleStop) {
        var resumeOnStart = false
        val observer = LifecycleEventObserver { _, event ->
            if (!config.pauseOnLifecycleStop) return@LifecycleEventObserver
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

    // Smoothly poll playback and buffer progress while active.
    LaunchedEffect(state, state.isPlaying, state.isBuffering, state.isScrubbing) {
        while (true) {
            state.syncProgressFromPlayer()
            delay(if (state.isPlaying) 250L else 500L)
        }
    }

    // Auto-hide controls overlay after timeout when actively playing.
    LaunchedEffect(
        state.isControlsVisible,
        state.isPlaying,
        state.isBuffering,
        state.isEnded,
        state.isScrubbing,
        state.isSettingsSheetVisible,
        state.interactionNonce,
        config.controlsAutoHideTimeoutMs,
    ) {
        val shouldAutoHide = state.isControlsVisible &&
            state.isPlaying &&
            !state.isBuffering &&
            !state.isEnded &&
            !state.isScrubbing &&
            !state.isSettingsSheetVisible &&
            state.errorMessage == null

        if (shouldAutoHide && config.controlsAutoHideTimeoutMs > 0L) {
            delay(config.controlsAutoHideTimeoutMs)
            state.hideControls()
        }
    }

    return state
}
