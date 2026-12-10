package com.videoplayer

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import com.videoplayer.components.VideoPreviewController
import com.videoplayer.components.rememberVideoPreviewController

/**
 * Represents a single video entry rendered inside [com.videoplayer.screen.VideoListScreen].
 *
 * Supply either [thumbnailUri] (static image such as `.jpg`/`.png`/`.webp`), [previewUri]
 * (short looping video preview such as a small `.mp4`), or both (recommended: [thumbnailUri]
 * renders instantaneously while scrolling, and [previewUri] smoothly crossfades in once scroll
 * settles or on long-press).
 */
@Immutable
public data class VideoListItem(
    public val id: String,
    public val title: String,
    public val subtitle: String = "",
    public val thumbnailUri: String? = null,
    public val previewUri: String? = null,
    public val durationLabel: String = "",
    public val aspectRatio: Float = 16f / 9f,
    /**
     * Optional logical section key matching [VideoListScrollSection.id] (e.g. `"2025-12"` or `"M"`).
     * Enables smooth reverse thumb mapping and [VideoListScrollInfo.currentSection] tracking even
     * when per-section counts are not supplied.
     */
    public val sectionId: String? = null,
)

/**
 * Describes a single logical group along [com.videoplayer.components.VideoListFastScrollbar]
 * (e.g., `"Dec 2025"` for Photos-style date scrubbing or `"M"` for Contacts-style alphabetical scrubbing).
 *
 * Supply sections in the list's exact display order (Date Desc, Date Asc, A–Z, Z–A, etc.):
 * - **Histogram mode (Google Photos / Immich / batched `per_page: 0` GraphQL counts):** Provide
 *   [count] (and optionally [startIndex]) for exact proportional track weighting and exact global
 *   [VideoListSectionJumpTarget.targetGlobalIndex] calculation.
 * - **Unknown-size mode (Android Contacts / filter-only GraphQL):** Leave [count] as `null` for
 *   equal vertical track bands and key-based section jumping.
 */
@Immutable
public data class VideoListScrollSection(
    /** Stable unique key for the group (e.g. `"2025-12"`, `"M"`, `"#"`). */
    public val id: String,
    /** Full label displayed in the floating fast-scroll bubble (e.g. `"Dec 2025"`, `"M"`). */
    public val label: String,
    /**
     * Optional compact landmark label shown along the right-edge scrollbar rail (e.g. `"2025"` or `"M"`).
     * Adjacent identical [shortLabel] values (such as 12 months of `"2025"`) are automatically
     * collapsed into a single year landmark tick.
     */
    public val shortLabel: String? = null,
    /** Optional exact item count in this section (used for proportional track sizing and global index mapping). */
    public val count: Int? = null,
    /**
     * Optional explicit 0-based global start index of this section. When omitted while [count] is
     * provided, computed automatically as the cumulative prefix sum of preceding sections.
     */
    public val startIndex: Int? = null,
)

/** Controls how [VideoListScrollSection] entries are distributed vertically along the fast-scrollbar track. */
public enum class VideoListSectionDistribution {
    /** Uses [PROPORTIONAL] when sections supply counts/startIndex, otherwise [EQUAL]. */
    AUTO,
    /** Sizes each section's track band proportionally to its item [VideoListScrollSection.count]. */
    PROPORTIONAL,
    /** Gives every section an equal vertical band (still computes exact global index when counts exist). */
    EQUAL,
}

/**
 * Payload emitted once on fast-scrollbar release when jumping to a [VideoListScrollSection].
 */
@Immutable
public data class VideoListSectionJumpTarget(
    /** The target section where the user released the fast-scrollbar thumb. */
    public val section: VideoListScrollSection,
    /** 0-based index of [section] within the supplied `scrollSections` list. */
    public val sectionIndex: Int,
    /**
     * 0-based global item index when sections provide `count` / `startIndex`, or `null` when
     * section sizes are unknown.
     */
    public val targetGlobalIndex: Int? = null,
    /** Normalized `[0f..1f]` position within [section] where the user released the thumb. */
    public val fractionInSection: Float = 0f,
)

