package com.youtubeplayer.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youtubeplayer.VideoListItem
import com.youtubeplayer.VideoListScrollInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Computes the normalized `[0f..1f]` vertical position of the fast-scrollbar thumb.
 */
internal fun computeScrollbarThumbFraction(
    firstVisibleVideoIndex: Int,
    visibleVideoCount: Int,
    totalVideoCount: Int,
): Float {
    if (totalVideoCount <= 1) return 0f
    val scrollableRange = (totalVideoCount - visibleVideoCount.coerceAtLeast(1)).coerceAtLeast(1)
    return (firstVisibleVideoIndex.coerceAtLeast(0).toFloat() / scrollableRange.toFloat())
        .coerceIn(0f, 1f)
}

/**
 * Maps a normalized `[0f..1f]` fast-scrollbar drag fraction to a 0-based target video index
 * in `0 until totalVideoCount`.
 */
internal fun computeFastScrollTargetIndex(
    dragFraction: Float,
    totalVideoCount: Int,
): Int {
    if (totalVideoCount <= 0) return 0
    val clamped = dragFraction.coerceIn(0f, 1f)
    return (clamped * (totalVideoCount - 1)).roundToInt().coerceIn(0, totalVideoCount - 1)
}

/**
 * Pure geometry helper computing [VideoListScrollInfo] from the currently visible video items.
 */
internal fun computeVideoListScrollInfo(
    visibleVideoIndices: List<Int>,
    visibleTopsPx: List<Int>,
    visibleBottomsPx: List<Int>,
    viewportStartPx: Int,
    viewportEndPx: Int,
    totalVideoCount: Int,
    isScrolling: Boolean,
): VideoListScrollInfo {
    if (totalVideoCount <= 0 || visibleVideoIndices.isEmpty()) {
        return VideoListScrollInfo(
            firstVisibleItemIndex = -1,
            lastVisibleItemIndex = -1,
            currentVisibleItemIndex = -1,
            totalItemCount = totalVideoCount.coerceAtLeast(0),
            isScrolling = isScrolling,
        )
    }

    var firstIdx = Int.MAX_VALUE
    var lastIdx = -1
    val viewportHeight = (viewportEndPx - viewportStartPx).coerceAtLeast(1)
    val viewportCenter = viewportStartPx + viewportHeight / 2f

    var bestQualifiedIdx = -1
    var bestQualifiedDistance = Float.MAX_VALUE
    var fallbackIdx = visibleVideoIndices.first()
    var fallbackVisibleFraction = -1f

    for (i in visibleVideoIndices.indices) {
        val videoIdx = visibleVideoIndices[i]
        if (videoIdx < firstIdx) firstIdx = videoIdx
        if (videoIdx > lastIdx) lastIdx = videoIdx

        val top = visibleTopsPx.getOrElse(i) { 0 }
        val bottom = visibleBottomsPx.getOrElse(i) { 0 }
        val height = (bottom - top).coerceAtLeast(1)
        val visiblePx = (min(bottom, viewportEndPx) - max(top, viewportStartPx)).coerceAtLeast(0)
        val fraction = visiblePx.toFloat() / height.toFloat()
        val center = (top + bottom) / 2f
        val distance = abs(center - viewportCenter)

        if (fraction >= 0.5f) {
            if (distance < bestQualifiedDistance) {
                bestQualifiedDistance = distance
                bestQualifiedIdx = videoIdx
            }
        } else if (fraction > fallbackVisibleFraction) {
            fallbackVisibleFraction = fraction
            fallbackIdx = videoIdx
        }
    }

    val resolvedCurrent = if (bestQualifiedIdx >= 0) bestQualifiedIdx else fallbackIdx
    return VideoListScrollInfo(
        firstVisibleItemIndex = if (firstIdx == Int.MAX_VALUE) -1 else firstIdx,
        lastVisibleItemIndex = lastIdx,
        currentVisibleItemIndex = resolvedCurrent,
        totalItemCount = totalVideoCount,
        isScrolling = isScrolling,
    )
}

/**
 * Interactive right-edge fast scrollbar designed for very large video catalogs (25,000+ items).
 *
 * Uses instant O(1) `gridState.scrollToItem(...)` jumps while dragging so scrubbing across
 * tens of thousands of rows remains 60/120fps with zero stutter, displays a floating position
 * bubble while dragging, and auto-hides cleanly when idle.
 */
