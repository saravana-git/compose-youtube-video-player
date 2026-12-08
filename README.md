# Compose YouTube Video Player (`com.youtubeplayer`)

[![JitPack](https://jitpack.io/v/saravana-git/compose-youtube-video-player.svg)](https://jitpack.io/#saravana-git/compose-youtube-video-player)

A publishable Jetpack Compose + Material 3 + Media3 (`ExoPlayer`) Android library built to mirror the mobile YouTube experience — organized into ready-to-use **Screens** (`VideoListScreen`, `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, `VideoShortsPager`) and modular **Components** (`VideoPlayer`, `VideoListItemCard`, `VideoPreviewController`, `VideoMiniPlayerContainer`), designed for **inversion of control** with external `ExoPlayer` injection, composable slot APIs, smooth single-instance MP4 list previews, seamless thumbnail posters, and gapless playlist / Shorts queues.

## Documentation

- **[Consumer Integration & Performance Guide](docs/CONSUMER_GUIDE.md)** — Fast-start `ExoPlayer` setup, LAN MP4 checklist, seamless thumbnail posters, `VideoListScreen` preview tips, GraphQL 25k fast scroll, and troubleshooting.
- **[Migration Guide: `1.0.0-alpha8` → `1.0.0-alpha9`](docs/MIGRATION_ALPHA8_TO_ALPHA9.md)** — `bottomOverlaySlot(scrollInfo)`, GraphQL 25k fast scroll & `onJumpToIndex`, enter-always collapsible `headerSlot`, and keyboard/touch fixes.
- **[Migration Guide: `1.0.0-alpha7` → `1.0.0-alpha8`](docs/MIGRATION_ALPHA7_TO_ALPHA8.md)** — Complete symbol/package mapping, before/after snippets, and upgrade checklist.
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

- **JitPack Package Page:** [jitpack.io/#saravana-git/compose-youtube-video-player](https://jitpack.io/#saravana-git/compose-youtube-video-player/1.0.0-alpha9)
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
    implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha9")
}
```

> Upgrading from `1.0.0-alpha8`? See the **[Migration Guide (`1.0.0-alpha8` → `1.0.0-alpha9`)](docs/MIGRATION_ALPHA8_TO_ALPHA9.md)** for `bottomOverlaySlot(scrollInfo)`, GraphQL 25k fast scroll, and enter-always collapsible `headerSlot`. Upgrading from `1.0.0-alpha7`? Also see **[`1.0.0-alpha7` → `1.0.0-alpha8`](docs/MIGRATION_ALPHA7_TO_ALPHA8.md)**.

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

## Features

- **Ready-to-Use Screen Experiences (`com.youtubeplayer.screen`)**:
  - **`VideoListScreen`**: YouTube Home-style feed & configurable multi-column grid with static thumbnails (`.jpg`) + smooth single-instance muted MP4 previews (behind-the-grid `VideoSurface` for 100% native tap/scroll on playing previews, auto-play after configurable scroll-settle delay + instant long-press trigger), pinned toolbar (`titleSlot`, `fixedMenuSlot`, `overflowMenuSlot`), enter-always collapsible (or pinnable) `headerSlot`, 4 thumbnail corner overlays, `itemBottomSlot`, floating `bottomOverlaySlot(scrollInfo)`, Photos/Contacts-style grouped & 25k-item draggable `VideoListFastScrollbar` (`scrollSections`, landmark ticks, haptics, GraphQL `onJumpToSection` / `onJumpToIndex`), pull-to-refresh, and bi-directional pagination.
  - **`SingleVideoPlayerScreen`**: Dedicated single-video watch screen built on `components.VideoPlayer` with seamless thumbnail poster shutter, portrait title/subtitle header, optional `detailsContent` slot, and fullscreen handling.
  - **`MultipleVideoPlayerScreen` & `VideoShortsPager`**: Multi-video portrait playlist + full-bleed vertical Shorts swipe built on `components.VideoPlayer` with background neighbor byte & thumbnail pre-caching, real video thumbnail posters, and a `450ms` delayed loading spinner.
- **Modular Reusable Components (`com.youtubeplayer.components`)**: `VideoPlayer`, `VideoSurface`, `VideoListItemCard`, `VideoPreviewController`, `VideoMiniPlayerContainer`, `VideoControlsOverlay`, `VideoSeekBar`, `VideoGestureOverlay`, `VideoSettingsBottomSheet`, and `VideoFullscreenEffect`.
- **Inversion of Control (`exoPlayer: ExoPlayer`)**: Supply your own Media3 `ExoPlayer` (custom `OkHttpDataSource.Factory` auth headers, DRM, FFmpeg/AV1 codecs, PiP, MediaSession) — the library never destroys externally owned players.
- **Composable Slot APIs**: Customize chrome and metadata via `topBarActions`, `bottomBarActions`, `videoOverlay`, `posterContent`, `detailsContent`, and `VideoListScreen` toolbar/header/corner/bottom slots.
- **Reactive Telemetry & Controls (`VideoPlayerState`)**: Exposes `isPlaying`, `isBuffering`, `isEnded`, `currentPositionMs`, `durationMs`, `bufferedPositionMs`, `playbackSpeed`, `isMuted`, `areControlsVisible`, `currentQuality`, `availableQualities`, plus `seekTo`, `seekBy`, `setSpeed`, `toggleMute`, `selectQuality`, `showControls`, `hideControls`, and `toggleControls`.
- **Configurable Theming (`VideoPlayerColors`) & Gestures (`VideoPlayerConfig`)**: Brand colors via `VideoPlayerDefaults.colors(...)` and tune `seekStepMs`, `enableDoubleTapSeek`, `enableVerticalSwipe`, `swipeThresholdDp`, `loadingSpinnerDelayMs`, and `autoHideControlsTimeoutMs`.

## Package & Public API Overview

| Package | Public APIs |
| --- | --- |
| `com.youtubeplayer.screen` | `VideoListScreen`, `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, `VideoShortsPager` |
| `com.youtubeplayer.components` | `VideoPlayer`, `VideoSurface`, `VideoListItemCard`, `VideoListFastScrollbar`, `VideoPreviewController`, `rememberVideoPreviewController`, `VideoMiniPlayerContainer`, `VideoMiniPlayerState`, `MiniPlayerMode`, `rememberVideoMiniPlayerState`, `VideoControlsOverlay`, `VideoSeekBar`, `VideoMiniProgressBar`, `VideoGestureOverlay`, `VideoSettingsBottomSheet`, `VideoFullscreenEffect` |
| `com.youtubeplayer` | `VideoListItem`, `VideoListConfig`, `VideoListScrollInfo`, `VideoListScrollSection`, `VideoListSectionDistribution`, `VideoListSectionJumpTarget`, `VideoItem`, `VideoPlayerConfig`, `VideoPlayerState`, `rememberVideoPlayerState`, `VideoPlayerColors`, `VideoPlayerDefaults`, `VideoPlayerCache`, `VideoThumbnailCache`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `SeekDirection`, `formatDuration`, `formatPlaybackSpeed`, `clampSeekPosition` |

## Quick Start

### 1. Video List Screen — `com.youtubeplayer.screen.VideoListScreen`

```kotlin
import com.youtubeplayer.VideoListConfig
import com.youtubeplayer.VideoListItem
import com.youtubeplayer.screen.VideoListScreen

VideoListScreen(
    items = videoListItems, // VideoListItem(id, title, subtitle, thumbnailUri = "*.jpg", previewUri = "*.mp4", durationLabel)
    onItemClick = { item -> /* Open SingleVideoPlayerScreen or MultipleVideoPlayerScreen */ },
    config = VideoListConfig(
        autoPlayPreview = true,
        previewStartDelayMs = 350L,
        enableLongPressPreview = true,
        pinHeader = false,           // Toolbar stays pinned; headerSlot scrolls with list by default
        columns = 1,                 // 1 = YouTube Home feed, 2+ = multi-column grid
        enableFastScrollbar = true,  // Draggable right-edge fast scrollbar for 25,000+ items
    ),
    previewDataSourceFactory = okHttpDataSourceFactory, // Optional auth / custom OkHttp for MP4 previews
    thumbnailContent = { item, modifier ->
        // Optional custom image loader (e.g. Coil AsyncImage); omit to use built-in LRU loader
        AsyncImage(
            model = item.thumbnailUri,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    },
    isRefreshing = isRefreshing,
    onRefresh = { viewModel.refresh() },
    isLoadingMore = isLoadingMore,
    hasMore = hasMore,
    onLoadMore = { viewModel.loadNextPage() },
    titleSlot = { Text("Home") },
    fixedMenuSlot = { /* Fixed toolbar action buttons */ },
    overflowMenuSlot = { dismiss -> /* DropdownMenuItem entries */ },
    headerSlot = { /* Search bar, filter chips, sort controls */ },
    thumbnailTopStartOverlay = { item, isPreviewPlaying -> /* Top-left badge */ },
    thumbnailTopEndOverlay = { item, isPreviewPlaying -> /* Top-right badge */ },
    thumbnailBottomStartOverlay = { item, isPreviewPlaying -> /* Bottom-left badge */ },
    thumbnailBottomEndOverlay = { item, isPreviewPlaying -> /* Bottom-right badge (defaults to durationLabel) */ },
    itemBottomSlot = { item -> /* Custom metadata row below thumbnail frame */ },
    fastScrollbarLabel = { index, _ -> "${index + 1} / ${videoListItems.size}" },
    bottomOverlaySlot = { scrollInfo ->
        // Floating video position pill (e.g. "42 of 25000")
        if (scrollInfo.currentVisibleItemIndex >= 0) {
            Text("${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}")
        }
    },
)
```

### 2. Single-Video Screen — `com.youtubeplayer.screen.SingleVideoPlayerScreen`

```kotlin
import com.youtubeplayer.screen.SingleVideoPlayerScreen

// Drop-in URL overload:
SingleVideoPlayerScreen(
    videoUrl = "https://example.com/protected/stream.mp4",
    title = "Protected Stream",
    subtitle = "Channel Name",
    thumbnailUri = "https://example.com/protected/thumb.jpg",
    dataSourceFactory = okHttpDataSourceFactory, // Optional auth / headers
    detailsContent = {
        /* Optional metadata, description, or action buttons below the title */
    },
)

// External ExoPlayer overload (for ViewModel-owned players, PiP, DRM, or custom caching):
SingleVideoPlayerScreen(
    exoPlayer = exoPlayer,
    title = "Protected Stream",
    subtitle = "Channel Name",
    thumbnailUri = "https://example.com/protected/thumb.jpg",
    playerState = playerState,
)
```

### 3. Multi-Video Playlist & Shorts Screen — `com.youtubeplayer.screen.MultipleVideoPlayerScreen`

```kotlin
import com.youtubeplayer.FullscreenOrientation
import com.youtubeplayer.screen.MultipleVideoPlayerScreen

MultipleVideoPlayerScreen(
    playlist = playlist,
    playlistTitle = "Blender Open Movies",
    fullscreenOrientation = FullscreenOrientation.UNSPECIFIED, // Follows device orientation by default
    prefetchCacheDataSourceFactory = cachedFactory, // Optional: pass when supplying your own external ExoPlayer
    thumbnailHeaders = mapOf("Authorization" to "Bearer $token"),
)
```

### 4. Standalone Gapless Shorts Feed — `com.youtubeplayer.screen.VideoShortsPager`

```kotlin
import com.youtubeplayer.VideoPlayerCache
import com.youtubeplayer.screen.VideoShortsPager

// Built-in managed players enable fast-start buffering + LRU disk pre-caching automatically.
// For external ExoPlayer instances (e.g. custom OkHttpDataSource auth), wrap your factory in 2 lines:
val cachedFactory = VideoPlayerCache.createCachedDataSourceFactory(context, okHttpDataSourceFactory)
val exoPlayer = ExoPlayer.Builder(context)
    .setLoadControl(VideoPlayerCache.createFastStartLoadControl())
    .setMediaSourceFactory(DefaultMediaSourceFactory(cachedFactory))
    .build()

VideoShortsPager(
    exoPlayer = exoPlayer,
    items = shortsItems,
    prefetchCacheDataSourceFactory = cachedFactory, // Prefetches next (+1, +2) and prev (-1) videos automatically
    onPageChanged = { page -> exoPlayer.seekTo(page, 0L) },
)
```

### 5. Core Reusable Player Component — `com.youtubeplayer.components.VideoPlayer`

```kotlin
import com.youtubeplayer.*
import com.youtubeplayer.components.VideoPlayer

val playerState = rememberVideoPlayerState(
    exoPlayer = exoPlayer,
    config = VideoPlayerConfig(
        autoHideControlsTimeoutMs = 3_000L,
        seekStepMs = 10_000L,
        enableDoubleTapSeek = true,
        enableVerticalSwipe = true,
        swipeThresholdDp = 60f,
        defaultSpeed = 1.0f,
    ),
)

VideoPlayer(
    exoPlayer = exoPlayer,
    title = "Custom Authenticated Stream",
    modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
    playerState = playerState,
    colors = VideoPlayerDefaults.colors(
        accentColor = Color(0xFFFF0000),
    ),
    currentIndex = currentIndex,
    queueSize = queue.size,
    isFullscreen = isFullscreen,
    onPrevious = { /* previous track */ },
    onNext = { /* next track */ },
    onToggleFullscreen = { target -> isFullscreen = target },
    onBack = { isFullscreen = false },
    topBarActions = {
        IconButton(onClick = { /* Cast / custom action */ }) {
            Icon(Icons.Rounded.Cast, contentDescription = "Cast", tint = Color.White)
        }
    },
    bottomBarActions = {
        Text("HD", color = Color.White, fontSize = 11.sp)
    },
    videoOverlay = {
        /* Optional custom overlay layer (toasts, watermarks, etc.) */
    },
)
```

### 6. Swipe-Down Mini-Player Container — `com.youtubeplayer.components.VideoMiniPlayerContainer`

```kotlin
import com.youtubeplayer.components.MiniPlayerMode
import com.youtubeplayer.components.VideoMiniPlayerContainer
import com.youtubeplayer.components.rememberVideoMiniPlayerState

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
- **Enable shared LRU pre-caching:** Wrap your `DataSource.Factory` (e.g., singleton `OkHttpClient` + `OkHttpDataSource.Factory`) with `VideoPlayerCache.createCachedDataSourceFactory(...)` and pass it to `prefetchCacheDataSourceFactory`.
- **Pre-load the queue once:** Call `exoPlayer.setMediaItems(queue)` + `prepare()` once and use `exoPlayer.seekTo(page, 0L)` on swipe rather than calling `setMediaItem` + `prepare()` on every swipe.
- **High-bitrate / LAN MP4s:** Increase `VideoPlayerConfig.prefetchBytesPerVideo` to `4 MB`+ for 1080p/4K files and prefer `faststart` MP4s (`moov` atom at file start).
- **Seamless video thumbnail posters:** Set `VideoItem.thumbnailUri` (with optional `thumbnailHeaders`) or pass your Coil/Glide composable via `thumbnailContent` (with `ContentScale.Fit`) — or rely on automatic frame-0 extraction (`extractVideoFrameThumbnails = true`). A `450ms` `loadingSpinnerDelayMs` keeps fast transitions spinner-free so the thumbnail comes alive seamlessly.
- **Smooth `VideoListScreen` previews:** Supply both `thumbnailUri` and lightweight faststart `previewUri` clips when available, and pass your singleton `OkHttpDataSource.Factory` via `previewDataSourceFactory` so muted previews reuse auth headers, sockets, and the shared LRU disk cache.

## Library Structure

| Module / File | Responsibility |
| --- | --- |
| `youtube-player/build.gradle.kts` | Android library module with `maven-publish` (JitPack / MavenLocal / Release AAR + sources JAR) |
| `screen/VideoListScreen.kt` | YouTube Home-style video list/grid screen with toolbar/header/bottom/corner slots, pagination, pull-to-refresh & smooth single-preview engine |
| `screen/SingleVideoPlayerScreen.kt` | Single-video player screen built on `components.VideoPlayer` with portrait header, details slot & fullscreen |
| `screen/MultipleVideoPlayerScreen.kt` | Multi-video playlist screen & gapless `VideoShortsPager` built on `components.VideoPlayer` |
| `components/VideoPlayer.kt` | Core reusable `VideoPlayer` & `VideoSurface` component (`ExoPlayer`, state, and URL overloads) |
| `components/VideoPreviewPlayer.kt` | Single-instance muted `ExoPlayer` preview controller & center-focused candidate selector for smooth scrolling |
| `components/VideoListItemCard.kt` | Reusable video card with static thumbnail, behind-grid preview window, 4 corner overlays & bottom slot |
| `components/VideoListFastScrollbar.kt` | Interactive right-edge draggable fast scrollbar with floating bubble & O(1) jumping for 25,000+ item lists |
| `components/VideoControlsOverlay.kt` | Top/center/bottom controls, conditional back arrow, `topBarActions` & `bottomBarActions` slots |
| `components/VideoSeekBar.kt` | Themed YouTube-red seek bar with scrub preview pill & 2dp mini progress strip |
| `components/VideoGestureOverlay.kt` | Single-tap toggle and configurable cumulative double-tap seek with ripple & chevrons |
| `components/VideoSettingsSheet.kt` | Material 3 `ModalBottomSheet` for Quality, Playback Speed, Captions, and Audio |
| `components/VideoFullscreenHandler.kt` | Orientation lock, immersive system bars, `BackHandler`, and fullscreen swipe animations |
| `components/VideoMiniPlayerContainer.kt` | Interactive swipe-down mini-player container with single mounted `PlayerView` |
| `VideoListModels.kt` | `VideoListItem`, `VideoListConfig` & `VideoListScrollInfo` dedicated to `VideoListScreen` |
| `VideoPlayerCache.kt` | Shared bounded LRU `SimpleCache`, fast-start `DefaultLoadControl` (`500ms`), and background neighbor prefetcher |
| `VideoThumbnailLoader.kt` | 24 MB LRU RAM thumbnail cache, `thumbnailUri` decoder, neighbor prefetcher, and automatic frame-0 extractor |
| `VideoPlayerColors.kt` | `VideoPlayerColors` & `VideoPlayerDefaults.colors(...)` theme tokens |
| `VideoPlayerModels.kt` | `VideoItem`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `VideoPlayerConfig` |
| `VideoPlayerState.kt` | `VideoPlayerState` telemetry & controls + `rememberVideoPlayerState` overloads |
| `VideoPlayerSample.kt` | Reference samples for all integration patterns |
| `src/test/.../VideoPlayerLogicTest.kt` | Unit tests for seek clamping, formatting, gestures, state transitions, prefetching, thumbnail caching, preview focus & pagination |
| `docs/CONSUMER_GUIDE.md` | Consumer integration, caching, LAN MP4 & `VideoListScreen` performance best practices |
| `docs/MIGRATION_ALPHA7_TO_ALPHA8.md` | Migration guide from `1.0.0-alpha7` to `1.0.0-alpha8` |
| `docs/ROADMAP_V2.md` | Planned V2.0 improvements roadmap |
