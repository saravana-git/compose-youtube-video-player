# Consumer Integration & Performance Best Practices Guide

This guide explains how host Android apps (such as LAN media browsers, authenticated streaming apps, or playlist/Shorts feeds) should configure `ExoPlayer`, caching, networking, and Compose integration to get **instant (< 300ms), zero-flicker video playback, smooth list previews, and seamless swiping** with **Compose Video Player**.

> **Upgrading from `1.0.0-alpha9`?** See the **[Migration Guide (`1.0.0-alpha9` → `1.0.0-alpha10`)](MIGRATION_ALPHA9_TO_ALPHA10.md)** for the neutral `com.videoplayer` package rename, domain-grouped `VideoListScreen`, and canonical state-hoisted player APIs.

---

## 1. Fast-Start `ExoPlayer` Setup (External `ExoPlayer` Injection)

When your app builds and owns its own `ExoPlayer` instance, the library intentionally does not mutate its `LoadControl` or `DataSource.Factory` after creation. To eliminate Media3's default 2.5-second startup delay and enable background pre-caching of adjacent playlist videos, wire `VideoPlayerCache` when building your `ExoPlayer`:

```kotlin
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.videoplayer.VideoPlayerCache
import com.videoplayer.VideoPlayerDefaults
import com.videoplayer.rememberVideoPlayerState
import com.videoplayer.screen.MultipleVideoPlayerScreen
import com.videoplayer.screen.SingleVideoPlayerScreen
import com.videoplayer.screen.VideoShortsPager
import okhttp3.OkHttpClient

// 1. Reuse a SINGLETON OkHttpClient so HTTP Keep-Alive reuses open TCP sockets to your server
val okHttpClient: OkHttpClient = /* your app's shared OkHttpClient (with auth interceptors if needed) */
val upstreamFactory = OkHttpDataSource.Factory(okHttpClient)

// 2. Wrap upstream with the shared 150 MB LRU SimpleCache
val cachedFactory = VideoPlayerCache.createCachedDataSourceFactory(
    context = appContext,
    upstreamFactory = upstreamFactory,
)

// 3. Configure fast-start LoadControl:
//    - 250ms for fast local-network (LAN) MP4 servers
//    - 500ms (default) for internet / cellular streams
val fastLoadControl = VideoPlayerCache.createFastStartLoadControl(
    bufferForPlaybackMs = 250,
    bufferForPlaybackAfterRebufferMs = 1_000,
    minBufferMs = 15_000,
    maxBufferMs = 50_000,
    backBufferDurationMs = 5_000,
)

// 4. Build ExoPlayer (typically inside a ViewModel or PlayerRepository so it survives navigation & PiP)
val exoPlayer = ExoPlayer.Builder(appContext)
    .setLoadControl(fastLoadControl)
    .setMediaSourceFactory(DefaultMediaSourceFactory(cachedFactory))
    .build()
```

### Pass `prefetchCacheDataSourceFactory` into `rememberVideoPlayerState`

When using an external `ExoPlayer`, pass `cachedFactory` into `rememberVideoPlayerState(...)` so the library automatically prefetches the next (`+1`, `+2`) and previous (`-1`) videos in the background while keeping your UI composables free of `@UnstableApi` opt-ins:

```kotlin
val config = VideoPlayerDefaults.config(
    enablePreCaching = true,
    // 2 MB default; bump to 4 MB for high-bitrate 1080p/4K LAN MP4 files
    prefetchBytesPerVideo = 4L * 1024L * 1024L,
    bufferForPlaybackMs = 250,
)

val playerState = rememberVideoPlayerState(
    items = playlistItems,
    externalPlayer = exoPlayer,
    config = config,
    prefetchCacheDataSourceFactory = cachedFactory,
)

MultipleVideoPlayerScreen(state = playerState)
```

---

## 2. Pre-Load the Queue Once (Do Not Re-Call `setMediaItem` + `prepare()` on Every Swipe)

**Do this (fast):** Load the full playlist into `ExoPlayer` once, then seek between items on swipe:

```kotlin
// Once when the playlist opens:
val mediaItems = playlistItems.map { item ->
    MediaItem.Builder()
        .setMediaId(item.id)
        .setUri(item.mediaUri)
        .build()
}
exoPlayer.setMediaItems(mediaItems, initialIndex, 0L)
exoPlayer.playWhenReady = true
exoPlayer.prepare()

// On swipe (inside onPageChanged if you manage the queue manually):
onPageChanged = { page ->
    exoPlayer.seekTo(page, 0L)
    exoPlayer.playWhenReady = true
}
```

