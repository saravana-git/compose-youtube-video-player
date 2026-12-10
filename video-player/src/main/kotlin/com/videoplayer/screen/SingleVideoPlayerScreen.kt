package com.videoplayer.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videoplayer.FullscreenOrientation
import com.videoplayer.VideoItem
import com.videoplayer.VideoPlayerCallbacks
import com.videoplayer.VideoPlayerColors
import com.videoplayer.VideoPlayerDefaults
import com.videoplayer.VideoPlayerSlots
import com.videoplayer.VideoPlayerState
import com.videoplayer.components.VideoFullscreenEffect
import com.videoplayer.components.VideoPlayer
import com.videoplayer.rememberVideoThumbnail

/**
 * Single-video watch screen experience built on top of [VideoPlayer]:
 *
 * - **Portrait mode:** Pins the 16:9 [VideoPlayer] at the top with a seamless video thumbnail
 *   poster shutter before frame 0 renders, displays the video title/subtitle below, and renders
 *   optional consumer [detailsContent] (descriptions, actions, comments, etc.).
 * - **Fullscreen mode:** Expands [VideoPlayer] to full-bleed edge-to-edge playback with
 *   immersive system bars, orientation handling ([fullscreenOrientation]), and swipe-down to exit.
 *
 * Create [state] via [com.videoplayer.rememberVideoPlayerState] (from a `VideoItem`, `videoUrl`,
 * or an externally owned `ExoPlayer`).
 */
@Composable
public fun SingleVideoPlayerScreen(
    state: VideoPlayerState,
    modifier: Modifier = Modifier,
    video: VideoItem? = state.currentVideo,
    colors: VideoPlayerColors = VideoPlayerDefaults.colors(),
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.UNSPECIFIED,
    enableFullscreenHandling: Boolean = true,
    thumbnailHeaders: Map<String, String> = emptyMap(),
    callbacks: VideoPlayerCallbacks = VideoPlayerCallbacks(),
    slots: VideoPlayerSlots = VideoPlayerSlots(),
    thumbnailContent: (@Composable (item: VideoItem, modifier: Modifier) -> Unit)? = null,
    detailsContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val activeVideo = video ?: state.currentVideo

    if (enableFullscreenHandling) {
        VideoFullscreenEffect(
            isFullscreen = state.isFullscreen,
            onExitFullscreen = { state.exitFullscreen() },
            orientation = fullscreenOrientation,
        )
    }

    val resolvedPosterSlot: (@Composable (Modifier) -> Unit)? = slots.posterContent ?: activeVideo?.let { item ->
        { posterModifier ->
            if (thumbnailContent != null) {
                thumbnailContent(item, posterModifier.background(Color.Black))
            } else {
                val bmp = rememberVideoThumbnail(
                    item = item,
                    headers = thumbnailHeaders,
                    extractVideoFrameFallback = state.config.extractVideoFrameThumbnails,
                )
                Box(modifier = posterModifier.background(Color.Black)) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    val resolvedSlots = slots.copy(posterContent = resolvedPosterSlot)
    val toggleFullscreenHandler: (Boolean) -> Unit = callbacks.onToggleFullscreen ?: { target ->
        if (target) state.enterFullscreen() else state.exitFullscreen()
    }

    if (state.isFullscreen) {
        VideoPlayer(
            state = state,
            modifier = modifier.fillMaxSize(),
            title = activeVideo?.title,
            subtitle = activeVideo?.subtitle,
            colors = colors,
            isFullscreen = true,
            enableFullscreenHandling = false,
            enableSwipeFullscreen = state.config.enableVerticalSwipe,
            callbacks = callbacks.copy(
                onToggleFullscreen = toggleFullscreenHandler,
                onBack = { state.exitFullscreen() },
            ),
            slots = resolvedSlots,
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            VideoPlayer(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                title = activeVideo?.title,
                subtitle = activeVideo?.subtitle,
                colors = colors,
                isFullscreen = false,
                enableFullscreenHandling = false,
                enableSwipeFullscreen = state.config.enableVerticalSwipe,
                callbacks = callbacks.copy(
                    onToggleFullscreen = toggleFullscreenHandler,
                ),
                slots = resolvedSlots,
            )

            if (activeVideo != null && (activeVideo.title.isNotEmpty() || activeVideo.subtitle.isNotEmpty())) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (activeVideo.title.isNotEmpty()) {
                        Text(
                            text = activeVideo.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (activeVideo.subtitle.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = activeVideo.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (detailsContent != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    detailsContent()
                }
            }
        }
    }
}
