package com.example.youtubeplayer

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Custom YouTube-style timeline scrubber featuring:
 * - Track background, buffered progress bar, and YouTube red played bar
 * - Animated track height & thumb radius while scrubbing
 * - Floating timestamp preview pill above the thumb during drag
 * - Immediate tap-to-seek and smooth horizontal drag-to-scrub
 */
@Composable
fun YouTubeSeekBar(
    currentPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    onScrubStart: () -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFFFF0000),
    showPreviewTooltip: Boolean = true,
) {
    val safeDuration = durationMs.coerceAtLeast(0L)
    val playedFraction = if (safeDuration > 0L) {
        (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bufferedFraction = if (safeDuration > 0L) {
        (bufferedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(playedFraction) }
    var barWidthPx by remember { mutableIntStateOf(0) }
    var tooltipWidthPx by remember { mutableIntStateOf(0) }

    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnScrubStart by rememberUpdatedState(onScrubStart)
    val latestOnScrubChange by rememberUpdatedState(onScrubChange)
    val latestOnScrubFinished by rememberUpdatedState(onScrubFinished)

    val displayedFraction = if (isDragging) dragFraction else playedFraction
    val previewTimeMs = (displayedFraction * safeDuration).toLong()

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 5.dp else 3.dp,
        label = "seekBarTrackHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 6.dp,
        label = "seekBarThumbRadius",
    )

    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { barWidthPx = it.width }
            .semantics {
                contentDescription = "Video progress ${formatDuration(currentPositionMs)} of ${formatDuration(safeDuration)}"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = displayedFraction,
                    range = 0f..1f,
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (latestDuration <= 0L || size.width <= 0) return@awaitEachGesture

                    down.consume()
                    isDragging = true
                    latestOnScrubStart()

                    fun updateFromX(x: Float): Long {
                        val f = (x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragFraction = f
                        return (f * latestDuration).toLong()
                    }

                    var lastPositionMs = updateFromX(down.position.x)
                    latestOnScrubChange(lastPositionMs)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (change.position != change.previousPosition) {
                            change.consume()
                            lastPositionMs = updateFromX(change.position.x)
                            latestOnScrubChange(lastPositionMs)
                        }
                    }

                    isDragging = false
                    latestOnScrubFinished(lastPositionMs)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (isDragging && showPreviewTooltip && barWidthPx > 0) {
            val thumbCenterX = (displayedFraction * barWidthPx).roundToInt()
            val tooltipX = (thumbCenterX - tooltipWidthPx / 2)
                .coerceIn(0, (barWidthPx - tooltipWidthPx).coerceAtLeast(0))
            val tooltipYOffsetPx = with(density) { (-32).dp.roundToPx() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(tooltipX, tooltipYOffsetPx) }
                    .onSizeChanged { tooltipWidthPx = it.width }
                    .background(
                        color = Color.Black.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = formatDuration(previewTimeMs),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
        ) {
            val centerY = size.height / 2f
            val trackHeightPx = trackHeight.toPx()
            val trackTop = centerY - trackHeightPx / 2f
            val cornerRadius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)

            // Unplayed track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                topLeft = Offset(0f, trackTop),
                size = Size(size.width, trackHeightPx),
                cornerRadius = cornerRadius,
            )

            // Buffered progress
            if (bufferedFraction > 0f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.55f),
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width * bufferedFraction, trackHeightPx),
                    cornerRadius = cornerRadius,
                )
            }

            // Played progress (YouTube red)
            val playedWidth = size.width * displayedFraction
            if (playedWidth > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(playedWidth, trackHeightPx),
                    cornerRadius = cornerRadius,
                )
            }

            // Thumb
            val thumbRadiusPx = thumbRadius.toPx()
            val clampedThumbX = playedWidth.coerceIn(thumbRadiusPx, (size.width - thumbRadiusPx).coerceAtLeast(thumbRadiusPx))
            drawCircle(
                color = accentColor,
                radius = thumbRadiusPx,
                center = Offset(clampedThumbX, centerY),
            )
        }
    }
}

/**
 * Thin 2dp YouTube-style non-interactive progress strip used along the bottom edge of the mini-player.
 */
@Composable
fun YouTubeMiniProgressBar(
    currentPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFFFF0000),
) {
    val safeDuration = durationMs.coerceAtLeast(0L)
    val playedFraction = if (safeDuration > 0L) {
        (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bufferedFraction = if (safeDuration > 0L) {
        (bufferedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp),
    ) {
        drawRect(
            color = Color.White.copy(alpha = 0.2f),
            size = size,
        )
        if (bufferedFraction > 0f) {
            drawRect(
                color = Color.White.copy(alpha = 0.45f),
                size = Size(size.width * bufferedFraction, size.height),
            )
        }
        if (playedFraction > 0f) {
            drawRect(
                color = accentColor,
                size = Size(size.width * playedFraction, size.height),
            )
        }
    }
}
