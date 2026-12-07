# Migration Guide: `1.0.0-alpha8` → `1.0.0-alpha9`

`1.0.0-alpha9` polishes `VideoListScreen` for large-scale production feeds (up to **25,000+ GraphQL items**) and fixes critical touch, keyboard-focus, and header-scrolling issues:

- **100% Native Tap, Long-Press & Scroll on Playing Previews:** The single persistent preview `VideoSurface` now sits **behind** `LazyVerticalGrid`, so touching or dragging directly on a playing preview item works natively with zero `AndroidView` touch interception.
- **Reactive Visible Scroll Position (`VideoListScrollInfo`) in `bottomOverlaySlot`:** Enables live `"item i of n"` indicators (with global indices across paginated/jumped windows).
- **25,000-Item Fast Scrollbar & GraphQL Random-Access Jumping (`VideoListFastScrollbar`):** Right-edge draggable thumb + floating index bubble, O(1) jumping inside the loaded window, deferred single-query `onJumpToIndex` outside the loaded window, and bi-directional pagination (`onLoadPrevious` + `onLoadMore`).
- **Enter-Always Collapsible `headerSlot` + Keyboard Focus Fix:** `headerSlot` now lives permanently outside `LazyVerticalGrid` (with non-focusable `PlayerView`), so typing in a search `TextField` never dismisses the keyboard, while scrolling down smoothly hides `headerSlot` and scrolling back up immediately reveals it at any list position.

---

## 1. Update Your Gradle Dependency

```kotlin
dependencies {
    // Before:
    // implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha8")

    // After:
    implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha9")
}
```

---

## 2. Breaking API Change: `VideoListScreen.bottomOverlaySlot`

`bottomOverlaySlot` now passes a reactive `VideoListScrollInfo` parameter so consumers can render live visible item counters (e.g. `"12 of 25,000"`).

### Signature Change

| `1.0.0-alpha8` | `1.0.0-alpha9` |
| --- | --- |
| `bottomOverlaySlot: (@Composable BoxScope.() -> Unit)? = null` | `bottomOverlaySlot: (@Composable BoxScope.(scrollInfo: VideoListScrollInfo) -> Unit)? = null` |

### `com.youtubeplayer.VideoListScrollInfo` Properties

| Property | Type | Description |
| --- | --- | --- |
| `firstVisibleItemIndex` | `Int` | 0-based global index of the first visible video item (`-1` when empty) |
| `lastVisibleItemIndex` | `Int` | 0-based global index of the last visible video item (`-1` when empty) |
| `currentVisibleItemIndex` | `Int` | 0-based global index of the most-centered visible video item (`-1` when empty) |
| `totalItemCount` | `Int` | Total video count (`max(totalItemCount, indexOffset + items.size)`) |
| `isScrolling` | `Boolean` | `true` while scrolling, flinging, or dragging the fast scrollbar |

### Before / After

**Before (`1.0.0-alpha8`):**
```kotlin
VideoListScreen(
    items = items,
    onItemClick = { ... },
    bottomOverlaySlot = {
        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.78f)) {
            Text(
                text = "${items.size} videos",
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    },
)
```

**After (`1.0.0-alpha9`):**
```kotlin
VideoListScreen(
    items = items,
    onItemClick = { ... },
    bottomOverlaySlot = { scrollInfo ->
        val label = if (scrollInfo.currentVisibleItemIndex >= 0) {
            "${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}"
        } else {
            "0 of ${scrollInfo.totalItemCount}"
        }
        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.78f)) {
            Text(
                text = label,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    },
)
```

> If you don't need `scrollInfo` yet, simply ignore the lambda parameter (`bottomOverlaySlot = { _ -> ... }`).

---

## 3. New `VideoListScreen` Parameters (Fast Scroll & GraphQL 25k Windowed Pagination)

All new parameters on `com.youtubeplayer.screen.VideoListScreen` are optional with backward-compatible defaults:

| Parameter | Default | Description |
| --- | --- | --- |
| `totalItemCount: Int` | `items.size` | Full catalog count (e.g. GraphQL `count = 25_000`) used for fast scrollbar mapping and `VideoListScrollInfo.totalItemCount` |
| `indexOffset: Int` | `0` | 0-based global index of `items[0]` when showing a jumped GraphQL page window |
| `isLoadingPrevious: Boolean` | `false` | Shows a compact top loading indicator while fetching an earlier page above `indexOffset` |
| `onLoadPrevious: (() -> Unit)?` | `null` | Triggered when scrolling within `config.paginationThreshold` items of the top while `indexOffset > 0` |
| `onJumpToIndex: ((targetIndex: Int) -> Unit)?` | `null` | Fired **once** on fast-scrollbar thumb release when the user scrubs outside the currently loaded `[indexOffset .. indexOffset + items.size)` window |
| `fastScrollbarLabel: ((index: Int, item: VideoListItem?) -> String)?` | `null` | Custom floating bubble label during fast-scrollbar drag (`item` is non-null when `index` is inside the loaded window; defaults to `"${index + 1} / $total"`) |
| `fastScrollbarThumbColor: Color?` | `null` | Idle thumb color (defaults to `onSurfaceVariant` at 65% alpha) |
| `fastScrollbarActiveThumbColor: Color?` | `null` | Active dragging thumb color (defaults to `MaterialTheme.colorScheme.primary`) |

### Full GraphQL 25,000-Item Integration Example

