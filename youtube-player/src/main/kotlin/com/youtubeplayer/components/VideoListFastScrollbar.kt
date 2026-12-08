package com.youtubeplayer.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youtubeplayer.VideoListItem
import com.youtubeplayer.VideoListScrollInfo
import com.youtubeplayer.VideoListScrollSection
import com.youtubeplayer.VideoListSectionDistribution
import com.youtubeplayer.VideoListSectionJumpTarget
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
 * Precomputed metadata for a single [VideoListScrollSection] along the normalized `[0f..1f]` track.
 */
internal data class ResolvedScrollSection(
    val section: VideoListScrollSection,
    val sectionIndex: Int,
    val startIndex: Int?,
    val endIndexExclusive: Int?,
    val startFraction: Float,
    val endFraction: Float,
) {
    val count: Int?
        get() = if (startIndex != null && endIndexExclusive != null) {
            (endIndexExclusive - startIndex).coerceAtLeast(0)
        } else {
            null
        }

    val centerFraction: Float
        get() = (startFraction + endFraction) * 0.5f
}

/**
 * A single non-overlapping right-edge landmark tick label (e.g. `"2025"` or `"M"`).
 */
internal data class SectionTickMark(
    val label: String,
    val sectionId: String,
    val fraction: Float,
)

/**
 * Precomputed O(G) lookup structure supporting both:
 * - **Histogram / Weighted mode** (Google Photos / Immich / batched `per_page: 0` GraphQL counts):
 *   prefix-sum global index ranges + O(log G) binary search.
 * - **Unknown-size / Equal-band mode** (Android Contacts / filter-only GraphQL):
 *   uniform vertical rail bands + O(1) `sectionId -> sectionIndex` reverse tracking.
 */
