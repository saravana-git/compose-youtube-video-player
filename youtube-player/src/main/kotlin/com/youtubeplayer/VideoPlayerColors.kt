package com.youtubeplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Theme color tokens for [com.youtubeplayer.components.VideoPlayer],
 * [com.youtubeplayer.components.VideoSeekBar],
 * [com.youtubeplayer.components.VideoControlsOverlay], and
 * [com.youtubeplayer.components.VideoMiniPlayerContainer].
 */
@Immutable
data class VideoPlayerColors(
    val accentColor: Color = Color(0xFFFF0000),
    val bufferedColor: Color = Color.White.copy(alpha = 0.5f),
    val trackColor: Color = Color.White.copy(alpha = 0.3f),
    val overlayBackground: Color = Color.Black.copy(alpha = 0.7f),
    val previewPillBackground: Color = Color.Black.copy(alpha = 0.85f),
)

/**
 * Default values and factory helpers for [com.youtubeplayer.components.VideoPlayer] theming.
 */
object VideoPlayerDefaults {
    @Composable
    fun colors(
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
}
