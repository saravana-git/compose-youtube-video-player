package com.videoplayer.components

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import com.videoplayer.FullscreenOrientation
import com.videoplayer.R
import com.videoplayer.VideoPlayerCallbacks
import com.videoplayer.VideoPlayerColors
import com.videoplayer.VideoPlayerDefaults
import com.videoplayer.VideoPlayerSlots
import com.videoplayer.VideoPlayerState
import kotlinx.coroutines.launch

/**
 * Low-level Media3 [PlayerView] surface wrapper with built-in controller disabled
 * so Compose controls and subtitle rendering stay cleanly separated.
 *
 * Uses a `TextureView`-backed [PlayerView] by default ([useTextureView] = true) so
 * vertical pager swipes, rounded corners, and Compose preview overlays composite without
 * `SurfaceView` z-order bleeding or stale-frame flashes. Set [useTextureView] = false for
 * DRM streams requiring a secure `SurfaceView`.
 */
@OptIn(UnstableApi::class)
@Composable
public fun VideoSurface(
    exoPlayer: ExoPlayer,
    modifier: Modifier = Modifier,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    useTextureView: Boolean = true,
) {
    AndroidView(
        factory = { context ->
            val playerView = if (useTextureView) {
                LayoutInflater.from(context)
                    .inflate(R.layout.youtube_player_texture_view, null, false) as PlayerView
            } else {
                PlayerView(context)
            }
            playerView.apply {
                useController = false
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                setKeepContentOnPlayerReset(false)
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
 * Core reusable state-hoisted [VideoPlayer] component used by both
 * [com.videoplayer.screen.SingleVideoPlayerScreen] and
 * [com.videoplayer.screen.MultipleVideoPlayerScreen], as well as standalone embedded layouts.
 *
 * Construct [state] via [com.videoplayer.rememberVideoPlayerState] (accepting an externally owned
 * `ExoPlayer`, a `VideoItem`, a `List<VideoItem>`, or a direct `videoUrl`).
 */
@Composable
public fun VideoPlayer(
    state: VideoPlayerState,
    modifier: Modifier = Modifier,
    title: String? = state.currentVideo?.title,
    subtitle: String? = state.currentVideo?.subtitle,
    colors: VideoPlayerColors = VideoPlayerDefaults.colors(),
    currentIndex: Int = state.currentIndex,
    queueSize: Int = maxOf(state.playlist.size, state.exoPlayer.mediaItemCount, 1),
    isFullscreen: Boolean = state.isFullscreen,
    showCollapseButton: Boolean = false,
    enableFullscreenHandling: Boolean = true,
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.LANDSCAPE,
    enableGestures: Boolean = true,
    enableSwipeFullscreen: Boolean = state.config.enableVerticalSwipe,
    showControlsOverlay: Boolean = true,
    callbacks: VideoPlayerCallbacks = VideoPlayerCallbacks(),
    slots: VideoPlayerSlots = VideoPlayerSlots(),
) {
    val config = state.config
    val exoPlayer = state.exoPlayer
    val effectiveFullscreenHandling = enableFullscreenHandling && callbacks.onToggleFullscreen == null

    val requestFullscreenChange: (Boolean) -> Unit = { targetFullscreen ->
        state.enterFullscreenDragProgress = 0f
        state.exitFullscreenDragProgress = 0f
        val externalToggle = callbacks.onToggleFullscreen
        if (externalToggle != null) {
            externalToggle(targetFullscreen)
        } else if (targetFullscreen) {
            state.enterFullscreen()
        } else {
            state.exitFullscreen()
        }
    }

    if (effectiveFullscreenHandling) {
        VideoFullscreenEffect(
            isFullscreen = isFullscreen,
            onExitFullscreen = {
                val onBack = callbacks.onBack
                if (onBack != null) onBack() else requestFullscreenChange(false)
            },
            orientation = fullscreenOrientation,
        )
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val settleScale = remember { Animatable(1f) }
    var previousFullscreen by remember { mutableStateOf(isFullscreen) }
    LaunchedEffect(isFullscreen) {
        if (isFullscreen != previousFullscreen) {
            previousFullscreen = isFullscreen
            settleScale.snapTo(if (isFullscreen) 0.92f else 1.04f)
            settleScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    // Scale full swipe travel directly from config.swipeThresholdDp so commit happens right at swipeThresholdDp.
    val swipeDragDistancePx = with(density) {
        (config.swipeThresholdDp.coerceAtLeast(24f) / ENTER_FULLSCREEN_SWIPE_THRESHOLD).dp.toPx()
    }.coerceAtLeast(1f)
    var lastVerticalDelta by remember { mutableFloatStateOf(0f) }

    val standaloneSwipeModifier = if (enableGestures && enableSwipeFullscreen) {
        Modifier.pointerInput(isFullscreen, swipeDragDistancePx) {
            detectVerticalDragGestures(
                onDragStart = {
                    lastVerticalDelta = 0f
                },
                onDragEnd = {
                    if (!isFullscreen) {
                        val shouldEnter = state.enterFullscreenDragProgress >= ENTER_FULLSCREEN_SWIPE_THRESHOLD ||
                            (lastVerticalDelta < -18f && state.enterFullscreenDragProgress > 0.15f)
                        if (shouldEnter) {
                            requestFullscreenChange(true)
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
                            requestFullscreenChange(false)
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
                    if (!isFullscreen) {
                        if (dragAmount < 0f || state.enterFullscreenDragProgress > 0f) {
                            change.consume()
                            if (state.areControlsVisible) state.hideControls()
                            val next = (state.enterFullscreenDragProgress + (-dragAmount / swipeDragDistancePx))
                                .coerceIn(0f, 1f)
                            state.enterFullscreenDragProgress = next
                        }
                    } else {
                        if (dragAmount > 0f || state.exitFullscreenDragProgress > 0f) {
                            change.consume()
                            if (state.areControlsVisible) state.hideControls()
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
        isFullscreen = isFullscreen,
        enterProgress = state.enterFullscreenDragProgress,
        exitProgress = state.exitFullscreenDragProgress,
    )

    val outerContainerModifier = if (isFullscreen) {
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
            val surfaceOverride = slots.videoSurfaceOverride
            if (surfaceOverride != null) {
                surfaceOverride(Modifier.fillMaxSize())
            } else {
                VideoSurface(
                    exoPlayer = exoPlayer,
                    modifier = Modifier.fillMaxSize(),
                    useTextureView = config.useTextureView,
                )

                // Mask stale frames on the surface until Media3 renders frame 0 of the current item.
                AnimatedVisibility(
                    visible = !state.isFirstFrameRendered,
                    enter = EnterTransition.None,
                    exit = fadeOut(tween(100)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val poster = slots.posterContent
                    if (poster != null) {
                        poster(Modifier.fillMaxSize())
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                        )
                    }
                }
            }

            if (enableGestures) {
                VideoGestureOverlay(
                    onSingleTap = { state.toggleControls() },
                    onDoubleTapSeek = { _, deltaMs ->
                        state.seekBy(deltaMs)
                    },
                    onCenterDoubleTap = { state.togglePlayPause() },
                    seekStepMs = config.seekStepMs,
                    continuationWindowMs = config.doubleTapContinuationWindowMs,
                    enableDoubleTapSeek = config.enableDoubleTapSeek,
                )
            }

            if (showControlsOverlay) {
                VideoControlsOverlay(
                    state = state,
                    title = title,
                    subtitle = subtitle,
                    colors = colors,
                    isFullscreen = isFullscreen,
                    currentIndex = currentIndex,
                    queueSize = queueSize,
                    showCollapseButton = showCollapseButton,
                    onCollapseClick = callbacks.onCollapse,
                    onBack = callbacks.onBack,
                    onToggleFullscreen = { requestFullscreenChange(!isFullscreen) },
                    onNextClick = callbacks.onNext,
                    onPreviousClick = callbacks.onPrevious,
                    onCaptionSelected = callbacks.onCaptionSelected,
                    topBarActions = slots.topBarActions,
                    bottomBarActions = slots.bottomBarActions,
                )
            }

            // Consumer custom overlay layer (toasts, watermarks, badges, etc.)
            slots.videoOverlay?.invoke(this)
        }

        VideoFullscreenSwipeHintOverlay(
            visuals = swipeVisuals,
            colors = colors,
        )
    }

    VideoSettingsBottomSheet(
        state = state,
        onDismiss = { state.closeSettings() },
        onQualitySelected = callbacks.onQualitySelected,
        onCaptionSelected = callbacks.onCaptionSelected,
    )
}