internal data class ScrollSectionIndex(
    val sections: List<ResolvedScrollSection>,
    val nonEmptyPositions: List<Int>,
    val idToSectionIndex: Map<String, Int>,
    val hasCounts: Boolean,
    val effectiveDistribution: VideoListSectionDistribution,
    val totalCount: Int,
) {
    val isEmpty: Boolean get() = sections.isEmpty()

    /**
     * Maps a normalized `[0f..1f]` drag fraction to the target section, within-section fraction,
     * and exact 0-based global item index (when section counts/startIndex are known).
     */
    fun resolveAtFraction(fraction: Float): VideoListSectionJumpTarget? {
        if (sections.isEmpty()) return null
        val clamped = fraction.coerceIn(0f, 1f)

        if (effectiveDistribution == VideoListSectionDistribution.PROPORTIONAL && nonEmptyPositions.isNotEmpty()) {
            // Binary search non-empty sections whose [startFraction..endFraction] partition [0f..1f].
            var low = 0
            var high = nonEmptyPositions.lastIndex
            while (low < high) {
                val mid = (low + high) ushr 1
                val entry = sections[nonEmptyPositions[mid]]
                if (clamped < entry.endFraction) {
                    high = mid
                } else {
                    low = mid + 1
                }
            }
            val resolved = sections[nonEmptyPositions[low]]
            val span = (resolved.endFraction - resolved.startFraction).coerceAtLeast(1e-6f)
            val fractionInSection = ((clamped - resolved.startFraction) / span).coerceIn(0f, 1f)
            val targetGlobalIndex = computeTargetGlobalIndex(resolved, fractionInSection)
            return VideoListSectionJumpTarget(
                section = resolved.section,
                sectionIndex = resolved.sectionIndex,
                targetGlobalIndex = targetGlobalIndex,
                fractionInSection = fractionInSection,
            )
        }

        // EQUAL distribution across all sections.
        val n = sections.size
        val idx = if (clamped >= 1f) n - 1 else (clamped * n).toInt().coerceIn(0, n - 1)
        val resolved = sections[idx]
        val fractionInSection = ((clamped - resolved.startFraction) * n).coerceIn(0f, 1f)
        val targetGlobalIndex = computeTargetGlobalIndex(resolved, fractionInSection)
        return VideoListSectionJumpTarget(
            section = resolved.section,
            sectionIndex = resolved.sectionIndex,
            targetGlobalIndex = targetGlobalIndex,
            fractionInSection = fractionInSection,
        )
    }

    /**
     * Resolves the active [VideoListScrollSection] for a 0-based global item index in O(log G)
     * when counts are known, or falls back to [visibleSectionId] when sizes are unknown.
     */
    fun resolveSectionForPosition(
        globalIndex: Int,
        visibleSectionId: String? = null,
    ): VideoListScrollSection? {
        if (sections.isEmpty()) return null
        if (hasCounts && globalIndex >= 0 && nonEmptyPositions.isNotEmpty()) {
            val resolved = findNonEmptySectionForGlobalIndex(globalIndex)
            if (resolved != null) return resolved.section
        }
        if (visibleSectionId != null) {
            val idx = idToSectionIndex[visibleSectionId]
            if (idx != null) return sections[idx].section
        }
        return null
    }

    /**
     * Computes the normalized `[0f..1f]` scrollbar thumb position during normal grid scrolling.
     */
    fun computeThumbFraction(
        globalFirstIndex: Int,
        visibleVideoCount: Int,
        totalVideoCount: Int,
        visibleSectionId: String? = null,
    ): Float {
        if (sections.isEmpty()) {
            return computeScrollbarThumbFraction(globalFirstIndex, visibleVideoCount, totalVideoCount)
        }

        return when {
            effectiveDistribution == VideoListSectionDistribution.PROPORTIONAL && hasCounts -> {
                val effectiveTotal = max(totalVideoCount, totalCount)
                computeScrollbarThumbFraction(globalFirstIndex, visibleVideoCount, effectiveTotal)
            }
            hasCounts && globalFirstIndex >= 0 && nonEmptyPositions.isNotEmpty() -> {
                // EQUAL band distribution with known counts: interpolate smoothly inside the active band.
                val resolved = findNonEmptySectionForGlobalIndex(globalFirstIndex) ?: return 0f
                val start = resolved.startIndex ?: 0
                val count = (resolved.count ?: 1).coerceAtLeast(1)
                val subFrac = if (count > 1) {
                    ((globalFirstIndex - start).toFloat() / (count - 1).toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                (resolved.startFraction + subFrac * (resolved.endFraction - resolved.startFraction))
                    .coerceIn(0f, 1f)
            }
            visibleSectionId != null -> {
                val idx = idToSectionIndex[visibleSectionId]
                if (idx != null) {
                    if (sections.size <= 1) 0f else (idx.toFloat() / (sections.size - 1).toFloat()).coerceIn(0f, 1f)
                } else {
                    computeScrollbarThumbFraction(globalFirstIndex, visibleVideoCount, totalVideoCount)
                }
            }
            else -> {
                computeScrollbarThumbFraction(globalFirstIndex, visibleVideoCount, totalVideoCount)
            }
        }
    }

    private fun findNonEmptySectionForGlobalIndex(globalIndex: Int): ResolvedScrollSection? {
        if (nonEmptyPositions.isEmpty()) return null
        var low = 0
        var high = nonEmptyPositions.lastIndex
        while (low < high) {
            val mid = (low + high) ushr 1
            val entry = sections[nonEmptyPositions[mid]]
            val end = entry.endIndexExclusive ?: Int.MAX_VALUE
            if (globalIndex < end) {
                high = mid
            } else {
                low = mid + 1
            }
        }
        return sections[nonEmptyPositions[low]]
    }

    private fun computeTargetGlobalIndex(
        resolved: ResolvedScrollSection,
        fractionInSection: Float,
    ): Int? {
        val start = resolved.startIndex ?: return null
        val count = resolved.count ?: return null
        return if (count > 1) {
            start + (fractionInSection * (count - 1)).roundToInt().coerceIn(0, count - 1)
        } else {
            start
        }
    }
}

/**
 * Builds a [ScrollSectionIndex] from consumer-supplied [sections] in O(G) time.
 */
internal fun buildScrollSectionIndex(
    sections: List<VideoListScrollSection>,
    distribution: VideoListSectionDistribution = VideoListSectionDistribution.AUTO,
    fallbackTotalCount: Int = 0,
): ScrollSectionIndex {
    if (sections.isEmpty()) {
        return ScrollSectionIndex(
            sections = emptyList(),
            nonEmptyPositions = emptyList(),
            idToSectionIndex = emptyMap(),
            hasCounts = false,
            effectiveDistribution = VideoListSectionDistribution.EQUAL,
            totalCount = 0,
        )
    }

    val allHaveCounts = sections.all { it.count != null }
    val allHaveStartIndices = sections.all { it.startIndex != null }
    val rawStarts = IntArray(sections.size)
    val rawEnds = IntArray(sections.size)
    var computedTotal = 0
    val hasCounts: Boolean

    if (allHaveCounts) {
        var running = 0
        for (i in sections.indices) {
            val s = sections[i]
            val start = s.startIndex?.coerceAtLeast(0) ?: running
            val count = (s.count ?: 0).coerceAtLeast(0)
            val end = start + count
            rawStarts[i] = start
            rawEnds[i] = end
            running = max(running, end)
        }
        computedTotal = running
        hasCounts = computedTotal > 0
    } else if (allHaveStartIndices) {
        for (i in sections.indices) {
            val start = sections[i].startIndex!!.coerceAtLeast(0)
            val nextStart = if (i + 1 < sections.size) {
                sections[i + 1].startIndex!!.coerceAtLeast(start)
            } else {
                max(fallbackTotalCount, start + 1)
            }
            rawStarts[i] = start
            rawEnds[i] = nextStart
            computedTotal = max(computedTotal, nextStart)
        }
        hasCounts = computedTotal > 0
    } else {
        hasCounts = false
    }

    val effectiveDistribution = when (distribution) {
        VideoListSectionDistribution.AUTO -> {
            if (hasCounts) VideoListSectionDistribution.PROPORTIONAL else VideoListSectionDistribution.EQUAL
        }
        VideoListSectionDistribution.PROPORTIONAL -> {
            if (hasCounts) VideoListSectionDistribution.PROPORTIONAL else VideoListSectionDistribution.EQUAL
        }
        VideoListSectionDistribution.EQUAL -> VideoListSectionDistribution.EQUAL
    }

    val resolved = ArrayList<ResolvedScrollSection>(sections.size)
    val nonEmptyPositions = ArrayList<Int>(sections.size)
    val idToIndex = HashMap<String, Int>(sections.size * 2)
    val n = sections.size.toFloat()

    for (i in sections.indices) {
        val s = sections[i]
        idToIndex.putIfAbsent(s.id, i)

        val startIdx = if (hasCounts) rawStarts[i] else null
        val endIdx = if (hasCounts) rawEnds[i] else null
        val itemCount = if (startIdx != null && endIdx != null) endIdx - startIdx else 0

        val startFrac: Float
        val endFrac: Float
        if (effectiveDistribution == VideoListSectionDistribution.PROPORTIONAL && hasCounts && computedTotal > 0) {
            startFrac = (startIdx!!.toFloat() / computedTotal.toFloat()).coerceIn(0f, 1f)
            endFrac = (endIdx!!.toFloat() / computedTotal.toFloat()).coerceIn(startFrac, 1f)
        } else {
            startFrac = (i.toFloat() / n).coerceIn(0f, 1f)
            endFrac = ((i + 1).toFloat() / n).coerceIn(startFrac, 1f)
        }

        if (!hasCounts || itemCount > 0) {
            nonEmptyPositions.add(i)
        }

        resolved.add(
            ResolvedScrollSection(
                section = s,
                sectionIndex = i,
                startIndex = startIdx,
                endIndexExclusive = endIdx,
                startFraction = startFrac,
                endFraction = endFrac,
            ),
        )
    }

    return ScrollSectionIndex(
        sections = resolved,
        nonEmptyPositions = nonEmptyPositions,
        idToSectionIndex = idToIndex,
        hasCounts = hasCounts,
        effectiveDistribution = effectiveDistribution,
        totalCount = computedTotal,
    )
}

/**
 * Selects deduplicated, non-overlapping right-edge landmark ticks (e.g., `"2026"`, `"2025"`, `"2024"`
 * for dates or `"A"`, `"E"`, `"I"`, `"M"`, `"Q"`, `"U"`, `"Z"` for alphabetical lists).
 */
internal fun selectVisibleSectionTicks(
    index: ScrollSectionIndex,
    maxTicks: Int,
): List<SectionTickMark> {
    if (index.isEmpty || maxTicks <= 0) return emptyList()

    // 1. Collect candidate landmarks, collapsing consecutive sections with the same shortLabel
    //    (e.g. 12 months sharing shortLabel = "2025" collapse into one "2025" landmark at its start).
    val candidates = ArrayList<SectionTickMark>()
    var prevLabel: String? = null
    val sourceList = if (index.effectiveDistribution == VideoListSectionDistribution.PROPORTIONAL && index.nonEmptyPositions.isNotEmpty()) {
        index.nonEmptyPositions.map { index.sections[it] }
    } else {
        index.sections
    }

    var i = 0
    while (i < sourceList.size) {
        val current = sourceList[i]
        val rawLabel = (current.section.shortLabel ?: current.section.label).trim()
        if (rawLabel.isEmpty()) {
            i++
            continue
        }
        if (rawLabel == prevLabel) {
            i++
            continue
        }

        // Check if multiple adjacent sections share this landmark label (e.g. months in a year).
        var runEnd = i
        while (runEnd + 1 < sourceList.size) {
            val nextLabel = (sourceList[runEnd + 1].section.shortLabel ?: sourceList[runEnd + 1].section.label).trim()
            if (nextLabel == rawLabel) runEnd++ else break
        }
        val isMultiSectionGroup = runEnd > i
        val anchorFraction = if (isMultiSectionGroup) {
            current.startFraction
        } else {
            current.centerFraction
        }
        candidates.add(
            SectionTickMark(
                label = rawLabel,
                sectionId = current.section.id,
                fraction = anchorFraction.coerceIn(0f, 1f),
            ),
        )
        prevLabel = rawLabel
        i = runEnd + 1
    }

    if (candidates.size <= 1) return candidates

    // 2. Enforce minimum vertical fraction spacing so ticks never overlap visually.
    val safeMax = maxTicks.coerceAtLeast(2)
    val minGap = 1f / safeMax.toFloat()
    val result = ArrayList<SectionTickMark>(min(candidates.size, safeMax))
    result.add(candidates.first())

    val lastCandidate = candidates.last()
    for (idx in 1 until candidates.lastIndex) {
        val c = candidates[idx]
        val farEnoughFromPrev = (c.fraction - result.last().fraction) >= minGap
        val leavesRoomForLast = (lastCandidate.fraction - c.fraction) >= minGap * 0.7f
        if (farEnoughFromPrev && leavesRoomForLast) {
            result.add(c)
        }
    }

    if ((lastCandidate.fraction - result.last().fraction) >= minGap * 0.5f) {
        result.add(lastCandidate)
    }

    return result
}

/**
 * Pure geometry helper computing global [VideoListScrollInfo] from the currently visible
 * local video items plus optional [indexOffset] (for jumped GraphQL page windows) and
 * [currentSection] (when grouped fast scrolling is enabled).
 */
internal fun computeVideoListScrollInfo(
    visibleVideoIndices: List<Int>,
    visibleTopsPx: List<Int>,
    visibleBottomsPx: List<Int>,
    viewportStartPx: Int,
    viewportEndPx: Int,
    totalVideoCount: Int,
    isScrolling: Boolean,
    indexOffset: Int = 0,
    currentSection: VideoListScrollSection? = null,
): VideoListScrollInfo {
    val safeOffset = indexOffset.coerceAtLeast(0)
    if (totalVideoCount <= 0 || visibleVideoIndices.isEmpty()) {
        return VideoListScrollInfo(
            firstVisibleItemIndex = -1,
            lastVisibleItemIndex = -1,
            currentVisibleItemIndex = -1,
            totalItemCount = totalVideoCount.coerceAtLeast(0),
            isScrolling = isScrolling,
            currentSection = currentSection,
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
    val resolvedTotal = max(totalVideoCount, safeOffset + lastIdx + 1)
    return VideoListScrollInfo(
        firstVisibleItemIndex = if (firstIdx == Int.MAX_VALUE) -1 else safeOffset + firstIdx,
        lastVisibleItemIndex = if (lastIdx < 0) -1 else safeOffset + lastIdx,
        currentVisibleItemIndex = safeOffset + resolvedCurrent,
        totalItemCount = resolvedTotal,
        isScrolling = isScrolling,
        currentSection = currentSection,
    )
}

/**
 * Interactive right-edge fast scrollbar designed for very large video catalogs (25,000+ items),
 * supporting:
 * 1. **Index-based scrubbing (`scrollSections` empty):** Instant 120fps O(1) jumping inside the
 *    loaded window + deferred single-query [onJumpToIndex] outside the loaded window.
 * 2. **Photos / Contacts-style grouped scrubbing (`scrollSections` non-empty):**
 *    - **Histogram mode** (e.g. batched `per_page: 0` GraphQL counts): proportional track geometry,
 *      O(log G) binary search for section label + exact global index, and auto-thinned right-edge
 *      landmark ticks (`2026`, `2025`, `2024` or `A`, `E`, `M`, `Z`).
 *    - **Unknown-size mode** (`count == null`): equal-band section rail, reverse thumb tracking via
 *      [VideoListItem.sectionId] / [itemSectionId], and single-query [onJumpToSection] on release.
 */
@Composable
fun VideoListFastScrollbar(
    gridState: LazyGridState,
    items: List<VideoListItem>,
    contentStartOffset: Int,
    onFastScrollingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    totalItemCount: Int = items.size,
    indexOffset: Int = 0,
    onJumpToIndex: ((targetIndex: Int) -> Unit)? = null,
    scrollSections: List<VideoListScrollSection> = emptyList(),
    sectionDistribution: VideoListSectionDistribution = VideoListSectionDistribution.AUTO,
    showSectionTicks: Boolean = true,
    enableSectionHaptics: Boolean = true,
    itemSectionId: ((VideoListItem) -> String?)? = null,
    onJumpToSection: ((VideoListSectionJumpTarget) -> Unit)? = null,
    thumbColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
    activeThumbColor: Color = MaterialTheme.colorScheme.primary,
    bubbleLabelProvider: ((index: Int, item: VideoListItem?) -> String)? = null,
) {
    val safeOffset = indexOffset.coerceAtLeast(0)
    val sectionIndex = remember(scrollSections, sectionDistribution, totalItemCount, items.size, safeOffset) {
        buildScrollSectionIndex(
            sections = scrollSections,
            distribution = sectionDistribution,
            fallbackTotalCount = max(totalItemCount, safeOffset + items.size),
        )
    }
    val hasSections = !sectionIndex.isEmpty
    val hasExternalJump = onJumpToIndex != null || onJumpToSection != null
    val effectiveTotalCount = if (hasExternalJump || sectionIndex.hasCounts) {
        max(max(totalItemCount, sectionIndex.totalCount), safeOffset + items.size)
    } else {
        items.size
    }
    if (effectiveTotalCount <= 1 && scrollSections.size < 2) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current

    val latestItems by rememberUpdatedState(items)
    val latestContentStartOffset by rememberUpdatedState(contentStartOffset)
    val latestIndexOffset by rememberUpdatedState(safeOffset)
    val latestEffectiveTotal by rememberUpdatedState(effectiveTotalCount)
    val latestOnJumpToIndex by rememberUpdatedState(onJumpToIndex)
    val latestOnJumpToSection by rememberUpdatedState(onJumpToSection)
    val latestOnFastScrollingChanged by rememberUpdatedState(onFastScrollingChanged)
    val latestSectionIndex by rememberUpdatedState(sectionIndex)
    val latestEnableHaptics by rememberUpdatedState(enableSectionHaptics)
    val latestItemSectionId by rememberUpdatedState(itemSectionId)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragTargetGlobalIndex by remember { mutableIntStateOf(0) }
    var dragSectionTarget by remember { mutableStateOf<VideoListSectionJumpTarget?>(null) }
    var trackHeightPx by remember { mutableIntStateOf(0) }
    var isVisible by remember { mutableStateOf(false) }

    val thumbHeightDp = 52.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val verticalPaddingPx = with(density) { 8.dp.toPx() }
    val minTickSpacingPx = with(density) { 26.dp.toPx() }

    val listThumbFraction by remember(
        gridState,
        items,
        effectiveTotalCount,
        contentStartOffset,
        safeOffset,
        hasExternalJump,
        sectionIndex,
    ) {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            var firstLocalVideoIdx = -1
            var visibleVideoCount = 0
            for (i in visible.indices) {
                val videoIdx = visible[i].index - contentStartOffset
                if (videoIdx in 0 until items.size) {
                    if (firstLocalVideoIdx < 0) firstLocalVideoIdx = videoIdx
                    visibleVideoCount++
                }
            }
            if (firstLocalVideoIdx < 0) {
                0f
            } else {
                val globalFirst = if (hasExternalJump || sectionIndex.hasCounts) {
                    safeOffset + firstLocalVideoIdx
                } else {
                    firstLocalVideoIdx
                }
                val firstItem = items.getOrNull(firstLocalVideoIdx)
                val visibleSecId = firstItem?.let { item ->
                    latestItemSectionId?.invoke(item) ?: item.sectionId
                }
                sectionIndex.computeThumbFraction(
                    globalFirstIndex = globalFirst,
                    visibleVideoCount = visibleVideoCount,
                    totalVideoCount = effectiveTotalCount,
                    visibleSectionId = visibleSecId,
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

    val visibleTicks = remember(sectionIndex, showSectionTicks, trackHeightPx) {
        if (!showSectionTicks || sectionIndex.isEmpty || trackHeightPx <= 0) {
            emptyList()
        } else {
            val usable = (trackHeightPx - thumbHeightPx - verticalPaddingPx * 2f).coerceAtLeast(1f)
            val maxTicks = (usable / minTickSpacingPx).toInt().coerceIn(2, 16)
            selectVisibleSectionTicks(sectionIndex, maxTicks)
        }
    }
    val hasRenderedTicks = visibleTicks.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxHeight()
            .onSizeChanged { trackHeightPx = it.height },
        contentAlignment = Alignment.TopEnd,
    ) {
        // Subtle right-edge landmark ticks (e.g. 2026 / 2025 / 2024 or A / E / M / Z),
        // visible only while scrolling or dragging and smoothly aligned to section anchors.
        if (hasRenderedTicks && barAlphaState.value > 0.01f) {
            val activeTickLabel = if (isDragging) {
                val sec = dragSectionTarget?.section
                (sec?.shortLabel ?: sec?.label)?.trim()
            } else {
                null
            }
            val tickHeightPx = with(density) { 16.dp.toPx() }
            val tickCenterBasePx = verticalPaddingPx + thumbHeightPx / 2f

            visibleTicks.forEach { tick ->
                val yPx = (tickCenterBasePx + tick.fraction * usableTrackPx - tickHeightPx / 2f).roundToInt()
                val isTickActive = activeTickLabel != null && tick.label == activeTickLabel
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isTickActive) {
                        activeThumbColor.copy(alpha = 0.92f)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                    },
                    modifier = Modifier
                        .offset { IntOffset(x = 0, y = yPx) }
                        .padding(end = 18.dp)
                        .graphicsLayer { alpha = barAlphaState.value },
                ) {
                    Text(
                        text = tick.label,
                        color = if (isTickActive) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (isTickActive) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }

        // Floating position / section bubble shown to the left of the thumb while dragging.
        if (isDragging && (latestEffectiveTotal > 0 || hasSections)) {
            val safeGlobalIdx = if (latestEffectiveTotal > 0) {
                dragTargetGlobalIndex.coerceIn(0, latestEffectiveTotal - 1)
            } else {
                0
            }
            val localIdx = safeGlobalIdx - latestIndexOffset
            val loadedItem = if (dragSectionTarget == null || dragSectionTarget?.targetGlobalIndex != null) {
                latestItems.getOrNull(localIdx)
            } else {
                null
            }
            val bubbleText = bubbleLabelProvider?.invoke(safeGlobalIdx, loadedItem)
                ?: dragSectionTarget?.section?.label
                ?: "${safeGlobalIdx + 1} / $latestEffectiveTotal"

            Row(
                modifier = Modifier
                    .offset { IntOffset(x = 0, y = thumbTopOffsetPx) }
                    .padding(end = if (hasRenderedTicks) 56.dp else 36.dp)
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

        // 30.dp right-edge grab lane — only intercepts touches when the scrollbar is visible
        // so resting taps on right-side card overlays (e.g. topEndOverlay) are never hijacked.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(30.dp)
                .graphicsLayer { alpha = barAlphaState.value }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!isVisible && !isDragging) {
                            return@awaitEachGesture
                        }
                        val trackH = size.height.toFloat()
                        val usable = (trackH - thumbHeightPx - verticalPaddingPx * 2f).coerceAtLeast(1f)
                        var pendingExternalJumpIndex: Int? = null
                        var pendingSectionJump: VideoListSectionJumpTarget? = null
                        var lastHapticSectionId: String? = null

                        fun scrubToY(yPx: Float) {
                            val fraction = ((yPx - verticalPaddingPx - thumbHeightPx / 2f) / usable)
                                .coerceIn(0f, 1f)
                            val secIdx = latestSectionIndex
                            val total = latestEffectiveTotal
                            dragFraction = fraction

                            if (!secIdx.isEmpty) {
                                val target = secIdx.resolveAtFraction(fraction)
                                dragSectionTarget = target
                                if (target != null) {
                                    if (latestEnableHaptics && lastHapticSectionId != null && lastHapticSectionId != target.section.id) {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    lastHapticSectionId = target.section.id

                                    val globalIdx = target.targetGlobalIndex
                                    if (globalIdx != null) {
                                        dragTargetGlobalIndex = globalIdx
                                        val loadedStart = latestIndexOffset
                                        val loadedEndExclusive = loadedStart + latestItems.size
                                        if (globalIdx in loadedStart until loadedEndExclusive) {
                                            pendingExternalJumpIndex = null
                                            pendingSectionJump = null
                                            val targetGridIdx = (globalIdx - loadedStart) + latestContentStartOffset
                                            scope.launch {
                                                gridState.scrollToItem(targetGridIdx)
                                            }
                                        } else {
                                            // Outside loaded GraphQL window: defer single jump until thumb release.
                                            pendingSectionJump = target
                                            pendingExternalJumpIndex = globalIdx
                                        }
                                    } else {
                                        // Unknown group sizes (count == null): check if currently loaded items
                                        // already contain this sectionId for instant local jump; otherwise defer to GraphQL.
                                        val localMatchIdx = latestItems.indexOfFirst { item ->
                                            (latestItemSectionId?.invoke(item) ?: item.sectionId) == target.section.id
                                        }
                                        if (localMatchIdx >= 0 && latestOnJumpToSection == null) {
                                            pendingSectionJump = null
                                            pendingExternalJumpIndex = null
                                            scope.launch {
                                                gridState.scrollToItem(localMatchIdx + latestContentStartOffset)
                                            }
                                        } else {
                                            pendingSectionJump = target
                                            pendingExternalJumpIndex = null
                                        }
                                    }
                                }
                            } else {
                                dragSectionTarget = null
                                if (total <= 0) return
                                val targetGlobalIdx = computeFastScrollTargetIndex(fraction, total)
                                dragTargetGlobalIndex = targetGlobalIdx

                                val loadedStart = latestIndexOffset
                                val loadedEndExclusive = loadedStart + latestItems.size
                                if (targetGlobalIdx in loadedStart until loadedEndExclusive) {
                                    pendingExternalJumpIndex = null
                                    val targetGridIdx = (targetGlobalIdx - loadedStart) + latestContentStartOffset
                                    scope.launch {
                                        gridState.scrollToItem(targetGridIdx)
                                    }
                                } else if (latestOnJumpToIndex != null) {
                                    // Outside currently loaded GraphQL window: defer network query until
                                    // thumb release so scrubbing across 25,000 items fires ONE request.
                                    pendingExternalJumpIndex = targetGlobalIdx
                                }
                            }
                        }

                        isDragging = true
                        latestOnFastScrollingChanged(true)
                        down.consume()
                        scrubToY(down.position.y)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                break
                            }
                            change.consume()
                            scrubToY(change.position.y)
                        }

                        isDragging = false
                        dragSectionTarget = null
                        latestOnFastScrollingChanged(false)

                        val sectionJump = pendingSectionJump
                        val indexJump = pendingExternalJumpIndex
                        if (sectionJump != null && latestOnJumpToSection != null) {
                            latestOnJumpToSection?.invoke(sectionJump)
                        } else if (indexJump != null && latestOnJumpToIndex != null) {
                            latestOnJumpToIndex?.invoke(indexJump)
                        }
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
