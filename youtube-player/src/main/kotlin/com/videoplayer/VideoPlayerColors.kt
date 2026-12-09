package com.videoplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Binary-compatible theme color tokens for [com.videoplayer.components.VideoPlayer],
 * [com.videoplayer.components.VideoSeekBar],
 * [com.videoplayer.components.VideoControlsOverlay], and
 * [com.videoplayer.components.VideoMiniPlayerContainer].
 */
@Immutable
public class VideoPlayerColors(
    public val accentColor: Color = Color(0xFFFF0000),
    public val bufferedColor: Color = Color.White.copy(alpha = 0.5f),
    public val trackColor: Color = Color.White.copy(alpha = 0.3f),
    public val overlayBackground: Color = Color.Black.copy(alpha = 0.7f),
    public val previewPillBackground: Color = Color.Black.copy(alpha = 0.85f),
) {
    public fun copy(
        accentColor: Color = this.accentColor,
        bufferedColor: Color = this.bufferedColor,
        trackColor: Color = this.trackColor,
        overlayBackground: Color = this.overlayBackground,
        previewPillBackground: Color = this.previewPillBackground,
    ): VideoPlayerColors = VideoPlayerColors(
        accentColor = accentColor,
        bufferedColor = bufferedColor,
        trackColor = trackColor,
        overlayBackground = overlayBackground,
        previewPillBackground = previewPillBackground,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoPlayerColors) return false
        return accentColor == other.accentColor &&
            bufferedColor == other.bufferedColor &&
            trackColor == other.trackColor &&
            overlayBackground == other.overlayBackground &&
            previewPillBackground == other.previewPillBackground
    }

    override fun hashCode(): Int {
        var result = accentColor.hashCode()
        result = 31 * result + bufferedColor.hashCode()
        result = 31 * result + trackColor.hashCode()
        result = 31 * result + overlayBackground.hashCode()
        result = 31 * result + previewPillBackground.hashCode()
        return result
    }

    override fun toString(): String =
        "VideoPlayerColors(accentColor=$accentColor, bufferedColor=$bufferedColor, trackColor=$trackColor)"
}

/**
 * Default values and factory helpers for [com.videoplayer.components.VideoPlayer] theming and configuration.
 */
public object VideoPlayerDefaults {
    @Composable
    public fun colors(
        accentColor: Color = Color(0xFFFF0000),
        bufferedColor: Color = Color.White.copy(alpha = 0.5f),
        trackColor: Color = Color.White.copy(alpha = 0.3f),
        overlayBackground: Color = Color.Black.copy(alpha = 0.7f),
        previewPillBackground: Color = Color.Black.copy(alpha = 0.85f),
    ): VideoPlayerColors = VideoPlayerColors(
        accentColor = accentColor,
        bufferedColor = bufferedColor,
        trackColor = trackColor,
        overlayBackground = overlayBackground,
        previewPillBackground = previewPillBackground,
    )

    public fun config(
        autoHideControlsTimeoutMs: Long = 3_000L,
        seekStepMs: Long = 10_000L,
        enableDoubleTapSeek: Boolean = true,
        enableVerticalSwipe: Boolean = true,
        swipeThresholdDp: Float = 60f,
        defaultSpeed: Float = 1.0f,
        doubleTapContinuationWindowMs: Long = 750L,
        playbackSpeedOptions: List<Float> = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f),
        autoPlay: Boolean = true,
        pauseOnLifecycleStop: Boolean = true,
        useTextureView: Boolean = true,
        enablePreCaching: Boolean = true,
        prefetchBytesPerVideo: Long = 2L * 1024L * 1024L,
        bufferForPlaybackMs: Int = 500,
        loadingSpinnerDelayMs: Long = 450L,
        extractVideoFrameThumbnails: Boolean = true,
    ): VideoPlayerConfig = VideoPlayerConfig(
        autoHideControlsTimeoutMs = autoHideControlsTimeoutMs,
        seekStepMs = seekStepMs,
        enableDoubleTapSeek = enableDoubleTapSeek,
        enableVerticalSwipe = enableVerticalSwipe,
        swipeThresholdDp = swipeThresholdDp,
        defaultSpeed = defaultSpeed,
        doubleTapContinuationWindowMs = doubleTapContinuationWindowMs,
        playbackSpeedOptions = playbackSpeedOptions,
        autoPlay = autoPlay,
        pauseOnLifecycleStop = pauseOnLifecycleStop,
        useTextureView = useTextureView,
        enablePreCaching = enablePreCaching,
        prefetchBytesPerVideo = prefetchBytesPerVideo,
        bufferForPlaybackMs = bufferForPlaybackMs,
        loadingSpinnerDelayMs = loadingSpinnerDelayMs,
        extractVideoFrameThumbnails = extractVideoFrameThumbnails,
    )
}
