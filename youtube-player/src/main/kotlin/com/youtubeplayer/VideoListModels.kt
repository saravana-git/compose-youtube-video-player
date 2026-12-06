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
    /** Cache preview clips in the shared bounded [YouTubePlayerCache] LRU disk cache. */
    val enablePreviewCaching: Boolean = true,
    /** Fast-start buffer threshold (ms) for preview playback. */
    val previewBufferForPlaybackMs: Int = 200,
    /** Extract frame 0 from [VideoListItem.previewUri] when [VideoListItem.thumbnailUri] is null. */
    val extractPreviewFrameFallback: Boolean = true,
    /** Number of items from the bottom at which `onLoadMore` triggers. */
    val paginationThreshold: Int = 6,
    /** If false (default), `headerSlot` scrolls with the list while the toolbar stays pinned. */
    val pinHeader: Boolean = false,
    /** Number of columns (`1` = YouTube Home feed, `2+` = multi-column video grid). */
    val columns: Int = 1,
)
