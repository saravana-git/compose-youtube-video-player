# Migration Guide: `1.0.0-alpha7` → `1.0.0-alpha8`

`1.0.0-alpha8` introduces:
- Clean package organization into **Screens** (`com.youtubeplayer.screen`), **Reusable UI Components** (`com.youtubeplayer.components`), and **Core State / Models / Caching** (`com.youtubeplayer`).
- Consistent **`Video*` naming** across all files, classes, composables, and helper functions (replacing the `YouTube*` prefix while preserving the root package `com.youtubeplayer`).
- Two new screen experiences: **`VideoListScreen`** (YouTube Home-style feed/grid with static thumbnails & smooth single-instance MP4 previews) and **`SingleVideoPlayerScreen`**.

Because old `YouTube*` names were cleanly removed (no deprecated aliases), consumers upgrading from `1.0.0-alpha7` should update their imports and symbol names using the mapping below.

---

## 1. Update Your Gradle Dependency

```kotlin
dependencies {
    // Before:
    // implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha7")

    // After:
    implementation("com.github.saravana-git:compose-youtube-video-player:1.0.0-alpha8")
}
```

---

## 2. Complete Package & Symbol Mapping

### Screens (`com.youtubeplayer.screen`)

| `1.0.0-alpha7` | `1.0.0-alpha8` | Notes |
| --- | --- | --- |
| `com.youtubeplayer.YouTubePlaylistPlayerScreen` | `com.youtubeplayer.screen.MultipleVideoPlayerScreen` | Renamed; same parameters and behavior |
| `com.youtubeplayer.YouTubeShortsPager` | `com.youtubeplayer.screen.VideoShortsPager` | Moved to `screen` and renamed |
| *(New)* | `com.youtubeplayer.screen.SingleVideoPlayerScreen` | Dedicated single-video screen built on `components.VideoPlayer` |
| *(New)* | `com.youtubeplayer.screen.VideoListScreen` | YouTube Home-style video list/grid screen with smooth MP4 previews |

### Reusable Components (`com.youtubeplayer.components`)

| `1.0.0-alpha7` | `1.0.0-alpha8` | Notes |
| --- | --- | --- |
| `com.youtubeplayer.YouTubeVideoPlayer` | `com.youtubeplayer.components.VideoPlayer` | Core player component used by both player screens |
| `com.youtubeplayer.YouTubeVideoSurface` | `com.youtubeplayer.components.VideoSurface` | Low-level `PlayerView` surface wrapper |
| `com.youtubeplayer.YouTubeMiniPlayerContainer` | `com.youtubeplayer.components.VideoMiniPlayerContainer` | Moved to `components` and renamed |
| `com.youtubeplayer.YouTubeMiniPlayerState` | `com.youtubeplayer.components.VideoMiniPlayerState` | Moved to `components` and renamed |
| `com.youtubeplayer.rememberYouTubeMiniPlayerState` | `com.youtubeplayer.components.rememberVideoMiniPlayerState` | Moved to `components` and renamed |
| `com.youtubeplayer.MiniPlayerMode` | `com.youtubeplayer.components.MiniPlayerMode` | Moved to `components` |
| `com.youtubeplayer.YouTubeControlsOverlay` | `com.youtubeplayer.components.VideoControlsOverlay` | Moved to `components` and renamed |
| `com.youtubeplayer.YouTubeSeekBar` | `com.youtubeplayer.components.VideoSeekBar` | Moved to `components` and renamed |
| `com.youtubeplayer.YouTubeMiniProgressBar` | `com.youtubeplayer.components.VideoMiniProgressBar` | Moved to `components` and renamed |
| `com.youtubeplayer.YouTubeGestureOverlay` | `com.youtubeplayer.components.VideoGestureOverlay` | Moved to `components` and renamed |
| `com.youtubeplayer.YouTubeSettingsBottomSheet` | `com.youtubeplayer.components.VideoSettingsBottomSheet` | Moved to `components` and renamed |
| `com.youtubeplayer.YouTubeFullscreenEffect` | `com.youtubeplayer.components.VideoFullscreenEffect` | Moved to `components` and renamed |
| *(New)* | `com.youtubeplayer.components.VideoListItemCard` | Reusable card with 4 corner overlays & bottom slot |
| *(New)* | `com.youtubeplayer.components.VideoPreviewController` | Single-instance muted preview controller |
| *(New)* | `com.youtubeplayer.components.rememberVideoPreviewController` | Lifecycle-aware preview controller helper |

