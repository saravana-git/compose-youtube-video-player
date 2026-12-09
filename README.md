# Compose YouTube Video Player (`com.videoplayer`)

[![JitPack](https://jitpack.io/v/saravana-git/compose-youtube-video-player.svg)](https://jitpack.io/#saravana-git/compose-youtube-video-player)

A publishable Jetpack Compose + Material 3 + Media3 (`ExoPlayer`) Android library built to mirror the mobile YouTube experience — organized into ready-to-use **Screens** (`VideoListScreen`, `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, `VideoShortsPager`) and modular **Components** (`VideoPlayer`, `VideoListItemCard`, `VideoListFastScrollbar`, `VideoPreviewController`, `VideoMiniPlayerContainer`), designed with **Kotlin `explicitApi()`**, **binary-safe `@Immutable` holders**, **zero `@UnstableApi` leakage on UI composables**, inversion of control via external `ExoPlayer` injection, smooth single-instance MP4 list previews, Photos/Contacts-style grouped 25k fast scrolling, and gapless playlist / Shorts queues.

## Documentation

- **[Migration Guide: `1.0.0-alpha9` → `1.0.0-alpha11`](docs/MIGRATION_ALPHA9_TO_ALPHA11.md)** — Pre-beta API refactor (`com.videoplayer` package, domain-grouped `VideoListScreen`, single canonical state-hoisted players, zero `@UnstableApi` on UI screens).
- **[Consumer Integration & Performance Guide](docs/CONSUMER_GUIDE.md)** — Fast-start `ExoPlayer` setup, LAN MP4 checklist, seamless thumbnail posters, `VideoListScreen` preview tips, GraphQL 25k grouped fast scroll, and troubleshooting.
- **[Migration Guide: `1.0.0-alpha8` → `1.0.0-alpha9`](docs/MIGRATION_ALPHA8_TO_ALPHA9.md)** — Earlier `bottomOverlaySlot(scrollInfo)`, fast scroll, and collapsible header changes.
- **[Migration Guide: `1.0.0-alpha7` → `1.0.0-alpha8`](docs/MIGRATION_ALPHA7_TO_ALPHA8.md)** — Earlier `YouTube*` → `Video*` rename guide.
- **[V2.0 Roadmap](docs/ROADMAP_V2.md)** — Planned post-`1.0.0` enhancements (prepend anchor preservation, shimmer loading, watched progress bars, 2x long-press boost, PiP, Baseline Profiles).

## Screenshots

### Multi-Video Screen (`MultipleVideoPlayerScreen`) & Fullscreen Shorts-Style Swipe (`VideoShortsPager`)

| Portrait Mode (Top `VideoPlayer` + Bottom Playlist) | Fullscreen Shorts-Style Vertical Swipe (Next / Previous) |
| :---: | :---: |
| <img src="docs/screenshots/player_playlist_screen.png" alt="MultipleVideoPlayerScreen Portrait Layout" width="260" /> | <img src="docs/screenshots/player_fullscreen_shorts_swipe.gif" alt="Fullscreen YouTube Shorts-Style Vertical Swipe" width="460" /> |

### Swipe-Up Enter Fullscreen & Swipe-Down Exit Fullscreen (`components.VideoPlayer`)

| Swipe Up to Enter Fullscreen | Swipe Down to Exit Fullscreen |
| :---: | :---: |
| <img src="docs/screenshots/player_swipe_enter_fullscreen.gif" alt="Swipe Up to Enter Fullscreen" width="260" /> | <img src="docs/screenshots/player_swipe_exit_fullscreen.gif" alt="Swipe Down to Exit Fullscreen" width="460" /> |

### Swipe-Down Minimize & Swipe-Up Expand (`components.VideoMiniPlayerContainer`)

<p align="center">
  <img src="docs/screenshots/player_swipe_transition.gif" alt="Swipe Down to Mini-Player and Swipe Up to Expand Animation" width="280" />
</p>

### Player States (`components.VideoPlayer`)

| Expanded Player & Controls | Double-Tap Seek (±10s) | Settings Bottom Sheet | Docked Mini-Player |
| :---: | :---: | :---: | :---: |
| ![Expanded Player](docs/screenshots/player_expanded.png) | ![Double-Tap Seek](docs/screenshots/player_double_tap_seek.png) | ![Settings Bottom Sheet](docs/screenshots/player_settings_sheet.png) | ![Docked Mini-Player](docs/screenshots/player_mini.png) |

**Landscape Fullscreen:**

![Fullscreen Landscape Player](docs/screenshots/player_fullscreen.png)

## Installation

### Via JitPack

- **JitPack Package Page:** [jitpack.io/#saravana-git/compose-youtube-video-player](https://jitpack.io/#saravana-git/compose-youtube-video-player/1.0.0-alpha11)
- **GitHub Releases (AAR Downloads):** [github.com/saravana-git/compose-youtube-video-player/releases](https://github.com/saravana-git/compose-youtube-video-player/releases)

Add JitPack to your root `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven(url = "https://jitpack.io")
    }
}
```

Add the library dependency to your module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha11")
}
```

> Upgrading from `1.0.0-alpha9`? Follow the **[Migration Guide (`1.0.0-alpha9` → `1.0.0-alpha11`)](docs/MIGRATION_ALPHA9_TO_ALPHA11.md)** to update the `com.videoplayer` package and clean state-hoisted APIs.

### Build Binary Locally (Release AAR / MavenLocal)

```bash
# Build release binary AAR -> youtube-player/build/outputs/aar/youtube-player-release.aar
./gradlew :youtube-player:assembleRelease

# Publish AAR + sources JAR + POM to ~/.m2/repository
./gradlew :youtube-player:publishToMavenLocal

# Run library unit tests
./gradlew :youtube-player:testDebugUnitTest
```

## AndroidManifest Configuration

Add `INTERNET` permission (for remote streams) and prevent Activity recreation on fullscreen orientation changes so playback continues uninterrupted:

```xml
<uses-permission android:name="android.permission.INTERNET" />

<activity
    android:name=".MainActivity"
    android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize"
    android:exported="true" />
```

## Package & Public API Overview

| Package | Public APIs |
| --- | --- |
| `com.videoplayer.screen` | `VideoListScreen`, `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, `VideoShortsPager` |
| `com.videoplayer.components` | `VideoPlayer`, `VideoSurface`, `VideoListItemCard`, `VideoListFastScrollbar`, `VideoPreviewController`, `rememberVideoPreviewController`, `VideoMiniPlayerContainer`, `VideoMiniPlayerState`, `MiniPlayerMode`, `rememberVideoMiniPlayerState`, `VideoControlsOverlay`, `VideoSeekBar`, `VideoMiniProgressBar`, `VideoGestureOverlay`, `VideoSettingsBottomSheet`, `VideoFullscreenEffect` |
| `com.videoplayer` | `VideoListState`, `rememberVideoListState`, `VideoListDefaults`, `VideoListConfig`, `VideoListColors`, `VideoListLayout`, `VideoListPagination`, `VideoListFastScroll`, `VideoListThumbnailOverlays`, `VideoListItem`, `VideoListScrollInfo`, `VideoListScrollSection`, `VideoListSectionDistribution`, `VideoListSectionJumpTarget`, `VideoItem`, `VideoPlayerState`, `rememberVideoPlayerState`, `VideoPlayerDefaults`, `VideoPlayerConfig`, `VideoPlayerColors`, `VideoPlayerCallbacks`, `VideoPlayerSlots`, `VideoPlayerCache`, `VideoThumbnailCache`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `SeekDirection`, `formatDuration`, `formatPlaybackSpeed` |

## Quick Start

### 1. Video List Screen — `com.videoplayer.screen.VideoListScreen`

```kotlin
import com.videoplayer.VideoListDefaults
import com.videoplayer.VideoListFastScroll
import com.videoplayer.VideoListPagination
import com.videoplayer.VideoListThumbnailOverlays
import com.videoplayer.rememberVideoListState
import com.videoplayer.screen.VideoListScreen

val listState = rememberVideoListState(
    config = VideoListDefaults.config(
        autoPlayPreview = true,
        previewStartDelayMs = 350L,
        enableLongPressPreview = true,
        pinHeader = false,           // Enter-always collapsible headerSlot
        columns = 1,                 // 1 = YouTube Home feed, 2+ = multi-column grid
        enableFastScrollbar = true,  // Draggable right-edge fast scrollbar for 25,000+ items
    ),
    previewDataSourceFactory = okHttpDataSourceFactory, // Optional auth / custom OkHttp for MP4 previews
)

VideoListScreen(
    items = uiState.items,
    onItemClick = { item -> /* Open SingleVideoPlayerScreen or MultipleVideoPlayerScreen */ },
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
        sections = uiState.scrollSections, // Optional Photos Month/Year or Contacts A-Z sections
        onJumpToIndex = { viewModel.jumpToGlobalIndex(it) },
        onJumpToSection = { target ->
            target.targetGlobalIndex?.let(viewModel::jumpToGlobalIndex)
                ?: viewModel.jumpToSectionKey(target.section.id)
        },
    ),
    isRefreshing = uiState.isRefreshing,
    onRefresh = { viewModel.refresh() },
    titleSlot = { Text("Home") },
    fixedMenuSlot = { /* Fixed toolbar action buttons */ },
    overflowMenuSlot = { dismiss -> /* DropdownMenuItem entries */ },
    headerSlot = { /* Search bar, filter chips, sort controls */ },
    thumbnailOverlays = VideoListThumbnailOverlays(
        topEnd = { item, isPreviewPlaying -> /* Top-right badge */ },
    ),
    itemBottomSlot = { item -> /* Custom metadata row below thumbnail frame */ },
    bottomOverlaySlot = { scrollInfo ->
        if (scrollInfo.currentVisibleItemIndex >= 0) {
            val prefix = scrollInfo.currentSection?.label?.let { "$it • " }.orEmpty()
            Text("$prefix${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}")
        }
    },
)
```

### 2. Single-Video Screen — `com.videoplayer.screen.SingleVideoPlayerScreen`

```kotlin
import com.videoplayer.VideoPlayerCallbacks
import com.videoplayer.VideoPlayerSlots
import com.videoplayer.rememberVideoPlayerState
import com.videoplayer.screen.SingleVideoPlayerScreen

