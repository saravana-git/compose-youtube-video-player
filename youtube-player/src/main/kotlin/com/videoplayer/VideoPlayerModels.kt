package com.videoplayer

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.media3.common.MimeTypes
import java.util.Locale

/**
 * Represents a single playable video item in a playlist or standalone player.
 */
@Immutable
public data class VideoItem(
    public val id: String,
    public val title: String,
    public val subtitle: String = "",
    public val mediaUri: String,
    public val durationLabel: String = "",
    public val thumbnailUri: String? = null,
    public val subtitleUri: String? = null,
    public val subtitleMimeType: String = MimeTypes.TEXT_VTT,
    public val subtitleLanguage: String = "en",
)

/**
 * Preferred screen orientation when the player enters fullscreen mode.
 */
public enum class FullscreenOrientation {
    LANDSCAPE,
    PORTRAIT,
    UNSPECIFIED,
}

/**
 * Represents a selectable video quality option (either discovered from Media3 tracks
 * or supplied externally via custom quality hooks).
 */
@Immutable
public data class VideoQualityOption(
    public val id: String,
    public val label: String,
    public val height: Int? = null,
    public val bitrate: Int? = null,
    public val isAuto: Boolean = false,
    internal val groupIndex: Int = -1,
    internal val trackIndex: Int = -1,
) {
    public companion object {
        public val Auto: VideoQualityOption = VideoQualityOption(
            id = "auto",
            label = "Auto",
            isAuto = true,
        )
    }
}

/**
 * Represents a selectable closed-caption / subtitle track option (either discovered
 * from Media3 text tracks or supplied externally via custom caption hooks).
 */
@Immutable
public data class CaptionTrackOption(
    public val id: String,
    public val label: String,
    public val language: String? = null,
    public val isOff: Boolean = false,
    internal val groupIndex: Int = -1,
    internal val trackIndex: Int = -1,
) {
    public companion object {
        public val Off: CaptionTrackOption = CaptionTrackOption(
            id = "off",
            label = "Off",
            isOff = true,
        )
    }
}

/**
 * Direction of a double-tap seek gesture.
 */
public enum class SeekDirection {
    BACKWARD,
    FORWARD,
}

/**
 * Binary-compatible behavioural and gesture configuration for [com.videoplayer.components.VideoPlayer].
 *
 * Prefer constructing via [VideoPlayerDefaults.config] or the primary constructor.
 */