/**
 * Snapshot of the currently visible video range in [com.videoplayer.screen.VideoListScreen],
 * supplied to `bottomOverlaySlot` so host apps can display indicators such as `"Dec 2025 • 12 of 25,000"`.
 */
@Immutable
public data class VideoListScrollInfo(
    /** 0-based index of the first visible video item (`-1` when the list is empty). */
    public val firstVisibleItemIndex: Int = -1,
    /** 0-based index of the last visible video item (`-1` when the list is empty). */
    public val lastVisibleItemIndex: Int = -1,
    /** 0-based index of the primary (most-centered) visible video item (`-1` when the list is empty). */
    public val currentVisibleItemIndex: Int = -1,
    /** Total number of video items in the catalog. */
    public val totalItemCount: Int = 0,
    /** True while the user is scrolling, flinging, or dragging the fast scrollbar. */
    public val isScrolling: Boolean = false,
    /** Active [VideoListScrollSection] for the current visible item when `scrollSections` are provided. */
    public val currentSection: VideoListScrollSection? = null,
)

/**
 * Binary-compatible behavioural and layout configuration for [com.videoplayer.screen.VideoListScreen].
 */
@Immutable
public class VideoListConfig(
    public val autoPlayPreview: Boolean = true,
    public val previewStartDelayMs: Long = 350L,
    public val enableLongPressPreview: Boolean = true,
    public val mutePreview: Boolean = true,
    public val loopPreview: Boolean = true,
    public val enablePreviewCaching: Boolean = true,
    public val previewBufferForPlaybackMs: Int = 200,
    public val extractPreviewFrameFallback: Boolean = true,
    public val paginationThreshold: Int = 6,
    public val pinHeader: Boolean = false,
    public val columns: Int = 1,
    public val enableFastScrollbar: Boolean = true,
    public val fastScrollbarMinItemCount: Int = 20,
    public val sectionDistribution: VideoListSectionDistribution = VideoListSectionDistribution.AUTO,
    public val showFastScrollbarSectionTicks: Boolean = true,
    public val enableFastScrollbarSectionHaptics: Boolean = true,
) {
    public fun copy(
        autoPlayPreview: Boolean = this.autoPlayPreview,
        previewStartDelayMs: Long = this.previewStartDelayMs,
        enableLongPressPreview: Boolean = this.enableLongPressPreview,
        mutePreview: Boolean = this.mutePreview,
        loopPreview: Boolean = this.loopPreview,
        enablePreviewCaching: Boolean = this.enablePreviewCaching,
        previewBufferForPlaybackMs: Int = this.previewBufferForPlaybackMs,
        extractPreviewFrameFallback: Boolean = this.extractPreviewFrameFallback,
        paginationThreshold: Int = this.paginationThreshold,
        pinHeader: Boolean = this.pinHeader,
        columns: Int = this.columns,
        enableFastScrollbar: Boolean = this.enableFastScrollbar,
        fastScrollbarMinItemCount: Int = this.fastScrollbarMinItemCount,
        sectionDistribution: VideoListSectionDistribution = this.sectionDistribution,
        showFastScrollbarSectionTicks: Boolean = this.showFastScrollbarSectionTicks,
        enableFastScrollbarSectionHaptics: Boolean = this.enableFastScrollbarSectionHaptics,
    ): VideoListConfig = VideoListConfig(
        autoPlayPreview = autoPlayPreview,
        previewStartDelayMs = previewStartDelayMs,
        enableLongPressPreview = enableLongPressPreview,
        mutePreview = mutePreview,
        loopPreview = loopPreview,
        enablePreviewCaching = enablePreviewCaching,
        previewBufferForPlaybackMs = previewBufferForPlaybackMs,
        extractPreviewFrameFallback = extractPreviewFrameFallback,
        paginationThreshold = paginationThreshold,
        pinHeader = pinHeader,
        columns = columns,
        enableFastScrollbar = enableFastScrollbar,
        fastScrollbarMinItemCount = fastScrollbarMinItemCount,
        sectionDistribution = sectionDistribution,
        showFastScrollbarSectionTicks = showFastScrollbarSectionTicks,
        enableFastScrollbarSectionHaptics = enableFastScrollbarSectionHaptics,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoListConfig) return false
        return autoPlayPreview == other.autoPlayPreview &&
            previewStartDelayMs == other.previewStartDelayMs &&
            enableLongPressPreview == other.enableLongPressPreview &&
            mutePreview == other.mutePreview &&
            loopPreview == other.loopPreview &&
            enablePreviewCaching == other.enablePreviewCaching &&
            previewBufferForPlaybackMs == other.previewBufferForPlaybackMs &&
            extractPreviewFrameFallback == other.extractPreviewFrameFallback &&
            paginationThreshold == other.paginationThreshold &&
            pinHeader == other.pinHeader &&
            columns == other.columns &&
            enableFastScrollbar == other.enableFastScrollbar &&
            fastScrollbarMinItemCount == other.fastScrollbarMinItemCount &&
            sectionDistribution == other.sectionDistribution &&
            showFastScrollbarSectionTicks == other.showFastScrollbarSectionTicks &&
            enableFastScrollbarSectionHaptics == other.enableFastScrollbarSectionHaptics
    }

    override fun hashCode(): Int {
        var result = autoPlayPreview.hashCode()
        result = 31 * result + previewStartDelayMs.hashCode()
        result = 31 * result + enableLongPressPreview.hashCode()
        result = 31 * result + mutePreview.hashCode()
        result = 31 * result + loopPreview.hashCode()
        result = 31 * result + enablePreviewCaching.hashCode()
        result = 31 * result + previewBufferForPlaybackMs
        result = 31 * result + extractPreviewFrameFallback.hashCode()
        result = 31 * result + paginationThreshold
        result = 31 * result + pinHeader.hashCode()
        result = 31 * result + columns
        result = 31 * result + enableFastScrollbar.hashCode()
        result = 31 * result + fastScrollbarMinItemCount
        result = 31 * result + sectionDistribution.hashCode()
        result = 31 * result + showFastScrollbarSectionTicks.hashCode()
        result = 31 * result + enableFastScrollbarSectionHaptics.hashCode()
        return result
    }

    override fun toString(): String =
        "VideoListConfig(columns=$columns, autoPlayPreview=$autoPlayPreview, pinHeader=$pinHeader, " +
            "enableFastScrollbar=$enableFastScrollbar, sectionDistribution=$sectionDistribution)"
}