val playerState = rememberVideoPlayerState(
    videoUrl = "https://example.com/protected/stream.mp4",
    title = "Protected Stream",
    subtitle = "Channel Name",
    thumbnailUri = "https://example.com/protected/thumb.jpg",
    dataSourceFactory = okHttpDataSourceFactory, // Optional auth / headers
)

SingleVideoPlayerScreen(
    state = playerState,
    callbacks = VideoPlayerCallbacks(onBack = onBack),
    slots = VideoPlayerSlots(topBarActions = { /* Cast / Share */ }),
    detailsContent = {
        /* Optional metadata, description, or action buttons below the title */
    },
)
```

### 3. Multi-Video Playlist & Shorts Screen — `com.videoplayer.screen.MultipleVideoPlayerScreen`

```kotlin
import com.videoplayer.FullscreenOrientation
import com.videoplayer.rememberVideoPlayerState
import com.videoplayer.screen.MultipleVideoPlayerScreen

val playerState = rememberVideoPlayerState(
    items = playlist,
    externalPlayer = exoPlayer, // Optional externally owned ExoPlayer
    prefetchCacheDataSourceFactory = cachedFactory, // Optional when supplying external ExoPlayer
)

MultipleVideoPlayerScreen(
    state = playerState,
    playlistTitle = "Blender Open Movies",
    fullscreenOrientation = FullscreenOrientation.UNSPECIFIED,
    thumbnailHeaders = mapOf("Authorization" to "Bearer $token"),
)
```

### 4. Standalone Gapless Shorts Feed — `com.videoplayer.screen.VideoShortsPager`

```kotlin
import com.videoplayer.VideoPlayerCache
import com.videoplayer.rememberVideoPlayerState
import com.videoplayer.screen.VideoShortsPager