@Immutable
public class VideoPlayerConfig(
    public val autoHideControlsTimeoutMs: Long = 3_000L,
    public val seekStepMs: Long = 10_000L,
    public val enableDoubleTapSeek: Boolean = true,
    public val enableVerticalSwipe: Boolean = true,
    public val swipeThresholdDp: Float = 60f,
    public val defaultSpeed: Float = 1.0f,
    public val doubleTapContinuationWindowMs: Long = 750L,
    public val playbackSpeedOptions: List<Float> = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f),
    public val autoPlay: Boolean = true,
    public val pauseOnLifecycleStop: Boolean = true,
    public val useTextureView: Boolean = true,
    public val enablePreCaching: Boolean = true,
    public val prefetchBytesPerVideo: Long = 2L * 1024L * 1024L,
    public val bufferForPlaybackMs: Int = 500,
    public val loadingSpinnerDelayMs: Long = 450L,
    public val extractVideoFrameThumbnails: Boolean = true,
) {
    public fun copy(
        autoHideControlsTimeoutMs: Long = this.autoHideControlsTimeoutMs,
        seekStepMs: Long = this.seekStepMs,
        enableDoubleTapSeek: Boolean = this.enableDoubleTapSeek,
        enableVerticalSwipe: Boolean = this.enableVerticalSwipe,
        swipeThresholdDp: Float = this.swipeThresholdDp,
        defaultSpeed: Float = this.defaultSpeed,
        doubleTapContinuationWindowMs: Long = this.doubleTapContinuationWindowMs,
        playbackSpeedOptions: List<Float> = this.playbackSpeedOptions,
        autoPlay: Boolean = this.autoPlay,
        pauseOnLifecycleStop: Boolean = this.pauseOnLifecycleStop,
        useTextureView: Boolean = this.useTextureView,
        enablePreCaching: Boolean = this.enablePreCaching,
        prefetchBytesPerVideo: Long = this.prefetchBytesPerVideo,
        bufferForPlaybackMs: Int = this.bufferForPlaybackMs,
        loadingSpinnerDelayMs: Long = this.loadingSpinnerDelayMs,
        extractVideoFrameThumbnails: Boolean = this.extractVideoFrameThumbnails,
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

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoPlayerConfig) return false
        return autoHideControlsTimeoutMs == other.autoHideControlsTimeoutMs &&
            seekStepMs == other.seekStepMs &&
            enableDoubleTapSeek == other.enableDoubleTapSeek &&
            enableVerticalSwipe == other.enableVerticalSwipe &&
            swipeThresholdDp == other.swipeThresholdDp &&
            defaultSpeed == other.defaultSpeed &&
            doubleTapContinuationWindowMs == other.doubleTapContinuationWindowMs &&
            playbackSpeedOptions == other.playbackSpeedOptions &&
            autoPlay == other.autoPlay &&
            pauseOnLifecycleStop == other.pauseOnLifecycleStop &&
            useTextureView == other.useTextureView &&
            enablePreCaching == other.enablePreCaching &&
            prefetchBytesPerVideo == other.prefetchBytesPerVideo &&
            bufferForPlaybackMs == other.bufferForPlaybackMs &&
            loadingSpinnerDelayMs == other.loadingSpinnerDelayMs &&
            extractVideoFrameThumbnails == other.extractVideoFrameThumbnails
    }

    override fun hashCode(): Int {
        var result = autoHideControlsTimeoutMs.hashCode()
        result = 31 * result + seekStepMs.hashCode()
        result = 31 * result + enableDoubleTapSeek.hashCode()
        result = 31 * result + enableVerticalSwipe.hashCode()
        result = 31 * result + swipeThresholdDp.hashCode()
        result = 31 * result + defaultSpeed.hashCode()
        result = 31 * result + doubleTapContinuationWindowMs.hashCode()
        result = 31 * result + playbackSpeedOptions.hashCode()
        result = 31 * result + autoPlay.hashCode()
        result = 31 * result + pauseOnLifecycleStop.hashCode()
        result = 31 * result + useTextureView.hashCode()
        result = 31 * result + enablePreCaching.hashCode()
        result = 31 * result + prefetchBytesPerVideo.hashCode()
        result = 31 * result + bufferForPlaybackMs
        result = 31 * result + loadingSpinnerDelayMs.hashCode()
        result = 31 * result + extractVideoFrameThumbnails.hashCode()
        return result
    }

    override fun toString(): String =
        "VideoPlayerConfig(autoHideControlsTimeoutMs=$autoHideControlsTimeoutMs, seekStepMs=$seekStepMs, " +
            "enableDoubleTapSeek=$enableDoubleTapSeek, enableVerticalSwipe=$enableVerticalSwipe, " +
            "autoPlay=$autoPlay, bufferForPlaybackMs=$bufferForPlaybackMs, loadingSpinnerDelayMs=$loadingSpinnerDelayMs)"
}

/**
 * Unified callback holder for [com.videoplayer.components.VideoPlayer],
 * [com.videoplayer.screen.SingleVideoPlayerScreen], [com.videoplayer.screen.MultipleVideoPlayerScreen],
 * and [com.videoplayer.screen.VideoShortsPager].
 */