/**
 * Binary-compatible color tokens for [com.videoplayer.screen.VideoListScreen].
 */
@Immutable
public class VideoListColors(
    public val containerColor: Color,
    public val topBarContainerColor: Color,
    public val topBarContentColor: Color,
    public val headerContainerColor: Color,
    public val scrollbarThumbColor: Color,
    public val scrollbarActiveThumbColor: Color,
) {
    public fun copy(
        containerColor: Color = this.containerColor,
        topBarContainerColor: Color = this.topBarContainerColor,
        topBarContentColor: Color = this.topBarContentColor,
        headerContainerColor: Color = this.headerContainerColor,
        scrollbarThumbColor: Color = this.scrollbarThumbColor,
        scrollbarActiveThumbColor: Color = this.scrollbarActiveThumbColor,
    ): VideoListColors = VideoListColors(
        containerColor = containerColor,
        topBarContainerColor = topBarContainerColor,
        topBarContentColor = topBarContentColor,
        headerContainerColor = headerContainerColor,
        scrollbarThumbColor = scrollbarThumbColor,
        scrollbarActiveThumbColor = scrollbarActiveThumbColor,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoListColors) return false
        return containerColor == other.containerColor &&
            topBarContainerColor == other.topBarContainerColor &&
            topBarContentColor == other.topBarContentColor &&
            headerContainerColor == other.headerContainerColor &&
            scrollbarThumbColor == other.scrollbarThumbColor &&
            scrollbarActiveThumbColor == other.scrollbarActiveThumbColor
    }

    override fun hashCode(): Int {
        var result = containerColor.hashCode()
        result = 31 * result + topBarContainerColor.hashCode()
        result = 31 * result + topBarContentColor.hashCode()
        result = 31 * result + headerContainerColor.hashCode()
        result = 31 * result + scrollbarThumbColor.hashCode()
        result = 31 * result + scrollbarActiveThumbColor.hashCode()
        return result
    }

    override fun toString(): String = "VideoListColors(containerColor=$containerColor)"
}

