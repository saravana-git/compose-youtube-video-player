# Migration Guide: `1.0.0-alpha7` → `1.0.0-alpha8`

`1.0.0-alpha8` introduces a cleaner separation between **Screens** (`com.youtubeplayer.screen`), **Reusable UI Components** (`com.youtubeplayer.components`), and **Core State / Models / Caching** (`com.youtubeplayer`), and adds the new YouTube Home-style `VideoListScreen` and `SingleVideoPlayerScreen`.

Because old screen and component names were cleanly removed (no deprecated aliases), consumers upgrading from `1.0.0-alpha7` should update their imports and renamed composables using the mapping below.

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

### Renamed & Moved Screens (`com.youtubeplayer.screen`)

| `1.0.0-alpha7` | `1.0.0-alpha8` | Notes |
| --- | --- | --- |
| `com.youtubeplayer.YouTubePlaylistPlayerScreen` | `com.youtubeplayer.screen.MultipleVideoPlayerScreen` | Renamed; same parameters and behavior |
| `com.youtubeplayer.YouTubeShortsPager` | `com.youtubeplayer.screen.YouTubeShortsPager` | Moved to `screen` package |
| *(New)* | `com.youtubeplayer.screen.SingleVideoPlayerScreen` | Dedicated single-video screen built on `components.VideoPlayer` |
| *(New)* | `com.youtubeplayer.screen.VideoListScreen` | YouTube Home-style video list/grid screen with smooth MP4 previews |

### Renamed & Moved Components (`com.youtubeplayer.components`)

| `1.0.0-alpha7` | `1.0.0-alpha8` | Notes |
| --- | --- | --- |
| `com.youtubeplayer.YouTubeVideoPlayer` | `com.youtubeplayer.components.VideoPlayer` | Renamed core player component (used by both screens) |
| `com.youtubeplayer.YouTubeVideoSurface` | `com.youtubeplayer.components.VideoSurface` | Renamed low-level `PlayerView` surface wrapper |
| `com.youtubeplayer.YouTubeMiniPlayerContainer` | `com.youtubeplayer.components.YouTubeMiniPlayerContainer` | Moved to `components` package |
| `com.youtubeplayer.YouTubeMiniPlayerState` | `com.youtubeplayer.components.YouTubeMiniPlayerState` | Moved to `components` package |
| `com.youtubeplayer.MiniPlayerMode` | `com.youtubeplayer.components.MiniPlayerMode` | Moved to `components` package |
| `com.youtubeplayer.rememberYouTubeMiniPlayerState` | `com.youtubeplayer.components.rememberYouTubeMiniPlayerState` | Moved to `components` package |
| `com.youtubeplayer.YouTubeControlsOverlay` | `com.youtubeplayer.components.YouTubeControlsOverlay` | Moved to `components` package |
| `com.youtubeplayer.YouTubeSeekBar` | `com.youtubeplayer.components.YouTubeSeekBar` | Moved to `components` package |
| `com.youtubeplayer.YouTubeMiniProgressBar` | `com.youtubeplayer.components.YouTubeMiniProgressBar` | Moved to `components` package |
| `com.youtubeplayer.YouTubeGestureOverlay` | `com.youtubeplayer.components.YouTubeGestureOverlay` | Moved to `components` package |
| `com.youtubeplayer.YouTubeSettingsBottomSheet` | `com.youtubeplayer.components.YouTubeSettingsBottomSheet` | Moved to `components` package |
| `com.youtubeplayer.YouTubeFullscreenEffect` | `com.youtubeplayer.components.YouTubeFullscreenEffect` | Moved to `components` package |
| *(New)* | `com.youtubeplayer.components.VideoListItemCard` | Reusable card with 4 corner overlays & bottom slot |
| *(New)* | `com.youtubeplayer.components.VideoPreviewController` | Single-instance muted preview controller |
| *(New)* | `com.youtubeplayer.components.rememberVideoPreviewController` | Lifecycle-aware preview controller helper |