### Core Models, State, Theming & Utilities (`com.youtubeplayer`)

| `1.0.0-alpha7` | `1.0.0-alpha8` |
| --- | --- |
| `com.youtubeplayer.YouTubeVideoItem` | `com.youtubeplayer.VideoItem` |
| `com.youtubeplayer.YouTubePlayerConfig` | `com.youtubeplayer.VideoPlayerConfig` |
| `com.youtubeplayer.YouTubePlayerState` | `com.youtubeplayer.VideoPlayerState` |
| `com.youtubeplayer.rememberYouTubePlayerState` | `com.youtubeplayer.rememberVideoPlayerState` |
| `com.youtubeplayer.YouTubePlayerColors` | `com.youtubeplayer.VideoPlayerColors` |
| `com.youtubeplayer.YouTubePlayerDefaults` | `com.youtubeplayer.VideoPlayerDefaults` |
| `com.youtubeplayer.YouTubePlayerCache` | `com.youtubeplayer.VideoPlayerCache` |
| `com.youtubeplayer.YouTubeThumbnailCache` | `com.youtubeplayer.VideoThumbnailCache` |
| *(New)* | `com.youtubeplayer.VideoListItem`, `com.youtubeplayer.VideoListConfig` |

Unchanged symbols in `com.youtubeplayer`:
- `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `SeekDirection`
- `formatDuration`, `formatPlaybackSpeed`, `clampSeekPosition`

---

## 3. Before / After Code Examples

### A. Multi-Video Playlist Screen & Fast-Start Cache Setup

**Before (`1.0.0-alpha7`):**
```kotlin
import com.youtubeplayer.YouTubePlayerCache
import com.youtubeplayer.YouTubePlayerConfig
import com.youtubeplayer.YouTubePlaylistPlayerScreen
import com.youtubeplayer.YouTubeVideoItem
import com.youtubeplayer.rememberYouTubePlayerState

val cachedFactory = YouTubePlayerCache.createCachedDataSourceFactory(appContext, upstreamFactory)
val fastLoadControl = YouTubePlayerCache.createFastStartLoadControl(bufferForPlaybackMs = 250)

val items = listOf(
    YouTubeVideoItem(id = "1", title = "Clip 1", mediaUri = streamUrl, thumbnailUri = posterUrl),
)
val playerState = rememberYouTubePlayerState(
    exoPlayer = exoPlayer,
    config = YouTubePlayerConfig(bufferForPlaybackMs = 250),
)

YouTubePlaylistPlayerScreen(
    playlist = items,
    playerState = playerState,
    prefetchCacheDataSourceFactory = cachedFactory,
)
```

**After (`1.0.0-alpha8`):**
```kotlin
import com.youtubeplayer.VideoItem
import com.youtubeplayer.VideoPlayerCache
import com.youtubeplayer.VideoPlayerConfig
import com.youtubeplayer.rememberVideoPlayerState
import com.youtubeplayer.screen.MultipleVideoPlayerScreen

val cachedFactory = VideoPlayerCache.createCachedDataSourceFactory(appContext, upstreamFactory)
val fastLoadControl = VideoPlayerCache.createFastStartLoadControl(bufferForPlaybackMs = 250)

val items = listOf(
    VideoItem(id = "1", title = "Clip 1", mediaUri = streamUrl, thumbnailUri = posterUrl),
)
val playerState = rememberVideoPlayerState(
    exoPlayer = exoPlayer,
    config = VideoPlayerConfig(bufferForPlaybackMs = 250),
)

MultipleVideoPlayerScreen(
    playlist = items,
    playerState = playerState,
    prefetchCacheDataSourceFactory = cachedFactory,
)
```

### B. Embedded Player Component vs. Single-Video Screen

**Before (`1.0.0-alpha7`):**
```kotlin
import com.youtubeplayer.YouTubePlayerDefaults
import com.youtubeplayer.YouTubeVideoPlayer

YouTubeVideoPlayer(
    exoPlayer = exoPlayer,
    title = "My Video",
    playerState = playerState,
    colors = YouTubePlayerDefaults.colors(accentColor = Color(0xFFFF0000)),
    modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
)
```

**After (`1.0.0-alpha8` — embedded component):**
```kotlin
import com.youtubeplayer.VideoPlayerDefaults
import com.youtubeplayer.components.VideoPlayer

