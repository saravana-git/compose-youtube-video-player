package com.youtubeplayer

import androidx.compose.runtime.Immutable

/**
 * Represents a single video entry rendered inside [com.youtubeplayer.screen.VideoListScreen].
 *
 * Supply either [thumbnailUri] (static image such as `.jpg`/`.png`/`.webp`), [previewUri]
 * (short looping video preview such as a small `.mp4`), or both (recommended: [thumbnailUri]
 * renders instantaneously while scrolling, and [previewUri] smoothly crossfades in once scroll
 * settles or on long-press).
 */
@Immutable
data class VideoListItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUri: String? = null,
    val previewUri: String? = null,
    val durationLabel: String = "",
    val aspectRatio: Float = 16f / 9f,
    /**
     * Optional logical section key matching [VideoListScrollSection.id] (e.g. `"2025-12"` or `"M"`).
     * Enables smooth reverse thumb mapping and [VideoListScrollInfo.currentSection] tracking even
     * when per-section counts are not supplied.
     */
    val sectionId: String? = null,
)

/**
 * Describes a single logical group along [com.youtubeplayer.components.VideoListFastScrollbar]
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
data class VideoListScrollSection(
    /** Stable unique key for the group (e.g. `"2025-12"`, `"M"`, `"#"`). */
    val id: String,
    /** Full label displayed in the floating fast-scroll bubble (e.g. `"Dec 2025"`, `"M"`). */
    val label: String,
    /**
     * Optional compact landmark label shown along the right-edge scrollbar rail (e.g. `"2025"` or `"M"`).
     * Adjacent identical [shortLabel] values (such as 12 months of `"2025"`) are automatically
     * collapsed into a single year landmark tick.
     */
    val shortLabel: String? = null,
    /** Optional exact item count in this section (used for proportional track sizing and global index mapping). */
    val count: Int? = null,
    /**
     * Optional explicit 0-based global start index of this section. When omitted while [count] is
     * provided, computed automatically as the cumulative prefix sum of preceding sections.
     */
    val startIndex: Int? = null,
)

/** Controls how [VideoListScrollSection] entries are distributed vertically along the fast-scrollbar track. */
enum class VideoListSectionDistribution {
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
data class VideoListSectionJumpTarget(
    /** The target section where the user released the fast-scrollbar thumb. */
    val section: VideoListScrollSection,
    /** 0-based index of [section] within the supplied `scrollSections` list. */
    val sectionIndex: Int,
    /**
     * 0-based global item index when sections provide `count` / `startIndex`, or `null` when
     * section sizes are unknown.
     */
    val targetGlobalIndex: Int? = null,
    /** Normalized `[0f..1f]` position within [section] where the user released the thumb. */
    val fractionInSection: Float = 0f,
)

/**
 * Snapshot of the currently visible video range in [com.youtubeplayer.screen.VideoListScreen],
 * supplied to `bottomOverlaySlot` so host apps can display indicators such as `"Dec 2025 • 12 of 25,000"`.
 */
@Immutable
data class VideoListScrollInfo(
    /** 0-based index of the first visible video item (`-1` when the list is empty). */
    val firstVisibleItemIndex: Int = -1,
    /** 0-based index of the last visible video item (`-1` when the list is empty). */
    val lastVisibleItemIndex: Int = -1,
    /** 0-based index of the primary (most-centered) visible video item (`-1` when the list is empty). */
    val currentVisibleItemIndex: Int = -1,
    /** Total number of video items in the catalog. */
    val totalItemCount: Int = 0,
    /** True while the user is scrolling, flinging, or dragging the fast scrollbar. */
    val isScrolling: Boolean = false,
    /** Active [VideoListScrollSection] for the current visible item when `scrollSections` are provided. */
    val currentSection: VideoListScrollSection? = null,
)

/**
 * Behavioural and layout configuration for [com.youtubeplayer.screen.VideoListScreen].
 */
@Immutable
data class VideoListConfig(
    /** Automatically play the single most-visible item's [VideoListItem.previewUri] after scroll settles. */
    val autoPlayPreview: Boolean = true,
    /** Delay (ms) after scrolling stops before starting the focused video's preview. */
    val previewStartDelayMs: Long = 350L,
    /** Allow long-pressing any card with a [VideoListItem.previewUri] to immediately preview it. */
    val enableLongPressPreview: Boolean = true,
    /** Mute preview playback so browsing never interrupts background audio. */
    val mutePreview: Boolean = true,
    /** Loop preview clips seamlessly while the card remains focused. */
    val loopPreview: Boolean = true,
    /** Cache preview clips in the shared bounded [VideoPlayerCache] LRU disk cache. */
    val enablePreviewCaching: Boolean = true,
    /** Fast-start buffer threshold (ms) for preview playback. */
    val previewBufferForPlaybackMs: Int = 200,
    /** Extract frame 0 from [VideoListItem.previewUri] when [VideoListItem.thumbnailUri] is null. */
    val extractPreviewFrameFallback: Boolean = true,
    /** Number of items from the bottom at which `onLoadMore` triggers. */
    val paginationThreshold: Int = 6,
    /**
     * If false (default), `headerSlot` uses enter-always collapsible behavior (scrolls up out of
     * view when scrolling down the list, and immediately slides back down when scrolling up) while
     * staying permanently mounted outside `LazyVerticalGrid` so search inputs retain focus.
     * If true, `headerSlot` stays pinned directly below the toolbar.
     */
    val pinHeader: Boolean = false,
    /** Number of columns (`1` = YouTube Home feed, `2+` = multi-column video grid). */
    val columns: Int = 1,
    /** Enable the draggable right-edge fast scrollbar designed for very large lists (e.g. 25,000+ videos). */
    val enableFastScrollbar: Boolean = true,
    /** Minimum item count required before showing the fast scrollbar. */
    val fastScrollbarMinItemCount: Int = 20,
    /** Controls how `scrollSections` are distributed along the fast-scrollbar track. */
    val sectionDistribution: VideoListSectionDistribution = VideoListSectionDistribution.AUTO,
    /** Show subtle auto-thinned landmark labels (e.g. `2026`, `2025` or `A`, `E`, `M`, `Z`) along the fast scrollbar. */
    val showFastScrollbarSectionTicks: Boolean = true,
    /** Trigger subtle haptic feedback when dragging the fast scrollbar across section boundaries. */
    val enableFastScrollbarSectionHaptics: Boolean = true,
)
