package com.youtubeplayer

import androidx.compose.ui.geometry.Offset
import androidx.media3.exoplayer.ExoPlayer
import com.youtubeplayer.components.DoubleTapSeekState
import com.youtubeplayer.components.computeFullscreenSwipeVisuals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class VideoPlayerLogicTest {

    private fun fakeExoPlayer(initialVolume: Float = 1f): ExoPlayer {
        var volume = initialVolume
        return Proxy.newProxyInstance(
            ExoPlayer::class.java.classLoader,
            arrayOf(ExoPlayer::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getVolume" -> volume
                "setVolume" -> {
                    volume = (args?.firstOrNull() as? Float) ?: volume
                    Unit
                }
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    Float::class.javaPrimitiveType -> 1f
                    else -> null
                }
            }
        } as ExoPlayer
    }

    @Test
    fun formatDuration_handlesZeroNegativeMinutesAndHours() {
        assertEquals("0:00", formatDuration(-5_000L))
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:09", formatDuration(9_500L))
        assertEquals("12:34", formatDuration((12 * 60 + 34) * 1_000L))
        assertEquals("1:05:09", formatDuration((3600 + 5 * 60 + 9) * 1_000L))
    }

    @Test
    fun formatPlaybackSpeed_formatsNormalAndFractionalValues() {
        assertEquals("Normal", formatPlaybackSpeed(1.0f))
        assertEquals("0.25x", formatPlaybackSpeed(0.25f))
        assertEquals("0.5x", formatPlaybackSpeed(0.5f))
        assertEquals("1.25x", formatPlaybackSpeed(1.25f))
        assertEquals("1.5x", formatPlaybackSpeed(1.5f))
        assertEquals("2x", formatPlaybackSpeed(2.0f))
    }

    @Test
    fun clampSeekPosition_clampsWithinBounds() {
        assertEquals(0L, clampSeekPosition(-10_000L, 60_000L))
        assertEquals(30_000L, clampSeekPosition(30_000L, 60_000L))
        assertEquals(60_000L, clampSeekPosition(90_000L, 60_000L))
        assertEquals(15_000L, clampSeekPosition(15_000L, 0L))
    }

    @Test
    fun doubleTapSeekState_accumulatesSameDirectionAndResetsOpposite() {
        val initial = DoubleTapSeekState()
        val first = initial.registerSeek(SeekDirection.FORWARD, 10, Offset(100f, 50f))
        assertEquals(SeekDirection.FORWARD, first.direction)
        assertEquals(10, first.accumulatedSeconds)

        val second = first.registerSeek(SeekDirection.FORWARD, 10, Offset(110f, 50f))
        assertEquals(SeekDirection.FORWARD, second.direction)
        assertEquals(20, second.accumulatedSeconds)

        val switched = second.registerSeek(SeekDirection.BACKWARD, 10, Offset(20f, 50f))
        assertEquals(SeekDirection.BACKWARD, switched.direction)
        assertEquals(10, switched.accumulatedSeconds)
    }

    @Test
    fun fullscreenSwipeVisuals_enterAndExitCurvesAndHints() {
        val resting = computeFullscreenSwipeVisuals(isFullscreen = false, enterProgress = 0f, exitProgress = 0f)
        assertEquals(1f, resting.scale, 0.001f)
        assertEquals(null, resting.hintText)

        val enterMid = computeFullscreenSwipeVisuals(isFullscreen = false, enterProgress = 0.25f, exitProgress = 0f)
        assertFalse(enterMid.isReadyToCommit)
        assertEquals("Swipe up for fullscreen", enterMid.hintText)
        assertTrue(enterMid.scale > 1f)

        val enterReady = computeFullscreenSwipeVisuals(isFullscreen = false, enterProgress = 0.6f, exitProgress = 0f)
        assertTrue(enterReady.isReadyToCommit)
        assertEquals("Release for fullscreen", enterReady.hintText)

        val exitMid = computeFullscreenSwipeVisuals(isFullscreen = true, enterProgress = 0f, exitProgress = 0.25f)
        assertFalse(exitMid.isReadyToCommit)
        assertEquals("Swipe down to exit", exitMid.hintText)
        assertTrue(exitMid.scale < 1f)

        val exitReady = computeFullscreenSwipeVisuals(isFullscreen = true, enterProgress = 0f, exitProgress = 0.6f)
        assertTrue(exitReady.isReadyToCommit)
        assertEquals("Release to exit fullscreen", exitReady.hintText)
        assertTrue(exitReady.cornerRadiusDp.value > 10f)
    }

    @Test
    fun playerState_controlMethodsUpdateTelemetryState() {
        val state = VideoPlayerState(
            exoPlayer = fakeExoPlayer(),
            config = VideoPlayerConfig(defaultSpeed = 1.25f),
        )
        assertEquals(1.25f, state.playbackSpeed, 0.001f)
        assertTrue(state.areControlsVisible)

        state.hideControls()
        assertFalse(state.areControlsVisible)
        state.toggleControls()
        assertTrue(state.areControlsVisible)

        state.setSpeed(1.75f)
        assertEquals(1.75f, state.playbackSpeed, 0.001f)

        state.toggleMute(true)
        assertTrue(state.isMuted)
        state.toggleMute(false)
        assertFalse(state.isMuted)

        val hd = VideoQualityOption(id = "1080p", label = "1080p", height = 1080)
        state.setCustomOptions(qualities = listOf(VideoQualityOption.Auto, hd), captions = null)
        state.selectQuality(hd)
        assertEquals(hd, state.currentQuality)
    }

    @Test
    fun playerState_resetsFirstFrameRenderedOnItemTransition() {
        val state = VideoPlayerState(exoPlayer = fakeExoPlayer())
        state.isFirstFrameRendered = true
        assertTrue(state.isFirstFrameRendered)

        state.markTransitionToIndex(1)
        assertEquals(1, state.currentIndex)
        assertTrue(state.awaitingMediaTransition)
        assertFalse(state.isFirstFrameRendered)

        // Premature onRenderedFirstFrame while still awaiting MediaItem switch must be ignored.
        state.onRenderedFirstFrameCallback()
        assertFalse(state.isFirstFrameRendered)

        // Once MediaItem transitions to the new item, awaitingMediaTransition clears but shutter stays up until frame 0.
        val nextItem = androidx.media3.common.MediaItem.Builder().setMediaId("next").build()
        state.onExternalMediaChanged(nextItem, androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        assertFalse(state.awaitingMediaTransition)
        assertFalse(state.isFirstFrameRendered)

        // Media3 fires onRenderedFirstFrame() even while playbackState is still STATE_BUFFERING;
        // once awaitingMediaTransition is false, the first frame must be revealed immediately.
        state.onRenderedFirstFrameCallback()
        assertTrue(state.isFirstFrameRendered)
    }

    @Test
    fun prefetchHelpers_prioritizeNextThenPreviousAndFilterAdaptiveOrLocalUris() {
        assertEquals(listOf(2, 3, 0), computePrefetchIndices(currentIndex = 1, totalCount = 5))
        assertEquals(listOf(1, 2), computePrefetchIndices(currentIndex = 0, totalCount = 5))
        assertEquals(listOf(3), computePrefetchIndices(currentIndex = 4, totalCount = 5))
        assertEquals(emptyList<Int>(), computePrefetchIndices(currentIndex = 0, totalCount = 1))

        assertTrue(isPrefetchableUri("https://cdn.example.com/video.mp4?token=abc"))
        assertTrue(isPrefetchableUri("http://192.168.1.5:9999/scene/12/stream"))
        assertFalse(isPrefetchableUri("https://cdn.example.com/master.m3u8?token=abc"))
        assertFalse(isPrefetchableUri("https://cdn.example.com/manifest.mpd"))
        assertFalse(isPrefetchableUri("file:///sdcard/video.mp4"))
        assertFalse(isPrefetchableUri("content://media/external/video/1"))
    }

    @Test
    fun thumbnailHelpers_computeDownsamplingAndCacheKeys() {
        assertEquals(1, computeInSampleSize(width = 1080, height = 720, maxDimension = 1080))
        assertEquals(2, computeInSampleSize(width = 3840, height = 2160, maxDimension = 1080))
        assertEquals(4, computeInSampleSize(width = 7680, height = 4320, maxDimension = 1080))

        val withThumb = VideoItem(
            id = "1",
            title = "A",
            mediaUri = "https://example.com/a.mp4",
            thumbnailUri = "https://example.com/a.jpg",
        )
        assertEquals("https://example.com/a.jpg", VideoThumbnailCache.cacheKey(withThumb))

        val withoutThumb = VideoItem(
            id = "2",
            title = "B",
            mediaUri = "https://example.com/b.mp4",
        )
        assertEquals("frame:https://example.com/b.mp4", VideoThumbnailCache.cacheKey(withoutThumb))

        val listItemWithStaticThumb = VideoListItem(
            id = "3",
            title = "C",
            thumbnailUri = "https://example.com/c.jpg",
            previewUri = "https://example.com/c_preview.mp4",
        )
        assertEquals("https://example.com/c.jpg", VideoThumbnailCache.cacheKey(listItemWithStaticThumb))

        val listItemPreviewOnly = VideoListItem(
            id = "4",
            title = "D",
            previewUri = "https://example.com/d_preview.mp4",
        )
        assertEquals("frame:https://example.com/d_preview.mp4", VideoThumbnailCache.cacheKey(listItemPreviewOnly))
    }

    @Test
    fun videoListPreviewSelection_prefersCenteredPreviewableItemAndSkipsStaticItems() {
        val candidates = listOf(
            com.youtubeplayer.components.PreviewCandidate(itemId = "top_clipped", hasPreview = true, topPx = -300, bottomPx = 100),
            com.youtubeplayer.components.PreviewCandidate(itemId = "center_static", hasPreview = false, topPx = 120, bottomPx = 520),
            com.youtubeplayer.components.PreviewCandidate(itemId = "center_preview", hasPreview = true, topPx = 540, bottomPx = 940),
            com.youtubeplayer.components.PreviewCandidate(itemId = "bottom_preview", hasPreview = true, topPx = 960, bottomPx = 1360),
        )
        val selected = com.youtubeplayer.components.selectFocusedPreviewItemId(
            candidates = candidates,
            viewportStartPx = 0,
            viewportEndPx = 1200,
        )
        assertEquals("center_preview", selected)

        val staticOnly = listOf(
            com.youtubeplayer.components.PreviewCandidate(itemId = "a", hasPreview = false, topPx = 0, bottomPx = 400),
        )
        assertEquals(
            null,
            com.youtubeplayer.components.selectFocusedPreviewItemId(staticOnly, viewportStartPx = 0, viewportEndPx = 1000),
        )
    }

    @Test
    fun videoListPagination_triggersAtThresholdOnlyWhenMoreAvailable() {
        assertFalse(
            com.youtubeplayer.components.shouldTriggerLoadMore(
                lastVisibleVideoIndex = 10,
                totalVideoCount = 50,
                threshold = 6,
                hasMore = true,
                isLoadingMore = false,
            ),
        )
        assertTrue(
            com.youtubeplayer.components.shouldTriggerLoadMore(
                lastVisibleVideoIndex = 44,
                totalVideoCount = 50,
                threshold = 6,
                hasMore = true,
                isLoadingMore = false,
            ),
        )
        assertFalse(
            com.youtubeplayer.components.shouldTriggerLoadMore(
                lastVisibleVideoIndex = 49,
                totalVideoCount = 50,
                threshold = 6,
                hasMore = true,
                isLoadingMore = true,
            ),
        )
        assertFalse(
            com.youtubeplayer.components.shouldTriggerLoadMore(
                lastVisibleVideoIndex = 49,
                totalVideoCount = 50,
                threshold = 6,
                hasMore = false,
                isLoadingMore = false,
            ),
        )
    }

    @Test
    fun videoPreviewController_pauseForScrollKeepsSurfaceMountedAndStopDetaches() {
        val controller = com.youtubeplayer.components.VideoPreviewController(
            exoPlayer = fakeExoPlayer(),
            ownsPlayer = false,
            mutePreview = true,
            loopPreview = true,
        )
        controller.mountedItemId = "video_1"
        controller.activeItemId = "video_1"
        controller.isFirstFrameRendered = true

        // Starting a scroll immediately hides active preview without detaching mounted surface.
        controller.pauseForScroll()
        assertEquals("video_1", controller.mountedItemId)
        assertEquals(null, controller.activeItemId)
        assertFalse(controller.isFirstFrameRendered)

        // Full stop (navigation / background) detaches surface cleanly.
        controller.stopPreview()
        assertEquals(null, controller.mountedItemId)
        assertEquals(null, controller.activeItemId)
    }

    @Test
    fun fastScrollbar_mapsFractionsAccuratelyAcross25000Items() {
        assertEquals(0f, com.youtubeplayer.components.computeScrollbarThumbFraction(0, 6, 25_000), 0.0001f)
        assertEquals(1f, com.youtubeplayer.components.computeScrollbarThumbFraction(24_994, 6, 25_000), 0.0001f)
        assertEquals(0.5f, com.youtubeplayer.components.computeScrollbarThumbFraction(12_497, 6, 25_000), 0.001f)

        assertEquals(0, com.youtubeplayer.components.computeFastScrollTargetIndex(0f, 25_000))
        assertEquals(12_500, com.youtubeplayer.components.computeFastScrollTargetIndex(0.5f, 25_000))
        assertEquals(24_999, com.youtubeplayer.components.computeFastScrollTargetIndex(1f, 25_000))
        assertEquals(0, com.youtubeplayer.components.computeFastScrollTargetIndex(-0.5f, 25_000))
        assertEquals(24_999, com.youtubeplayer.components.computeFastScrollTargetIndex(1.5f, 25_000))
    }

    @Test
    fun videoListScrollInfo_tracksFirstLastAndCenteredVisibleItemIndex() {
        val info = com.youtubeplayer.components.computeVideoListScrollInfo(
            visibleVideoIndices = listOf(10, 11, 12),
            visibleTopsPx = listOf(-250, 150, 560),
            visibleBottomsPx = listOf(140, 550, 960),
            viewportStartPx = 0,
            viewportEndPx = 900,
            totalVideoCount = 25_000,
            isScrolling = true,
        )
        assertEquals(10, info.firstVisibleItemIndex)
        assertEquals(12, info.lastVisibleItemIndex)
        assertEquals(11, info.currentVisibleItemIndex)
        assertEquals(25_000, info.totalItemCount)
        assertTrue(info.isScrolling)

        val empty = com.youtubeplayer.components.computeVideoListScrollInfo(
            visibleVideoIndices = emptyList(),
            visibleTopsPx = emptyList(),
            visibleBottomsPx = emptyList(),
            viewportStartPx = 0,
            viewportEndPx = 900,
            totalVideoCount = 0,
            isScrolling = false,
        )
        assertEquals(-1, empty.firstVisibleItemIndex)
        assertEquals(-1, empty.currentVisibleItemIndex)
        assertEquals(0, empty.totalItemCount)

        // Jumped GraphQL page window (page 361 starting at global index 18_000 of 25_000).
        val jumped = com.youtubeplayer.components.computeVideoListScrollInfo(
            visibleVideoIndices = listOf(0, 1, 2),
            visibleTopsPx = listOf(-250, 150, 560),
            visibleBottomsPx = listOf(140, 550, 960),
            viewportStartPx = 0,
            viewportEndPx = 900,
            totalVideoCount = 25_000,
            isScrolling = false,
            indexOffset = 18_000,
        )
        assertEquals(18_000, jumped.firstVisibleItemIndex)
        assertEquals(18_001, jumped.currentVisibleItemIndex)
        assertEquals(18_002, jumped.lastVisibleItemIndex)
        assertEquals(25_000, jumped.totalItemCount)
    }

    @Test
    fun videoListUpwardPagination_triggersOnlyWhenJumpedWindowNearTop() {
        assertFalse(
            com.youtubeplayer.components.shouldTriggerLoadPrevious(
                firstVisibleVideoIndex = 0,
                indexOffset = 0,
                threshold = 6,
                isLoadingPrevious = false,
            ),
        )
        assertTrue(
            com.youtubeplayer.components.shouldTriggerLoadPrevious(
                firstVisibleVideoIndex = 4,
                indexOffset = 18_000,
                threshold = 6,
                isLoadingPrevious = false,
            ),
        )
        assertFalse(
            com.youtubeplayer.components.shouldTriggerLoadPrevious(
                firstVisibleVideoIndex = 20,
                indexOffset = 18_000,
                threshold = 6,
                isLoadingPrevious = false,
            ),
        )
        assertFalse(
            com.youtubeplayer.components.shouldTriggerLoadPrevious(
                firstVisibleVideoIndex = 2,
                indexOffset = 18_000,
                threshold = 6,
                isLoadingPrevious = true,
            ),
        )
    }

    @Test
    fun collapsibleHeaderOffset_hidesOnScrollUpAndReappearsOnScrollDown() {
        val headerHeight = 160f
        // Scrolling up (deltaY < 0) collapses header cleanly down to -headerHeight.
        val halfHidden = com.youtubeplayer.screen.computeCollapsibleHeaderOffset(0f, -80f, headerHeight)
        assertEquals(-80f, halfHidden, 0.001f)
        val fullyHidden = com.youtubeplayer.screen.computeCollapsibleHeaderOffset(halfHidden, -200f, headerHeight)
        assertEquals(-160f, fullyHidden, 0.001f)

        // Scrolling down (deltaY > 0) brings header smoothly back up to 0f.
        val partialReturn = com.youtubeplayer.screen.computeCollapsibleHeaderOffset(fullyHidden, 60f, headerHeight)
        assertEquals(-100f, partialReturn, 0.001f)
        val fullyShown = com.youtubeplayer.screen.computeCollapsibleHeaderOffset(partialReturn, 200f, headerHeight)
        assertEquals(0f, fullyShown, 0.001f)
    }
}