VideoPlayer(
    exoPlayer = exoPlayer,
    title = "My Video",
    playerState = playerState,
    colors = VideoPlayerDefaults.colors(accentColor = Color(0xFFFF0000)),
    modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
)
```

**Or use the new full single-video screen (`1.0.0-alpha8`):**
```kotlin
import com.youtubeplayer.screen.SingleVideoPlayerScreen

SingleVideoPlayerScreen(
    exoPlayer = exoPlayer,
    title = "My Video",
    subtitle = "Channel • 1080p",
    thumbnailUri = video.posterUrl,
    playerState = playerState,
    detailsContent = {
        /* Optional metadata, description, or action buttons below the title */
    },
)
```

### C. Standalone Shorts Pager

**Before (`1.0.0-alpha7`):**
```kotlin
import com.youtubeplayer.YouTubeShortsPager
```

**After (`1.0.0-alpha8`):**
```kotlin
import com.youtubeplayer.screen.VideoShortsPager
```

### D. Mini-Player Container

**Before (`1.0.0-alpha7`):**
```kotlin
import com.youtubeplayer.MiniPlayerMode
import com.youtubeplayer.YouTubeMiniPlayerContainer
import com.youtubeplayer.rememberYouTubeMiniPlayerState
```

**After (`1.0.0-alpha8`):**
```kotlin
import com.youtubeplayer.components.MiniPlayerMode
import com.youtubeplayer.components.VideoMiniPlayerContainer
import com.youtubeplayer.components.rememberVideoMiniPlayerState
```

---

## 4. Adopting New Features in `1.0.0-alpha8`

### YouTube Home-Style `VideoListScreen`

Replace custom home feed lists with `com.youtubeplayer.screen.VideoListScreen` to get:
- **Static thumbnails (`.jpg`) and smooth single-instance muted MP4 previews (`.mp4`)** — auto-plays after configurable `previewStartDelayMs` once scroll settles, pauses immediately during flings, and plays instantly on long-press.
- **Full slot customization:** `titleSlot`, `fixedMenuSlot`, `overflowMenuSlot`, `headerSlot` (search bar / filters, scrollable or pinned via `VideoListConfig.pinHeader`), `bottomOverlaySlot` (e.g. video count badge), 4 thumbnail corner overlays (`thumbnailTopStartOverlay`, `thumbnailTopEndOverlay`, `thumbnailBottomStartOverlay`, `thumbnailBottomEndOverlay`), and `itemBottomSlot`.
- **Large-list support:** Configurable `columns` (`1` = feed, `2+` = grid), `onLoadMore` infinite pagination, and `onRefresh` pull-to-refresh.

See [CONSUMER_GUIDE.md](CONSUMER_GUIDE.md#5-youtube-home-style-video-list-screen-videolistscreen) for full integration examples.

---

## 5. Quick Find-and-Replace Checklist

1. `com.youtubeplayer.YouTubePlaylistPlayerScreen` → `com.youtubeplayer.screen.MultipleVideoPlayerScreen` (and call sites `YouTubePlaylistPlayerScreen(` → `MultipleVideoPlayerScreen(`)
2. `com.youtubeplayer.YouTubeShortsPager` → `com.youtubeplayer.screen.VideoShortsPager` (and call sites `YouTubeShortsPager(` → `VideoShortsPager(`)
3. `com.youtubeplayer.YouTubeVideoPlayer` → `com.youtubeplayer.components.VideoPlayer` (and call sites `YouTubeVideoPlayer(` → `VideoPlayer(`)
4. `com.youtubeplayer.YouTubeVideoSurface` → `com.youtubeplayer.components.VideoSurface`
5. `YouTubeVideoItem` → `VideoItem`
6. `YouTubePlayerConfig` → `VideoPlayerConfig`
7. `YouTubePlayerState` → `VideoPlayerState`
8. `rememberYouTubePlayerState` → `rememberVideoPlayerState`
9. `YouTubePlayerColors` → `VideoPlayerColors`
10. `YouTubePlayerDefaults` → `VideoPlayerDefaults`
11. `YouTubePlayerCache` → `VideoPlayerCache`
12. `YouTubeThumbnailCache` → `VideoThumbnailCache`
13. Update any component imports (`VideoMiniPlayerContainer`, `VideoMiniPlayerState`, `rememberVideoMiniPlayerState`, `MiniPlayerMode`, `VideoControlsOverlay`, `VideoSeekBar`, `VideoMiniProgressBar`, `VideoGestureOverlay`, `VideoSettingsBottomSheet`, `VideoFullscreenEffect`) to `com.youtubeplayer.components.*`.
14. Sync Gradle and rebuild.