### Unchanged Root APIs (`com.youtubeplayer`)

No import or name changes are required for core models, state, theme, or caching utilities:

- `YouTubeVideoItem`, `YouTubePlayerConfig`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `SeekDirection`
- `YouTubePlayerState`, `rememberYouTubePlayerState`
- `YouTubePlayerColors`, `YouTubePlayerDefaults`
- `YouTubePlayerCache`, `YouTubeThumbnailCache`
- `formatDuration`, `formatPlaybackSpeed`, `clampSeekPosition`
- *(New in root)* `VideoListItem`, `VideoListConfig`

---

## 3. Before / After Code Examples

### A. Multi-Video Playlist Screen

**Before (`1.0.0-alpha7`):**
```kotlin
import com.youtubeplayer.YouTubePlaylistPlayerScreen

YouTubePlaylistPlayerScreen(
    playlist = playlistItems,
    playerState = playerState,
    prefetchCacheDataSourceFactory = cachedFactory,
    thumbnailContent = { item, _, modifier ->
        AsyncImage(
            model = item.thumbnailUri,
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            modifier = modifier.background(Color.Black),
        )
    },
)
```

**After (`1.0.0-alpha8`):**
```kotlin
import com.youtubeplayer.screen.MultipleVideoPlayerScreen

MultipleVideoPlayerScreen(
    playlist = playlistItems,
    playerState = playerState,
    prefetchCacheDataSourceFactory = cachedFactory,
    thumbnailContent = { item, _, modifier ->
        AsyncImage(
            model = item.thumbnailUri,
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            modifier = modifier.background(Color.Black),
        )
    },
)
```

### B. Standalone Player Component vs. Single-Video Screen

If you embed the player inline inside your own custom layout, switch `YouTubeVideoPlayer` to `components.VideoPlayer`:

**Before (`1.0.0-alpha7`):**
```kotlin
import com.youtubeplayer.YouTubeVideoPlayer

YouTubeVideoPlayer(
    exoPlayer = exoPlayer,
    title = "My Video",
    playerState = playerState,
    modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
)
```

**After (`1.0.0-alpha8` — embedded component):**
```kotlin
import com.youtubeplayer.components.VideoPlayer

VideoPlayer(
    exoPlayer = exoPlayer,
    title = "My Video",
    playerState = playerState,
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
import com.youtubeplayer.screen.YouTubeShortsPager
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
import com.youtubeplayer.components.YouTubeMiniPlayerContainer
import com.youtubeplayer.components.rememberYouTubeMiniPlayerState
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

1. Replace `com.youtubeplayer.YouTubePlaylistPlayerScreen` → `com.youtubeplayer.screen.MultipleVideoPlayerScreen`
2. Replace `YouTubePlaylistPlayerScreen(` → `MultipleVideoPlayerScreen(`
3. Replace `com.youtubeplayer.YouTubeVideoPlayer` → `com.youtubeplayer.components.VideoPlayer`
4. Replace `YouTubeVideoPlayer(` → `VideoPlayer(` (or migrate full-page single video screens to `SingleVideoPlayerScreen(`)
5. Replace `com.youtubeplayer.YouTubeVideoSurface` → `com.youtubeplayer.components.VideoSurface`
6. Replace `com.youtubeplayer.YouTubeShortsPager` → `com.youtubeplayer.screen.YouTubeShortsPager`
7. Update any direct imports of `YouTubeMiniPlayerContainer`, `YouTubeMiniPlayerState`, `MiniPlayerMode`, `rememberYouTubeMiniPlayerState`, `YouTubeControlsOverlay`, `YouTubeSeekBar`, `YouTubeMiniProgressBar`, `YouTubeGestureOverlay`, `YouTubeSettingsBottomSheet`, or `YouTubeFullscreenEffect` from `com.youtubeplayer.*` → `com.youtubeplayer.components.*`
8. Sync Gradle and rebuild.
