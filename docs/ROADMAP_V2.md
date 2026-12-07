# V2.0 Roadmap & Planned Improvements

This document tracks post-`1.0.0` enhancements prioritized for **V2.0** while we focus on polishing and stabilizing **V1.0**.

---

## `VideoListScreen` (Large GraphQL Catalogs)

1. **Anchor-Preserving Prepend Compensation (`onLoadPrevious`)**
   - Automatically preserve the user's current top card anchor and pixel scroll offset when `onLoadPrevious()` prepends items to a jumped GraphQL page window (`indexOffset` decreases), preventing upward viewport jumps.
2. **Skeleton / Shimmer Loading State (`isLoading` & `loadingContent`)**
   - Provide built-in 16:9 shimmer skeleton cards matching `config.columns` during initial GraphQL loads and fast-scroll page jumps (`onJumpToIndex`) instead of showing the empty state.
3. **Watched Progress Bar on List Thumbnails (`VideoListItem.watchedFraction`)**
   - Render a classic YouTube-style 3dp red watched progress strip along the bottom edge of partially watched video thumbnails (with live progress updates during inline preview playback).
4. **Inline Preview Mute Toggle & Quick Scroll-to-Top**
   - Expose an inline mute/unmute toggle on `VideoPreviewController` (speaker icon in thumbnail corner) and optional toolbar-tap / floating "Back to top" affordance for jumping back to `#1` from deep in a 25,000+ item catalog.

---

## Video Players (`SingleVideoPlayerScreen`, `MultipleVideoPlayerScreen`, `components.VideoPlayer`)

5. **YouTube-Style Long-Press `2x` Speed Boost**
   - Press and hold anywhere on the player surface to temporarily play at `2x` with a top `"2x »"` pill, snapping back to the prior playback speed on release (`VideoPlayerConfig.enableLongPressSpeedBoost`).
6. **Picture-in-Picture (PiP) Mode & Resume Position**
   - Add `isInPictureInPictureMode: Boolean` on `VideoPlayer` to automatically hide controls/overlays while in PiP, plus `initialPositionMs` on `VideoItem` for resuming partially watched videos.

---

## Performance, Documentation & Release Polish

7. **Baseline Profiles & Rendered `VideoListScreen` Screenshots**
   - Ship an AndroidX Baseline Profile to eliminate cold-start / first-scroll JIT compilation jank in release consumer builds.
   - Add rendered `VideoListScreen` screenshots (feed, 2-column grid, and fast scrollbar drag) to `README.md`.
