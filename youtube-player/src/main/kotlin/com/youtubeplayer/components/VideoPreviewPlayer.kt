package com.youtubeplayer.components

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import com.youtubeplayer.VideoListConfig
import com.youtubeplayer.YouTubePlayerCache
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure geometry descriptor for a visible item inside [com.youtubeplayer.screen.VideoListScreen],
 * used to deterministically pick the single best candidate for auto-play preview.
 */
internal data class PreviewCandidate(
    val itemId: String,
    val hasPreview: Boolean,
    val topPx: Int,
    val bottomPx: Int,
)

/**
 * Selects the single visible item with a preview clip that should auto-play once scrolling settles:
 * - Ignores items without a preview clip (`hasPreview == false`).
 * - Prefers items that are at least 50% visible in the viewport; among those, picks the item
 *   whose vertical center is closest to the viewport center.
 * - Falls back to the most-visible previewable item if none reach 50% (e.g. very short screens).
 */
internal fun selectFocusedPreviewItemId(
    candidates: List<PreviewCandidate>,
    viewportStartPx: Int,
    viewportEndPx: Int,
): String? {
    val viewportHeight = (viewportEndPx - viewportStartPx).coerceAtLeast(1)
    val viewportCenter = viewportStartPx + viewportHeight / 2f

    var bestQualifiedId: String? = null
    var bestQualifiedDistance = Float.MAX_VALUE

    var fallbackId: String? = null
    var fallbackVisibleFraction = 0f

    for (candidate in candidates) {
        if (!candidate.hasPreview) continue
        val itemHeight = (candidate.bottomPx - candidate.topPx).coerceAtLeast(0)
        if (itemHeight <= 0) continue

        val visiblePx = (min(candidate.bottomPx, viewportEndPx) - max(candidate.topPx, viewportStartPx))
            .coerceAtLeast(0)
        if (visiblePx <= 0) continue

        val visibleFraction = visiblePx.toFloat() / itemHeight.toFloat()
        val itemCenter = (candidate.topPx + candidate.bottomPx) / 2f
        val distanceFromCenter = abs(itemCenter - viewportCenter)

        if (visibleFraction >= 0.5f) {
            if (distanceFromCenter < bestQualifiedDistance) {
                bestQualifiedDistance = distanceFromCenter
                bestQualifiedId = candidate.itemId
            }
        } else if (visibleFraction > fallbackVisibleFraction) {
            fallbackVisibleFraction = visibleFraction
            fallbackId = candidate.itemId
        }
    }

    return bestQualifiedId ?: fallbackId
}

/**
 * Determines whether the infinite-scroll pagination callback should fire.
 */
internal fun shouldTriggerLoadMore(
    lastVisibleVideoIndex: Int,
    totalVideoCount: Int,
    threshold: Int,
    hasMore: Boolean,
    isLoadingMore: Boolean,
): Boolean {
    if (!hasMore || isLoadingMore || totalVideoCount <= 0 || lastVisibleVideoIndex < 0) {
        return false
    }
    val safeThreshold = threshold.coerceAtLeast(1)
    return lastVisibleVideoIndex >= (totalVideoCount - safeThreshold).coerceAtLeast(0)
}

/**
 * Single-instance, lightweight preview player controller shared across all items in
 * [com.youtubeplayer.screen.VideoListScreen].
 *
 * Keeping a single muted [ExoPlayer] instance and only attaching its `TextureView` surface to
 * the currently focused card keeps scrolling through hundreds or thousands of videos at a
 * steady 60/120fps with minimal memory and decoder churn.
 */