/**
 * Binary-compatible spacing and geometry tokens for [com.videoplayer.screen.VideoListScreen].
 */
@Immutable
public class VideoListLayout(
    public val contentPadding: PaddingValues? = null,
    public val itemSpacing: Dp? = null,
    public val thumbnailCornerRadius: Dp? = null,
) {
    public fun copy(
        contentPadding: PaddingValues? = this.contentPadding,
        itemSpacing: Dp? = this.itemSpacing,
        thumbnailCornerRadius: Dp? = this.thumbnailCornerRadius,
    ): VideoListLayout = VideoListLayout(
        contentPadding = contentPadding,
        itemSpacing = itemSpacing,
        thumbnailCornerRadius = thumbnailCornerRadius,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoListLayout) return false
        return contentPadding == other.contentPadding &&
            itemSpacing == other.itemSpacing &&
            thumbnailCornerRadius == other.thumbnailCornerRadius
    }

    override fun hashCode(): Int {
        var result = contentPadding?.hashCode() ?: 0
        result = 31 * result + (itemSpacing?.hashCode() ?: 0)
        result = 31 * result + (thumbnailCornerRadius?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "VideoListLayout(contentPadding=$contentPadding, itemSpacing=$itemSpacing, thumbnailCornerRadius=$thumbnailCornerRadius)"
}

/**
 * Bi-directional pagination state & callbacks for [com.videoplayer.screen.VideoListScreen]
 * (supports sequential infinite scroll as well as 25,000+ item jumped GraphQL windows).
 */
@Immutable
public class VideoListPagination(
    public val totalItemCount: Int = 0,
    public val indexOffset: Int = 0,
    public val hasMore: Boolean = false,
    public val isLoadingMore: Boolean = false,
    public val onLoadMore: (() -> Unit)? = null,
    public val isLoadingPrevious: Boolean = false,
    public val onLoadPrevious: (() -> Unit)? = null,
) {
    public fun copy(
        totalItemCount: Int = this.totalItemCount,
        indexOffset: Int = this.indexOffset,
        hasMore: Boolean = this.hasMore,
        isLoadingMore: Boolean = this.isLoadingMore,
        onLoadMore: (() -> Unit)? = this.onLoadMore,
        isLoadingPrevious: Boolean = this.isLoadingPrevious,
        onLoadPrevious: (() -> Unit)? = this.onLoadPrevious,
    ): VideoListPagination = VideoListPagination(
        totalItemCount = totalItemCount,
        indexOffset = indexOffset,
        hasMore = hasMore,
        isLoadingMore = isLoadingMore,
        onLoadMore = onLoadMore,
        isLoadingPrevious = isLoadingPrevious,
        onLoadPrevious = onLoadPrevious,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoListPagination) return false
        return totalItemCount == other.totalItemCount &&
            indexOffset == other.indexOffset &&
            hasMore == other.hasMore &&
            isLoadingMore == other.isLoadingMore &&
            onLoadMore == other.onLoadMore &&
            isLoadingPrevious == other.isLoadingPrevious &&
            onLoadPrevious == other.onLoadPrevious
    }

    override fun hashCode(): Int {
        var result = totalItemCount
        result = 31 * result + indexOffset
        result = 31 * result + hasMore.hashCode()
        result = 31 * result + isLoadingMore.hashCode()
        result = 31 * result + (onLoadMore?.hashCode() ?: 0)
        result = 31 * result + isLoadingPrevious.hashCode()
        result = 31 * result + (onLoadPrevious?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "VideoListPagination(totalItemCount=$totalItemCount, indexOffset=$indexOffset, hasMore=$hasMore)"
}

/**
 * Grouped & random-access fast-scroll configuration for [com.videoplayer.screen.VideoListScreen].
 */
@Immutable
public class VideoListFastScroll(
    public val sections: List<VideoListScrollSection> = emptyList(),
    public val itemSectionId: ((VideoListItem) -> String?)? = null,
    public val onJumpToIndex: ((targetIndex: Int) -> Unit)? = null,
    public val onJumpToSection: ((VideoListSectionJumpTarget) -> Unit)? = null,
    public val labelProvider: ((index: Int, item: VideoListItem?) -> String)? = null,
) {
    public fun copy(
        sections: List<VideoListScrollSection> = this.sections,
        itemSectionId: ((VideoListItem) -> String?)? = this.itemSectionId,
        onJumpToIndex: ((targetIndex: Int) -> Unit)? = this.onJumpToIndex,
        onJumpToSection: ((VideoListSectionJumpTarget) -> Unit)? = this.onJumpToSection,
        labelProvider: ((index: Int, item: VideoListItem?) -> String)? = this.labelProvider,
    ): VideoListFastScroll = VideoListFastScroll(
        sections = sections,
        itemSectionId = itemSectionId,
        onJumpToIndex = onJumpToIndex,
        onJumpToSection = onJumpToSection,
        labelProvider = labelProvider,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoListFastScroll) return false
        return sections == other.sections &&
            itemSectionId == other.itemSectionId &&
            onJumpToIndex == other.onJumpToIndex &&
            onJumpToSection == other.onJumpToSection &&
            labelProvider == other.labelProvider
    }

    override fun hashCode(): Int {
        var result = sections.hashCode()
        result = 31 * result + (itemSectionId?.hashCode() ?: 0)
        result = 31 * result + (onJumpToIndex?.hashCode() ?: 0)
        result = 31 * result + (onJumpToSection?.hashCode() ?: 0)
        result = 31 * result + (labelProvider?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String = "VideoListFastScroll(sections=${sections.size})"
}

/**
 * Four corner overlay slots rendered on top of each card's thumbnail frame inside
 * [com.videoplayer.screen.VideoListScreen].
 */
@Immutable
public class VideoListThumbnailOverlays(
    public val topStart: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    public val topEnd: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    public val bottomStart: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    public val bottomEnd: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
) {
    public fun copy(
        topStart: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = this.topStart,
        topEnd: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = this.topEnd,
        bottomStart: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = this.bottomStart,
        bottomEnd: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = this.bottomEnd,
    ): VideoListThumbnailOverlays = VideoListThumbnailOverlays(
        topStart = topStart,
        topEnd = topEnd,
        bottomStart = bottomStart,
        bottomEnd = bottomEnd,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoListThumbnailOverlays) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomStart == other.bottomStart &&
            bottomEnd == other.bottomEnd
    }

    override fun hashCode(): Int {
        var result = topStart?.hashCode() ?: 0
        result = 31 * result + (topEnd?.hashCode() ?: 0)
        result = 31 * result + (bottomStart?.hashCode() ?: 0)
        result = 31 * result + (bottomEnd?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String = "VideoListThumbnailOverlays(...)"
}

/**
 * Default values and factory helpers for [com.videoplayer.screen.VideoListScreen].
 */
public object VideoListDefaults {
    public fun config(
        autoPlayPreview: Boolean = true,
        previewStartDelayMs: Long = 350L,
        enableLongPressPreview: Boolean = true,
        mutePreview: Boolean = true,
        loopPreview: Boolean = true,
        enablePreviewCaching: Boolean = true,
        previewBufferForPlaybackMs: Int = 200,
        extractPreviewFrameFallback: Boolean = true,
        paginationThreshold: Int = 6,
        pinHeader: Boolean = false,
        columns: Int = 1,
        enableFastScrollbar: Boolean = true,
        fastScrollbarMinItemCount: Int = 20,
        sectionDistribution: VideoListSectionDistribution = VideoListSectionDistribution.AUTO,
        showFastScrollbarSectionTicks: Boolean = true,
        enableFastScrollbarSectionHaptics: Boolean = true,
    ): VideoListConfig = VideoListConfig(
        autoPlayPreview = autoPlayPreview,
        previewStartDelayMs = previewStartDelayMs,
        enableLongPressPreview = enableLongPressPreview,
        mutePreview = mutePreview,
        loopPreview = loopPreview,
        enablePreviewCaching = enablePreviewCaching,
        previewBufferForPlaybackMs = previewBufferForPlaybackMs,
        extractPreviewFrameFallback = extractPreviewFrameFallback,
        paginationThreshold = paginationThreshold,
        pinHeader = pinHeader,
        columns = columns,
        enableFastScrollbar = enableFastScrollbar,
        fastScrollbarMinItemCount = fastScrollbarMinItemCount,
        sectionDistribution = sectionDistribution,
        showFastScrollbarSectionTicks = showFastScrollbarSectionTicks,
        enableFastScrollbarSectionHaptics = enableFastScrollbarSectionHaptics,
    )

    @Composable
    public fun colors(
        containerColor: Color = MaterialTheme.colorScheme.background,
        topBarContainerColor: Color = MaterialTheme.colorScheme.surface,
        topBarContentColor: Color = MaterialTheme.colorScheme.onSurface,
        headerContainerColor: Color = MaterialTheme.colorScheme.surface,
        scrollbarThumbColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        scrollbarActiveThumbColor: Color = MaterialTheme.colorScheme.primary,
    ): VideoListColors = VideoListColors(
        containerColor = containerColor,
        topBarContainerColor = topBarContainerColor,
        topBarContentColor = topBarContentColor,
        headerContainerColor = headerContainerColor,
        scrollbarThumbColor = scrollbarThumbColor,
        scrollbarActiveThumbColor = scrollbarActiveThumbColor,
    )

    public fun layout(
        contentPadding: PaddingValues? = null,
        itemSpacing: Dp? = null,
        thumbnailCornerRadius: Dp? = null,
    ): VideoListLayout = VideoListLayout(
        contentPadding = contentPadding,
        itemSpacing = itemSpacing,
        thumbnailCornerRadius = thumbnailCornerRadius,
    )
}

/**
 * Hoisted state holder for [com.videoplayer.screen.VideoListScreen] bundling [gridState],
 * [previewController], and [config] so [com.videoplayer.screen.VideoListScreen] itself stays free
 * of Media3 `@UnstableApi` parameters.
 */
@Stable
public class VideoListState(
    public val gridState: LazyGridState,
    public val previewController: VideoPreviewController,
    public val config: VideoListConfig,
)

/**
 * Creates and remembers a [VideoListState] for [com.videoplayer.screen.VideoListScreen].
 *
 * Pass [previewDataSourceFactory] (e.g. an authenticated `OkHttpDataSource.Factory`) or an
 * externally owned [previewExoPlayer] here so the UI screen composable needs zero Media3 imports.
 */
@OptIn(UnstableApi::class)
@Composable
public fun rememberVideoListState(
    config: VideoListConfig = VideoListDefaults.config(),
    gridState: LazyGridState = rememberLazyGridState(),
    previewExoPlayer: ExoPlayer? = null,
    previewDataSourceFactory: DataSource.Factory? = null,
    previewController: VideoPreviewController = rememberVideoPreviewController(
        config = config,
        externalExoPlayer = previewExoPlayer,
        dataSourceFactory = previewDataSourceFactory,
    ),
): VideoListState = remember(gridState, previewController, config) {
    VideoListState(
        gridState = gridState,
        previewController = previewController,
        config = config,
    )
}
