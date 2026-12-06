package com.youtubeplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Theme color tokens for [com.youtubeplayer.component.VideoPlayer], [YouTubeSeekBar], [YouTubeControlsOverlay],
 * and [YouTubeMiniPlayerContainer].
 */
@Immutable
data class YouTubePlayerColors(
    val accentColor: Color = Color(0xFFFF0000),
    val bufferedColor: Color = Color.White.copy(alpha = 0.5f),
    val trackColor: Color = Color.White.copy(alpha = 0.3f),
    val overlayBackground: Color = Color.Black.copy(alpha = 0.7f),
    val previewPillBackground: Color = Color.Black.copy(alpha = 0.85f),
)

/**
 * Default values and factory helpers for [com.youtubeplayer.component.VideoPlayer] theming.
 */
object YouTubePlayerDefaults {
    @Composable
    fun colors(
        accentColor: Color = Color(0xFFFF0000),
        bufferedColor: Color = Color.White.copy(alpha = 0.5f),
        trackColor: Color = Color.White.copy(alpha = 0.3f),
        overlayBackground: Color = Color.Black.copy(alpha = 0.7f),
        previewPillBackground: Color = Color.Black.copy(alpha = 0.85f),
    ): YouTubePlayerColors = YouTubePlayerColors(
        accentColor = accentColor,
        bufferedColor = bufferedColor,
        trackColor = trackColor,
        overlayBackground = overlayBackground,
        previewPillBackground = previewPillBackground,
    )
}