@OptIn(UnstableApi::class)
@Stable
class VideoPreviewController internal constructor(
    val exoPlayer: ExoPlayer,
    internal val ownsPlayer: Boolean,
    private val mutePreview: Boolean,
    private val loopPreview: Boolean,
) {
    /** ID of the item currently targeted for preview playback, or null when idle/scrolling. */
    var activeItemId: String? by mutableStateOf(null)
        internal set

    /** True once [exoPlayer] has rendered frame 0 for [activeItemId], enabling a smooth fade-in. */
    var isFirstFrameRendered: Boolean by mutableStateOf(false)
        internal set

    private var loadedItemId: String? = null
    private var loadedPreviewUri: String? = null

    internal val playerListener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            val currentMediaId = exoPlayer.currentMediaItem?.mediaId
            if (activeItemId != null && currentMediaId == activeItemId) {
                isFirstFrameRendered = true
            }
        }
    }

    init {
        exoPlayer.repeatMode = if (loopPreview) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exoPlayer.volume = if (mutePreview) 0f else 1f
    }

    /**
     * Begins or resumes muted looping preview playback for [itemId] at [previewUri].
     */
    fun playPreview(itemId: String, previewUri: String) {
        if (previewUri.isBlank()) {
            stopPreview()
            return
        }
        exoPlayer.volume = if (mutePreview) 0f else 1f
        exoPlayer.repeatMode = if (loopPreview) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

        if (loadedItemId == itemId && loadedPreviewUri == previewUri) {
            activeItemId = itemId
            exoPlayer.playWhenReady = true
            if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED) {
                isFirstFrameRendered = false
                exoPlayer.seekTo(0L)
                exoPlayer.prepare()
            } else {
                isFirstFrameRendered = true
            }
            return
        }

        activeItemId = itemId
        loadedItemId = itemId
        loadedPreviewUri = previewUri
        isFirstFrameRendered = false

        val mediaItem = MediaItem.Builder()
            .setMediaId(itemId)
            .setUri(previewUri)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
    }

    /**
     * Immediately pauses playback and detaches active preview UI (e.g. when a scroll begins)
     * without blocking the main thread.
     */
    fun pauseForScroll() {
        if (activeItemId != null || exoPlayer.playWhenReady) {
            activeItemId = null
            isFirstFrameRendered = false
            exoPlayer.playWhenReady = false
        }
    }

    /**
     * Stops preview playback completely and clears loaded state.
     */
    fun stopPreview() {
        activeItemId = null
        loadedItemId = null
        loadedPreviewUri = null
        isFirstFrameRendered = false
        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
    }
}

@OptIn(UnstableApi::class)
private fun buildPreviewExoPlayer(
    context: Context,
    config: VideoListConfig,
    dataSourceFactory: DataSource.Factory?,
): ExoPlayer {
    val appContext = context.applicationContext
    val loadControl = YouTubePlayerCache.createFastStartLoadControl(
        bufferForPlaybackMs = config.previewBufferForPlaybackMs,
        bufferForPlaybackAfterRebufferMs = (config.previewBufferForPlaybackMs * 2).coerceAtLeast(400),
        minBufferMs = 2_000,
        maxBufferMs = 6_000,
        backBufferDurationMs = 0,
    )
    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    val builder = ExoPlayer.Builder(appContext)
        .setLoadControl(loadControl)
        .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)

    val effectiveFactory = if (config.enablePreviewCaching) {
        YouTubePlayerCache.createCachedDataSourceFactory(
            context = appContext,
            upstreamFactory = dataSourceFactory,
        )
    } else {
        dataSourceFactory
    }

    if (effectiveFactory != null) {
        builder.setMediaSourceFactory(DefaultMediaSourceFactory(effectiveFactory))
    }

    return builder.build().apply {
        videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        volume = if (config.mutePreview) 0f else 1f
        repeatMode = if (config.loopPreview) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
}

/**
 * Remembers a lifecycle-aware [VideoPreviewController] backed by either an externally supplied
 * [externalExoPlayer] or a lightweight internally managed muted [ExoPlayer].
 */
@OptIn(UnstableApi::class)
@Composable
fun rememberVideoPreviewController(
    config: VideoListConfig = VideoListConfig(),
    externalExoPlayer: ExoPlayer? = null,
    dataSourceFactory: DataSource.Factory? = null,
): VideoPreviewController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val controller = remember(
        externalExoPlayer,
        dataSourceFactory,
        config.enablePreviewCaching,
        config.previewBufferForPlaybackMs,
        config.mutePreview,
        config.loopPreview,
    ) {
        val player = externalExoPlayer ?: buildPreviewExoPlayer(
            context = context,
            config = config,
            dataSourceFactory = dataSourceFactory,
        )
        VideoPreviewController(
            exoPlayer = player,
            ownsPlayer = externalExoPlayer == null,
            mutePreview = config.mutePreview,
            loopPreview = config.loopPreview,
        )
    }

    DisposableEffect(controller, lifecycleOwner) {
        controller.exoPlayer.addListener(controller.playerListener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                controller.pauseForScroll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.exoPlayer.removeListener(controller.playerListener)
            controller.pauseForScroll()
            if (controller.ownsPlayer) {
                controller.exoPlayer.release()
            }
        }
    }

    return controller
}
