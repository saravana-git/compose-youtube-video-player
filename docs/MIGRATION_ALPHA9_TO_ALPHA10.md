# Migration Guide: `1.0.0-alpha9` → `1.0.0-alpha10`

`1.0.0-alpha10` is our **pre-beta industry-standard API refactor**, cleaning up the public API surface before freezing for `1.0.0-beta1`:

- **Neutral Root Package (`com.videoplayer`) & Repo Rename (`compose-video-player`):** Renamed Kotlin root package and Android `namespace` from `com.youtubeplayer` → `com.videoplayer` (`com.videoplayer.screen`, `com.videoplayer.components`), renamed the `:youtube-player` module to `:video-player`, and renamed the repository/JitPack artifact from `compose-youtube-video-player` → `compose-video-player` (`com.github.saravana-git:compose-video-player:1.0.0-alpha10`).
- **Domain-Grouped `VideoListScreen` API:** Cut 39 flat parameters down to cohesive, binary-safe holders — **`VideoListState`**, **`VideoListDefaults`** (`config`, `colors`, `layout`), **`VideoListPagination`**, **`VideoListFastScroll`** (including Photos/Contacts-style grouped fast scroll with landmark ticks & section haptics), and **`VideoListThumbnailOverlays`** — while keeping familiar `*Slot` names.
- **Single Canonical State-Hoisted Player Composables:** Consolidated duplicated 3-overload player signatures into one canonical `state: VideoPlayerState` signature on **`VideoPlayer`**, **`SingleVideoPlayerScreen`**, **`MultipleVideoPlayerScreen`**, and **`VideoShortsPager`**, paired with unified **`VideoPlayerCallbacks`** and **`VideoPlayerSlots`**.
- **Zero Media3 `@UnstableApi` Leakage on UI Screens:** Hoisted all Media3 `ExoPlayer`, `DataSource.Factory`, and `CacheDataSource.Factory` parameters into `rememberVideoListState(...)` and `rememberVideoPlayerState(...)`.
- **Kotlin `explicitApi()` & Binary-Safe `@Immutable` Classes:** Enabled `explicitApi()`, removed `VideoPlayerSample.kt` from the published AAR, and converted config/color/holder types to binary-compatible `@Immutable class`es (while keeping `VideoItem`, `VideoListItem`, `VideoListScrollSection`, `VideoListSectionJumpTarget`, and `VideoListScrollInfo` as `@Immutable data class`es).

---

## 1. Update Your Gradle Dependency

```kotlin
dependencies {
    // Before:
    // implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha9")

    // After:
    implementation("com.github.saravana-git:compose-video-player:1.0.0-alpha10")
}
```

---

## 2. Package Rename (`com.youtubeplayer` → `com.videoplayer`)

| `1.0.0-alpha9` | `1.0.0-alpha10` |
| --- | --- |
| `com.youtubeplayer.*` | `com.videoplayer.*` |
| `com.youtubeplayer.screen.*` | `com.videoplayer.screen.*` |
| `com.youtubeplayer.components.*` | `com.videoplayer.components.*` |

Quick project-wide replace:
- `import com.youtubeplayer.` → `import com.videoplayer.`

---

## 3. `VideoListScreen` Migration (Domain-Grouped Holders + Grouped Fast Scroll)

### Parameter Mapping

| `1.0.0-alpha9` Flat Parameters | `1.0.0-alpha10` Grouped Holder |
| --- | --- |
| `config`, `gridState`, `previewExoPlayer`, `previewDataSourceFactory`, `previewController` | `state: VideoListState = rememberVideoListState(config, gridState, previewExoPlayer, previewDataSourceFactory)` |
| `fastScrollbarThumbColor`, `fastScrollbarActiveThumbColor` (+ Scaffold/TopAppBar/header colors) | `colors: VideoListColors = VideoListDefaults.colors(...)` |
| `contentPadding`, `itemSpacing`, `thumbnailCornerRadius` | `layout: VideoListLayout = VideoListDefaults.layout(...)` |
| `totalItemCount`, `indexOffset`, `hasMore`, `isLoadingMore`, `onLoadMore`, `isLoadingPrevious`, `onLoadPrevious` | `pagination: VideoListPagination(...)` |
| `onJumpToIndex`, `fastScrollbarLabel` (+ new `sections`, `itemSectionId`, `onJumpToSection`) | `fastScroll: VideoListFastScroll(...)` |
| `thumbnailTopStartOverlay`, `thumbnailTopEndOverlay`, `thumbnailBottomStartOverlay`, `thumbnailBottomEndOverlay` | `thumbnailOverlays: VideoListThumbnailOverlays(topStart, topEnd, bottomStart, bottomEnd)` |
| `titleSlot`, `fixedMenuSlot`, `overflowMenuSlot`, `headerSlot`, `bottomOverlaySlot`, `itemBottomSlot`, `navigationIcon`, `emptyContent`, `thumbnailContent` | **Unchanged** |