val cachedFactory = VideoPlayerCache.createCachedDataSourceFactory(context, okHttpDataSourceFactory)
val exoPlayer = ExoPlayer.Builder(context)
    .setLoadControl(VideoPlayerCache.createFastStartLoadControl())
    .setMediaSourceFactory(DefaultMediaSourceFactory(cachedFactory))
    .build()

val playerState = rememberVideoPlayerState(
    exoPlayer = exoPlayer,
    prefetchCacheDataSourceFactory = cachedFactory,
)

VideoShortsPager(
    state = playerState,
    items = shortsItems,
    onPageChanged = { page -> exoPlayer.seekTo(page, 0L) },
)
```

### 5. Core Reusable Player Component — `com.videoplayer.components.VideoPlayer`

```kotlin
import com.videoplayer.VideoPlayerCallbacks
import com.videoplayer.VideoPlayerDefaults
import com.videoplayer.VideoPlayerSlots
import com.videoplayer.components.VideoPlayer
import com.videoplayer.rememberVideoPlayerState

val playerState = rememberVideoPlayerState(
    exoPlayer = exoPlayer,
    config = VideoPlayerDefaults.config(
        autoHideControlsTimeoutMs = 3_000L,
        seekStepMs = 10_000L,
        enableDoubleTapSeek = true,
        enableVerticalSwipe = true,
    ),
)