**Avoid this (slow):** Calling `exoPlayer.setMediaItem(singleItem)` followed by `exoPlayer.prepare()` on every swipe tears down the `MediaSource` pipeline, discards buffered data, and adds 500ms–1.5s of overhead per swipe. Also avoid making blocking API/GraphQL calls inside `onPageChanged` before seeking.

---

## 3. Local Network (LAN) MP4 Server Checklist

Even on a fast gigabit LAN, three server/file traits can add 1–3 seconds of startup latency:

1. **MP4 `moov` Atom Placement ("Faststart"):**
   - MP4 files with their `moov` (index) atom at the **end** of the file force ExoPlayer to make an extra HTTP Range request to the end of the file before decoding frame 0, even if the first 2–4 MB are cached.
   - If you control your media pipeline, remuxing losslessly moves the `moov` atom to the start with zero re-encoding:
     ```bash
     ffmpeg -i input.mp4 -c copy -movflags +faststart output.mp4
     ```
2. **HTTP Range Requests (`Accept-Ranges: bytes`):**
   - Make sure your LAN server supports HTTP `206 Partial Content` range requests so `CacheWriter` can fetch leading byte ranges cleanly and seeking is instant.
3. **Avoid Unnecessary Server-Side Transcoding:**
   - Serving direct-play MP4 streams avoids FFmpeg spin-up latency (typically 2–3s per video).

---

## 4. Seamless Video Thumbnail Posters & Zero-Lag Transitions

