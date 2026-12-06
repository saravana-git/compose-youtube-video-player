package com.youtubeplayer.component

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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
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
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.youtubeplayer.CaptionTrackOption
import com.youtubeplayer.ENTER_FULLSCREEN_SWIPE_THRESHOLD
import com.youtubeplayer.EXIT_FULLSCREEN_SWIPE_THRESHOLD
import com.youtubeplayer.FullscreenOrientation
import com.youtubeplayer.R
import com.youtubeplayer.VideoQualityOption
import com.youtubeplayer.YouTubeControlsOverlay
import com.youtubeplayer.YouTubeFullscreenEffect
import com.youtubeplayer.YouTubeFullscreenSwipeHintOverlay
import com.youtubeplayer.YouTubeGestureOverlay
import com.youtubeplayer.YouTubePlayerColors
import com.youtubeplayer.YouTubePlayerConfig
import com.youtubeplayer.YouTubePlayerDefaults
import com.youtubeplayer.YouTubePlayerState
import com.youtubeplayer.YouTubeSettingsBottomSheet
import com.youtubeplayer.YouTubeVideoItem
import com.youtubeplayer.computeFullscreenSwipeVisuals
import com.youtubeplayer.rememberYouTubePlayerState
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
fun VideoSurface(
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
 * Core reusable [VideoPlayer] component used by both [com.youtubeplayer.screen.SingleVideoPlayerScreen]
 * and [com.youtubeplayer.screen.MultipleVideoPlayerScreen], as well as standalone integrations.
 *
 * Supports:
 * - External [ExoPlayer] ownership (custom `OkHttpDataSource.Factory` auth, DRM, codecs, PiP, MediaSession)
 * - Composable slot APIs: [topBarActions], [bottomBarActions], [videoOverlay], and [posterContent]
 * - Controlled [isFullscreen], [onToggleFullscreen], [onBack], [currentIndex], [queueSize], [onPrevious], [onNext]
 * - Configurable [YouTubePlayerConfig] gestures (`seekStepMs`, `enableDoubleTapSeek`, `enableVerticalSwipe`, `swipeThresholdDp`)
 * - Configurable [YouTubePlayerColors] theming
 */
@Composable
fun VideoPlayer(
    exoPlayer: ExoPlayer,
    title: String? = null,
    modifier: Modifier = Modifier,
    config: YouTubePlayerConfig = YouTubePlayerConfig(),
    playerState: YouTubePlayerState = rememberYouTubePlayerState(exoPlayer = exoPlayer, config = config),
    colors: YouTubePlayerColors = YouTubePlayerDefaults.colors(),
    currentIndex: Int = playerState.currentIndex,
    queueSize: Int = maxOf(playerState.playlist.size, exoPlayer.mediaItemCount, 1),
    isFullscreen: Boolean = playerState.isFullscreen,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onToggleFullscreen: ((Boolean) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
    videoOverlay: (@Composable BoxScope.() -> Unit)? = null,
    subtitle: String? = null,
    showCollapseButton: Boolean = false,
    onCollapseClick: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    enableFullscreenHandling: Boolean = onToggleFullscreen == null,
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.LANDSCAPE,
    enableGestures: Boolean = true,
    enableSwipeFullscreen: Boolean = config.enableVerticalSwipe,
    showControlsOverlay: Boolean = true,
    posterContent: (@Composable (Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (Modifier) -> Unit)? = null,
) {
    val requestFullscreenChange: (Boolean) -> Unit = { targetFullscreen ->
        playerState.enterFullscreenDragProgress = 0f
        playerState.exitFullscreenDragProgress = 0f
        if (onToggleFullscreen != null) {
            onToggleFullscreen(targetFullscreen)
        } else if (targetFullscreen) {
            playerState.enterFullscreen()
        } else {
            playerState.exitFullscreen()
        }
    }

    if (enableFullscreenHandling) {
        YouTubeFullscreenEffect(
            isFullscreen = isFullscreen,
            onExitFullscreen = {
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
    val swipeDragDistancePx = with(density) { (config.swipeThresholdDp.coerceAtLeast(24f) / ENTER_FULLSCREEN_SWIPE_THRESHOLD).dp.toPx() }
        .coerceAtLeast(1f)
    var lastVerticalDelta by remember { mutableFloatStateOf(0f) }

    val standaloneSwipeModifier = if (enableGestures && enableSwipeFullscreen) {
        Modifier.pointerInput(isFullscreen, swipeDragDistancePx) {
            detectVerticalDragGestures(
                onDragStart = {
                    lastVerticalDelta = 0f
                },
                onDragEnd = {
                    if (!isFullscreen) {
                        val shouldEnter = playerState.enterFullscreenDragProgress >= ENTER_FULLSCREEN_SWIPE_THRESHOLD ||
                            (lastVerticalDelta < -18f && playerState.enterFullscreenDragProgress > 0.15f)
                        if (shouldEnter) {
                            requestFullscreenChange(true)
                        } else {
                            val start = playerState.enterFullscreenDragProgress
                            scope.launch {
                                Animatable(start).animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                ) {
                                    playerState.enterFullscreenDragProgress = value
                                }
                            }
                        }
                    } else {
                        val shouldExit = playerState.exitFullscreenDragProgress >= EXIT_FULLSCREEN_SWIPE_THRESHOLD ||
                            (lastVerticalDelta > 18f && playerState.exitFullscreenDragProgress > 0.15f)
                        if (shouldExit) {
                            requestFullscreenChange(false)
                        } else {
                            val start = playerState.exitFullscreenDragProgress
                            scope.launch {
                                Animatable(start).animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                ) {
                                    playerState.exitFullscreenDragProgress = value
                                }
                            }
                        }
                    }
                },
                onDragCancel = {
                    scope.launch {
                        Animatable(playerState.enterFullscreenDragProgress).animateTo(0f) {
                            playerState.enterFullscreenDragProgress = value
                        }
                        Animatable(playerState.exitFullscreenDragProgress).animateTo(0f) {
                            playerState.exitFullscreenDragProgress = value
                        }
                    }
                },
                onVerticalDrag = { change, dragAmount ->
                    if (playerState.isScrubbing) return@detectVerticalDragGestures
                    lastVerticalDelta = dragAmount
                    if (!isFullscreen) {
                        if (dragAmount < 0f || playerState.enterFullscreenDragProgress > 0f) {
                            change.consume()
                            if (playerState.areControlsVisible) playerState.hideControls()
                            val next = (playerState.enterFullscreenDragProgress + (-dragAmount / swipeDragDistancePx))
                                .coerceIn(0f, 1f)
                            playerState.enterFullscreenDragProgress = next
                        }
                    } else {
                        if (dragAmount > 0f || playerState.exitFullscreenDragProgress > 0f) {
                            change.consume()
                            if (playerState.areControlsVisible) playerState.hideControls()
                            val next = (playerState.exitFullscreenDragProgress + (dragAmount / swipeDragDistancePx))
                                .coerceIn(0f, 1f)
                            playerState.exitFullscreenDragProgress = next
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
        enterProgress = playerState.enterFullscreenDragProgress,
        exitProgress = playerState.exitFullscreenDragProgress,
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
            if (videoSurfaceOverride != null) {
                videoSurfaceOverride(Modifier.fillMaxSize())
            } else {
                VideoSurface(
                    exoPlayer = exoPlayer,
                    modifier = Modifier.fillMaxSize(),
                    useTextureView = config.useTextureView,
                )

                // Mask stale frames on the surface until Media3 renders frame 0 of the current item.
                AnimatedVisibility(
                    visible = !playerState.isFirstFrameRendered,
                    enter = EnterTransition.None,
                    exit = fadeOut(tween(100)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (posterContent != null) {
                        posterContent(Modifier.fillMaxSize())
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
                YouTubeGestureOverlay(
                    onSingleTap = { playerState.toggleControls() },
                    onDoubleTapSeek = { _, deltaMs ->
                        playerState.seekBy(deltaMs)
                    },
                    onCenterDoubleTap = { playerState.togglePlayPause() },
                    seekStepMs = config.seekStepMs,
                    continuationWindowMs = config.doubleTapContinuationWindowMs,
                    enableDoubleTapSeek = config.enableDoubleTapSeek,
                )
            }

            if (showControlsOverlay) {
                YouTubeControlsOverlay(
                    state = playerState,
                    title = title,
                    subtitle = subtitle,
                    colors = colors,
                    isFullscreen = isFullscreen,
                    currentIndex = currentIndex,
                    queueSize = queueSize,
                    showCollapseButton = showCollapseButton,
                    onCollapseClick = onCollapseClick,
                    onBack = onBack,
                    onToggleFullscreen = { requestFullscreenChange(!isFullscreen) },
                    onNextClick = onNext,
                    onPreviousClick = onPrevious,
                    onCaptionSelected = onCaptionSelected,
                    topBarActions = topBarActions,
                    bottomBarActions = bottomBarActions,
                )
            }

            // Consumer custom overlay layer (toasts, watermarks, badges, etc.)
            videoOverlay?.invoke(this)
        }

        YouTubeFullscreenSwipeHintOverlay(
            visuals = swipeVisuals,
            colors = colors,
        )
    }

    YouTubeSettingsBottomSheet(
        state = playerState,
        onDismiss = { playerState.closeSettings() },
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
    )
}

/**
 * State-driven convenience overload delegating to the primary [ExoPlayer]-backed [VideoPlayer].
 */
@Composable
fun VideoPlayer(
    state: YouTubePlayerState,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    colors: YouTubePlayerColors = YouTubePlayerDefaults.colors(),
    isFullscreen: Boolean = state.isFullscreen,
    showCollapseButton: Boolean = false,
    onCollapseClick: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    onPreviousClick: (() -> Unit)? = null,
    onToggleFullscreen: ((Boolean) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
    videoOverlay: (@Composable BoxScope.() -> Unit)? = null,
    enableFullscreenHandling: Boolean = onToggleFullscreen == null,
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.LANDSCAPE,
    enableGestures: Boolean = true,
    enableSwipeFullscreen: Boolean = state.config.enableVerticalSwipe,
    showControlsOverlay: Boolean = true,
    posterContent: (@Composable (Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (Modifier) -> Unit)? = null,
) {
    VideoPlayer(
        exoPlayer = state.exoPlayer,
        title = title,
        modifier = modifier,
        config = state.config,
        playerState = state,
        colors = colors,
        currentIndex = state.currentIndex,
        queueSize = maxOf(state.playlist.size, state.exoPlayer.mediaItemCount, 1),
        isFullscreen = isFullscreen,
        onPrevious = onPreviousClick,
        onNext = onNextClick,
        onToggleFullscreen = onToggleFullscreen,
        onBack = onBack,
        topBarActions = topBarActions,
        bottomBarActions = bottomBarActions,
        videoOverlay = videoOverlay,
        subtitle = subtitle,
        showCollapseButton = showCollapseButton,
        onCollapseClick = onCollapseClick,
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
        enableFullscreenHandling = enableFullscreenHandling,
        fullscreenOrientation = fullscreenOrientation,
        enableGestures = enableGestures,
        enableSwipeFullscreen = enableSwipeFullscreen,
        showControlsOverlay = showControlsOverlay,
        posterContent = posterContent,
        videoSurfaceOverride = videoSurfaceOverride,
    )
}

/**
 * Convenience overload for simple single-video component embedding, with optional custom [dataSourceFactory]
 * (e.g., `OkHttpDataSource.Factory` for authenticated streams).
 */
@Composable
fun VideoPlayer(
    videoUrl: String,
    title: String? = null,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
    dataSourceFactory: DataSource.Factory? = null,
    subtitle: String? = null,
    subtitleUrl: String? = null,
    config: YouTubePlayerConfig = YouTubePlayerConfig(),
    colors: YouTubePlayerColors = YouTubePlayerDefaults.colors(),
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onToggleFullscreen: ((Boolean) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
    videoOverlay: (@Composable BoxScope.() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
) {
    val items = remember(videoUrl, title, subtitle, subtitleUrl) {
        listOf(
            YouTubeVideoItem(
                id = videoUrl,
                title = title.orEmpty(),
                subtitle = subtitle.orEmpty(),
                mediaUri = videoUrl,
                subtitleUri = subtitleUrl,
            ),
        )
    }
    val state = rememberYouTubePlayerState(
        items = items,
        config = config,
        dataSourceFactory = dataSourceFactory,
    )

    VideoPlayer(
        exoPlayer = state.exoPlayer,
        title = title,
        modifier = modifier,
        config = config,
        playerState = state,
        colors = colors,
        onPrevious = onPrevious,
        onNext = onNext,
        onToggleFullscreen = onToggleFullscreen,
        onBack = onBack,
        topBarActions = topBarActions,
        bottomBarActions = bottomBarActions,
        videoOverlay = videoOverlay,
        subtitle = subtitle,
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
    )
}