@Composable
fun VideoListFastScrollbar(
    gridState: LazyGridState,
    items: List<VideoListItem>,
    headerOffset: Int,
    onFastScrollingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    thumbColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
    activeThumbColor: Color = MaterialTheme.colorScheme.primary,
    bubbleLabelProvider: ((index: Int, item: VideoListItem) -> String)? = null,
) {
    val totalCount = items.size
    if (totalCount <= 1) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestItems by rememberUpdatedState(items)
    val latestHeaderOffset by rememberUpdatedState(headerOffset)
    val latestOnFastScrollingChanged by rememberUpdatedState(onFastScrollingChanged)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableIntStateOf(0) }
    var trackHeightPx by remember { mutableIntStateOf(0) }
    var isVisible by remember { mutableStateOf(false) }

    val thumbHeightDp = 52.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val verticalPaddingPx = with(density) { 8.dp.toPx() }

    val listThumbFraction by remember(gridState, totalCount, headerOffset) {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            var firstVideoIdx = -1
            var visibleVideoCount = 0
            for (i in visible.indices) {
                val videoIdx = visible[i].index - headerOffset
                if (videoIdx in 0 until totalCount) {
                    if (firstVideoIdx < 0) firstVideoIdx = videoIdx
                    visibleVideoCount++
                }
            }
            if (firstVideoIdx < 0) {
                0f
            } else {
                computeScrollbarThumbFraction(
                    firstVisibleVideoIndex = firstVideoIdx,
                    visibleVideoCount = visibleVideoCount,
                    totalVideoCount = totalCount,
                )
            }
        }
    }

    val isGridScrolling by remember(gridState) {
        derivedStateOf { gridState.isScrollInProgress }
    }

    LaunchedEffect(isGridScrolling, isDragging) {
        if (isGridScrolling || isDragging) {
            isVisible = true
        } else {
            delay(1_500L)
            isVisible = false
        }
    }

    val barAlphaState = animateFloatAsState(
        targetValue = if (isVisible || isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = if (isVisible || isDragging) 120 else 300),
        label = "fastScrollbarAlpha",
    )
    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 6.dp,
        animationSpec = tween(durationMillis = 120),
        label = "fastScrollbarWidth",
    )

    val activeFraction = if (isDragging) dragFraction else listThumbFraction
    val usableTrackPx = (trackHeightPx - thumbHeightPx - verticalPaddingPx * 2f).coerceAtLeast(1f)
    val thumbTopOffsetPx = (verticalPaddingPx + activeFraction * usableTrackPx).roundToInt()

    Box(
        modifier = modifier
            .fillMaxHeight()
            .onSizeChanged { trackHeightPx = it.height },
        contentAlignment = Alignment.TopEnd,
    ) {
        // Floating position bubble shown to the left of the thumb while dragging.
        if (isDragging && latestItems.isNotEmpty()) {
            val safeIdx = dragTargetIndex.coerceIn(0, latestItems.lastIndex)
            val bubbleText = bubbleLabelProvider?.invoke(safeIdx, latestItems[safeIdx])
                ?: "${safeIdx + 1} / ${latestItems.size}"

            Row(
                modifier = Modifier
                    .offset { IntOffset(x = 0, y = thumbTopOffsetPx) }
                    .padding(end = 40.dp)
                    .height(thumbHeightDp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.94f),
                    tonalElevation = 6.dp,
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        text = bubbleText,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // 28.dp right-edge grab lane — only intercepts touches when the scrollbar is visible
        // so resting taps on right-side card overlays (e.g. topEndOverlay) are never hijacked.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(28.dp)
                .graphicsLayer { alpha = barAlphaState.value }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!isVisible && !isDragging) {
                            return@awaitEachGesture
                        }
                        val trackH = size.height.toFloat()
                        val usable = (trackH - thumbHeightPx - verticalPaddingPx * 2f).coerceAtLeast(1f)

                        fun jumpToY(yPx: Float) {
                            val fraction = ((yPx - verticalPaddingPx - thumbHeightPx / 2f) / usable)
                                .coerceIn(0f, 1f)
                            val count = latestItems.size
                            if (count <= 0) return
                            val targetVideoIdx = computeFastScrollTargetIndex(fraction, count)
                            dragFraction = fraction
                            dragTargetIndex = targetVideoIdx
                            val targetGridIdx = targetVideoIdx + latestHeaderOffset
                            scope.launch {
                                gridState.scrollToItem(targetGridIdx)
                            }
                        }

                        isDragging = true
                        latestOnFastScrollingChanged(true)
                        down.consume()
                        jumpToY(down.position.y)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                break
                            }
                            change.consume()
                            jumpToY(change.position.y)
                        }

                        isDragging = false
                        latestOnFastScrollingChanged(false)
                    }
                },
            contentAlignment = Alignment.TopEnd,
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = 0, y = thumbTopOffsetPx) }
                    .padding(end = 4.dp)
                    .width(thumbWidthDp)
                    .height(thumbHeightDp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (isDragging) activeThumbColor else thumbColor),
            )
        }
    }
}
