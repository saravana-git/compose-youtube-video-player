package com.youtubeplayer.screen

import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.youtubeplayer.VideoListConfig
import com.youtubeplayer.VideoListItem
import com.youtubeplayer.components.PreviewCandidate
import com.youtubeplayer.components.VideoListItemCard
import com.youtubeplayer.components.VideoPreviewController
import com.youtubeplayer.components.VideoSurface
import com.youtubeplayer.components.VideoThumbnailCornerOverlays
import com.youtubeplayer.components.rememberVideoPreviewController
import com.youtubeplayer.components.selectFocusedPreviewItemId
import com.youtubeplayer.components.shouldTriggerLoadMore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

private const val KEY_HEADER_SLOT = "__video_list_header_slot__"
private const val KEY_LOADING_MORE_FOOTER = "__video_list_loading_more_footer__"
private const val CONTENT_TYPE_HEADER = "header"
private const val CONTENT_TYPE_VIDEO = "video"
private const val CONTENT_TYPE_FOOTER = "footer"

/**
 * YouTube Home-style video list / grid screen engineered for silky 60/120fps scrolling even across
 * large catalogs where every item has a video preview:
 *
 * - **Zero `AndroidView`s inside `LazyVerticalGrid`:** Every row in the list is 100% pure Compose,
 *   while **one single persistent `TextureView` ([VideoSurface])** is hoisted in the screen overlay
 *   (created lazily on the first settled preview and never torn down mid-fling), completely
 *   eliminating Media3 `clearVideoSurface()` main-thread stalls and XML/SurfaceTexture churn.
 * - **Pinned Toolbar:** [titleSlot], optional [navigationIcon], [fixedMenuSlot] action buttons, and
 *   [overflowMenuSlot] (renders a 3-dot overflow button opening a Material 3 [DropdownMenu]).
 * - **Header Slot:** [headerSlot] directly below the toolbar (scrolls with the list by default, or
 *   stays pinned when [VideoListConfig.pinHeader] is `true`).
 * - **Auto-Play & Long-Press Preview:** Plays a single muted looping preview after
 *   [VideoListConfig.previewStartDelayMs] once scroll settles, snaps back to the static thumbnail
 *   in 0ms on scroll-start, and supports instant preview on long-press.
 * - **Large-List Ready:** Configurable [VideoListConfig.columns], infinite pagination ([onLoadMore],
 *   [isLoadingMore], [hasMore]), and pull-to-refresh ([isRefreshing], [onRefresh]).
 * - **Rich Slots:** Four thumbnail corner overlays, [itemBottomSlot], optional custom
 *   [thumbnailContent] (e.g. Coil/Glide), and floating [bottomOverlaySlot].
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoListScreen(
    items: List<VideoListItem>,
    onItemClick: (VideoListItem) -> Unit,
    modifier: Modifier = Modifier,
    config: VideoListConfig = VideoListConfig(),
    gridState: LazyGridState = rememberLazyGridState(),
    previewExoPlayer: ExoPlayer? = null,
    previewDataSourceFactory: DataSource.Factory? = null,
    previewController: VideoPreviewController = rememberVideoPreviewController(
        config = config,
        externalExoPlayer = previewExoPlayer,
        dataSourceFactory = previewDataSourceFactory,
    ),
    thumbnailHeaders: Map<String, String> = emptyMap(),
    onItemLongClick: ((VideoListItem) -> Unit)? = null,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = false,
    onLoadMore: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    titleSlot: @Composable () -> Unit = {
        Text(
            text = "Videos",
            style = MaterialTheme.typography.titleLarge,
        )
    },
    fixedMenuSlot: (@Composable RowScope.() -> Unit)? = null,
    overflowMenuSlot: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
    headerSlot: (@Composable () -> Unit)? = null,
    bottomOverlaySlot: (@Composable BoxScope.() -> Unit)? = null,
    emptyContent: (@Composable () -> Unit)? = null,
    thumbnailContent: (@Composable (item: VideoListItem, modifier: Modifier) -> Unit)? = null,
    thumbnailTopStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    thumbnailTopEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    thumbnailBottomStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    thumbnailBottomEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    itemBottomSlot: (@Composable (item: VideoListItem) -> Unit)? = null,
    contentPadding: PaddingValues? = null,
    itemSpacing: Dp? = null,
    thumbnailCornerRadius: Dp? = null,
) {
    val columns = config.columns.coerceAtLeast(1)
    val resolvedItemSpacing = itemSpacing ?: if (columns > 1) 12.dp else 8.dp
    val resolvedCornerRadius = thumbnailCornerRadius ?: if (columns > 1) 10.dp else 0.dp
    val resolvedContentPadding = contentPadding ?: PaddingValues(
        start = if (columns > 1) 12.dp else 0.dp,
        end = if (columns > 1) 12.dp else 0.dp,
        top = if (columns > 1 && (config.pinHeader || headerSlot == null)) 12.dp else 0.dp,
        bottom = if (bottomOverlaySlot != null) 84.dp else 16.dp,
    )

    val itemsById = remember(items) { items.associateBy { it.id } }
    val indexById = remember(items) { items.withIndex().associate { (index, item) -> item.id to index } }
    val latestItemsById by rememberUpdatedState(itemsById)

    // Tracks a card explicitly triggered via long-press so it overrides auto-focus until scroll.
    var manualPreviewItemId by remember { mutableStateOf<String?>(null) }
    var isOverflowMenuExpanded by remember { mutableStateOf(false) }

    // Container root origin (non-reactive ref so placement updates trigger zero recompositions)
    // + active card's thumbnail bounds relative to the list viewport Box.
    val containerRootOffsetRef = remember { object { var value = Offset.Zero } }
    var activeThumbnailBounds by remember { mutableStateOf<IntRect?>(null) }
    var confirmedBoundsSession by remember { mutableStateOf<Pair<String, Int>?>(null) }

    // Clear manual preview if the item is removed/filtered out (e.g. via search header).
    LaunchedEffect(itemsById, manualPreviewItemId) {
        val currentManual = manualPreviewItemId
        if (currentManual != null && currentManual !in itemsById) {
            manualPreviewItemId = null
            previewController.pauseForScroll()
        }
    }

    // Pause previews while pull-to-refresh is active so refresh requests have full bandwidth.
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            manualPreviewItemId = null
            previewController.pauseForScroll()
        }
    }

    // 1. Pause preview immediately when the user starts scrolling so flinging stays 60/120fps.
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) {
                    manualPreviewItemId = null
                    previewController.pauseForScroll()
                }
            }
    }

    // 2. Auto-play the single most-visible previewable item after scroll settles + configurable delay.
    //    Uses latestItemsById so appending pagination pages never restarts or interrupts playback.
    LaunchedEffect(
        gridState,
        config.autoPlayPreview,
        config.previewStartDelayMs,
        manualPreviewItemId,
    ) {
        if (manualPreviewItemId != null) return@LaunchedEffect
        if (!config.autoPlayPreview) {
            previewController.pauseForScroll()
            return@LaunchedEffect
        }

        snapshotFlow {
            val map = latestItemsById
            if (gridState.isScrollInProgress || map.isEmpty()) {
                null
            } else {
                val layoutInfo = gridState.layoutInfo
                val candidates = layoutInfo.visibleItemsInfo.mapNotNull { info ->
                    val item = map[info.key] ?: return@mapNotNull null
                    PreviewCandidate(
                        itemId = item.id,
                        hasPreview = !item.previewUri.isNullOrBlank(),
                        topPx = info.offset.y,
                        bottomPx = info.offset.y + info.size.height,
                    )
                }
                selectFocusedPreviewItemId(
                    candidates = candidates,
                    viewportStartPx = layoutInfo.viewportStartOffset,
                    viewportEndPx = layoutInfo.viewportEndOffset,
                )
            }
        }
            .distinctUntilChanged()
            .collectLatest { candidateId ->
                if (manualPreviewItemId != null) return@collectLatest
                if (candidateId == null) {
                    previewController.pauseForScroll()
                } else {
                    val previewUri = latestItemsById[candidateId]?.previewUri
                    if (!previewUri.isNullOrBlank()) {
                        if (config.previewStartDelayMs > 0L) {
                            delay(config.previewStartDelayMs)
                        }
                        if (!gridState.isScrollInProgress && manualPreviewItemId == null) {
                            previewController.playPreview(candidateId, previewUri)
                        }
                    }
                }
            }
    }

    // 3. Infinite scroll pagination trigger (zero-allocation backward scan over visible items).
    LaunchedEffect(gridState, items.size, hasMore, isLoadingMore, config.paginationThreshold, onLoadMore) {
        val loadMore = onLoadMore ?: return@LaunchedEffect
        if (!hasMore || isLoadingMore || items.isEmpty()) return@LaunchedEffect

        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            var lastVisibleVideoIdx = -1
            for (i in visible.lastIndex downTo 0) {
                val idx = indexById[visible[i].key]
                if (idx != null) {
                    lastVisibleVideoIdx = idx
                    break
                }
            }
            shouldTriggerLoadMore(
                lastVisibleVideoIndex = lastVisibleVideoIdx,
                totalVideoCount = items.size,
                threshold = config.paginationThreshold,
                hasMore = hasMore,
                isLoadingMore = isLoadingMore,
            )
        }
            .distinctUntilChanged()
            .collect { trigger ->
                if (trigger) loadMore()
            }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = titleSlot,
                navigationIcon = { navigationIcon?.invoke() },
                actions = {
                    fixedMenuSlot?.invoke(this)
                    if (overflowMenuSlot != null) {
                        Box {
                            IconButton(onClick = { isOverflowMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options",
                                )
                            }
                            DropdownMenu(
                                expanded = isOverflowMenuExpanded,
                                onDismissRequest = { isOverflowMenuExpanded = false },
                            ) {
                                overflowMenuSlot { isOverflowMenuExpanded = false }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Optional pinned header directly below the pinned toolbar.
            if (config.pinHeader && headerSlot != null) {
                headerSlot()
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            containerRootOffsetRef.value = coords.positionInRoot()
                        }
                    },
            ) {
                val listContent: @Composable () -> Unit = {
                    if (items.isEmpty() && !isRefreshing) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (!config.pinHeader && headerSlot != null) {
                                headerSlot()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (emptyContent != null) {
                                    emptyContent()
                                } else {
                                    Text(
                                        text = "No videos found",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = resolvedContentPadding,
                            verticalArrangement = Arrangement.spacedBy(resolvedItemSpacing),
                            horizontalArrangement = Arrangement.spacedBy(resolvedItemSpacing),
                        ) {
                            if (!config.pinHeader && headerSlot != null) {
                                item(
                                    key = KEY_HEADER_SLOT,
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = CONTENT_TYPE_HEADER,
                                ) {
                                    headerSlot()
                                }
                            }

                            items(
                                items = items,
                                key = { item -> item.id },
                                contentType = { CONTENT_TYPE_VIDEO },
                            ) { item ->
                                // Zero AndroidViews inside LazyVerticalGrid: embedPreviewSurface = false.
                                // Only the single active card reports its thumbnail bounds for the
                                // hoisted persistent VideoSurface overlay.
                                VideoListItemCard(
                                    item = item,
                                    onClick = {
                                        manualPreviewItemId = null
                                        previewController.stopPreview()
                                        onItemClick(item)
                                    },
                                    onLongClick = if (config.enableLongPressPreview || onItemLongClick != null) {
                                        {
                                            if (config.enableLongPressPreview && !item.previewUri.isNullOrBlank()) {
                                                manualPreviewItemId = item.id
                                                previewController.playPreview(item.id, item.previewUri)
                                            }
                                            onItemLongClick?.invoke(item)
                                        }
                                    } else {
                                        null
                                    },
                                    previewController = previewController,
                                    embedPreviewSurface = false,
                                    onActiveThumbnailBoundsChanged = { coords ->
                                        val pos = coords.positionInRoot()
                                        val origin = containerRootOffsetRef.value
                                        val left = (pos.x - origin.x).roundToInt()
                                        val top = (pos.y - origin.y).roundToInt()
                                        val rect = IntRect(
                                            left = left,
                                            top = top,
                                            right = left + coords.size.width,
                                            bottom = top + coords.size.height,
                                        )
                                        if (rect.width > 0 && rect.height > 0) {
                                            activeThumbnailBounds = rect
                                            confirmedBoundsSession = item.id to previewController.playSessionId
                                        }
                                    },
                                    thumbnailCornerRadius = resolvedCornerRadius,
                                    thumbnailHeaders = thumbnailHeaders,
                                    extractPreviewFrameFallback = config.extractPreviewFrameFallback,
                                    thumbnailContent = thumbnailContent,
                                    topStartOverlay = thumbnailTopStartOverlay,
                                    topEndOverlay = thumbnailTopEndOverlay,
                                    bottomStartOverlay = thumbnailBottomStartOverlay,
                                    bottomEndOverlay = thumbnailBottomEndOverlay,
                                    bottomContent = itemBottomSlot,
                                )
                            }

                            if (isLoadingMore) {
                                item(
                                    key = KEY_LOADING_MORE_FOOTER,
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = CONTENT_TYPE_FOOTER,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.6.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (onRefresh != null) {
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        listContent()
                    }
                } else {
                    listContent()
                }

                // Single persistent hoisted preview overlay in its own isolated recomposition scope:
                // created ONCE on first settled preview and NEVER detached or re-inflated during
                // scrolling. Touches pass straight through to the LazyVerticalGrid underneath.
                HoistedVideoPreviewOverlay(
                    previewController = previewController,
                    gridState = gridState,
                    itemsById = itemsById,
                    boundsProvider = { activeThumbnailBounds },
                    confirmedSessionProvider = { confirmedBoundsSession },
                    cornerRadius = resolvedCornerRadius,
                    thumbnailTopStartOverlay = thumbnailTopStartOverlay,
                    thumbnailTopEndOverlay = thumbnailTopEndOverlay,
                    thumbnailBottomStartOverlay = thumbnailBottomStartOverlay,
                    thumbnailBottomEndOverlay = thumbnailBottomEndOverlay,
                )

                // Floating bottom overlay slot (e.g. video count pill, bulk selection bar, FAB).
                if (bottomOverlaySlot != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        bottomOverlaySlot()
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun HoistedVideoPreviewOverlay(
    previewController: VideoPreviewController,
    gridState: LazyGridState,
    itemsById: Map<String, VideoListItem>,
    boundsProvider: () -> IntRect?,
    confirmedSessionProvider: () -> Pair<String, Int>?,
    cornerRadius: Dp,
    thumbnailTopStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
    thumbnailTopEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
    thumbnailBottomStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
    thumbnailBottomEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
) {
    val bounds = boundsProvider()
    if (!previewController.hasEverPlayed || bounds == null || bounds.width <= 0 || bounds.height <= 0) {
        return
    }

    val activeItem = previewController.activeItemId?.let { itemsById[it] }
    val expectedSession = activeItem?.let { it.id to previewController.playSessionId }
    val hasFreshBounds = expectedSession != null && confirmedSessionProvider() == expectedSession

    val showOverlay = activeItem != null &&
        hasFreshBounds &&
        previewController.isFirstFrameRendered &&
        !gridState.isScrollInProgress

    // While actively loading frame 0 (stationary), keep alpha at 0.001f (0/255 invisible) rather
    // than 0f so Android HWUI still invokes TextureView.draw() -> onSurfaceTextureAvailable() on
    // all OEMs. During scrolling (activeItem == null), drop to 0f so HWUI skips drawing completely.
    val isPreparingActivePreview = activeItem != null && !gridState.isScrollInProgress
    val targetAlpha = when {
        showOverlay -> 1f
        isPreparingActivePreview -> 0.001f
        else -> 0f
    }

    // Smooth 180ms fade-in when stationary; instant 0ms snap on scroll-start so the overlay never
    // drifts behind the scrolling card underneath.
    val overlayAlphaState = animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (showOverlay) tween(durationMillis = 180) else snap(),
        label = "hoistedPreviewOverlayAlpha",
    )

    val density = LocalDensity.current
    val widthDp = with(density) { bounds.width.toDp() }
    val heightDp = with(density) { bounds.height.toDp() }
    val overlayShape = if (cornerRadius > 0.dp) {
        RoundedCornerShape(cornerRadius)
    } else {
        RoundedCornerShape(0.dp)
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(bounds.left, bounds.top) }
            .size(width = widthDp, height = heightDp)
            .graphicsLayer { alpha = overlayAlphaState.value }
            .clip(overlayShape),
    ) {
        VideoSurface(
            exoPlayer = previewController.exoPlayer,
            modifier = Modifier.fillMaxSize(),
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            useTextureView = true,
        )

        if (activeItem != null && showOverlay) {
            VideoThumbnailCornerOverlays(
                item = activeItem,
                isPreviewPlaying = true,
                topStartOverlay = thumbnailTopStartOverlay,
                topEndOverlay = thumbnailTopEndOverlay,
                bottomStartOverlay = thumbnailBottomStartOverlay,
                bottomEndOverlay = thumbnailBottomEndOverlay,
            )
        }
    }
}