@Immutable
public class VideoPlayerCallbacks(
    public val onBack: (() -> Unit)? = null,
    public val onPrevious: (() -> Unit)? = null,
    public val onNext: (() -> Unit)? = null,
    public val onToggleFullscreen: ((Boolean) -> Unit)? = null,
    public val onCollapse: (() -> Unit)? = null,
    public val onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    public val onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
) {
    public fun copy(
        onBack: (() -> Unit)? = this.onBack,
        onPrevious: (() -> Unit)? = this.onPrevious,
        onNext: (() -> Unit)? = this.onNext,
        onToggleFullscreen: ((Boolean) -> Unit)? = this.onToggleFullscreen,
        onCollapse: (() -> Unit)? = this.onCollapse,
        onQualitySelected: ((VideoQualityOption) -> Unit)? = this.onQualitySelected,
        onCaptionSelected: ((CaptionTrackOption) -> Unit)? = this.onCaptionSelected,
    ): VideoPlayerCallbacks = VideoPlayerCallbacks(
        onBack = onBack,
        onPrevious = onPrevious,
        onNext = onNext,
        onToggleFullscreen = onToggleFullscreen,
        onCollapse = onCollapse,
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoPlayerCallbacks) return false
        return onBack == other.onBack &&
            onPrevious == other.onPrevious &&
            onNext == other.onNext &&
            onToggleFullscreen == other.onToggleFullscreen &&
            onCollapse == other.onCollapse &&
            onQualitySelected == other.onQualitySelected &&
            onCaptionSelected == other.onCaptionSelected
    }

    override fun hashCode(): Int {
        var result = onBack?.hashCode() ?: 0
        result = 31 * result + (onPrevious?.hashCode() ?: 0)
        result = 31 * result + (onNext?.hashCode() ?: 0)
        result = 31 * result + (onToggleFullscreen?.hashCode() ?: 0)
        result = 31 * result + (onCollapse?.hashCode() ?: 0)
        result = 31 * result + (onQualitySelected?.hashCode() ?: 0)
        result = 31 * result + (onCaptionSelected?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String = "VideoPlayerCallbacks(...)"
}

/**
 * Composable slot holder for customizing player chrome, overlays, posters, and video surface rendering
 * across [com.videoplayer.components.VideoPlayer] and player screens.
 */
@Immutable
public class VideoPlayerSlots(
    public val topBarActions: (@Composable RowScope.() -> Unit)? = null,
    public val bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
    public val videoOverlay: (@Composable BoxScope.() -> Unit)? = null,
    public val posterContent: (@Composable (Modifier) -> Unit)? = null,
    public val videoSurfaceOverride: (@Composable (Modifier) -> Unit)? = null,
) {
    public fun copy(
        topBarActions: (@Composable RowScope.() -> Unit)? = this.topBarActions,
        bottomBarActions: (@Composable RowScope.() -> Unit)? = this.bottomBarActions,
        videoOverlay: (@Composable BoxScope.() -> Unit)? = this.videoOverlay,
        posterContent: (@Composable (Modifier) -> Unit)? = this.posterContent,
        videoSurfaceOverride: (@Composable (Modifier) -> Unit)? = this.videoSurfaceOverride,
    ): VideoPlayerSlots = VideoPlayerSlots(
        topBarActions = topBarActions,
        bottomBarActions = bottomBarActions,
        videoOverlay = videoOverlay,
        posterContent = posterContent,
        videoSurfaceOverride = videoSurfaceOverride,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoPlayerSlots) return false
        return topBarActions == other.topBarActions &&
            bottomBarActions == other.bottomBarActions &&
            videoOverlay == other.videoOverlay &&
            posterContent == other.posterContent &&
            videoSurfaceOverride == other.videoSurfaceOverride
    }

    override fun hashCode(): Int {
        var result = topBarActions?.hashCode() ?: 0
        result = 31 * result + (bottomBarActions?.hashCode() ?: 0)
        result = 31 * result + (videoOverlay?.hashCode() ?: 0)
        result = 31 * result + (posterContent?.hashCode() ?: 0)
        result = 31 * result + (videoSurfaceOverride?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String = "VideoPlayerSlots(...)"
}

/**
 * Formats a duration in milliseconds into YouTube-style timestamp strings:
 * - Under 1 hour: `M:SS` (e.g. `0:05`, `12:34`)
 * - 1 hour or more: `H:MM:SS` (e.g. `1:05:09`)
 */
public fun formatDuration(millis: Long): String {
    val safeMillis = millis.coerceAtLeast(0L)
    val totalSeconds = safeMillis / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L

    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

/**
 * Formats playback speed into YouTube-style labels (e.g. `1.0f` -> `"Normal"`, `1.5f` -> `"1.5x"`).
 */
public fun formatPlaybackSpeed(speed: Float): String {
    if (speed == 1.0f) return "Normal"
    val formatted = if (speed % 1.0f == 0f) {
        speed.toInt().toString()
    } else {
        speed.toString().trimEnd('0').trimEnd('.')
    }
    return "${formatted}x"
}

/**
 * Clamps a target seek position to `[0, durationMs]` when duration is known, or `>= 0` otherwise.
 */
internal fun clampSeekPosition(targetMs: Long, durationMs: Long): Long {
    val nonNegative = targetMs.coerceAtLeast(0L)
    return if (durationMs > 0L) nonNegative.coerceAtMost(durationMs) else nonNegative
}
