# YouTube-Style Jetpack Compose Video Player

A standalone, drop-in Jetpack Compose + Material 3 + Media3 (`ExoPlayer`) video player component built to mirror the mobile YouTube player experience.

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

## Features

- **Core playback & overlay**: Play / Pause / Replay / Retry pill, custom YouTube-red seek bar with buffered progress & floating scrub time preview pill, live `elapsed / total` timestamps, persistent buffering spinner, tap-to-toggle & automatic 3-second control fade-out.
- **Double-tap ±10s seek**: Left/right double-tap with curved translucent YouTube arc, expanding tap ripple, staggered animated chevrons (`<<<` / `>>>`), and cumulative rapid-tap accumulation (`10s → 20s → 30s`). Center double-tap toggles play/pause.
- **Interactive fullscreen enter/exit gestures & immersive mode**: Swipe **up** on the portrait player to lift, zoom, and enter fullscreen; swipe **down** in fullscreen to pull the video away from screen edges with rounded corners and exit back to portrait. Locks host `Activity` to sensor landscape (or configurable portrait/unspecified), hides system bars with swipe-to-reveal immersive mode, restores orientation on exit, and intercepts the system Back button.
- **Multi-video playlist screen with Shorts-style fullscreen swipe**: `YouTubePlaylistPlayerScreen` displays the 16:9 player on top and the scrollable current playlist on the bottom (with active-track highlighting, duration pills, and auto-scroll sync). Entering fullscreen transitions into a full-bleed `VerticalPager` so users can swipe **up/down** like YouTube Shorts to jump between next and previous videos seamlessly.
- **Settings bottom sheet (Material 3)**: In-sheet sub-menu navigation for **Quality** (Media3 adaptive track discovery or custom quality hooks), **Playback speed** (`0.25x` – `2x` with `Normal`), **Captions** (Media3 text tracks / sidecar WebVTT or custom caption hooks), and **Audio Mute**.
- **Playlist & Next / Previous**: Built-in Media3 playlist management (`skipToNext`, YouTube-style `skipToPrevious` restart-or-previous) plus optional `onNextClick` / `onPreviousClick` overrides.
- **Swipe-down mini-player**: Smooth interactive vertical drag from expanded 16:9 player to a docked bottom mini-player (with a single mounted `PlayerView` across expanded, dragging, mini, and fullscreen states for zero flicker), tap/swipe-up to expand, horizontal swipe or `X` to dismiss, and a 2dp YouTube-red bottom progress strip.

## Files

Drop the `com/example/youtubeplayer/` folder into your app's `src/main/java/` (or `src/main/kotlin/`) directory and adjust the package name if desired:

| File | Responsibility |
| --- | --- |
| `YouTubePlayerModels.kt` | Data classes (`YouTubeVideoItem`, `FullscreenOrientation`, `VideoQualityOption`, `CaptionTrackOption`, `YouTubePlayerConfig`) and formatting/clamping utilities |
| `YouTubePlayerState.kt` | Media3 `ExoPlayer` wrapper, lifecycle pause/resume, track discovery, progress polling, and controls auto-hide timer |
| `YouTubeSeekBar.kt` | Custom YouTube-red timeline scrubber (`YouTubeSeekBar`) and 2dp mini progress strip (`YouTubeMiniProgressBar`) |
| `YouTubeGestureOverlay.kt` | Single-tap toggle and cumulative double-tap ±10s seek with ripple & chevron animation |
| `YouTubeControlsOverlay.kt` | Top bar, center transport controls, bottom bar, timestamps, and buffering/error states |
| `YouTubeSettingsSheet.kt` | Material 3 `ModalBottomSheet` with Quality, Playback Speed, Captions, and Audio menus |
| `YouTubeFullscreenHandler.kt` | Configurable orientation lock, immersive system bars, `BackHandler`, and fullscreen swipe visual transforms |
| `YouTubeVideoPlayer.kt` | `YouTubeVideoSurface` + standalone `YouTubeVideoPlayer` composable |
| `YouTubeMiniPlayerContainer.kt` | `YouTubeMiniPlayerState` + swipe-down-to-mini-player `YouTubeMiniPlayerContainer` |
| `YouTubePlaylistPlayerScreen.kt` | Multi-video playlist screen (top player + bottom playlist) with YouTube Shorts-style `VerticalPager` in fullscreen |
| `YouTubePlayerSample.kt` | Minimal inline example, watch-screen mini-player demo, and playlist Shorts demo |

## Required Dependencies (`build.gradle.kts`)

```kotlin
dependencies {
    // Jetpack Compose + Material 3
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Media3 ExoPlayer
    val media3Version = "1.5.1" // Compatible with 1.4.x – 1.11.x
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    // Optional: add for HLS / DASH adaptive streams
    // implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    // implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
}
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

## Quick Start

### 1. Simple Inline Player

```kotlin
YouTubeVideoPlayer(
    videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
    title = "Big Buck Bunny",
    subtitle = "Blender Foundation",
    modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f),
)
```

### 2. Multi-Video Playlist Screen with Fullscreen Shorts-Style Swipe

```kotlin
YouTubePlaylistPlayerScreen(
    playlist = playlist,
    playlistTitle = "Blender Open Movies",
    fullscreenOrientation = FullscreenOrientation.LANDSCAPE, // or FullscreenOrientation.PORTRAIT
)
```

### 3. Full Swipe-Down Mini-Player + Playlist

```kotlin
val playerState = rememberYouTubePlayerState(items = playlist)
val miniPlayerState = rememberYouTubeMiniPlayerState(initialMode = MiniPlayerMode.EXPANDED)

YouTubeMiniPlayerContainer(
    playerState = playerState,
    miniPlayerState = miniPlayerState,
    backgroundContent = { /* Your home feed */ },
    expandedDetailsContent = { /* Video description & Up Next list */ },
)
```

### 4. Custom Quality / Caption Hooks

For adaptive HLS/DASH streams, Media3 automatically discovers available video qualities and subtitle tracks. To provide custom options (for example, switching CDN stream URLs externally):

```kotlin
val customQualities = listOf(
    VideoQualityOption.Auto,
    VideoQualityOption(id = "1080p", label = "1080p HD", height = 1080),
    VideoQualityOption(id = "720p", label = "720p", height = 720),
)

val playerState = rememberYouTubePlayerState(
    items = playlist,
    customQualities = customQualities,
)

YouTubeVideoPlayer(
    state = playerState,
    onQualitySelected = { quality ->
        // Switch stream URL or analytics hook
    },
    onCaptionSelected = { caption ->
        // Custom caption selection hook
    },
)
```
