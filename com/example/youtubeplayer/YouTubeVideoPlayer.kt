package com.example.youtubeplayer

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * Low-level Media3 [PlayerView] surface wrapper with built-in controller disabled
 * so Compose controls and subtitle rendering stay cleanly separated.
 */
@OptIn(UnstableApi::class)
@Composable
fun YouTubeVideoSurface(
    exoPlayer: ExoPlayer,
    modifier: Modifier = Modifier,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                this.resizeMode = resizeMode
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                player = exoPlayer
            }
        },
        update = { playerView ->
            if (playerView.player !== exoPlayer) {
                playerView.player = exoPlayer
            }
            if (playerView.resizeMode != resizeMode) {
                playerView.resizeMode = resizeMode
            }
        },
        onRelease = { playerView ->
            playerView.player = null
        },
        modifier = modifier.background(Color.Black),
    )
}

/**
 * Standalone YouTube-style Jetpack Compose video player backed by Media3 [ExoPlayer].
 *
 * Includes:
 * - Play / Pause / Replay / Retry, seek bar with buffer indicator & scrub tooltip, timestamps, buffering spinner
 * - Tap to toggle & auto-hide controls overlay
 * - Cumulative double-tap left/right ±10s seek with YouTube ripple & animated chevrons
 * - Fullscreen landscape orientation + immersive system bars + Back button handling
 * - Material 3 settings bottom sheet (Quality, Playback Speed, Captions, Audio Mute)
 * - Next / Previous video buttons with playlist support or external callbacks
 */
@Composable
fun YouTubeVideoPlayer(
    state: YouTubePlayerState,
    modifier: Modifier = Modifier,
    showCollapseButton: Boolean = false,
    onCollapseClick: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    onPreviousClick: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    enableFullscreenHandling: Boolean = true,
    enableGestures: Boolean = true,
    showControlsOverlay: Boolean = true,
) {
    if (enableFullscreenHandling) {
        YouTubeFullscreenEffect(
            isFullscreen = state.isFullscreen,
            onExitFullscreen = { state.exitFullscreen() },
        )
    }

    val containerModifier = if (state.isFullscreen) {
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    } else {
        modifier.background(Color.Black)
    }

    Box(modifier = containerModifier) {
        YouTubeVideoSurface(
            exoPlayer = state.exoPlayer,
            modifier = Modifier.fillMaxSize(),
        )

        if (enableGestures) {
            YouTubeGestureOverlay(
                onSingleTap = { state.toggleControls() },
                onDoubleTapSeek = { _, deltaMs ->
                    state.seekBy(deltaMs)
                },
                onCenterDoubleTap = { state.togglePlayPause() },
                seekStepMs = state.config.doubleTapSeekMs,
                continuationWindowMs = state.config.doubleTapContinuationWindowMs,
            )
        }

        if (showControlsOverlay) {
            YouTubeControlsOverlay(
                state = state,
                showCollapseButton = showCollapseButton,
                onCollapseClick = onCollapseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onCaptionSelected = onCaptionSelected,
            )
        }
    }

    YouTubeSettingsBottomSheet(
        state = state,
        onDismiss = { state.closeSettings() },
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
    )
}

/**
 * Convenience overload for playing a single video URL with minimal boilerplate.
 */
@Composable
fun YouTubeVideoPlayer(
    videoUrl: String,
    title: String,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
    subtitle: String = "",
    subtitleUrl: String? = null,
    config: YouTubePlayerConfig = YouTubePlayerConfig(),
    onNextClick: (() -> Unit)? = null,
    onPreviousClick: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
) {
    val items = remember(videoUrl, title, subtitle, subtitleUrl) {
        listOf(
            YouTubeVideoItem(
                id = videoUrl,
                title = title,
                subtitle = subtitle,
                mediaUri = videoUrl,
                subtitleUri = subtitleUrl,
            ),
        )
    }
    val state = rememberYouTubePlayerState(
        items = items,
        config = config,
    )

    YouTubeVideoPlayer(
        state = state,
        modifier = modifier,
        onNextClick = onNextClick,
        onPreviousClick = onPreviousClick,
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
    )
}