VideoPlayer(
    state = playerState,
    modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
    title = "Custom Authenticated Stream",
    colors = VideoPlayerDefaults.colors(accentColor = Color(0xFFFF0000)),
    currentIndex = currentIndex,
    queueSize = queue.size,
    isFullscreen = isFullscreen,
    callbacks = VideoPlayerCallbacks(
        onPrevious = { /* previous track */ },
        onNext = { /* next track */ },
        onToggleFullscreen = { target -> isFullscreen = target },
        onBack = { isFullscreen = false },
    ),
    slots = VideoPlayerSlots(
        topBarActions = { /* Cast / custom action */ },
        bottomBarActions = { Text("HD", color = Color.White, fontSize = 11.sp) },
        videoOverlay = { /* Optional custom overlay layer */ },
    ),
)
```

### 6. Swipe-Down Mini-Player Container — `com.videoplayer.components.VideoMiniPlayerContainer`

```kotlin
import com.videoplayer.components.MiniPlayerMode
import com.videoplayer.components.VideoMiniPlayerContainer
import com.videoplayer.components.rememberVideoMiniPlayerState

val miniPlayerState = rememberVideoMiniPlayerState(initialMode = MiniPlayerMode.EXPANDED)

VideoMiniPlayerContainer(
    playerState = playerState,
    miniPlayerState = miniPlayerState,
    backgroundContent = { /* Home feed behind mini-player */ },
    expandedDetailsContent = { /* Video metadata & Up Next list */ },
)
```

## Consumer Performance Checklist

For the best swipe, startup, and scrolling experience (especially with external `ExoPlayer` instances or local-network MP4 servers), see the full **[Consumer Integration & Performance Guide](docs/CONSUMER_GUIDE.md)**:

- **Wire fast-start `LoadControl`:** Use `VideoPlayerCache.createFastStartLoadControl(bufferForPlaybackMs = 250)` for LAN MP4s (or `500ms` for WAN) instead of Media3's `2500ms` default.
- **Enable shared LRU pre-caching:** Wrap your `DataSource.Factory` with `VideoPlayerCache.createCachedDataSourceFactory(...)` and pass it to `rememberVideoPlayerState(..., prefetchCacheDataSourceFactory = cachedFactory)`.
- **Pre-load the queue once:** Call `exoPlayer.setMediaItems(queue)` + `prepare()` once and use `exoPlayer.seekTo(page, 0L)` on swipe rather than calling `setMediaItem` + `prepare()` on every swipe.
- **High-bitrate / LAN MP4s:** Increase `VideoPlayerConfig.prefetchBytesPerVideo` to `4 MB`+ for 1080p/4K files and prefer `faststart` MP4s (`moov` atom at file start).
- **Smooth `VideoListScreen` previews & 25k grouped fast scroll:** Pass `previewDataSourceFactory` into `rememberVideoListState(...)` and populate `VideoListFastScroll.sections` from a single batched `per_page: 0` GraphQL query for instant Google Photos / Contacts-style grouped scrubbing.

## Library Structure

| Module / File | Responsibility |
| --- | --- |
| `youtube-player/build.gradle.kts` | Android library module (`namespace = "com.videoplayer"`, Kotlin `explicitApi()`, `maven-publish`) |
| `screen/VideoListScreen.kt` | YouTube Home-style video list/grid screen with grouped holders, behind-grid preview engine, collapsible `headerSlot` & 25k fast scroll |
| `screen/SingleVideoPlayerScreen.kt` | Single-video watch screen built on `components.VideoPlayer` |
| `screen/MultipleVideoPlayerScreen.kt` | Multi-video playlist screen & gapless `VideoShortsPager` built on `components.VideoPlayer` |
| `components/VideoPlayer.kt` | Core canonical state-hoisted `VideoPlayer` & `VideoSurface` component |
| `components/VideoPreviewPlayer.kt` | Single-instance muted `ExoPlayer` preview controller & center-focused candidate selector |
| `components/VideoListItemCard.kt` | Reusable video card with static thumbnail, behind-grid preview window, 4 corner overlays & bottom slot |
| `components/VideoListFastScrollbar.kt` | Photos/Contacts-style grouped & 25k-item fast scrollbar with right-edge landmark ticks & section haptics |
| `components/VideoControlsOverlay.kt` | Top/center/bottom controls, conditional back arrow, `topBarActions` & `bottomBarActions` slots |
| `components/VideoSeekBar.kt` | Themed YouTube-red seek bar with scrub preview pill & 2dp mini progress strip |
| `components/VideoGestureOverlay.kt` | Single-tap toggle and configurable cumulative double-tap seek with ripple & chevrons |
| `components/VideoSettingsSheet.kt` | Material 3 `ModalBottomSheet` for Quality, Playback Speed, Captions, and Audio |
| `components/VideoFullscreenHandler.kt` | Orientation lock, immersive system bars, `BackHandler`, and fullscreen swipe animations |
| `components/VideoMiniPlayerContainer.kt` | Interactive swipe-down mini-player container with single mounted `PlayerView` |
| `VideoListModels.kt` | `VideoListState`, `VideoListDefaults`, `VideoListConfig`, `VideoListColors`, `VideoListLayout`, `VideoListPagination`, `VideoListFastScroll`, `VideoListThumbnailOverlays`, `VideoListItem`, `VideoListScrollSection`, `VideoListScrollInfo` |
| `VideoPlayerCache.kt` | Shared bounded LRU `SimpleCache`, fast-start `DefaultLoadControl`, and background neighbor prefetcher |
| `VideoThumbnailLoader.kt` | 24 MB LRU RAM thumbnail cache, `thumbnailUri` decoder, neighbor prefetcher, and automatic frame-0 extractor |
| `VideoPlayerColors.kt` | Binary-safe `VideoPlayerColors` & `VideoPlayerDefaults` (`colors`, `config`) |
| `VideoPlayerModels.kt` | `VideoItem`, `VideoPlayerConfig`, `VideoPlayerCallbacks`, `VideoPlayerSlots`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption` |
| `VideoPlayerState.kt` | `VideoPlayerState` telemetry & controls + `rememberVideoPlayerState` overloads |
| `src/test/.../VideoPlayerLogicTest.kt` | Unit tests for state, caching, preview focus, collapsible header, grouped fast-scroll sections, and binary-safe holders |
| `docs/MIGRATION_ALPHA9_TO_ALPHA11.md` | Pre-beta migration guide (`1.0.0-alpha9` → `1.0.0-alpha11`) |
| `docs/CONSUMER_GUIDE.md` | Consumer integration, caching, LAN MP4 & GraphQL 25k fast-scroll guide |
| `docs/ROADMAP_V2.md` | Planned V2.0 improvements roadmap |