### Before (`1.0.0-alpha9`)

```kotlin
import com.youtubeplayer.VideoListConfig
import com.youtubeplayer.screen.VideoListScreen

VideoListScreen(
    items = uiState.items,
    onItemClick = { openVideo(it) },
    config = VideoListConfig(columns = 1, pinHeader = false),
    gridState = gridState,
    previewDataSourceFactory = okHttpFactory,
    totalItemCount = uiState.totalCount,
    indexOffset = uiState.indexOffset,
    hasMore = uiState.hasMore,
    isLoadingMore = uiState.isLoadingMore,
    onLoadMore = { viewModel.loadNextPage() },
    isLoadingPrevious = uiState.isLoadingPrevious,
    onLoadPrevious = { viewModel.loadPreviousPage() },
    onJumpToIndex = { viewModel.jumpToGlobalIndex(it) },
    fastScrollbarLabel = { index, _ -> "${index + 1} / ${uiState.totalCount}" },
    thumbnailTopEndOverlay = { item, _ -> FavoriteBadge(item) },
    headerSlot = { SearchBar(...) },
    bottomOverlaySlot = { scrollInfo ->
        Text("${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}")
    },
)
```

### After (`1.0.0-alpha10`)

```kotlin
import com.videoplayer.VideoListDefaults
import com.videoplayer.VideoListFastScroll
import com.videoplayer.VideoListPagination
import com.videoplayer.VideoListScrollSection
import com.videoplayer.VideoListThumbnailOverlays
import com.videoplayer.rememberVideoListState
import com.videoplayer.screen.VideoListScreen

val listState = rememberVideoListState(
    config = VideoListDefaults.config(
        columns = 1,
        pinHeader = false,
        showFastScrollbarSectionTicks = true,
        enableFastScrollbarSectionHaptics = true,
    ),
    previewDataSourceFactory = okHttpFactory,
)

VideoListScreen(
    items = uiState.items,
    onItemClick = { openVideo(it) },
    state = listState,
    pagination = VideoListPagination(
        totalItemCount = uiState.totalCount,
        indexOffset = uiState.indexOffset,
        hasMore = uiState.hasMore,
        isLoadingMore = uiState.isLoadingMore,
        onLoadMore = { viewModel.loadNextPage() },
        isLoadingPrevious = uiState.isLoadingPrevious,
        onLoadPrevious = { viewModel.loadPreviousPage() },
    ),
    fastScroll = VideoListFastScroll(
        // Optional Photos/Contacts-style sections (e.g. from batched per_page: 0 GraphQL counts):
        sections = uiState.scrollSections,
        onJumpToIndex = { viewModel.jumpToGlobalIndex(it) },
        onJumpToSection = { target ->
            target.targetGlobalIndex?.let(viewModel::jumpToGlobalIndex)
                ?: viewModel.jumpToSectionKey(target.section.id)
        },
    ),
    thumbnailOverlays = VideoListThumbnailOverlays(
        topEnd = { item, _ -> FavoriteBadge(item) },
    ),
    headerSlot = { SearchBar(...) },
    bottomOverlaySlot = { scrollInfo ->
        if (scrollInfo.currentVisibleItemIndex >= 0) {
            val section = scrollInfo.currentSection?.label?.let { "$it • " }.orEmpty()
            Text("$section${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}")
        }
    },
)
```

---

## 4. Player Composables & Screens Migration

All player composables now accept a single canonical **`state: VideoPlayerState`** created via `rememberVideoPlayerState(...)`, plus unified **`VideoPlayerCallbacks`** and **`VideoPlayerSlots`**:

| `rememberVideoPlayerState(...)` Overload | Use Case |
| --- | --- |
| `rememberVideoPlayerState(exoPlayer, config, manageLifecycle, prefetchCacheDataSourceFactory, ...)` | Externally owned `ExoPlayer` (custom auth, DRM, PiP, ViewModel player) |
| `rememberVideoPlayerState(items, initialIndex, config, dataSourceFactory, externalPlayer, prefetchCacheDataSourceFactory, ...)` | Multi-video playlist / Shorts feed |
| `rememberVideoPlayerState(video, config, dataSourceFactory, externalPlayer, ...)` | Single `VideoItem` |
| `rememberVideoPlayerState(videoUrl, title, subtitle, thumbnailUri, subtitleUri, config, dataSourceFactory)` | Direct video URL |

