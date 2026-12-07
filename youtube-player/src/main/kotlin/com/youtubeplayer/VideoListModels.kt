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
)

/**
 * Snapshot of the currently visible video range in [com.youtubeplayer.screen.VideoListScreen],
 * supplied to `bottomOverlaySlot` so host apps can display indicators such as `"12 of 25,000"`.
 */
@Immutable
data class VideoListScrollInfo(
    /** 0-based index of the first visible video item (`-1` when the list is empty). */
    val firstVisibleItemIndex: Int = -1,
    /** 0-based index of the last visible video item (`-1` when the list is empty). */
    val lastVisibleItemIndex: Int = -1,
    /** 0-based index of the primary (most-centered) visible video item (`-1` when the list is empty). */
    val currentVisibleItemIndex: Int = -1,
    /** Total number of video items currently loaded in the list. */
    val totalItemCount: Int = 0,
    /** True while the user is scrolling, flinging, or dragging the fast scrollbar. */
    val isScrolling: Boolean = false,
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
)
