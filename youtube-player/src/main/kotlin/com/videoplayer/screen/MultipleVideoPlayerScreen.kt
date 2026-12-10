package com.videoplayer.screen

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.videoplayer.FullscreenOrientation
import com.videoplayer.VideoItem
import com.videoplayer.VideoPlayerCache
import com.videoplayer.VideoPlayerCallbacks
import com.videoplayer.VideoPlayerColors
import com.videoplayer.VideoPlayerDefaults
import com.videoplayer.VideoPlayerSlots
import com.videoplayer.VideoPlayerState
import com.videoplayer.VideoThumbnailCache
import com.videoplayer.components.VideoFullscreenEffect
import com.videoplayer.components.VideoPlayer
import com.videoplayer.rememberVideoThumbnail
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Multi-video playlist player screen combining a Watch Playlist portrait view with a vertical Shorts-style fullscreen experience:
 *
 * - **Portrait mode:** Shows the 16:9 [VideoPlayer] pinned at the top and the scrollable current
 *   playlist underneath with active-item highlighting and scroll-to-current synchronization.
 * - **Fullscreen mode:** Transitions into a full-bleed [VerticalPager] ([VideoShortsPager]) backed by
 *   [VideoPlayer] so users can swipe **up** for the next video and **down** for the previous video while
 *   seeing the real thumbnail poster of the next/previous video seamlessly come alive into playback.
 *
 * Create [state] via [com.videoplayer.rememberVideoPlayerState] (optionally supplying
 * `prefetchCacheDataSourceFactory` there so this screen stays free of `@UnstableApi` opt-ins).
 */
