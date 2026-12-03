package com.example.youtubeplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Multi-video playlist player screen mimicking YouTube's Watch Playlist + YouTube Shorts fullscreen experience:
 *
 * - **Portrait mode:** Shows the 16:9 [YouTubeVideoPlayer] pinned at the top (with controls, double-tap ±10s seek,
 *   settings sheet, and swipe-up-to-enter-fullscreen) and the scrollable current playlist underneath with automatic
 *   active-item highlighting and scroll-to-current sync.
 * - **Fullscreen mode:** Transitions into a full-bleed [VerticalPager] so the user can swipe **up** for the next
 *   video and **down** for the previous video just like YouTube Shorts, with seamless synchronization back to the
 *   playlist and ExoPlayer.
 */
@Composable
fun YouTubePlaylistPlayerScreen(
    playlist: List<YouTubeVideoItem>,
    modifier: Modifier = Modifier,
    playlistTitle: String = "Current Playlist",
    initialIndex: Int = 0,
    playerState: YouTubePlayerState = rememberYouTubePlayerState(
        items = playlist,
        initialIndex = initialIndex,
    ),
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.LANDSCAPE,
    enableFullscreenHandling: Boolean = true,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    thumbnailContent: (@Composable (item: YouTubeVideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)? = null,
    fullscreenPreviewContent: (@Composable (item: YouTubeVideoItem, index: Int, total: Int, modifier: Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
) {
    val items = playerState.playlist.ifEmpty { playlist }

    if (enableFullscreenHandling) {
        YouTubeFullscreenEffect(
            isFullscreen = playerState.isFullscreen,
            onExitFullscreen = { playerState.exitFullscreen() },
            orientation = fullscreenOrientation,
        )
    }

    if (items.isEmpty()) {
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

    if (playerState.isFullscreen) {
        YouTubeFullscreenShortsPager(
            items = items,
            playerState = playerState,
            modifier = modifier,
            onQualitySelected = onQualitySelected,
            onCaptionSelected = onCaptionSelected,
            fullscreenPreviewContent = fullscreenPreviewContent,
            videoSurfaceOverride = videoSurfaceOverride,
        )
    } else {
        YouTubePortraitPlaylistLayout(
            items = items,
            playlistTitle = playlistTitle,
            playerState = playerState,
            modifier = modifier,
            onQualitySelected = onQualitySelected,
            onCaptionSelected = onCaptionSelected,
            thumbnailContent = thumbnailContent,
            videoSurfaceOverride = videoSurfaceOverride,
        )
    }
}

@Composable
private fun YouTubePortraitPlaylistLayout(
    items: List<YouTubeVideoItem>,
    playlistTitle: String,
    playerState: YouTubePlayerState,
    modifier: Modifier = Modifier,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    thumbnailContent: (@Composable (item: YouTubeVideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = playerState.currentIndex.coerceIn(0, items.lastIndex),
    )

    // Keep the playlist scrolled to the currently playing video (e.g., after swiping in fullscreen).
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
        // Top: 16:9 Video Player (supports swipe-up to enter fullscreen + all YouTube controls)
        YouTubeVideoPlayer(
            state = playerState,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            enableFullscreenHandling = false,
            enableSwipeFullscreen = playerState.config.enableSwipeFullscreenGesture,
            onQualitySelected = onQualitySelected,
            onCaptionSelected = onCaptionSelected,
            videoSurfaceOverride = videoSurfaceOverride?.let { override ->
                { mod -> override(currentItem, mod) }
            },
        )

        // Active video details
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

        // Playlist header strip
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

            // Subtle badge hinting at Shorts-style vertical swipe in fullscreen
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

        // Bottom: Scrollable playlist items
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
                    accentColor = playerState.config.accentColor,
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
    item: YouTubeVideoItem,
    isCurrent: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    thumbnailContent: (@Composable (item: YouTubeVideoItem, isCurrent: Boolean, modifier: Modifier) -> Unit)? = null,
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
        // Track number or active red play indicator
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

        // 16:9 Thumbnail with optional duration pill
        Box(
            modifier = Modifier
                .width(124.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp)),
        ) {
            if (thumbnailContent != null) {
                thumbnailContent(item, isCurrent, Modifier.fillMaxSize())
            } else {
                DefaultPlaylistThumbnail(
                    index = index,
                    isCurrent = isCurrent,
                    modifier = Modifier.fillMaxSize(),
                )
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

/**
 * Fullscreen YouTube Shorts-style vertical pager:
 * - Swipe UP to play the next video in the playlist
 * - Swipe DOWN to play the previous video in the playlist
 * - Mounts a single live [YouTubeVideoPlayer] surface on the active page while rendering lightweight
 *   full-bleed preview cards on adjacent pages during drags to avoid ExoPlayer surface contention.
 */
@Composable
internal fun YouTubeFullscreenShortsPager(
    items: List<YouTubeVideoItem>,
    playerState: YouTubePlayerState,
    modifier: Modifier = Modifier,
    initialPageOffsetFraction: Float = 0f,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    fullscreenPreviewContent: (@Composable (item: YouTubeVideoItem, index: Int, total: Int, modifier: Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val safeInitialPage = playerState.currentIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitialPage,
        initialPageOffsetFraction = initialPageOffsetFraction,
        pageCount = { items.size },
    )

    // Hide controls while actively swiping vertically between videos, just like YouTube Shorts.
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress && playerState.isControlsVisible) {
            playerState.hideControls()
        }
    }

    // Sync Shorts vertical swipe -> ExoPlayer playlist index once the page settles.
    LaunchedEffect(pagerState, items.size) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledPage ->
                if (settledPage in items.indices && settledPage != playerState.currentIndex) {
                    playerState.playItemAt(settledPage)
                }
            }
    }

    // Sync external playlist changes (Next/Prev buttons or auto-advance) -> VerticalPager position.
    LaunchedEffect(playerState.currentIndex, items.size) {
        val target = playerState.currentIndex.coerceIn(0, items.lastIndex)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(target)
        }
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
            val item = items[page]
            val isCurrentPage = page == pagerState.currentPage

            if (isCurrentPage) {
                YouTubeVideoPlayer(
                    state = playerState,
                    modifier = Modifier.fillMaxSize(),
                    showCollapseButton = true,
                    onCollapseClick = { playerState.exitFullscreen() },
                    onNextClick = if (page < items.lastIndex) {
                        {
                            scope.launch { pagerState.animateScrollToPage(page + 1) }
                        }
                    } else {
                        null
                    },
                    onPreviousClick = if (page > 0) {
                        {
                            scope.launch { pagerState.animateScrollToPage(page - 1) }
                        }
                    } else {
                        null
                    },
                    onQualitySelected = onQualitySelected,
                    onCaptionSelected = onCaptionSelected,
                    enableFullscreenHandling = false,
                    enableGestures = true,
                    // Vertical drags in fullscreen playlist mode are owned by VerticalPager for Shorts-style swiping.
                    enableSwipeFullscreen = false,
                    showControlsOverlay = !pagerState.isScrollInProgress,
                    videoSurfaceOverride = videoSurfaceOverride?.let { override ->
                        { mod -> override(item, mod) }
                    },
                )
            } else {
                // Incoming / outgoing adjacent page preview during vertical swipe
                if (fullscreenPreviewContent != null) {
                    fullscreenPreviewContent(item, page, items.size, Modifier.fillMaxSize())
                } else {
                    DefaultFullscreenShortsPreviewPage(
                        item = item,
                        index = page,
                        total = items.size,
                        isNext = page > pagerState.currentPage,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Shorts-style vertical page indicator on the right edge (visible when controls show or while swiping)
        val showIndicator = items.size > 1 && (playerState.isControlsVisible || pagerState.isScrollInProgress)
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
                totalCount = items.size,
                accentColor = playerState.config.accentColor,
            )
        }
    }
}

@Composable
private fun DefaultFullscreenShortsPreviewPage(
    item: YouTubeVideoItem,
    index: Int,
    total: Int,
    isNext: Boolean,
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

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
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
