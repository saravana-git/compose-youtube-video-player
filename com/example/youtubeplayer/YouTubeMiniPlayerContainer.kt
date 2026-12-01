package com.example.youtubeplayer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Display state of the expandable/collapsible YouTube mini-player container.
 */
enum class MiniPlayerMode {
    EXPANDED,
    MINI,
    HIDDEN,
}

private enum class ContainerVerticalDragMode {
    NONE,
    ENTER_FULLSCREEN,
    EXIT_FULLSCREEN,
    MINI_PLAYER,
}

/**
 * State holder driving YouTube's swipe-down-to-mini-player transition.
 */
@Stable
class YouTubeMiniPlayerState(
    initialMode: MiniPlayerMode = MiniPlayerMode.EXPANDED,
    private val scope: CoroutineScope,
) {
    var mode: MiniPlayerMode by mutableStateOf(initialMode)
        private set

    /**
     * Normalized transition progress: `0f` = fully expanded, `1f` = docked mini-player.
     */
    val collapseProgress = Animatable(if (initialMode == MiniPlayerMode.MINI) 1f else 0f)

    val isVisible: Boolean
        get() = mode != MiniPlayerMode.HIDDEN

    val isExpanded: Boolean
        get() = mode == MiniPlayerMode.EXPANDED

    val isMini: Boolean
        get() = mode == MiniPlayerMode.MINI

    fun expand() {
        mode = MiniPlayerMode.EXPANDED
        scope.launch {
            collapseProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    fun collapse() {
        if (mode == MiniPlayerMode.HIDDEN) return
        mode = MiniPlayerMode.MINI
        scope.launch {
            collapseProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    fun dismiss() {
        mode = MiniPlayerMode.HIDDEN
    }

    fun showExpanded() {
        mode = MiniPlayerMode.EXPANDED
        scope.launch {
            collapseProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    internal fun snapProgress(progress: Float) {
        scope.launch {
            collapseProgress.snapTo(progress.coerceIn(0f, 1f))
        }
    }

    internal fun settleAfterDrag(lastDragDeltaPx: Float) {
        val shouldCollapse = when {
            lastDragDeltaPx > 14f -> true
            lastDragDeltaPx < -14f -> false
            else -> collapseProgress.value > 0.35f
        }
        if (shouldCollapse) collapse() else expand()
    }
}

@Composable
fun rememberYouTubeMiniPlayerState(
    initialMode: MiniPlayerMode = MiniPlayerMode.EXPANDED,
): YouTubeMiniPlayerState {
    val scope = rememberCoroutineScope()
    return remember(scope) {
        YouTubeMiniPlayerState(
            initialMode = initialMode,
            scope = scope,
        )
    }
}

/**
 * Full YouTube-style watch screen container supporting:
 * - Interactive vertical swipe down from the video player to collapse into a bottom mini-player
 * - Single mounted [PlayerView] across expanded, dragging, mini-player, and fullscreen states (zero flicker)
 * - Mini-player bar with live 16:9 video preview, title/subtitle, play/pause/replay, close button, and 2dp red progress strip
 * - Tap or swipe up on the mini-player to re-expand; horizontal swipe on the mini-player to dismiss
 * - System Back button collapses expanded player to mini-player (after exiting fullscreen if active)
 */
@Composable
fun YouTubeMiniPlayerContainer(
    playerState: YouTubePlayerState,
    modifier: Modifier = Modifier,
    miniPlayerState: YouTubeMiniPlayerState = rememberYouTubeMiniPlayerState(),
    miniPlayerHeight: Dp = 64.dp,
    miniPlayerBottomPadding: Dp = 0.dp,
    onNextClick: (() -> Unit)? = null,
    onPreviousClick: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    onCloseMiniPlayer: () -> Unit = {
        playerState.pause()
        miniPlayerState.dismiss()
    },
    backgroundContent: @Composable () -> Unit = {},
    expandedDetailsContent: @Composable () -> Unit = {},
    videoContent: (@Composable (Modifier, Boolean) -> Unit)? = null,
) {
    // System Back collapses expanded player into mini-player (fullscreen handler runs with higher priority when fullscreen).
    BackHandler(enabled = miniPlayerState.isExpanded && !playerState.isFullscreen) {
        miniPlayerState.collapse()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Underlying screen (e.g., Home / Feed) visible behind mini-player and while dragging down.
        backgroundContent()

        if (!miniPlayerState.isVisible) {
            return@BoxWithConstraints
        }

        val isFullscreen = playerState.isFullscreen
        val density = LocalDensity.current
        val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
        val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }

        val containerHeightDp = maxHeight
        val containerWidthDp = maxWidth
        val expandedVideoHeightDp = containerWidthDp * (9f / 16f)
        val miniVideoWidthDp = miniPlayerHeight * (16f / 9f)

        val progress = if (isFullscreen) 0f else miniPlayerState.collapseProgress.value.coerceIn(0f, 1f)
        val expandedTopDp = if (isFullscreen) 0.dp else statusBarTopDp
        val miniTopDp = (containerHeightDp - miniPlayerHeight - navBarBottomDp - miniPlayerBottomPadding)
            .coerceAtLeast(0.dp)
        val maxVerticalTravelPx = with(density) { (miniTopDp - expandedTopDp).toPx() }.coerceAtLeast(1f)

        val currentTopOffsetDp = if (isFullscreen) 0.dp else lerp(expandedTopDp, miniTopDp, progress)
        val currentVideoWidthDp = if (isFullscreen) containerWidthDp else lerp(containerWidthDp, miniVideoWidthDp, progress)
        val currentVideoHeightDp = if (isFullscreen) containerHeightDp else lerp(expandedVideoHeightDp, miniPlayerHeight, progress)

        val detailsAlpha = if (isFullscreen) 0f else (1f - progress * 3.0f).coerceIn(0f, 1f)
        val backdropScrimAlpha = if (isFullscreen) 0f else ((1f - progress) * 0.55f).coerceIn(0f, 0.55f)
        val miniBarAlpha = if (isFullscreen) 0f else ((progress - 0.30f) / 0.55f).coerceIn(0f, 1f)
        val isMiniInteractive = !isFullscreen && progress > 0.85f
        val isExpandedInteractive = isFullscreen || progress < 0.05f

        // Horizontal swipe-to-dismiss state for mini-player mode.
        var miniSwipeOffsetX by remember { mutableFloatStateOf(0f) }
        val swipeDismissAlpha = if (isMiniInteractive) {
            (1f - abs(miniSwipeOffsetX) / with(density) { 200.dp.toPx() }).coerceIn(0.25f, 1f)
        } else {
            1f
        }

        val scope = rememberCoroutineScope()
        val fullscreenSwipeDistancePx = with(density) { 150.dp.toPx() }.coerceAtLeast(1f)
        var lastVerticalDelta by remember { mutableFloatStateOf(0f) }
        var activeDragMode by remember { mutableStateOf(ContainerVerticalDragMode.NONE) }

        val verticalDragModifier = Modifier.pointerInput(
            isFullscreen,
            maxVerticalTravelPx,
            fullscreenSwipeDistancePx,
            playerState.config.enableSwipeFullscreenGesture,
        ) {
            detectVerticalDragGestures(
                onDragStart = {
                    lastVerticalDelta = 0f
                    activeDragMode = ContainerVerticalDragMode.NONE
                },
                onDragEnd = {
                    when (activeDragMode) {
                        ContainerVerticalDragMode.ENTER_FULLSCREEN -> {
                            val shouldEnter = playerState.enterFullscreenDragProgress >= ENTER_FULLSCREEN_SWIPE_THRESHOLD ||
                                (lastVerticalDelta < -18f && playerState.enterFullscreenDragProgress > 0.15f)
                            if (shouldEnter) {
                                playerState.enterFullscreen()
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
                        }

                        ContainerVerticalDragMode.EXIT_FULLSCREEN -> {
                            val shouldExit = playerState.exitFullscreenDragProgress >= EXIT_FULLSCREEN_SWIPE_THRESHOLD ||
                                (lastVerticalDelta > 18f && playerState.exitFullscreenDragProgress > 0.15f)
                            if (shouldExit) {
                                playerState.exitFullscreen()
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

                        ContainerVerticalDragMode.MINI_PLAYER -> {
                            miniPlayerState.settleAfterDrag(lastVerticalDelta)
                        }

                        ContainerVerticalDragMode.NONE -> Unit
                    }
                    activeDragMode = ContainerVerticalDragMode.NONE
                },
                onDragCancel = {
                    when (activeDragMode) {
                        ContainerVerticalDragMode.ENTER_FULLSCREEN -> {
                            scope.launch {
                                Animatable(playerState.enterFullscreenDragProgress).animateTo(0f) {
                                    playerState.enterFullscreenDragProgress = value
                                }
                            }
                        }

                        ContainerVerticalDragMode.EXIT_FULLSCREEN -> {
                            scope.launch {
                                Animatable(playerState.exitFullscreenDragProgress).animateTo(0f) {
                                    playerState.exitFullscreenDragProgress = value
                                }
                            }
                        }

                        ContainerVerticalDragMode.MINI_PLAYER -> miniPlayerState.settleAfterDrag(0f)
                        ContainerVerticalDragMode.NONE -> Unit
                    }
                    activeDragMode = ContainerVerticalDragMode.NONE
                },
                onVerticalDrag = { change, dragAmount ->
                    if (playerState.isScrubbing) return@detectVerticalDragGestures
                    lastVerticalDelta = dragAmount

                    // Lock gesture mode on first significant vertical movement.
                    if (activeDragMode == ContainerVerticalDragMode.NONE) {
                        activeDragMode = when {
                            isFullscreen && playerState.config.enableSwipeFullscreenGesture && dragAmount > 0f ->
                                ContainerVerticalDragMode.EXIT_FULLSCREEN

                            !isFullscreen &&
                                playerState.config.enableSwipeFullscreenGesture &&
                                miniPlayerState.collapseProgress.value <= 0.01f &&
                                dragAmount < 0f ->
                                ContainerVerticalDragMode.ENTER_FULLSCREEN

                            !isFullscreen -> ContainerVerticalDragMode.MINI_PLAYER
                            else -> ContainerVerticalDragMode.NONE
                        }
                        if (activeDragMode != ContainerVerticalDragMode.NONE && playerState.isControlsVisible) {
                            playerState.hideControls()
                        }
                    }

                    when (activeDragMode) {
                        ContainerVerticalDragMode.ENTER_FULLSCREEN -> {
                            change.consume()
                            val next = (playerState.enterFullscreenDragProgress + (-dragAmount / fullscreenSwipeDistancePx))
                                .coerceIn(0f, 1f)
                            playerState.enterFullscreenDragProgress = next
                        }

                        ContainerVerticalDragMode.EXIT_FULLSCREEN -> {
                            change.consume()
                            val next = (playerState.exitFullscreenDragProgress + (dragAmount / fullscreenSwipeDistancePx))
                                .coerceIn(0f, 1f)
                            playerState.exitFullscreenDragProgress = next
                        }

                        ContainerVerticalDragMode.MINI_PLAYER -> {
                            change.consume()
                            val deltaProgress = dragAmount / maxVerticalTravelPx
                            miniPlayerState.snapProgress(miniPlayerState.collapseProgress.value + deltaProgress)
                        }

                        ContainerVerticalDragMode.NONE -> Unit
                    }
                },
            )
        }

        val horizontalDismissModifier = if (isMiniInteractive) {
            Modifier.pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val thresholdPx = with(density) { 120.dp.toPx() }
                        if (abs(miniSwipeOffsetX) > thresholdPx) {
                            miniSwipeOffsetX = 0f
                            onCloseMiniPlayer()
                        } else {
                            miniSwipeOffsetX = 0f
                        }
                    },
                    onDragCancel = { miniSwipeOffsetX = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        miniSwipeOffsetX += dragAmount
                    },
                )
            }
        } else {
            Modifier
        }

        // Subtle dimming scrim over Home Feed that clears smoothly as you swipe down
        if (backdropScrimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = backdropScrimAlpha)),
            )
        }

        // Expanded watch-page surface behind the player & details (fades out as player collapses or enters fullscreen).
        val effectiveDetailsAlpha = (detailsAlpha * (1f - playerState.enterFullscreenDragProgress * 1.4f)).coerceIn(0f, 1f)
        if (effectiveDetailsAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset {
                        IntOffset(0, with(density) { currentTopOffsetDp.roundToPx() })
                    }
                    .alpha(effectiveDetailsAlpha)
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = currentVideoHeightDp),
                ) {
                    expandedDetailsContent()
                }
            }
        }

        // Player & Mini-Player Foreground Strip (single mounted PlayerView across all modes)
        val stripSurfaceColor = if (isFullscreen) {
            Color.Transparent
        } else {
            colorLerp(
                start = Color.Black,
                stop = MaterialTheme.colorScheme.surface,
                fraction = (progress * 2.5f).coerceIn(0f, 1f),
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset {
                    val yPx = with(density) { currentTopOffsetDp.roundToPx() }
                    val xPx = if (isMiniInteractive) miniSwipeOffsetX.roundToInt() else 0
                    IntOffset(xPx, yPx)
                }
                .alpha(swipeDismissAlpha)
                .shadow(elevation = if (isFullscreen) 0.dp else lerp(0.dp, 8.dp, progress))
                .then(verticalDragModifier)
                .then(horizontalDismissModifier),
            color = stripSurfaceColor,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(currentVideoHeightDp)
                        .then(
                            if (isMiniInteractive) {
                                Modifier.clickable { miniPlayerState.expand() }
                            } else {
                                Modifier
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val videoModifier = Modifier
                        .width(currentVideoWidthDp)
                        .fillMaxHeight()

                    if (videoContent != null) {
                        videoContent(videoModifier, isExpandedInteractive)
                    } else {
                        // Single mounted player across expanded <-> dragging <-> mini <-> fullscreen
                        YouTubeVideoPlayer(
                            state = playerState,
                            modifier = videoModifier,
                            showCollapseButton = true,
                            onCollapseClick = { miniPlayerState.collapse() },
                            onNextClick = onNextClick,
                            onPreviousClick = onPreviousClick,
                            onQualitySelected = onQualitySelected,
                            onCaptionSelected = onCaptionSelected,
                            enableFullscreenHandling = true,
                            enableGestures = isExpandedInteractive,
                            enableSwipeFullscreen = false,
                            showControlsOverlay = isExpandedInteractive,
                        )
                    }

                    // Mini-player metadata & quick actions
                    if (miniBarAlpha > 0.01f) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .alpha(miniBarAlpha)
                                .padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = playerState.currentVideo?.title.orEmpty(),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = playerState.currentVideo?.subtitle.orEmpty()
                                if (subtitle.isNotEmpty()) {
                                    Text(
                                        text = subtitle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            IconButton(
                                onClick = { playerState.togglePlayPause() },
                                modifier = Modifier.size(40.dp),
                            ) {
                                val (icon, contentDesc) = when {
                                    playerState.isEnded -> Icons.Rounded.Replay to "Replay"
                                    playerState.isPlaying -> Icons.Rounded.Pause to "Pause"
                                    else -> Icons.Rounded.PlayArrow to "Play"
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = contentDesc,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            IconButton(
                                onClick = onCloseMiniPlayer,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close mini-player",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Thin YouTube-red progress strip along the bottom edge of the mini-player
                if (miniBarAlpha > 0.01f) {
                    YouTubeMiniProgressBar(
                        currentPositionMs = playerState.currentPositionMs,
                        bufferedPositionMs = playerState.bufferedPositionMs,
                        durationMs = playerState.durationMs,
                        accentColor = playerState.config.accentColor,
                        modifier = Modifier.alpha(miniBarAlpha),
                    )
                }
            }
        }
    }
}
