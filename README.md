# Compose YouTube Video Player (`com.youtubeplayer`)

[![JitPack](https://jitpack.io/v/saravana-git/compose-youtube-video-player.svg)](https://jitpack.io/#saravana-git/compose-youtube-video-player)

A publishable Jetpack Compose + Material 3 + Media3 (`ExoPlayer`) Android library built to mirror the mobile YouTube media player — designed for **inversion of control** with external `ExoPlayer` injection, composable slot APIs, customizable theming, gesture configuration, and gapless YouTube Shorts / playlist queues.

## Screenshots

### Multi-Video Playlist Screen & Fullscreen YouTube Shorts-Style Swipe

| Playlist Screen (Top Player + Bottom Playlist) | Fullscreen Shorts-Style Vertical Swipe (Next / Previous) |
| :---: | :---: |
| <img src="docs/screenshots/player_playlist_screen.png" alt="Playlist Screen with Top Player and Bottom Playlist" width="260" /> | <img src="docs/screenshots/player_fullscreen_shorts_swipe.gif" alt="Fullscreen YouTube Shorts-Style Vertical Swipe" width="460" /> |

### Swipe-Up Enter Fullscreen & Swipe-Down Exit Fullscreen Animations

| Swipe Up to Enter Fullscreen | Swipe Down to Exit Fullscreen |
| :---: | :---: |
| <img src="docs/screenshots/player_swipe_enter_fullscreen.gif" alt="Swipe Up to Enter Fullscreen" width="260" /> | <img src="docs/screenshots/player_swipe_exit_fullscreen.gif" alt="Swipe Down to Exit Fullscreen" width="460" /> |

### Swipe-Down Minimize & Swipe-Up Expand Mini-Player Animation

<p align="center">
  <img src="docs/screenshots/player_swipe_transition.gif" alt="Swipe Down to Mini-Player and Swipe Up to Expand Animation" width="280" />
</p>

### Player States

| Expanded Player & Controls | Double-Tap Seek (±10s) | Settings Bottom Sheet | Docked Mini-Player |
| :---: | :---: | :---: | :---: |
| ![Expanded Player](docs/screenshots/player_expanded.png) | ![Double-Tap Seek](docs/screenshots/player_double_tap_seek.png) | ![Settings Bottom Sheet](docs/screenshots/player_settings_sheet.png) | ![Docked Mini-Player](docs/screenshots/player_mini.png) |

**Landscape Fullscreen:**

![Fullscreen Landscape Player](docs/screenshots/player_fullscreen.png)

## Installation

### Via JitPack

- **JitPack Package Page:** [jitpack.io/#saravana-git/compose-youtube-video-player](https://jitpack.io/#saravana-git/compose-youtube-video-player/1.0.0-alpha7)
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
    implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha7")
}
```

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

## Documentation

- **[Consumer Integration & Performance Guide](docs/CONSUMER_GUIDE.md)** — Fast-start `ExoPlayer` setup, LAN MP4 checklist, seamless thumbnail posters, `VideoListScreen` preview tips, and package/API quick reference.
- **[Migration Guide: `1.0.0-alpha7` → `1.0.0-alpha8`](docs/MIGRATION_ALPHA7_TO_ALPHA8.md)** — Complete symbol/package mapping, before/after snippets, and upgrade checklist.

## Features

- **Three Ready-to-Use Screen Experiences (`com.youtubeplayer.screen`)**:
  - `VideoListScreen`: YouTube Home-style video feed & configurable grid with static thumbnails (`.jpg`) + smooth single-instance muted MP4 previews (auto-play on scroll settle + instant long-press), pinned toolbar (`titleSlot`, `fixedMenuSlot`, `overflowMenuSlot`), scrollable/pinnable `headerSlot`, 4 thumbnail corner overlays, `itemBottomSlot`, floating `bottomOverlaySlot`, pull-to-refresh, and infinite pagination.
  - `SingleVideoPlayerScreen`: Dedicated single-video watch screen built on `components.VideoPlayer` with seamless thumbnail poster shutter, portrait title/subtitle header, optional `detailsContent` slot, and fullscreen handling.
  - `MultipleVideoPlayerScreen` & `YouTubeShortsPager`: Multi-video portrait playlist + full-bleed vertical Shorts swipe built on `components.VideoPlayer` with background neighbor pre-caching, real video thumbnail posters, and `450ms` delayed loading spinner.
- **Modular Reusable Components (`com.youtubeplayer.components`)**: `VideoPlayer`, `VideoSurface`, `VideoListItemCard`, `VideoPreviewController`, `YouTubeMiniPlayerContainer`, `YouTubeControlsOverlay`, `YouTubeSeekBar`, `YouTubeGestureOverlay`, `YouTubeSettingsBottomSheet`, and `YouTubeFullscreenEffect`.
- **Inversion of Control (`exoPlayer: ExoPlayer`)**: Supply your own Media3 `ExoPlayer` (custom `OkHttpDataSource.Factory` auth headers, DRM, FFmpeg/AV1 codecs, PiP, MediaSession) — the library never destroys externally owned players.
- **Composable Slot APIs**: Inject custom UI via `topBarActions`, `bottomBarActions`, `videoOverlay`, `posterContent`, and `VideoListScreen` toolbar/header/corner/bottom slots.
- **Reactive Telemetry & Controls (`YouTubePlayerState`)**: Exposes `isPlaying`, `isBuffering`, `isEnded`, `currentPositionMs`, `durationMs`, `bufferedPositionMs`, `playbackSpeed`, `isMuted`, `areControlsVisible`, `currentQuality`, `availableQualities`, plus `seekTo`, `seekBy`, `setSpeed`, `toggleMute`, `selectQuality`, `showControls`, `hideControls`, and `toggleControls`.
- **Configurable Theming (`YouTubePlayerColors`) & Gestures (`YouTubePlayerConfig`)**: Brand colors via `YouTubePlayerDefaults.colors(...)` and tune `seekStepMs`, `enableDoubleTapSeek`, `enableVerticalSwipe`, `swipeThresholdDp`, `loadingSpinnerDelayMs`, and `autoHideControlsTimeoutMs`.

## Quick Start

### 1. Core Component — `com.youtubeplayer.components.VideoPlayer` (External `ExoPlayer`, Slots & Theming)

```kotlin
import com.youtubeplayer.*
import com.youtubeplayer.components.VideoPlayer

val playerState = rememberYouTubePlayerState(
    exoPlayer = exoPlayer,
    config = YouTubePlayerConfig(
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
    colors = YouTubePlayerDefaults.colors(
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

### 2. Single-Video Screen Experience — `com.youtubeplayer.screen.SingleVideoPlayerScreen`

```kotlin
import com.youtubeplayer.screen.SingleVideoPlayerScreen

SingleVideoPlayerScreen(
    videoUrl = "https://example.com/protected/stream.m3u8",
    title = "Protected Stream",
    subtitle = "Channel Name",
    thumbnailUri = "https://example.com/protected/thumb.jpg",
    dataSourceFactory = okHttpDataSourceFactory, // Optional auth / headers
)
```

### 3. Multi-Video Playlist & Shorts Screen Experience — `com.youtubeplayer.screen.MultipleVideoPlayerScreen`

```kotlin
import com.youtubeplayer.screen.MultipleVideoPlayerScreen

MultipleVideoPlayerScreen(
    playlist = playlist,
    playlistTitle = "Blender Open Movies",
    fullscreenOrientation = FullscreenOrientation.UNSPECIFIED, // Follows device orientation by default
    prefetchCacheDataSourceFactory = cachedFactory, // Optional: pass when supplying your own external ExoPlayer
)
```

### 4. Standalone Gapless Shorts Feed — `com.youtubeplayer.screen.YouTubeShortsPager`

```kotlin
import com.youtubeplayer.screen.YouTubeShortsPager

// Built-in managed players enable fast-start buffering + LRU disk pre-caching automatically.
// For external ExoPlayer instances (e.g. custom OkHttpDataSource auth), wrap your factory in 2 lines:
val cachedFactory = YouTubePlayerCache.createCachedDataSourceFactory(context, okHttpDataSourceFactory)
val exoPlayer = ExoPlayer.Builder(context)
    .setLoadControl(YouTubePlayerCache.createFastStartLoadControl())
    .setMediaSourceFactory(DefaultMediaSourceFactory(cachedFactory))
    .build()

YouTubeShortsPager(
    exoPlayer = exoPlayer,
    items = shortsItems,
    prefetchCacheDataSourceFactory = cachedFactory, // Prefetches next (+1, +2) and prev (-1) videos automatically
    onPageChanged = { page -> exoPlayer.seekTo(page, 0L) },
)
```

### 5. YouTube Home-Style Video List Screen — `com.youtubeplayer.screen.VideoListScreen`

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
        pinHeader = false, // Toolbar stays pinned; headerSlot scrolls with list by default
        columns = 1,       // 1 = YouTube Home feed, 2+ = multi-column grid
    ),
    previewDataSourceFactory = okHttpDataSourceFactory, // Optional auth / custom OkHttp for MP4 previews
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
    bottomOverlaySlot = { /* Floating video count pill / action bar */ },
)
```

## Consumer Performance Checklist

For the best swipe and startup experience (especially with external `ExoPlayer` instances or local-network MP4 servers), see the full **[Consumer Integration & Performance Guide](docs/CONSUMER_GUIDE.md)**:

- **Wire fast-start `LoadControl`:** Use `YouTubePlayerCache.createFastStartLoadControl(bufferForPlaybackMs = 250)` for LAN MP4s (or `500ms` for WAN) instead of Media3's `2500ms` default.
- **Enable shared LRU pre-caching:** Wrap your `DataSource.Factory` (e.g., singleton `OkHttpClient` + `OkHttpDataSource.Factory`) with `YouTubePlayerCache.createCachedDataSourceFactory(...)` and pass it to `prefetchCacheDataSourceFactory`.
- **Pre-load the queue once:** Call `exoPlayer.setMediaItems(queue)` + `prepare()` once and use `exoPlayer.seekTo(page, 0L)` on swipe rather than calling `setMediaItem` + `prepare()` on every swipe.
- **High-bitrate / LAN MP4s:** Increase `YouTubePlayerConfig.prefetchBytesPerVideo` to `4 MB`+ for 1080p/4K files and prefer `faststart` MP4s (`moov` atom at file start).
- **Seamless video thumbnail posters:** Set `YouTubeVideoItem.thumbnailUri` (with optional `thumbnailHeaders`) or pass your Coil/Glide composable via `thumbnailContent` (with `ContentScale.Fit`) — or rely on automatic frame-0 extraction (`extractVideoFrameThumbnails = true`). A `450ms` `loadingSpinnerDelayMs` keeps fast transitions spinner-free so the thumbnail comes alive seamlessly.

## Library Structure

| Module / File | Responsibility |
| --- | --- |
| `youtube-player/build.gradle.kts` | Android library module with `maven-publish` (JitPack / MavenLocal / Release AAR + sources JAR) |
| `screen/VideoListScreen.kt` | YouTube Home-style video list/grid screen with toolbar/header/bottom/corner slots, pagination, pull-to-refresh & smooth single-preview engine |
| `screen/SingleVideoPlayerScreen.kt` | Single-video player screen built on `components.VideoPlayer` with portrait header, details slot & fullscreen |
| `screen/MultipleVideoPlayerScreen.kt` | Multi-video playlist screen & gapless `YouTubeShortsPager` built on `components.VideoPlayer` |
| `components/VideoPlayer.kt` | Core reusable `VideoPlayer` & `VideoSurface` component (`ExoPlayer`, state, and URL overloads) |
| `components/VideoPreviewPlayer.kt` | Single-instance muted `ExoPlayer` preview controller & center-focused candidate selector for smooth scrolling |
| `components/VideoListItemCard.kt` | Reusable video card with static thumbnail, zero-flicker preview crossfade, 4 corner overlays & bottom slot |
| `components/YouTubeControlsOverlay.kt` | Top/center/bottom controls, conditional back arrow, `topBarActions` & `bottomBarActions` slots |
| `components/YouTubeSeekBar.kt` | Themed YouTube-red seek bar with scrub preview pill & 2dp mini progress strip |
| `components/YouTubeGestureOverlay.kt` | Single-tap toggle and configurable cumulative double-tap seek with ripple & chevrons |
| `components/YouTubeSettingsSheet.kt` | Material 3 `ModalBottomSheet` for Quality, Playback Speed, Captions, and Audio |
| `components/YouTubeFullscreenHandler.kt` | Orientation lock, immersive system bars, `BackHandler`, and fullscreen swipe animations |
| `components/YouTubeMiniPlayerContainer.kt` | Interactive swipe-down mini-player container with single mounted `PlayerView` |
| `VideoListModels.kt` | `VideoListItem` & `VideoListConfig` dedicated to `VideoListScreen` |
| `YouTubePlayerCache.kt` | Shared bounded LRU `SimpleCache`, fast-start `DefaultLoadControl` (`500ms`), and background neighbor prefetcher |
| `YouTubeThumbnailLoader.kt` | 24 MB LRU RAM thumbnail cache, `thumbnailUri` decoder, neighbor prefetcher, and automatic frame-0 extractor |
| `YouTubePlayerColors.kt` | `YouTubePlayerColors` & `YouTubePlayerDefaults.colors(...)` theme tokens |
| `YouTubePlayerModels.kt` | `YouTubeVideoItem`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `YouTubePlayerConfig` |
| `YouTubePlayerState.kt` | `YouTubePlayerState` telemetry & controls + `rememberYouTubePlayerState` overloads |
| `YouTubePlayerSample.kt` | Reference samples for all integration patterns |
