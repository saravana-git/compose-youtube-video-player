package com.videoplayer.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.videoplayer.VideoListItem
import com.videoplayer.rememberVideoListThumbnail

/**
 * Video Player feed/grid video card component with:
 * - Static thumbnail layer ([thumbnailContent] slot or built-in cached [VideoListItem.thumbnailUri] /
 *   frame-0 loader) that renders instantaneously during fast scrolling.
 * - Optional inline video preview layer when [embedPreviewSurface] is `true` (standalone use),
 *   or zero-`AndroidView` hosted preview mode when [embedPreviewSurface] is `false` (used by
 *   [com.videoplayer.screen.VideoListScreen]'s behind-the-grid persistent preview surface so
 *   taps, long-presses, and scroll drags starting directly on the playing preview work 100% natively).
 * - Four corner overlay slots on the thumbnail frame: [topStartOverlay], [topEndOverlay],
 *   [bottomStartOverlay], and [bottomEndOverlay] (defaulting to the classic duration pill if null).
 * - Customizable [bottomContent] slot directly below the thumbnail frame.
 * - Tap to open ([onClick]) and long-press to trigger preview ([onLongClick]).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalFoundationApi::class)
@Composable
public fun VideoListItemCard(
    item: VideoListItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    previewController: VideoPreviewController? = null,
    isPreviewActive: Boolean = false,
    embedPreviewSurface: Boolean = true,
    isHostedPreviewReadyProvider: (() -> Boolean)? = null,
    onActiveThumbnailBoundsChanged: ((LayoutCoordinates) -> Unit)? = null,
    thumbnailCornerRadius: Dp = 0.dp,
    thumbnailHeaders: Map<String, String> = emptyMap(),
    extractPreviewFrameFallback: Boolean = true,
    thumbnailContent: (@Composable (item: VideoListItem, modifier: Modifier) -> Unit)? = null,
    topStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    topEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    bottomStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    bottomEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)? = null,
    bottomContent: (@Composable (item: VideoListItem) -> Unit)? = null,
) {
    val hasPreviewUri = !item.previewUri.isNullOrBlank()

    val isActiveTarget by remember(previewController, item.id, hasPreviewUri, isPreviewActive) {
        derivedStateOf {
            hasPreviewUri && previewController != null &&
                (isPreviewActive || previewController.activeItemId == item.id)
        }
    }

    val isSurfaceMounted by remember(previewController, item.id, hasPreviewUri, isPreviewActive, embedPreviewSurface) {
        derivedStateOf {
            embedPreviewSurface && hasPreviewUri && previewController != null &&
                (isPreviewActive || previewController.mountedItemId == item.id)
        }
    }

    val isPreviewPlaying by remember(
        previewController,
        item.id,
        hasPreviewUri,
        isPreviewActive,
        embedPreviewSurface,
        isHostedPreviewReadyProvider,
    ) {
        derivedStateOf {
            hasPreviewUri && previewController != null &&
                previewController.activeItemId == item.id &&
                previewController.isFirstFrameRendered &&
                (embedPreviewSurface || (isHostedPreviewReadyProvider?.invoke() ?: true))
        }
    }

    // Fade the opaque poster out cleanly over 180ms once frame 0 renders to reveal the preview
    // (either inline or directly behind the grid); snap back to 1f in 0ms on scroll-start.
    val previewRevealAlphaState = animateFloatAsState(
        targetValue = if (isPreviewPlaying) 1f else 0f,
        animationSpec = if (isPreviewPlaying) tween(durationMillis = 180) else snap(),
        label = "videoPreviewRevealAlpha",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        val frameShape = if (thumbnailCornerRadius > 0.dp) {
            RoundedCornerShape(thumbnailCornerRadius)
        } else {
            RoundedCornerShape(0.dp)
        }

        // Only attach onGloballyPositioned to the single active card so scrolling thousands of
        // cards triggers zero coordinate callbacks.
        val boundsModifier = if (!embedPreviewSurface && isActiveTarget && onActiveThumbnailBoundsChanged != null) {
            Modifier.onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    onActiveThumbnailBoundsChanged(coords)
                }
            }
        } else {
            Modifier
        }

        // In hosted mode (embedPreviewSurface == false), the thumbnail frame itself has a
        // transparent background so fading out the poster reveals the behind-the-grid VideoSurface
        // while keeping 100% of taps, long-presses, scroll drags, and corner overlays on top!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(item.aspectRatio.coerceIn(0.5f, 2.5f))
                .then(boundsModifier)
                .clip(frameShape)
                .then(if (embedPreviewSurface) Modifier.background(Color.Black) else Modifier),
        ) {
            // 1. Standalone inline preview surface (omitted inside VideoListScreen where a single
            //    behind-the-grid persistent VideoSurface eliminates all mid-fling AndroidView teardown).
            if (isSurfaceMounted && previewController != null) {
                VideoSurface(
                    exoPlayer = previewController.exoPlayer,
                    modifier = Modifier.fillMaxSize(),
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                    useTextureView = true,
                )
            }

            // 2. Opaque static thumbnail poster layer (fades cleanly on GPU draw layer via
            //    graphicsLayer to reveal the live video preview with zero recomposition).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - previewRevealAlphaState.value }
                    .background(Color.Black),
            ) {
                if (thumbnailContent != null) {
                    thumbnailContent(item, Modifier.fillMaxSize())
                } else {
                    val bmp = rememberVideoListThumbnail(
                        item = item,
                        headers = thumbnailHeaders,
                        extractVideoFrameFallback = extractPreviewFrameFallback,
                    )
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        DefaultVideoListThumbnailPlaceholder(
                            itemId = item.id,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            // 3. Four corner overlay slots on the thumbnail frame (always on top & touchable).
            VideoThumbnailCornerOverlays(
                item = item,
                isPreviewPlaying = isPreviewPlaying,
                topStartOverlay = topStartOverlay,
                topEndOverlay = topEndOverlay,
                bottomStartOverlay = bottomStartOverlay,
                bottomEndOverlay = bottomEndOverlay,
            )
        }

        // 4. Bottom slot below the thumbnail frame.
        if (bottomContent != null) {
            bottomContent(item)
        } else {
            DefaultVideoListItemBottomSlot(item = item)
        }
    }
}

@Composable
internal fun BoxScope.VideoThumbnailCornerOverlays(
    item: VideoListItem,
    isPreviewPlaying: Boolean,
    topStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
    topEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
    bottomStartOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
    bottomEndOverlay: (@Composable BoxScope.(item: VideoListItem, isPreviewPlaying: Boolean) -> Unit)?,
) {
    if (topStartOverlay != null) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
        ) {
            topStartOverlay(item, isPreviewPlaying)
        }
    }

    if (topEndOverlay != null) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
        ) {
            topEndOverlay(item, isPreviewPlaying)
        }
    }

    if (bottomStartOverlay != null) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        ) {
            bottomStartOverlay(item, isPreviewPlaying)
        }
    }

    if (bottomEndOverlay != null) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
        ) {
            bottomEndOverlay(item, isPreviewPlaying)
        }
    } else if (item.durationLabel.isNotEmpty()) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.82f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = item.durationLabel,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun DefaultVideoListItemBottomSlot(
    item: VideoListItem,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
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

@Composable
private fun DefaultVideoListThumbnailPlaceholder(
    itemId: String,
    modifier: Modifier = Modifier,
) {
    val palette = when ((itemId.hashCode() and 0x7FFFFFFF) % 4) {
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
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(36.dp),
        )
    }
}
