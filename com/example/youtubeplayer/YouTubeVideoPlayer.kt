package com.example.youtubeplayer

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch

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
 * - Interactive swipe-up to enter fullscreen & swipe-down to exit fullscreen with spring scale/corner animations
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
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.LANDSCAPE,
    enableGestures: Boolean = true,
    enableSwipeFullscreen: Boolean = state.config.enableSwipeFullscreenGesture,
    showControlsOverlay: Boolean = true,
    videoSurfaceOverride: (@Composable (Modifier) -> Unit)? = null,
) {
    if (enableFullscreenHandling) {
        YouTubeFullscreenEffect(
            isFullscreen = state.isFullscreen,
            onExitFullscreen = { state.exitFullscreen() },
            orientation = fullscreenOrientation,
        )
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Smooth spring settle animation whenever fullscreen enters or exits.
    val settleScale = remember { Animatable(1f) }
    var previousFullscreen by remember { mutableStateOf(state.isFullscreen) }
    LaunchedEffect(state.isFullscreen) {
        if (state.isFullscreen != previousFullscreen) {
            previousFullscreen = state.isFullscreen
            settleScale.snapTo(if (state.isFullscreen) 0.92f else 1.04f)
            settleScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    // Standalone vertical swipe-up (enter fullscreen) & swipe-down (exit fullscreen) gesture.
    val swipeDragDistancePx = with(density) { 150.dp.toPx() }.coerceAtLeast(1f)
    var lastVerticalDelta by remember { mutableFloatStateOf(0f) }

    val standaloneSwipeModifier = if (enableGestures && enableSwipeFullscreen) {
        Modifier.pointerInput(state.isFullscreen, swipeDragDistancePx) {
            detectVerticalDragGestures(
                onDragStart = {
                    lastVerticalDelta = 0f
                },
                onDragEnd = {
                    if (!state.isFullscreen) {
                        val shouldEnter = state.enterFullscreenDragProgress >= ENTER_FULLSCREEN_SWIPE_THRESHOLD ||
                            (lastVerticalDelta < -18f && state.enterFullscreenDragProgress > 0.15f)
                        if (shouldEnter) {
                            state.enterFullscreen()
                        } else {
                            val start = state.enterFullscreenDragProgress
                            scope.launch {
                                Animatable(start).animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                ) {
                                    state.enterFullscreenDragProgress = value
                                }
                            }
                        }
                    } else {
                        val shouldExit = state.exitFullscreenDragProgress >= EXIT_FULLSCREEN_SWIPE_THRESHOLD ||
                            (lastVerticalDelta > 18f && state.exitFullscreenDragProgress > 0.15f)
                        if (shouldExit) {
                            state.exitFullscreen()
                        } else {
                            val start = state.exitFullscreenDragProgress
                            scope.launch {
                                Animatable(start).animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                ) {
                                    state.exitFullscreenDragProgress = value
                                }
                            }
                        }
                    }
                },
                onDragCancel = {
                    scope.launch {
                        Animatable(state.enterFullscreenDragProgress).animateTo(0f) {
                            state.enterFullscreenDragProgress = value
                        }
                        Animatable(state.exitFullscreenDragProgress).animateTo(0f) {
                            state.exitFullscreenDragProgress = value
                        }
                    }
                },
                onVerticalDrag = { change, dragAmount ->
                    if (state.isScrubbing) return@detectVerticalDragGestures
                    lastVerticalDelta = dragAmount
                    if (!state.isFullscreen) {
                        // Swipe UP to enter fullscreen
                        if (dragAmount < 0f || state.enterFullscreenDragProgress > 0f) {
                            change.consume()
                            if (state.isControlsVisible) state.hideControls()
                            val next = (state.enterFullscreenDragProgress + (-dragAmount / swipeDragDistancePx))
                                .coerceIn(0f, 1f)
                            state.enterFullscreenDragProgress = next
                        }
                    } else {
                        // Swipe DOWN to exit fullscreen
                        if (dragAmount > 0f || state.exitFullscreenDragProgress > 0f) {
                            change.consume()
                            if (state.isControlsVisible) state.hideControls()
                            val next = (state.exitFullscreenDragProgress + (dragAmount / swipeDragDistancePx))
                                .coerceIn(0f, 1f)
                            state.exitFullscreenDragProgress = next
                        }
                    }
                },
            )
        }
    } else {
        Modifier
    }

    val swipeVisuals = computeFullscreenSwipeVisuals(
        isFullscreen = state.isFullscreen,
        enterProgress = state.enterFullscreenDragProgress,
        exitProgress = state.exitFullscreenDragProgress,
    )

    val outerContainerModifier = if (state.isFullscreen) {
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = swipeVisuals.backdropAlpha))
            .then(standaloneSwipeModifier)
    } else {
        modifier
            .background(Color.Black)
            .then(standaloneSwipeModifier)
    }

    val combinedScale = swipeVisuals.scale * settleScale.value
    val translationYPx = with(density) { swipeVisuals.translationYDp.toPx() }
    val cornerRadiusDp = swipeVisuals.cornerRadiusDp

    Box(modifier = outerContainerModifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = combinedScale
                    scaleY = combinedScale
                    translationY = translationYPx
                    if (cornerRadiusDp > 0.dp) {
                        shape = RoundedCornerShape(cornerRadiusDp)
                        clip = true
                    }
                }
                .background(Color.Black),
        ) {
            if (videoSurfaceOverride != null) {
                videoSurfaceOverride(Modifier.fillMaxSize())
            } else {
                YouTubeVideoSurface(
                    exoPlayer = state.exoPlayer,
                    modifier = Modifier.fillMaxSize(),
                )
            }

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

        YouTubeFullscreenSwipeHintOverlay(
            visuals = swipeVisuals,
            accentColor = state.config.accentColor,
        )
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