```kotlin
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.youtubeplayer.VideoListConfig
import com.youtubeplayer.screen.VideoListScreen

val gridState = rememberLazyGridState()

VideoListScreen(
    items = uiState.items,                      // Loaded window (e.g. 50–150 items)
    gridState = gridState,
    onItemClick = { video -> onOpenVideo(video) },
    config = VideoListConfig(
        columns = 1,
        pinHeader = false,                      // Enter-always collapsible search/filter header
        enableFastScrollbar = true,             // Right-edge draggable fast scrollbar
        fastScrollbarMinItemCount = 20,
        paginationThreshold = 6,
    ),
    totalItemCount = uiState.totalCount,        // GraphQL total count (e.g. 25_000)
    indexOffset = uiState.indexOffset,          // 0-based global index of uiState.items[0]
    isLoadingMore = uiState.isLoadingNext,
    hasMore = uiState.indexOffset + uiState.items.size < uiState.totalCount,
    onLoadMore = { viewModel.loadNextPage() },
    isLoadingPrevious = uiState.isLoadingPrev,
    onLoadPrevious = { viewModel.loadPreviousPage() },
    onJumpToIndex = { targetIndex ->
        // Fires ONCE when user releases the fast scrollbar thumb outside the loaded window:
        //   val page = (targetIndex / PAGE_SIZE) + 1
        //   val newOffset = (page - 1) * PAGE_SIZE
        //   fetch GraphQL page -> replace uiState.items & uiState.indexOffset = newOffset
        //   gridState.scrollToItem(targetIndex - newOffset)
        viewModel.jumpToGlobalIndex(targetIndex)
    },
    fastScrollbarLabel = { globalIndex, item ->
        item?.title?.take(24) ?: "${globalIndex + 1} / ${uiState.totalCount}"
    },
    headerSlot = {
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = viewModel::onSearchQueryChanged,
            placeholder = { Text("Search videos…") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    },
    bottomOverlaySlot = { scrollInfo ->
        if (scrollInfo.currentVisibleItemIndex >= 0) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.78f)) {
                Text(
                    text = "${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    },
)
```

---

## 4. Updated `VideoListConfig` Properties

| Property | Default | What Changed in `1.0.0-alpha9` |
| --- | --- | --- |
| `enableFastScrollbar: Boolean` | `true` | **New.** Enables the draggable right-edge fast scrollbar on large lists. |
| `fastScrollbarMinItemCount: Int` | `20` | **New.** Minimum item count before the fast scrollbar is shown. |
| `pinHeader: Boolean` | `false` | **Updated behavior.** When `false` (default), `headerSlot` is now **enter-always collapsible** (scrolls up out of view when scrolling down the list, and immediately slides back down when scrolling up at any position) while remaining permanently mounted outside `LazyVerticalGrid`. Set `pinHeader = true` to keep it pinned below the toolbar. |

---

## 5. New & Updated Components (`com.youtubeplayer.components`)

- **`VideoListFastScrollbar` (New):** Standalone right-edge draggable fast scrollbar with animated floating position bubble and auto-hide fade. Automatically integrated into `VideoListScreen`, and also available directly in `com.youtubeplayer.components.VideoListFastScrollbar`.
- **`VideoListItemCard` (Updated):** Added optional `isHostedPreviewReadyProvider: (() -> Boolean)? = null` parameter (defaults to `null`; no changes needed for standalone callers).

---

## 6. Automatic Fixes (Zero Consumer Code Changes Required)

Simply upgrading to `1.0.0-alpha9` gives you these fixes automatically:

1. **Tapping & scrolling directly on playing preview cards:** Previously, touching an item while its preview was playing was intercepted by the preview `AndroidView`. In `1.0.0-alpha9`, the single persistent `VideoSurface` sits **behind** `LazyVerticalGrid` and the active card's opaque poster fades out on `graphicsLayer`, so taps, long-presses, scroll drags, and corner overlay clicks work 100% natively.
2. **Search box keyboard no longer hides on every character:** `headerSlot` is permanently mounted outside `LazyVerticalGrid` (never recycled or unmounted when search results change or become empty), and `VideoSurface`'s underlying `PlayerView` is non-focusable (`isFocusable = false`, `isFocusableInTouchMode = false`, `FOCUS_BLOCK_DESCENDANTS`), preventing focus theft when previews start.
3. **Enter-always collapsible `headerSlot`:** Smooth 1:1 finger tracking via `NestedScrollConnection.onPostScroll` (never collapses on short non-scrollable search result lists), 160ms snap settle on fling, automatic re-show when empty or fast-scrolled back to index `0`, and proper layering beneath the Material 3 `PullToRefreshBox` spinner.

---

## 7. Quick Upgrade Checklist

1. Bump dependency to `com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha9`.
2. Update any `bottomOverlaySlot = { ... }` lambda on `VideoListScreen` to accept `scrollInfo` (`bottomOverlaySlot = { scrollInfo -> ... }`).
3. *(Optional, for GraphQL / large catalogs)* Pass `totalItemCount`, `indexOffset`, `onJumpToIndex`, `isLoadingPrevious`, and `onLoadPrevious` to enable single-query 25,000-item fast scrolling and bi-directional pagination.
4. *(Optional)* Customize `VideoListConfig(enableFastScrollbar = ..., fastScrollbarMinItemCount = ..., pinHeader = ...)` and `fastScrollbarLabel`.
5. Sync Gradle and rebuild.