Video Player feels instantaneous on swipe because the incoming page already displays the **real video thumbnail** (matching the video's aspect ratio) and hides any spinner unless decoding actually stalls. The library supports three ways to show real posters with automatic neighbor prefetching into RAM (`VideoThumbnailCache`, 24 MB LRU):

1. **Supply `thumbnailUri` on `VideoItem` (easiest):**
   ```kotlin
   VideoItem(
       id = video.id,
       title = video.title,
       mediaUri = video.streamUrl,
       thumbnailUri = video.posterUrl, // HTTP/HTTPS, content://, or file://
   )
   ```
   If your LAN server requires auth headers for thumbnails, pass `thumbnailHeaders = mapOf("Authorization" to "Bearer ...")` to `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, or `VideoShortsPager`.

2. **Supply your own image loader (`thumbnailContent` — recommended if you already use Coil / Glide):**
   ```kotlin
   MultipleVideoPlayerScreen(
       state = playerState,
       thumbnailContent = { item, _, modifier ->
           AsyncImage(
               model = item.thumbnailUri,
               contentDescription = item.title,
               contentScale = ContentScale.Fit, // Matches ExoPlayer AspectRatioFrameLayout.RESIZE_MODE_FIT
               modifier = modifier.background(Color.Black),
           )
       },
   )
   ```
   Using `ContentScale.Fit` on a black background ensures the poster image aligns pixel-for-pixel with the decoded first video frame so the still frame seamlessly "comes alive" into motion.

3. **Automatic frame-0 extraction fallback (zero consumer setup):**
   - If neither `thumbnailContent` nor `thumbnailUri` is provided, the library automatically extracts frame 0 via `MediaMetadataRetriever` for neighboring items (`+1`, `+2`, `-1`) in the background (toggleable via `VideoPlayerDefaults.config(extractVideoFrameThumbnails = true)`).
   - **Delayed loading spinner:** `VideoPlayerConfig.loadingSpinnerDelayMs` defaults to `450L` ms, so fast switches never flash a loading indicator over the thumbnail. A subtle spinner appears only if buffering exceeds `450ms`.

---

## 5. Video List Screen (`VideoListScreen`)

Use `com.videoplayer.screen.VideoListScreen` for large video feeds or grids with static thumbnails (`.jpg`/`.png`/`.webp`) and/or small `.mp4` previews:

```kotlin
import com.videoplayer.VideoListDefaults
import com.videoplayer.VideoListFastScroll
import com.videoplayer.VideoListPagination
import com.videoplayer.VideoListThumbnailOverlays
import com.videoplayer.rememberVideoListState
import com.videoplayer.screen.VideoListScreen

val listState = rememberVideoListState(
    config = VideoListDefaults.config(
        autoPlayPreview = true,         // Auto-play single centered item after scroll settles
        previewStartDelayMs = 350L,     // Configurable delay after fling stops
        enableLongPressPreview = true,  // Long-pressing any card triggers its preview immediately
        mutePreview = true,
        loopPreview = true,
        enablePreviewCaching = true,    // Reuses shared 150 MB SimpleCache for instant replay
        previewBufferForPlaybackMs = 200,
        pinHeader = false,              // Enter-always collapsible headerSlot (hides on scroll up, reappears on scroll down)
        columns = 1,                    // 1 = Video Player feed, 2+ = grid
        paginationThreshold = 6,
    ),
    // Pass your authenticated OkHttpDataSource.Factory so LAN MP4 previews reuse your auth & sockets
    previewDataSourceFactory = upstreamFactory,
)

VideoListScreen(
    items = items,
    onItemClick = { item ->
        // Navigate to SingleVideoPlayerScreen or MultipleVideoPlayerScreen
    },
    state = listState,
    pagination = VideoListPagination(
        totalItemCount = uiState.totalCount,
        hasMore = uiState.hasMore,
        isLoadingMore = uiState.isLoadingMore,
        onLoadMore = { viewModel.loadNextPage() },
    ),
    fastScroll = VideoListFastScroll(
        labelProvider = { index, _ -> "${index + 1} / ${uiState.totalCount}" },
    ),
    thumbnailHeaders = mapOf("Authorization" to "Bearer $token"),
    thumbnailContent = { item, modifier ->
        AsyncImage(
            model = item.thumbnailUri,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    },
    isRefreshing = uiState.isRefreshing,
    onRefresh = { viewModel.refresh() },
    titleSlot = { Text("Home") },
    fixedMenuSlot = { /* Cast / Notifications / Filter IconButtons */ },
    overflowMenuSlot = { dismiss ->
        DropdownMenuItem(text = { Text("Settings") }, onClick = { dismiss() })
    },
    headerSlot = { /* Search bar, filter chips, sort bar */ },
    thumbnailOverlays = VideoListThumbnailOverlays(
        topStart = { item, isPreviewPlaying -> /* Top-left badge */ },
        topEnd = { item, isPreviewPlaying -> /* Top-right badge */ },
        bottomStart = { item, isPreviewPlaying -> /* Bottom-left badge */ },
        bottomEnd = { item, isPreviewPlaying -> /* Defaults to durationLabel if null */ },
    ),
    itemBottomSlot = { item -> /* Custom metadata row below thumbnail frame */ },
    bottomOverlaySlot = { scrollInfo ->
        if (scrollInfo.currentVisibleItemIndex >= 0) {
            Text("${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}")
        }
    },
)
```

### GraphQL 25,000-Item Fast Scroll & Bi-Directional Pagination

For GraphQL servers returning `{ count, items }` by `page` / `per_page`, configure `VideoListPagination` and `VideoListFastScroll` so users can drag the fast scrollbar directly to item `18,000 / 25,000` with **only ONE GraphQL query fired on thumb release**:

```kotlin
VideoListScreen(
    items = uiState.items, // Currently loaded window (e.g. 50..150 items)
    onItemClick = { openVideo(it) },
    state = listState,
    pagination = VideoListPagination(
        totalItemCount = uiState.totalCount, // GraphQL total count (e.g. 25_000)
        indexOffset = uiState.indexOffset,   // 0-based global index of items[0] (e.g. 18_000 after a jump)
        hasMore = uiState.indexOffset + uiState.items.size < uiState.totalCount,
        isLoadingMore = uiState.isLoadingNext,
        onLoadMore = { viewModel.loadNextPage() },
        isLoadingPrevious = uiState.isLoadingPrev,
        onLoadPrevious = { viewModel.loadPreviousPage() },
    ),
    fastScroll = VideoListFastScroll(
        onJumpToIndex = { targetIndex ->
            // Fired ONCE when the user releases the fast scrollbar outside the loaded window:
            // page = (targetIndex / pageSize) + 1
            // indexOffset = (page - 1) * pageSize
            viewModel.jumpToGlobalIndex(targetIndex)
        },
    ),
    bottomOverlaySlot = { scrollInfo ->
        // Automatically displays active section + global index: e.g. "Dec 2025 • 18,042 of 25,000"
        if (scrollInfo.currentVisibleItemIndex >= 0) {
            val sectionPrefix = scrollInfo.currentSection?.label?.let { "$it • " }.orEmpty()
            Text("$sectionPrefix${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}")
        }
    },
)
```

### Photos / Contacts-Style Grouped Fast Scroll (Month/Year & A–Z)

Pass `VideoListFastScroll(sections = ...)` in the list's exact display order (Date Descending, Date Ascending, A–Z, or Z–A) to show right-edge landmark ticks (`2026 · 2025 · 2024` or `A · E · M · Z`), a floating section pill (`"Dec 2025"` / `"M"`), and haptic ticks on section boundaries:

1. **With exact group counts (Google Photos / Immich style — recommended with batched `per_page: 0` GraphQL queries):**
   Run one tiny aliased GraphQL query with `per_page: 0` (transferring zero video rows) using title regexes (`^[aA]`, `^[bB]`, ...) or month date ranges (`BETWEEN`) to populate `VideoListScrollSection.count`:
   ```kotlin
   val sections = listOf(
       VideoListScrollSection(id = "2026-01", label = "Jan 2026", shortLabel = "2026", count = 12),
       VideoListScrollSection(id = "2025-12", label = "Dec 2025", shortLabel = "2025", count = 480),
       VideoListScrollSection(id = "2025-11", label = "Nov 2025", shortLabel = "2025", count = 95),
   )

   VideoListScreen(
       items = uiState.items,
       onItemClick = { openVideo(it) },
       state = listState,
       pagination = VideoListPagination(
           totalItemCount = uiState.totalCount,
           indexOffset = uiState.indexOffset,
       ),
       fastScroll = VideoListFastScroll(
           sections = sections,
           onJumpToSection = { target ->
               // target.section.id == "2025-12", target.targetGlobalIndex == 245
               viewModel.jumpToGlobalIndex(target.targetGlobalIndex ?: 0)
           },
       ),
   )
   ```
   Adjacent identical `shortLabel` values (e.g. 12 months of `"2025"`) automatically collapse into a single `"2025"` year landmark at the start of 2025, while `Dec 2025` (480 items) gets proportionally more track height than `Jan 2026` (12 items). Prefer equal vertical slices for every group? Set `VideoListDefaults.config(sectionDistribution = VideoListSectionDistribution.EQUAL)` — exact global indices are still computed automatically.

2. **Without group counts (Contacts / unknown-size mode):**
   Leave `count = null`, set `VideoListItem.sectionId` (or pass `VideoListFastScroll(itemSectionId = { ... })`), and handle `onJumpToSection` by querying GraphQL with a predicate (e.g. `title >= "M"` or `date <= "2025-12-31"`).

### Smooth Scrolling Performance Tips for `VideoListScreen`
- **Provide both `thumbnailUri` and `previewUri` when possible:** The static image displays immediately at 60/120fps during flings, while the single persistent `VideoSurface` sits **behind** the grid (so 100% of taps, long-presses, and scroll drags starting on the playing preview hit the card directly).
- **Large catalogs (25,000+ videos):** `VideoListConfig.enableFastScrollbar = true` renders an interactive right-edge draggable fast scrollbar with O(1) `scrollToItem` jumping inside the loaded window, deferred single-query `onJumpToIndex` outside the loaded window, and a live floating bubble (`fastScrollbarLabel`).
- **Keep `previewUri` clips lightweight:** Short, low-bitrate faststart MP4 previews (`480p`–`720p`, `-movflags +faststart`) start in `< 150ms` and cache effortlessly in `VideoPlayerCache`.
- **Share your `OkHttpDataSource.Factory`:** Pass `previewDataSourceFactory` so authenticated LAN/API preview clips reuse open TCP connections and auth headers.

---

## 6. Activity Manifest & Orientation Configuration

Always declare `configChanges` on your host `Activity` in `AndroidManifest.xml` so rotating the phone or entering fullscreen never destroys the `Activity` and reloads the video:

```xml
<uses-permission android:name="android.permission.INTERNET" />

<activity
    android:name=".MainActivity"
    android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize"
    android:exported="true" />
```

- **Screen Experiences (`SingleVideoPlayerScreen` & `MultipleVideoPlayerScreen`):** Default to `FullscreenOrientation.UNSPECIFIED`, keeping fullscreen on the **exact current mobile orientation** without forcing rotation. Pass `FullscreenOrientation.LANDSCAPE` or `FullscreenOrientation.PORTRAIT` if you want to lock orientation explicitly.
- **Standalone Core Component (`components.VideoPlayer`):** Defaults to `FullscreenOrientation.LANDSCAPE`; override via `fullscreenOrientation`.

---

## 7. Package & API Quick Reference

| Package | Public APIs |
| --- | --- |
| `com.videoplayer.screen` | `VideoListScreen`, `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, `VideoShortsPager` |
| `com.videoplayer.components` | `VideoPlayer`, `VideoSurface`, `VideoListItemCard`, `VideoListFastScrollbar`, `VideoPreviewController`, `rememberVideoPreviewController`, `VideoMiniPlayerContainer`, `VideoMiniPlayerState`, `MiniPlayerMode`, `rememberVideoMiniPlayerState`, `VideoControlsOverlay`, `VideoSeekBar`, `VideoMiniProgressBar`, `VideoGestureOverlay`, `VideoSettingsBottomSheet`, `VideoFullscreenEffect` |
| `com.videoplayer` | `VideoListState`, `rememberVideoListState`, `VideoListDefaults`, `VideoListConfig`, `VideoListColors`, `VideoListLayout`, `VideoListPagination`, `VideoListFastScroll`, `VideoListThumbnailOverlays`, `VideoListItem`, `VideoListScrollInfo`, `VideoListScrollSection`, `VideoListSectionDistribution`, `VideoListSectionJumpTarget`, `VideoItem`, `VideoPlayerState`, `rememberVideoPlayerState`, `VideoPlayerDefaults`, `VideoPlayerConfig`, `VideoPlayerColors`, `VideoPlayerCallbacks`, `VideoPlayerSlots`, `VideoPlayerCache`, `VideoThumbnailCache`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `SeekDirection`, `formatDuration`, `formatPlaybackSpeed` |

---

## 8. DRM, Slots & Theming Tips

- **Widevine / DRM Protected Streams:** `VideoPlayerConfig.useTextureView` defaults to `true` for flicker-free `VerticalPager` swipes and rounded-corner exit animations. For DRM streams requiring a secure hardware surface, set `VideoPlayerConfig(useTextureView = false)`.
- **Custom Action Slots:** Use `topBarActions` (Cast, favorite, share icons next to CC & Settings), `bottomBarActions` (resolution/HDR badges), and `videoOverlay` (watermarks, toasts) instead of wrapping the player in overlapping `Box` gestures that might steal taps or swipes.
- **Brand Theming:** Pass `VideoPlayerDefaults.colors(accentColor = ...)` to match your app's brand palette across the seek bar, mini-player strip, CC underline, and fullscreen swipe pills.

---

## 9. Quick Troubleshooting Table

| Symptom | Likely Cause | Fix |
| --- | --- | --- |
| 2–3s delay after swiping when using external `ExoPlayer` | Default Media3 `LoadControl` (`2500ms`) + no disk prefetch | Wire `createFastStartLoadControl(250..500)` + `createCachedDataSourceFactory` + `prefetchCacheDataSourceFactory` |
| Delay only on specific MP4 files on LAN | MP4 `moov` atom is at end of file, or high bitrate (>15 Mbps) | Bump `prefetchBytesPerVideo` to `4 MB`+; remux with `-movflags +faststart` if possible |
| Swiping feels jarring / static placeholder flashes | Missing video poster or instant spinner | Populate `VideoItem.thumbnailUri` or pass `thumbnailContent` (Coil/Glide) with `ContentScale.Fit`; tune `loadingSpinnerDelayMs` (default `450ms`) |
| `VideoListScreen` MP4 previews fail to load on LAN/auth server | Missing auth headers on preview `ExoPlayer` | Pass your authenticated `OkHttpDataSource.Factory` to `previewDataSourceFactory` (and `thumbnailHeaders` or `thumbnailContent` for static thumbnails) |
| Video restarts from 0:00 when rotating phone | Missing `configChanges` in `AndroidManifest.xml` | Add `android:configChanges="orientation\|screenSize\|screenLayout\|smallestScreenSize"` |
| Black video with audio on DRM stream | `TextureView` cannot render secure DRM surfaces | Set `VideoPlayerConfig(useTextureView = false)` |
| Player stops on background / PiP | `manageLifecycle = true` or internal player disposed | Own `ExoPlayer` in a `ViewModel` and use `rememberVideoPlayerState(exoPlayer = exoPlayer)` (`manageLifecycle = false` by default) |