@Composable
public fun MultipleVideoPlayerScreen(
    state: VideoPlayerState,
    modifier: Modifier = Modifier,
    items: List<VideoItem> = state.playlist,
    playlistTitle: String = "Current Playlist",
    colors: VideoPlayerColors = VideoPlayerDefaults.colors(),
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.UNSPECIFIED,
    enableFullscreenHandling: Boolean = true,
    thumbnailHeaders: Map<String, String> = emptyMap(),
    callbacks: VideoPlayerCallbacks = VideoPlayerCallbacks(),
    slots: VideoPlayerSlots = VideoPlayerSlots(),
    thumbnailContent: (@Composable (item: VideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)? = null,
    fullscreenPreviewContent: (@Composable (item: VideoItem, index: Int, total: Int, modifier: Modifier) -> Unit)? = null,
    itemSurfaceOverride: (@Composable (item: VideoItem, modifier: Modifier) -> Unit)? = null,
) {
    val resolvedItems = items.ifEmpty { state.playlist }

    if (enableFullscreenHandling) {
        VideoFullscreenEffect(
            isFullscreen = state.isFullscreen,
            onExitFullscreen = { state.exitFullscreen() },
            orientation = fullscreenOrientation,
        )
    }

    if (resolvedItems.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "No videos in playlist",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    if (state.isFullscreen) {
        VideoShortsPager(
            state = state,
            modifier = modifier,
            items = resolvedItems,
            colors = colors,
            thumbnailHeaders = thumbnailHeaders,
            onExitFullscreen = { state.exitFullscreen() },
            callbacks = callbacks,
            slots = slots,
            thumbnailContent = thumbnailContent,
            fullscreenPreviewContent = fullscreenPreviewContent,
            itemSurfaceOverride = itemSurfaceOverride,
        )
    } else {
        PortraitPlaylistLayout(
            items = resolvedItems,
            playlistTitle = playlistTitle,
            playerState = state,
            colors = colors,
            thumbnailHeaders = thumbnailHeaders,
            modifier = modifier,
            callbacks = callbacks,
            slots = slots,
            thumbnailContent = thumbnailContent,
            itemSurfaceOverride = itemSurfaceOverride,
        )
    }
}

/**
 * Standalone Video Player Shorts / gapless queue vertical swipe feed backed by [VideoPlayerState].
 *
 * Displays the real thumbnail poster of each adjacent video (via [thumbnailContent],
 * [VideoItem.thumbnailUri], or automatic frame-0 extraction) and delays the loading spinner
 * by [com.videoplayer.VideoPlayerConfig.loadingSpinnerDelayMs] so short decode transitions feel seamless.
 */
@Composable
public fun VideoShortsPager(
    state: VideoPlayerState,
    modifier: Modifier = Modifier,
    items: List<VideoItem> = state.playlist,
    colors: VideoPlayerColors = VideoPlayerDefaults.colors(),
    thumbnailHeaders: Map<String, String> = emptyMap(),
    onPageChanged: ((Int) -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
    callbacks: VideoPlayerCallbacks = VideoPlayerCallbacks(),
    slots: VideoPlayerSlots = VideoPlayerSlots(),
    thumbnailContent: (@Composable (item: VideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)? = null,
    fullscreenPreviewContent: (@Composable (item: VideoItem, index: Int, total: Int, modifier: Modifier) -> Unit)? = null,
    itemSurfaceOverride: (@Composable (item: VideoItem, modifier: Modifier) -> Unit)? = null,
) {
    val resolvedItems = items.ifEmpty { state.playlist }
    if (resolvedItems.isEmpty()) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeInitialPage = state.currentIndex.coerceIn(0, resolvedItems.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitialPage,
        pageCount = { resolvedItems.size },
    )
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    fun commitPageSwitch(targetIndex: Int) {
        if (targetIndex in resolvedItems.indices && targetIndex != state.currentIndex) {
            if (onPageChanged != null) {
                state.markTransitionToIndex(targetIndex)
                onPageChanged(targetIndex)
            } else {
                state.playItemAt(targetIndex)
            }
        }
    }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress && state.areControlsVisible) {
            state.hideControls()
        }
    }

    // Commit immediately on finger-up using targetPage so seeking & decoding overlap with the fling.
    LaunchedEffect(pagerState, resolvedItems.size, isDragged) {
        if (!isDragged) {
            snapshotFlow { pagerState.targetPage }
                .distinctUntilChanged()
                .collect { targetPage ->
                    commitPageSwitch(targetPage)
                }
        }
    }

    // Fallback sync on settledPage for programmatic or edge-case settles.
    LaunchedEffect(pagerState, resolvedItems.size) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledPage ->
                commitPageSwitch(settledPage)
            }
    }

    LaunchedEffect(state.currentIndex, resolvedItems.size) {
        val target = state.currentIndex.coerceIn(0, resolvedItems.lastIndex)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(target)
        }
    }

    // Background prefetch of adjacent video bytes when state supplies a CacheDataSource.Factory.
    PrefetchPlaylistNeighborsEffect(state = state, items = resolvedItems)

    // Background prefetch of adjacent video thumbnails into RAM so the next video's poster is
    // already visible before the user even starts swiping.
    LaunchedEffect(
        resolvedItems,
        state.currentIndex,
        thumbnailHeaders,
        state.config.extractVideoFrameThumbnails,
        thumbnailContent == null && fullscreenPreviewContent == null,
    ) {
        if (thumbnailContent != null || fullscreenPreviewContent != null || itemSurfaceOverride != null) {
            return@LaunchedEffect
        }
        VideoThumbnailCache.prefetchNeighborThumbnails(
            context = context.applicationContext,
            items = resolvedItems,
            currentIndex = state.currentIndex,
            headers = thumbnailHeaders,
            extractVideoFrameFallback = state.config.extractVideoFrameThumbnails,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = resolvedItems[page]
            val isActivePlayerPage = page == state.currentIndex && !state.awaitingMediaTransition

            if (isActivePlayerPage) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val effectiveSlots = if (itemSurfaceOverride != null) {
                        slots.copy(videoSurfaceOverride = { mod -> itemSurfaceOverride(item, mod) })
                    } else {
                        slots
                    }
                    VideoPlayer(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        title = item.title,
                        subtitle = item.subtitle,
                        colors = colors,
                        currentIndex = page,
                        queueSize = resolvedItems.size,
                        isFullscreen = true,
                        enableFullscreenHandling = false,
                        enableGestures = true,
                        enableSwipeFullscreen = false,
                        showControlsOverlay = !pagerState.isScrollInProgress,
                        callbacks = callbacks.copy(
                            onPrevious = if (page > 0) {
                                { scope.launch { pagerState.animateScrollToPage(page - 1) } }
                            } else {
                                null
                            },
                            onNext = if (page < resolvedItems.lastIndex) {
                                { scope.launch { pagerState.animateScrollToPage(page + 1) } }
                            } else {
                                null
                            },
                            onToggleFullscreen = {
                                onExitFullscreen?.invoke() ?: state.exitFullscreen()
                            },
                            onBack = onExitFullscreen ?: { state.exitFullscreen() },
                        ),
                        slots = effectiveSlots,
                    )

                    // Seamless Video Player thumbnail poster covering the surface until frame 0
                    // renders — with NO spinner for the first `loadingSpinnerDelayMs` (450ms) so
                    // fast switches simply bring the thumbnail to life without feeling laggy.
                    AnimatedVisibility(
                        visible = effectiveSlots.videoSurfaceOverride == null && !state.isFirstFrameRendered,
                        enter = EnterTransition.None,
                        exit = fadeOut(tween(120)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        FullscreenShortsPosterCover(
                            item = item,
                            index = page,
                            total = resolvedItems.size,
                            isNext = true,
                            isLoading = true,
                            spinnerDelayMs = state.config.loadingSpinnerDelayMs,
                            thumbnailHeaders = thumbnailHeaders,
                            extractVideoFrameFallback = state.config.extractVideoFrameThumbnails,
                            thumbnailContent = thumbnailContent,
                            fullscreenPreviewContent = fullscreenPreviewContent,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                FullscreenShortsPosterCover(
                    item = item,
                    index = page,
                    total = resolvedItems.size,
                    isNext = page > state.currentIndex,
                    isLoading = page == state.currentIndex && state.awaitingMediaTransition,
                    spinnerDelayMs = state.config.loadingSpinnerDelayMs,
                    thumbnailHeaders = thumbnailHeaders,
                    extractVideoFrameFallback = state.config.extractVideoFrameThumbnails,
                    thumbnailContent = thumbnailContent,
                    fullscreenPreviewContent = fullscreenPreviewContent,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val showIndicator = resolvedItems.size > 1 && (state.areControlsVisible || pagerState.isScrollInProgress)
        AnimatedVisibility(
            visible = showIndicator,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp),
        ) {
            ShortsVerticalPageIndicator(
                currentIndex = pagerState.currentPage,
                totalCount = resolvedItems.size,
                accentColor = colors.accentColor,
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PrefetchPlaylistNeighborsEffect(
    state: VideoPlayerState,
    items: List<VideoItem>,
) {
    LaunchedEffect(
        state.prefetchCacheDataSourceFactory,
        items,
        state.currentIndex,
        state.config.enablePreCaching,
        state.config.prefetchBytesPerVideo,
    ) {
        val factory = state.prefetchCacheDataSourceFactory ?: return@LaunchedEffect
        if (!state.config.enablePreCaching || items.size <= 1) return@LaunchedEffect
        delay(200L)
        VideoPlayerCache.prefetchPlaylistNeighbors(
            items = items,
            currentIndex = state.currentIndex,
            cacheDataSourceFactory = factory,
            prefetchBytesPerVideo = state.config.prefetchBytesPerVideo,
        )
    }
}

@Composable
private fun FullscreenShortsPosterCover(
    item: VideoItem,
    index: Int,
    total: Int,
    isNext: Boolean,
    isLoading: Boolean,
    spinnerDelayMs: Long,
    thumbnailHeaders: Map<String, String>,
    extractVideoFrameFallback: Boolean,
    thumbnailContent: (@Composable (item: VideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)?,
    fullscreenPreviewContent: (@Composable (item: VideoItem, index: Int, total: Int, modifier: Modifier) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Only show a subtle spinner if decoding genuinely stalls beyond spinnerDelayMs (default 450ms).
    var showDelayedSpinner by remember(isLoading, item.id) { mutableStateOf(false) }
    LaunchedEffect(isLoading, item.id, spinnerDelayMs) {
        if (isLoading) {
            showDelayedSpinner = false
            if (spinnerDelayMs > 0L) delay(spinnerDelayMs)
            showDelayedSpinner = true
        } else {
            showDelayedSpinner = false
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when {
            fullscreenPreviewContent != null -> {
                fullscreenPreviewContent(item, index, total, Modifier.fillMaxSize())
            }

            thumbnailContent != null -> {
                thumbnailContent(item, isLoading, Modifier.fillMaxSize())
            }

            else -> {
                val loadedBitmap = rememberVideoThumbnail(
                    item = item,
                    headers = thumbnailHeaders,
                    extractVideoFrameFallback = extractVideoFrameFallback,
                )
                if (loadedBitmap != null) {
                    Image(
                        bitmap = loadedBitmap,
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    DefaultFullscreenShortsFallbackCard(
                        item = item,
                        index = index,
                        total = total,
                        isNext = isNext,
                        isLoading = isLoading,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Subtle delayed loading spinner only when playback actually takes longer than spinnerDelayMs.
        AnimatedVisibility(
            visible = showDelayedSpinner,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(100)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    color = Color.White,
                    strokeWidth = 2.6.dp,
                )
            }
        }
    }
}

@Composable
private fun PortraitPlaylistLayout(
    items: List<VideoItem>,
    playlistTitle: String,
    playerState: VideoPlayerState,
    colors: VideoPlayerColors,
    thumbnailHeaders: Map<String, String>,
    modifier: Modifier = Modifier,
    callbacks: VideoPlayerCallbacks = VideoPlayerCallbacks(),
    slots: VideoPlayerSlots = VideoPlayerSlots(),
    thumbnailContent: (@Composable (item: VideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)? = null,
    itemSurfaceOverride: (@Composable (item: VideoItem, modifier: Modifier) -> Unit)? = null,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = playerState.currentIndex.coerceIn(0, items.lastIndex),
    )

    LaunchedEffect(playerState.currentIndex, items.size) {
        val target = playerState.currentIndex.coerceIn(0, items.lastIndex)
        listState.animateScrollToItem(target)
    }

    val currentItem = items.getOrElse(playerState.currentIndex) { items.first() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        val posterSlot: @Composable (Modifier) -> Unit = slots.posterContent ?: { posterModifier ->
            if (thumbnailContent != null) {
                thumbnailContent(currentItem, true, posterModifier.background(Color.Black))
            } else {
                val bmp = rememberVideoThumbnail(
                    item = currentItem,
                    headers = thumbnailHeaders,
                    extractVideoFrameFallback = playerState.config.extractVideoFrameThumbnails,
                )
                Box(modifier = posterModifier.background(Color.Black)) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = currentItem.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        val effectiveSlots = slots.copy(
            posterContent = posterSlot,
            videoSurfaceOverride = itemSurfaceOverride?.let { override ->
                { mod -> override(currentItem, mod) }
            } ?: slots.videoSurfaceOverride,
        )

        VideoPlayer(
            state = playerState,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            title = currentItem.title,
            subtitle = currentItem.subtitle,
            colors = colors,
            enableFullscreenHandling = false,
            enableSwipeFullscreen = playerState.config.enableVerticalSwipe,
            callbacks = callbacks,
            slots = effectiveSlots,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = currentItem.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (currentItem.subtitle.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = currentItem.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = playlistTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "${playerState.currentIndex + 1} / ${items.size}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(vertical = 6.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { index, item -> "${item.id}_$index" },
            ) { index, item ->
                val isCurrent = index == playerState.currentIndex
                PlaylistVideoRow(
                    index = index,
                    item = item,
                    isCurrent = isCurrent,
                    accentColor = colors.accentColor,
                    thumbnailHeaders = thumbnailHeaders,
                    extractVideoFrameFallback = playerState.config.extractVideoFrameThumbnails,
                    onClick = { playerState.playItemAt(index) },
                    thumbnailContent = thumbnailContent,
                )
            }
        }
    }
}

@Composable
private fun PlaylistVideoRow(
    index: Int,
    item: VideoItem,
    isCurrent: Boolean,
    accentColor: Color,
    thumbnailHeaders: Map<String, String>,
    extractVideoFrameFallback: Boolean,
    onClick: () -> Unit,
    thumbnailContent: (@Composable (item: VideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)? = null,
) {
    val rowBackground = if (isCurrent) {
        accentColor.copy(alpha = 0.12f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Now playing",
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text(
                    text = "${index + 1}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .width(124.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp)),
        ) {
            if (thumbnailContent != null) {
                thumbnailContent(item, isCurrent, Modifier.fillMaxSize())
            } else {
                val bmp = rememberVideoThumbnail(
                    item = item,
                    headers = thumbnailHeaders,
                    extractVideoFrameFallback = extractVideoFrameFallback,
                )
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    DefaultPlaylistThumbnail(
                        index = index,
                        isCurrent = isCurrent,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (item.durationLabel.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.82f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = item.durationLabel,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DefaultPlaylistThumbnail(
    index: Int,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = when (index % 4) {
        0 -> listOf(Color(0xFF1E3C72), Color(0xFF2A5298))
        1 -> listOf(Color(0xFF232526), Color(0xFF414345))
        2 -> listOf(Color(0xFF4B134F), Color(0xFFC94B4B))
        else -> listOf(Color(0xFF134E5E), Color(0xFF71B280))
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(palette)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (isCurrent) 0.95f else 0.55f),
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun DefaultFullscreenShortsFallbackCard(
    item: VideoItem,
    index: Int,
    total: Int,
    isNext: Boolean,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    val gradient = when (index % 4) {
        0 -> listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364))
        1 -> listOf(Color(0xFF141E30), Color(0xFF243B55), Color(0xFF0F172A))
        2 -> listOf(Color(0xFF3A1C71), Color(0xFFD76D77), Color(0xFF1A0B2E))
        else -> listOf(Color(0xFF134E5E), Color(0xFF2C3E50), Color(0xFF0B132B))
    }

    Box(
        modifier = modifier
            .background(Brush.verticalGradient(gradient))
            .padding(24.dp),
    ) {
        if (!isLoading) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter),
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.55f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isNext) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isNext) "Up Next • ${index + 1} / $total" else "Previous • ${index + 1} / $total",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.subtitle,
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ShortsVerticalPageIndicator(
    currentIndex: Int,
    totalCount: Int,
    accentColor: Color,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.48f))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.25f),
            modifier = Modifier.size(14.dp),
        )

        val visibleDots = totalCount.coerceAtMost(7)
        val activeDot = if (totalCount <= 7) {
            currentIndex
        } else {
            ((currentIndex.toFloat() / (totalCount - 1)) * (visibleDots - 1)).toInt()
        }

        for (dot in 0 until visibleDots) {
            val isSelected = dot == activeDot
            Box(
                modifier = Modifier
                    .size(width = 5.dp, height = if (isSelected) 14.dp else 5.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accentColor else Color.White.copy(alpha = 0.45f)),
            )
        }

        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = if (currentIndex < totalCount - 1) Color.White else Color.White.copy(alpha = 0.25f),
            modifier = Modifier.size(14.dp),
        )
    }
}
