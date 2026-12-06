# Consumer Integration & Performance Best Practices Guide

This guide explains how host Android apps (such as LAN media browsers, authenticated streaming apps, or playlist/Shorts feeds) should configure `ExoPlayer`, caching, networking, and Compose integration to get **instant (< 300ms), zero-flicker video playback and swiping** with `compose-youtube-video-player`.

---

## 1. Fast-Start `ExoPlayer` Setup (External `ExoPlayer` Injection)

When your app builds and owns its own `ExoPlayer` instance, the library intentionally does not mutate its `LoadControl` or `DataSource.Factory` after creation. To eliminate Media3's default 2.5-second startup delay and enable background pre-caching of adjacent playlist videos, wire `YouTubePlayerCache` when building your `ExoPlayer`:

```kotlin
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.youtubeplayer.YouTubePlayerCache
import com.youtubeplayer.YouTubePlayerConfig
import com.youtubeplayer.rememberYouTubePlayerState
import com.youtubeplayer.screen.MultipleVideoPlayerScreen
import com.youtubeplayer.screen.SingleVideoPlayerScreen
import com.youtubeplayer.screen.YouTubeShortsPager
import okhttp3.OkHttpClient

// 1. Reuse a SINGLETON OkHttpClient so HTTP Keep-Alive reuses open TCP sockets to your server
val okHttpClient: OkHttpClient = /* your app's shared OkHttpClient (with auth interceptors if needed) */
val upstreamFactory = OkHttpDataSource.Factory(okHttpClient)

// 2. Wrap upstream with the shared 150 MB LRU SimpleCache
val cachedFactory = YouTubePlayerCache.createCachedDataSourceFactory(
    context = appContext,
    upstreamFactory = upstreamFactory,
)

// 3. Configure fast-start LoadControl:
//    - 250ms for fast local-network (LAN) MP4 servers
//    - 500ms (default) for internet / cellular streams
val fastLoadControl = YouTubePlayerCache.createFastStartLoadControl(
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

### Pass `prefetchCacheDataSourceFactory` into Playlist / Shorts Screens

When using an external `ExoPlayer`, pass `cachedFactory` into `MultipleVideoPlayerScreen` or `YouTubeShortsPager` so the library automatically prefetches the next (`+1`, `+2`) and previous (`-1`) videos in the background while the user watches the current video:

```kotlin
val config = YouTubePlayerConfig(
    enablePreCaching = true,
    // 2 MB default; bump to 4 MB for high-bitrate 1080p/4K LAN MP4 files
    prefetchBytesPerVideo = 4L * 1024L * 1024L,
    bufferForPlaybackMs = 250,
)

val playerState = rememberYouTubePlayerState(
    exoPlayer = exoPlayer,
    config = config,
)

MultipleVideoPlayerScreen(
    playlist = playlistItems,
    playerState = playerState,
    prefetchCacheDataSourceFactory = cachedFactory,
)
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

YouTube feels instantaneous on swipe because the incoming page already displays the **real video thumbnail** (matching the video's aspect ratio) and hides any spinner unless decoding actually stalls. The library now supports three ways to show real posters with automatic neighbor prefetching into RAM (`YouTubeThumbnailCache`, 24 MB LRU):

1. **Supply `thumbnailUri` on `YouTubeVideoItem` (easiest):**
   ```kotlin
   YouTubeVideoItem(
       id = video.id,
       title = video.title,
       mediaUri = video.streamUrl,
       thumbnailUri = video.posterUrl, // HTTP/HTTPS, content://, or file://
   )
   ```
   If your LAN server requires auth headers for thumbnails, pass `thumbnailHeaders = mapOf("Authorization" to "Bearer ...")` to `SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, or `YouTubeShortsPager`.

2. **Supply your own image loader (`thumbnailContent` — recommended if you already use Coil / Glide):**
   ```kotlin
   MultipleVideoPlayerScreen(
       playlist = playlistItems,
       playerState = playerState,
       prefetchCacheDataSourceFactory = cachedFactory,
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
   - If neither `thumbnailContent` nor `thumbnailUri` is provided, the library automatically extracts frame 0 via `MediaMetadataRetriever` for neighboring items (`+1`, `+2`, `-1`) in the background (toggleable via `YouTubePlayerConfig(extractVideoFrameThumbnails = true)`).
   - **Delayed loading spinner:** `YouTubePlayerConfig.loadingSpinnerDelayMs` defaults to `450L` ms, so fast switches never flash a loading indicator over the thumbnail. A subtle spinner appears only if buffering exceeds `450ms`.

---

## 5. Activity Manifest & Orientation Configuration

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

## 6. DRM, Slots & Theming Tips

- **Widevine / DRM Protected Streams:** `YouTubePlayerConfig.useTextureView` defaults to `true` for flicker-free `VerticalPager` swipes and rounded-corner exit animations. For DRM streams requiring a secure hardware surface, set `YouTubePlayerConfig(useTextureView = false)`.
- **Custom Action Slots:** Use `topBarActions` (Cast, favorite, share icons next to CC & Settings), `bottomBarActions` (resolution/HDR badges), and `videoOverlay` (watermarks, toasts) instead of wrapping the player in overlapping `Box` gestures that might steal taps or swipes.
- **Brand Theming:** Pass `YouTubePlayerDefaults.colors(accentColor = ...)` to match your app's brand palette across the seek bar, mini-player strip, CC underline, and fullscreen swipe pills.

---

## 7. Quick Troubleshooting Table

| Symptom | Likely Cause | Fix |
| --- | --- | --- |
| 2–3s delay after swiping when using external `ExoPlayer` | Default Media3 `LoadControl` (`2500ms`) + no disk prefetch | Wire `createFastStartLoadControl(250..500)` + `createCachedDataSourceFactory` + `prefetchCacheDataSourceFactory` |
| Delay only on specific MP4 files on LAN | MP4 `moov` atom is at end of file, or high bitrate (>15 Mbps) | Bump `prefetchBytesPerVideo` to `4 MB`+; remux with `-movflags +faststart` if possible |
| Swiping feels jarring / static placeholder flashes | Missing video poster or instant spinner | Populate `YouTubeVideoItem.thumbnailUri` or pass `thumbnailContent` (Coil/Glide) with `ContentScale.Fit`; tune `loadingSpinnerDelayMs` (default `450ms`) |
| Video restarts from 0:00 when rotating phone | Missing `configChanges` in `AndroidManifest.xml` | Add `android:configChanges="orientation\|screenSize\|screenLayout\|smallestScreenSize"` |
| Black video with audio on DRM stream | `TextureView` cannot render secure DRM surfaces | Set `YouTubePlayerConfig(useTextureView = false)` |
| Player stops on background / PiP | `manageLifecycle = true` or internal player disposed | Own `ExoPlayer` in a `ViewModel` and use `rememberYouTubePlayerState(exoPlayer = exoPlayer)` (`manageLifecycle = false` by default) |
