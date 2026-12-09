package com.videoplayer.screen

import androidx.annotation.OptIn
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.videoplayer.VideoListColors
import com.videoplayer.VideoListDefaults
import com.videoplayer.VideoListFastScroll
import com.videoplayer.VideoListItem
import com.videoplayer.VideoListLayout
import com.videoplayer.VideoListPagination
import com.videoplayer.VideoListScrollInfo
import com.videoplayer.VideoListState
import com.videoplayer.VideoListThumbnailOverlays
import com.videoplayer.components.PreviewCandidate
import com.videoplayer.components.ScrollSectionIndex
import com.videoplayer.components.VideoListFastScrollbar
import com.videoplayer.components.VideoListItemCard
import com.videoplayer.components.VideoPreviewController
import com.videoplayer.components.VideoSurface
import com.videoplayer.components.buildScrollSectionIndex
import com.videoplayer.components.computeVideoListScrollInfo
import com.videoplayer.components.selectFocusedPreviewItemId
import com.videoplayer.components.shouldTriggerLoadMore
import com.videoplayer.components.shouldTriggerLoadPrevious
import com.videoplayer.rememberVideoListState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

private const val KEY_LOADING_PREVIOUS_HEADER = "__video_list_loading_previous_header__"
private const val KEY_LOADING_MORE_FOOTER = "__video_list_loading_more_footer__"
private const val KEY_EMPTY_STATE = "__video_list_empty_state__"
private const val CONTENT_TYPE_VIDEO = "video"
private const val CONTENT_TYPE_FOOTER = "footer"
private const val CONTENT_TYPE_EMPTY = "empty"

/**
 * Computes the next vertical translation offset (`[-headerHeightPx..0f]`) for an enter-always
 * collapsible header:
 * - Scrolling up (`deltaYPx < 0`) slides the header up and out of view (`0f -> -headerHeightPx`).
 * - Scrolling down (`deltaYPx > 0`) slides the header back down into view (`-headerHeightPx -> 0f`).
 */
internal fun computeCollapsibleHeaderOffset(
    currentOffsetPx: Float,
    deltaYPx: Float,
    headerHeightPx: Float,
): Float {
    if (headerHeightPx <= 0f) return 0f
    return (currentOffsetPx + deltaYPx).coerceIn(-headerHeightPx, 0f)
}

