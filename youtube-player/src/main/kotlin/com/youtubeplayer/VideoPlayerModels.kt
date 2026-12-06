package com.youtubeplayer

import androidx.compose.runtime.Immutable
import androidx.media3.common.MimeTypes
import java.util.Locale

/**
 * Represents a single playable video item in a playlist or standalone player.
 */
@Immutable
data class YouTubeVideoItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val mediaUri: String,
    val durationLabel: String = "",
    val thumbnailUri: String? = null,
    val subtitleUri: String? = null,
    val subtitleMimeType: String = MimeTypes.TEXT_VTT,
    val subtitleLanguage: String = "en",
)

/**
 * Preferred screen orientation when the player enters fullscreen mode.
 */
enum class FullscreenOrientation {
    LANDSCAPE,
    PORTRAIT,
    UNSPECIFIED,
}

/**
 * Represents a selectable video quality option (either discovered from Media3 tracks
 * or supplied externally via custom quality hooks).
 */
@Immutable
data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int? = null,
    val bitrate: Int? = null,
    val isAuto: Boolean = false,
    internal val groupIndex: Int = -1,
    internal val trackIndex: Int = -1,
) {
    companion object {
        val Auto = VideoQualityOption(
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
data class CaptionTrackOption(
    val id: String,
    val label: String,
    val language: String? = null,
    val isOff: Boolean = false,
    internal val groupIndex: Int = -1,
    internal val trackIndex: Int = -1,
) {
    companion object {
        val Off = CaptionTrackOption(
            id = "off",
            label = "Off",
            isOff = true,
        )
    }
}

/**
 * Direction of a double-tap seek gesture.
 */
enum class SeekDirection {
    BACKWARD,
    FORWARD,
}

/**
 * Behavioural and gesture configuration for [com.youtubeplayer.components.VideoPlayer].
 */
@Immutable
data class YouTubePlayerConfig(
    val autoHideControlsTimeoutMs: Long = 3_000L,
    val seekStepMs: Long = 10_000L,
    val enableDoubleTapSeek: Boolean = true,
    val enableVerticalSwipe: Boolean = true,
    val swipeThresholdDp: Float = 60f,
    val defaultSpeed: Float = 1.0f,
    val doubleTapContinuationWindowMs: Long = 750L,
    val playbackSpeedOptions: List<Float> = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f),
    val autoPlay: Boolean = true,
    val pauseOnLifecycleStop: Boolean = true,
    val useTextureView: Boolean = true,
    val enablePreCaching: Boolean = true,
    val prefetchBytesPerVideo: Long = 2L * 1024L * 1024L,
    val bufferForPlaybackMs: Int = 500,
    val loadingSpinnerDelayMs: Long = 450L,
    val extractVideoFrameThumbnails: Boolean = true,
)

/**
 * Formats a duration in milliseconds into YouTube-style timestamp strings:
 * - Under 1 hour: `M:SS` (e.g. `0:05`, `12:34`)
 * - 1 hour or more: `H:MM:SS` (e.g. `1:05:09`)
 */
fun formatDuration(millis: Long): String {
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
fun formatPlaybackSpeed(speed: Float): String {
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
fun clampSeekPosition(targetMs: Long, durationMs: Long): Long {
    val nonNegative = targetMs.coerceAtLeast(0L)
    return if (durationMs > 0L) nonNegative.coerceAtMost(durationMs) else nonNegative
}