### A. `SingleVideoPlayerScreen`

**Before (`1.0.0-alpha9`):**
```kotlin
SingleVideoPlayerScreen(
    video = videoItem,
    dataSourceFactory = okHttpFactory,
    onBack = onBack,
    topBarActions = { ShareButton() },
    detailsContent = { VideoMetadata(videoItem) },
)
```

**After (`1.0.0-alpha10`):**
```kotlin
val playerState = rememberVideoPlayerState(
    video = videoItem,
    dataSourceFactory = okHttpFactory,
)

SingleVideoPlayerScreen(
    state = playerState,
    callbacks = VideoPlayerCallbacks(onBack = onBack),
    slots = VideoPlayerSlots(topBarActions = { ShareButton() }),
    detailsContent = { VideoMetadata(videoItem) },
)
```

### B. `MultipleVideoPlayerScreen` & `VideoShortsPager`

**Before (`1.0.0-alpha9`):**
```kotlin
val playerState = rememberVideoPlayerState(exoPlayer = exoPlayer)

MultipleVideoPlayerScreen(
    playlist = items,
    playerState = playerState,
    prefetchCacheDataSourceFactory = cachedFactory,
    onQualitySelected = { ... },
    topBarActions = { ... },
)
```

**After (`1.0.0-alpha10` — zero `@UnstableApi` on the screen composable!):**
```kotlin
val playerState = rememberVideoPlayerState(
    items = items,
    externalPlayer = exoPlayer,
    prefetchCacheDataSourceFactory = cachedFactory,
)

MultipleVideoPlayerScreen(
    state = playerState,
    callbacks = VideoPlayerCallbacks(onQualitySelected = { ... }),
    slots = VideoPlayerSlots(topBarActions = { ... }),
)
```

Standalone `VideoShortsPager`:
```kotlin
VideoShortsPager(
    state = playerState,
    items = items,
    onPageChanged = { index -> viewModel.selectVideo(index) },
    onExitFullscreen = { navController.popBackStack() },
    callbacks = VideoPlayerCallbacks(onQualitySelected = { ... }),
    slots = VideoPlayerSlots(topBarActions = { ... }),
)
```

### C. Embedded `VideoPlayer` & `VideoMiniPlayerContainer`

**Before (`1.0.0-alpha9`):**
```kotlin
VideoPlayer(
    exoPlayer = exoPlayer,
    title = video.title,
    onNext = { next() },
    onPrevious = { prev() },
    topBarActions = { ... },
)
```

**After (`1.0.0-alpha10`):**
```kotlin
val playerState = rememberVideoPlayerState(exoPlayer = exoPlayer)

VideoPlayer(
    state = playerState,
    modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
    title = video.title,
    callbacks = VideoPlayerCallbacks(
        onNext = { next() },
        onPrevious = { prev() },
    ),
    slots = VideoPlayerSlots(topBarActions = { ... }),
)
```

---

## 5. Other Cleanup in `1.0.0-alpha10`

- **`VideoPlayerSample.kt` removed** from the published AAR (see `README.md` and [CONSUMER_GUIDE.md](CONSUMER_GUIDE.md) for current integration snippets).
- **`clampSeekPosition` internalized** (internal math helper; `formatDuration` and `formatPlaybackSpeed` remain `public` in `com.videoplayer`).
- **Renamed `videoSurfaceOverride` on `MultipleVideoPlayerScreen` / `VideoShortsPager` → `itemSurfaceOverride`** to distinguish per-item overrides from `VideoPlayerSlots.videoSurfaceOverride`.

---

## 6. Quick Upgrade Checklist

1. Bump dependency and renamed repository coordinate to `com.github.saravana-git:compose-video-player:1.0.0-alpha10` (note the artifact rename from `compose-youtube-video-player`).
2. Replace `import com.youtubeplayer.` with `import com.videoplayer.`.
3. Update `VideoListScreen` call sites to pass `state = rememberVideoListState(...)`, `pagination = VideoListPagination(...)`, `fastScroll = VideoListFastScroll(...)`, `thumbnailOverlays = VideoListThumbnailOverlays(...)`, `colors = VideoListDefaults.colors(...)`, and `layout = VideoListDefaults.layout(...)`.
4. Update `VideoPlayer`, `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, `VideoShortsPager`, and `VideoMiniPlayerContainer` to pass `state = rememberVideoPlayerState(...)`, `callbacks = VideoPlayerCallbacks(...)`, and `slots = VideoPlayerSlots(...)`.
5. Remove any `@OptIn(UnstableApi::class)` annotations that were previously needed on your Compose UI screens!
6. Sync Gradle and rebuild.