/**
 * YouTube Home-style video list / grid screen engineered for silky 60/120fps scrolling even across
 * 25,000+ item GraphQL catalogs where every item has a video preview:
 *
 * - **Zero `AndroidView`s inside `LazyVerticalGrid` + 100% Native Touch/Scroll on Active Previews:**
 *   One single persistent `TextureView` ([VideoSurface]) is mounted **behind** the `LazyVerticalGrid`
 *   in an isolated scope. When frame 0 renders for the focused card, that card's opaque thumbnail
 *   fades out on the GPU draw layer (`graphicsLayer`) to reveal the live preview behind it.
 * - **Photos / Contacts-Style Grouped & 25,000-Item GraphQL Fast Scroll:** Configure [fastScroll]
 *   ([VideoListFastScroll]) and [pagination] ([VideoListPagination]) so scrubbing across 25,000
 *   items fires ONE GraphQL query on thumb release with optional bi-directional pagination.
 * - **Visible Scroll Info for Bottom Overlay:** [bottomOverlaySlot] receives a reactive
 *   [VideoListScrollInfo] (`currentVisibleItemIndex`, `firstVisibleItemIndex`, `lastVisibleItemIndex`,
 *   `totalItemCount`, `isScrolling`, `currentSection`).
 * - **Pinned Toolbar & Flexible Slots:** [titleSlot], [navigationIcon], [fixedMenuSlot],
 *   [overflowMenuSlot], enter-always collapsible (or pinned) [headerSlot], [thumbnailOverlays],
 *   [itemBottomSlot], optional custom [thumbnailContent], and pull-to-refresh.
 *
 * Construct [state] via [rememberVideoListState] (passing optional `previewDataSourceFactory` or
 * `previewExoPlayer` there so this composable needs zero Media3 `@UnstableApi` opt-ins).
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun VideoListScreen(
    items: List<VideoListItem>,
    onItemClick: (VideoListItem) -> Unit,
    modifier: Modifier = Modifier,
    state: VideoListState = rememberVideoListState(),
    colors: VideoListColors = VideoListDefaults.colors(),
    layout: VideoListLayout = VideoListDefaults.layout(),
    pagination: VideoListPagination = VideoListPagination(totalItemCount = items.size),
    fastScroll: VideoListFastScroll = VideoListFastScroll(),
    thumbnailHeaders: Map<String, String> = emptyMap(),
    onItemLongClick: ((VideoListItem) -> Unit)? = null,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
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
    bottomOverlaySlot: (@Composable BoxScope.(scrollInfo: VideoListScrollInfo) -> Unit)? = null,
    emptyContent: (@Composable () -> Unit)? = null,
    thumbnailContent: (@Composable (item: VideoListItem, modifier: Modifier) -> Unit)? = null,
    thumbnailOverlays: VideoListThumbnailOverlays = VideoListThumbnailOverlays(),
    itemBottomSlot: (@Composable (item: VideoListItem) -> Unit)? = null,
) {
    val config = state.config
    val gridState = state.gridState
    val previewController = state.previewController

    val totalItemCount = pagination.totalItemCount
    val indexOffset = pagination.indexOffset
    val isLoadingMore = pagination.isLoadingMore
    val hasMore = pagination.hasMore
    val onLoadMore = pagination.onLoadMore
    val isLoadingPrevious = pagination.isLoadingPrevious
    val onLoadPrevious = pagination.onLoadPrevious

    val scrollSections = fastScroll.sections
    val itemSectionId = fastScroll.itemSectionId
    val onJumpToIndex = fastScroll.onJumpToIndex
    val onJumpToSection = fastScroll.onJumpToSection
    val fastScrollbarLabel = fastScroll.labelProvider

    val contentPadding = layout.contentPadding
    val itemSpacing = layout.itemSpacing
    val thumbnailCornerRadius = layout.thumbnailCornerRadius

    val columns = config.columns.coerceAtLeast(1)
    val safeIndexOffset = indexOffset.coerceAtLeast(0)
    val scrollSectionIndex = remember(scrollSections, config.sectionDistribution, totalItemCount, items.size, safeIndexOffset) {
        buildScrollSectionIndex(
            sections = scrollSections,
            distribution = config.sectionDistribution,
            fallbackTotalCount = max(totalItemCount, safeIndexOffset + items.size),
        )
    }
    val effectiveTotalCount = max(max(totalItemCount, scrollSectionIndex.totalCount), safeIndexOffset + items.size)
    val isCollapsibleHeader = !config.pinHeader && headerSlot != null
    val loadingPreviousOffset = if (isLoadingPrevious && safeIndexOffset > 0) 1 else 0
    val contentStartOffset = loadingPreviousOffset

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()

    var collapsibleHeaderHeightPx by remember { mutableFloatStateOf(0f) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    var headerSnapJob by remember { mutableStateOf<Job?>(null) }
    val collapsibleHeaderHeightDp = if (isCollapsibleHeader && collapsibleHeaderHeightPx > 0f) {
        with(density) { collapsibleHeaderHeightPx.toDp() }
    } else {
        0.dp
    }

    // Keep header cleanly visible when pinned or when list becomes empty.
    LaunchedEffect(isCollapsibleHeader, items.isEmpty()) {
        if (!isCollapsibleHeader || items.isEmpty()) {
            headerSnapJob?.cancel()
            headerOffsetPx = 0f
        }
    }

    // Enter-always NestedScrollConnection (synchronous 1:1 finger tracking with zero frame lag):
    // - Uses onPostScroll's consumed.y so non-scrollable lists (e.g. 1 search result) never hide
    //   the header, while scrollable lists translate headerSlot 1:1 with the grid.
    // - Scrolling up (consumed.y < 0, moving down the list) slides headerSlot up & out of view.
    // - Scrolling down (consumed.y > 0, moving back toward top at any index) immediately slides
    //   headerSlot back into view (and also handles overscroll at the top when partially hidden).
    val headerNestedScrollConnection = remember(isCollapsibleHeader, gridState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isCollapsibleHeader && available.y != 0f) {
                    headerSnapJob?.cancel()
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!isCollapsibleHeader || collapsibleHeaderHeightPx <= 0f) return Offset.Zero
                val deltaY = if (headerOffsetPx < 0f && available.y > 0f) {
                    consumed.y + available.y
                } else {
                    consumed.y
                }
                if (deltaY != 0f) {
                    headerOffsetPx = computeCollapsibleHeaderOffset(
                        currentOffsetPx = headerOffsetPx,
                        deltaYPx = deltaY,
                        headerHeightPx = collapsibleHeaderHeightPx,
                    )
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!isCollapsibleHeader || collapsibleHeaderHeightPx <= 0f) return Velocity.Zero
                val current = headerOffsetPx
                if (current < 0f && current > -collapsibleHeaderHeightPx) {
                    val atTop = gridState.firstVisibleItemIndex == 0 &&
                        gridState.firstVisibleItemScrollOffset < collapsibleHeaderHeightPx
                    val target = if (atTop || current > -collapsibleHeaderHeightPx / 2f) {
                        0f
                    } else {
                        -collapsibleHeaderHeightPx
                    }
                    headerSnapJob?.cancel()
                    headerSnapJob = scope.launch {
                        animate(
                            initialValue = current,
                            targetValue = target,
                            animationSpec = tween(durationMillis = 160),
                        ) { value, _ ->
                            headerOffsetPx = value
                        }
                    }
                }
                return Velocity.Zero
            }
        }
    }

    val resolvedItemSpacing = itemSpacing ?: if (columns > 1) 12.dp else 8.dp
    val resolvedCornerRadius = thumbnailCornerRadius ?: if (columns > 1) 10.dp else 0.dp
    val baseContentPadding = contentPadding ?: PaddingValues(
        start = if (columns > 1) 12.dp else 0.dp,
        end = if (columns > 1) 12.dp else 0.dp,
        top = if (columns > 1) 12.dp else 0.dp,
        bottom = if (bottomOverlaySlot != null) 84.dp else 16.dp,
    )
    val resolvedContentPadding = PaddingValues(
        start = baseContentPadding.calculateStartPadding(layoutDirection),
        top = baseContentPadding.calculateTopPadding() + collapsibleHeaderHeightDp,
        end = baseContentPadding.calculateEndPadding(layoutDirection),
        bottom = baseContentPadding.calculateBottomPadding(),
    )

    val latestItems by rememberUpdatedState(items)
    val latestContentStartOffset by rememberUpdatedState(contentStartOffset)

    // Tracks a card explicitly triggered via long-press so it overrides auto-focus until scroll.
    var manualPreviewItemId by remember { mutableStateOf<String?>(null) }
    var isFastScrolling by remember { mutableStateOf(false) }
    var isOverflowMenuExpanded by remember { mutableStateOf(false) }

    // Container root origin (non-reactive ref so placement updates trigger zero recompositions)
    // + active card's thumbnail bounds relative to the list viewport Box.
    val containerRootOffsetRef = remember { object { var value = Offset.Zero } }
    var activeThumbnailBounds by remember { mutableStateOf<IntRect?>(null) }
    var confirmedBoundsSession by remember { mutableStateOf<Pair<String, Int>?>(null) }

    // Pause previews while pull-to-refresh or fast-scrollbar scrubbing is active.
    LaunchedEffect(isRefreshing, isFastScrolling) {
        if (isRefreshing || isFastScrolling) {
            manualPreviewItemId = null
            previewController.pauseForScroll()
        }
    }

    // Clear manual/active preview if the list becomes empty or filters out the manual target.
    LaunchedEffect(items, manualPreviewItemId) {
        if (items.isEmpty()) {
            manualPreviewItemId = null
            previewController.pauseForScroll()
            return@LaunchedEffect
        }
        val currentManual = manualPreviewItemId
        if (currentManual != null && items.none { it.id == currentManual }) {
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
    //    Uses O(1) index arithmetic (`info.index - headerOffset`) with zero HashMap allocations
    //    so 25,000+ item lists never pay map-build overhead.
    LaunchedEffect(
        gridState,
        config.autoPlayPreview,
        config.previewStartDelayMs,
        manualPreviewItemId,
        isFastScrolling,
        isRefreshing,
    ) {
        if (manualPreviewItemId != null || isFastScrolling || isRefreshing) return@LaunchedEffect
        if (!config.autoPlayPreview) {
            previewController.pauseForScroll()
            return@LaunchedEffect
        }

        snapshotFlow {
            val currentItems = latestItems
            val offset = latestContentStartOffset
            if (gridState.isScrollInProgress || currentItems.isEmpty()) {
                null
            } else {
                val layoutInfo = gridState.layoutInfo
                val visible = layoutInfo.visibleItemsInfo
                val candidates = ArrayList<PreviewCandidate>(visible.size)
                for (i in visible.indices) {
                    val info = visible[i]
                    val videoIdx = info.index - offset
                    if (videoIdx in currentItems.indices) {
                        val item = currentItems[videoIdx]
                        candidates.add(
                            PreviewCandidate(
                                itemId = item.id,
                                hasPreview = !item.previewUri.isNullOrBlank(),
                                topPx = info.offset.y,
                                bottomPx = info.offset.y + info.size.height,
                            ),
                        )
                    }
                }
                val selectedId = selectFocusedPreviewItemId(
                    candidates = candidates,
                    viewportStartPx = layoutInfo.viewportStartOffset,
                    viewportEndPx = layoutInfo.viewportEndOffset,
                )
                if (selectedId == null) {
                    null
                } else {
                    // Resolve previewUri directly from visible items (O(visible) — zero HashMap!).
                    var resolvedUri: String? = null
                    for (i in visible.indices) {
                        val videoIdx = visible[i].index - offset
                        if (videoIdx in currentItems.indices) {
                            val item = currentItems[videoIdx]
                            if (item.id == selectedId) {
                                resolvedUri = item.previewUri
                                break
                            }
                        }
                    }
                    if (!resolvedUri.isNullOrBlank()) selectedId to resolvedUri else null
                }
            }
        }
            .distinctUntilChanged()
            .collectLatest { target ->
                if (manualPreviewItemId != null || isFastScrolling || isRefreshing) return@collectLatest
                if (target == null) {
                    previewController.pauseForScroll()
                } else {
                    val (candidateId, previewUri) = target
                    if (config.previewStartDelayMs > 0L) {
                        delay(config.previewStartDelayMs)
                    }
                    if (!gridState.isScrollInProgress && manualPreviewItemId == null && !isFastScrolling && !isRefreshing) {
                        previewController.playPreview(candidateId, previewUri)
                    }
                }
            }
    }

    // 3. Downward infinite scroll pagination trigger (zero-allocation O(1) backward scan).
    LaunchedEffect(gridState, items.size, contentStartOffset, hasMore, isLoadingMore, config.paginationThreshold, onLoadMore) {
        val loadMore = onLoadMore ?: return@LaunchedEffect
        if (!hasMore || isLoadingMore || items.isEmpty()) return@LaunchedEffect

        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            var lastVisibleVideoIdx = -1
            for (i in visible.lastIndex downTo 0) {
                val videoIdx = visible[i].index - contentStartOffset
                if (videoIdx in 0 until items.size) {
                    lastVisibleVideoIdx = videoIdx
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

    // 4. Upward pagination trigger for jumped GraphQL windows (`indexOffset > 0`).
    LaunchedEffect(gridState, items.size, contentStartOffset, safeIndexOffset, isLoadingPrevious, config.paginationThreshold, onLoadPrevious) {
        val loadPrev = onLoadPrevious ?: return@LaunchedEffect
        if (safeIndexOffset <= 0 || isLoadingPrevious || items.isEmpty()) return@LaunchedEffect

        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            var firstVisibleVideoIdx = -1
            for (i in visible.indices) {
                val videoIdx = visible[i].index - contentStartOffset
                if (videoIdx in 0 until items.size) {
                    firstVisibleVideoIdx = videoIdx
                    break
                }
            }
            shouldTriggerLoadPrevious(
                firstVisibleVideoIndex = firstVisibleVideoIdx,
                indexOffset = safeIndexOffset,
                threshold = config.paginationThreshold,
                isLoadingPrevious = isLoadingPrevious,
            )
        }
            .distinctUntilChanged()
            .collect { trigger ->
                if (trigger) loadPrev()
            }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.containerColor,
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
                    containerColor = colors.topBarContainerColor,
                    titleContentColor = colors.topBarContentColor,
                    actionIconContentColor = colors.topBarContentColor,
                    navigationIconContentColor = colors.topBarContentColor,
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.headerContainerColor),
                ) {
                    headerSlot()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
            ) {
                val viewportContent: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(headerNestedScrollConnection)
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    containerRootOffsetRef.value = coords.positionInRoot()
                                }
                            },
                    ) {
                        // LAYER 1 (BEHIND LazyVerticalGrid):
                        // Single persistent TextureView preview surface created ONCE on first preview and
                        // NEVER torn down mid-fling. Sitting BEHIND the grid guarantees 100% of taps,
                        // long-presses, scroll drags, pull-to-refresh, and corner overlay buttons hit
                        // the card & LazyVerticalGrid directly with zero AndroidView touch interception!
                        BehindGridVideoPreviewSurface(
                            previewController = previewController,
                            gridState = gridState,
                            isFastScrolling = isFastScrolling,
                            boundsProvider = { activeThumbnailBounds },
                            cornerRadius = resolvedCornerRadius,
                        )

                        // LAYER 2 (ON TOP of preview surface):
                        // 100% pure Compose LazyVerticalGrid (zero AndroidViews inside rows).
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = resolvedContentPadding,
                            verticalArrangement = Arrangement.spacedBy(resolvedItemSpacing),
                            horizontalArrangement = Arrangement.spacedBy(resolvedItemSpacing),
                        ) {
                            if (items.isEmpty() && !isRefreshing) {
                                item(
                                    key = KEY_EMPTY_STATE,
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = CONTENT_TYPE_EMPTY,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 72.dp, horizontal = 24.dp),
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
                                if (isLoadingPrevious && safeIndexOffset > 0) {
                                    item(
                                        key = KEY_LOADING_PREVIOUS_HEADER,
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = CONTENT_TYPE_FOOTER,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.4.dp,
                                            )
                                        }
                                    }
                                }

                                items(
                                    items = items,
                                    key = { item -> item.id },
                                    contentType = { CONTENT_TYPE_VIDEO },
                                ) { item ->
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
                                        isHostedPreviewReadyProvider = {
                                            !gridState.isScrollInProgress &&
                                                !isFastScrolling &&
                                                !isRefreshing &&
                                                confirmedBoundsSession == (item.id to previewController.playSessionId)
                                        },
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
                                        topStartOverlay = thumbnailOverlays.topStart,
                                        topEndOverlay = thumbnailOverlays.topEnd,
                                        bottomStartOverlay = thumbnailOverlays.bottomStart,
                                        bottomEndOverlay = thumbnailOverlays.bottomEnd,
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

                        // LAYER 3: Collapsible "enter-always" headerSlot permanently mounted OUTSIDE
                        // LazyVerticalGrid: scrolls up & disappears when scrolling down the list, and
                        // immediately slides back down when scrolling up — while keeping any focused
                        // search TextField permanently mounted so the keyboard never dismisses!
                        if (!config.pinHeader && headerSlot != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .offset { IntOffset(x = 0, y = headerOffsetPx.roundToInt()) }
                                    .onSizeChanged { size ->
                                        val h = size.height.toFloat()
                                        if (h > 0f && h != collapsibleHeaderHeightPx) {
                                            collapsibleHeaderHeightPx = h
                                            headerOffsetPx = headerOffsetPx.coerceIn(-h, 0f)
                                        }
                                    }
                                    .background(colors.headerContainerColor),
                            ) {
                                headerSlot()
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
                        viewportContent()
                    }
                } else {
                    viewportContent()
                }

                // LAYER 4: Right-edge draggable fast scrollbar for large / grouped lists (e.g. 25,000+ items).
                val scrollbarTotal = if (onJumpToIndex != null || onJumpToSection != null || scrollSectionIndex.hasCounts) {
                    effectiveTotalCount
                } else {
                    items.size
                }
                if (config.enableFastScrollbar &&
                    (scrollbarTotal >= config.fastScrollbarMinItemCount || scrollSections.size >= 2)
                ) {
                    VideoListFastScrollbar(
                        gridState = gridState,
                        items = items,
                        contentStartOffset = contentStartOffset,
                        onFastScrollingChanged = { dragging ->
                            isFastScrolling = dragging
                            if (!dragging &&
                                isCollapsibleHeader &&
                                gridState.firstVisibleItemIndex == 0 &&
                                gridState.firstVisibleItemScrollOffset == 0
                            ) {
                                headerSnapJob?.cancel()
                                headerOffsetPx = 0f
                            }
                        },
                        totalItemCount = effectiveTotalCount,
                        indexOffset = safeIndexOffset,
                        onJumpToIndex = onJumpToIndex,
                        scrollSections = scrollSections,
                        sectionDistribution = config.sectionDistribution,
                        showSectionTicks = config.showFastScrollbarSectionTicks,
                        enableSectionHaptics = config.enableFastScrollbarSectionHaptics,
                        itemSectionId = itemSectionId,
                        onJumpToSection = onJumpToSection,
                        thumbColor = colors.scrollbarThumbColor,
                        activeThumbColor = colors.scrollbarActiveThumbColor,
                        bubbleLabelProvider = fastScrollbarLabel,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }

                // LAYER 5: Floating bottom overlay slot in its own isolated recomposition scope
                // receiving live global VideoListScrollInfo (current/first/last visible index + total + section).
                if (bottomOverlaySlot != null) {
                    VideoListBottomOverlay(
                        gridState = gridState,
                        items = items,
                        totalItemCount = effectiveTotalCount,
                        indexOffset = safeIndexOffset,
                        contentStartOffset = contentStartOffset,
                        isFastScrolling = isFastScrolling,
                        scrollSectionIndex = scrollSectionIndex,
                        itemSectionId = itemSectionId,
                        bottomOverlaySlot = bottomOverlaySlot,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun BehindGridVideoPreviewSurface(
    previewController: VideoPreviewController,
    gridState: LazyGridState,
    isFastScrolling: Boolean,
    boundsProvider: () -> IntRect?,
    cornerRadius: Dp,
) {
    val bounds = boundsProvider()
    if (!previewController.hasEverPlayed || bounds == null || bounds.width <= 0 || bounds.height <= 0) {
        return
    }

    // While stationary with an active preview target, keep alpha = 1f behind the opaque card poster
    // (guarantees HWUI runs TextureView.draw() -> onSurfaceTextureAvailable() on all OEMs, and
    // once frame 0 renders the card poster fades out smoothly to reveal it). Drop to 0f during
    // scrolling so HWUI skips drawing the TextureView completely during 120fps flings.
    val shouldDrawSurface = previewController.activeItemId != null &&
        !gridState.isScrollInProgress &&
        !isFastScrolling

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
            .graphicsLayer { alpha = if (shouldDrawSurface) 1f else 0f }
            .clip(overlayShape),
    ) {
        VideoSurface(
            exoPlayer = previewController.exoPlayer,
            modifier = Modifier.fillMaxSize(),
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            useTextureView = true,
        )
    }
}

@Composable
private fun VideoListBottomOverlay(
    gridState: LazyGridState,
    items: List<VideoListItem>,
    totalItemCount: Int,
    indexOffset: Int,
    contentStartOffset: Int,
    isFastScrolling: Boolean,
    scrollSectionIndex: ScrollSectionIndex,
    itemSectionId: ((VideoListItem) -> String?)?,
    bottomOverlaySlot: @Composable BoxScope.(scrollInfo: VideoListScrollInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestItemSectionId by rememberUpdatedState(itemSectionId)
    val scrollInfo by remember(
        gridState,
        items,
        totalItemCount,
        indexOffset,
        contentStartOffset,
        isFastScrolling,
        scrollSectionIndex,
    ) {
        derivedStateOf {
            if (items.isEmpty()) {
                VideoListScrollInfo(totalItemCount = totalItemCount, isScrolling = isFastScrolling)
            } else {
                val layoutInfo = gridState.layoutInfo
                val visible = layoutInfo.visibleItemsInfo
                val indices = ArrayList<Int>(visible.size)
                val tops = ArrayList<Int>(visible.size)
                val bottoms = ArrayList<Int>(visible.size)
                for (i in visible.indices) {
                    val info = visible[i]
                    val videoIdx = info.index - contentStartOffset
                    if (videoIdx in items.indices) {
                        indices.add(videoIdx)
                        tops.add(info.offset.y)
                        bottoms.add(info.offset.y + info.size.height)
                    }
                }
                val base = computeVideoListScrollInfo(
                    visibleVideoIndices = indices,
                    visibleTopsPx = tops,
                    visibleBottomsPx = bottoms,
                    viewportStartPx = layoutInfo.viewportStartOffset,
                    viewportEndPx = layoutInfo.viewportEndOffset,
                    totalVideoCount = totalItemCount,
                    isScrolling = gridState.isScrollInProgress || isFastScrolling,
                    indexOffset = indexOffset,
                )
                val resolvedSection = if (scrollSectionIndex.isEmpty || base.currentVisibleItemIndex < 0) {
                    null
                } else {
                    val localCurrentIdx = base.currentVisibleItemIndex - indexOffset
                    val currentItem = items.getOrNull(localCurrentIdx)
                    val secId = currentItem?.let { item ->
                        latestItemSectionId?.invoke(item) ?: item.sectionId
                    }
                    scrollSectionIndex.resolveSectionForPosition(
                        globalIndex = base.currentVisibleItemIndex,
                        visibleSectionId = secId,
                    )
                }
                if (resolvedSection != null) base.copy(currentSection = resolvedSection) else base
            }
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        bottomOverlaySlot(scrollInfo)
    }
}
