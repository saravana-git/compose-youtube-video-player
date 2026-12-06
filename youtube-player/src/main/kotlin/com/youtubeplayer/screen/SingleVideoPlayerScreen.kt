package com.youtubeplayer.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import com.youtubeplayer.CaptionTrackOption
import com.youtubeplayer.FullscreenOrientation
import com.youtubeplayer.VideoQualityOption
import com.youtubeplayer.YouTubePlayerColors
import com.youtubeplayer.YouTubePlayerConfig
import com.youtubeplayer.YouTubePlayerDefaults
import com.youtubeplayer.YouTubePlayerState
import com.youtubeplayer.YouTubeVideoItem
import com.youtubeplayer.components.VideoPlayer
import com.youtubeplayer.components.YouTubeFullscreenEffect
import com.youtubeplayer.rememberYouTubePlayerState
import com.youtubeplayer.rememberYouTubeThumbnail

/**
 * Single-video player screen experience built on top of [VideoPlayer]:
 *
 * - **Portrait mode:** Pins the 16:9 [VideoPlayer] at the top with a seamless video thumbnail
 *   poster shutter before frame 0 renders, displays the video title/subtitle below, and renders
 *   optional consumer [detailsContent] (descriptions, actions, comments, etc.).
 * - **Fullscreen mode:** Expands [VideoPlayer] to full-bleed edge-to-edge playback with
 *   immersive system bars, orientation handling ([fullscreenOrientation]), and swipe-down to exit.
 */
@Composable
fun SingleVideoPlayerScreen(
    video: YouTubeVideoItem,
    modifier: Modifier = Modifier,
    config: YouTubePlayerConfig = YouTubePlayerConfig(),
    colors: YouTubePlayerColors = YouTubePlayerDefaults.colors(),
    dataSourceFactory: DataSource.Factory? = null,
    playerState: YouTubePlayerState = rememberYouTubePlayerState(
        items = listOf(video),
        config = config,
        dataSourceFactory = dataSourceFactory,
    ),
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.UNSPECIFIED,
    enableFullscreenHandling: Boolean = true,
    thumbnailHeaders: Map<String, String> = emptyMap(),
    onBack: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
    videoOverlay: (@Composable BoxScope.() -> Unit)? = null,
    thumbnailContent: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
    detailsContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    if (enableFullscreenHandling) {
        YouTubeFullscreenEffect(
            isFullscreen = playerState.isFullscreen,
            onExitFullscreen = { playerState.exitFullscreen() },
            orientation = fullscreenOrientation,
        )
    }

    val posterSlot: @Composable (Modifier) -> Unit = { posterModifier ->
        if (thumbnailContent != null) {
            thumbnailContent(video, posterModifier.background(Color.Black))
        } else {
            val bmp = rememberYouTubeThumbnail(
                item = video,
                headers = thumbnailHeaders,
                extractVideoFrameFallback = playerState.config.extractVideoFrameThumbnails,
            )
            Box(modifier = posterModifier.background(Color.Black)) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = video.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    if (playerState.isFullscreen) {
        VideoPlayer(
            state = playerState,
            modifier = modifier.fillMaxSize(),
            title = video.title,
            subtitle = video.subtitle,
            colors = colors,
            isFullscreen = true,
            onToggleFullscreen = { target ->
                if (target) playerState.enterFullscreen() else playerState.exitFullscreen()
            },
            onBack = { playerState.exitFullscreen() },
            onQualitySelected = onQualitySelected,
            onCaptionSelected = onCaptionSelected,
            topBarActions = topBarActions,
            bottomBarActions = bottomBarActions,
            videoOverlay = videoOverlay,
            enableFullscreenHandling = false,
            enableSwipeFullscreen = playerState.config.enableVerticalSwipe,
            posterContent = posterSlot,
            videoSurfaceOverride = videoSurfaceOverride?.let { override ->
                { mod -> override(video, mod) }
            },
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            VideoPlayer(
                state = playerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                title = video.title,
                subtitle = video.subtitle,
                colors = colors,
                isFullscreen = false,
                onToggleFullscreen = { target ->
                    if (target) playerState.enterFullscreen() else playerState.exitFullscreen()
                },
                onBack = onBack,
                onQualitySelected = onQualitySelected,
                onCaptionSelected = onCaptionSelected,
                topBarActions = topBarActions,
                bottomBarActions = bottomBarActions,
                videoOverlay = videoOverlay,
                enableFullscreenHandling = false,
                enableSwipeFullscreen = playerState.config.enableVerticalSwipe,
                posterContent = posterSlot,
                videoSurfaceOverride = videoSurfaceOverride?.let { override ->
                    { mod -> override(video, mod) }
                },
            )

            if (video.title.isNotEmpty() || video.subtitle.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (video.title.isNotEmpty()) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (video.subtitle.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = video.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (detailsContent != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                detailsContent()
            }
        }
    }
}

/**
 * External-[ExoPlayer] overload of [SingleVideoPlayerScreen] for full inversion of control
 * (custom `OkHttpDataSource.Factory` auth, DRM, codecs, PiP, or ViewModel-owned players).
 */
@Composable
fun SingleVideoPlayerScreen(
    exoPlayer: ExoPlayer,
    title: String = "",
    modifier: Modifier = Modifier,
    subtitle: String = "",
    thumbnailUri: String? = null,
    config: YouTubePlayerConfig = YouTubePlayerConfig(),
    colors: YouTubePlayerColors = YouTubePlayerDefaults.colors(),
    playerState: YouTubePlayerState = rememberYouTubePlayerState(
        exoPlayer = exoPlayer,
        config = config,
    ),
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.UNSPECIFIED,
    enableFullscreenHandling: Boolean = true,
    thumbnailHeaders: Map<String, String> = emptyMap(),
    onBack: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
    videoOverlay: (@Composable BoxScope.() -> Unit)? = null,
    thumbnailContent: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
    detailsContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val item = remember(title, subtitle, thumbnailUri, exoPlayer) {
        YouTubeVideoItem(
            id = exoPlayer.currentMediaItem?.mediaId?.ifEmpty { title } ?: title,
            title = title,
            subtitle = subtitle,
            mediaUri = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty(),
            thumbnailUri = thumbnailUri,
        )
    }

    SingleVideoPlayerScreen(
        video = item,
        modifier = modifier,
        config = config,
        colors = colors,
        playerState = playerState,
        fullscreenOrientation = fullscreenOrientation,
        enableFullscreenHandling = enableFullscreenHandling,
        thumbnailHeaders = thumbnailHeaders,
        onBack = onBack,
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
        topBarActions = topBarActions,
        bottomBarActions = bottomBarActions,
        videoOverlay = videoOverlay,
        thumbnailContent = thumbnailContent,
        videoSurfaceOverride = videoSurfaceOverride,
        detailsContent = detailsContent,
    )
}

/**
 * Convenience URL overload of [SingleVideoPlayerScreen] for drop-in single-video playback.
 */
@Composable
fun SingleVideoPlayerScreen(
    videoUrl: String,
    title: String = "",
    modifier: Modifier = Modifier,
    subtitle: String = "",
    thumbnailUri: String? = null,
    subtitleUrl: String? = null,
    dataSourceFactory: DataSource.Factory? = null,
    config: YouTubePlayerConfig = YouTubePlayerConfig(),
    colors: YouTubePlayerColors = YouTubePlayerDefaults.colors(),
    fullscreenOrientation: FullscreenOrientation = FullscreenOrientation.UNSPECIFIED,
    enableFullscreenHandling: Boolean = true,
    thumbnailHeaders: Map<String, String> = emptyMap(),
    onBack: (() -> Unit)? = null,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
    videoOverlay: (@Composable BoxScope.() -> Unit)? = null,
    thumbnailContent: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
    videoSurfaceOverride: (@Composable (item: YouTubeVideoItem, modifier: Modifier) -> Unit)? = null,
    detailsContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val item = remember(videoUrl, title, subtitle, thumbnailUri, subtitleUrl) {
        YouTubeVideoItem(
            id = videoUrl,
            title = title,
            subtitle = subtitle,
            mediaUri = videoUrl,
            thumbnailUri = thumbnailUri,
            subtitleUri = subtitleUrl,
        )
    }

    SingleVideoPlayerScreen(
        video = item,
        modifier = modifier,
        config = config,
        colors = colors,
        dataSourceFactory = dataSourceFactory,
        fullscreenOrientation = fullscreenOrientation,
        enableFullscreenHandling = enableFullscreenHandling,
        thumbnailHeaders = thumbnailHeaders,
        onBack = onBack,
        onQualitySelected = onQualitySelected,
        onCaptionSelected = onCaptionSelected,
        topBarActions = topBarActions,
        bottomBarActions = bottomBarActions,
        videoOverlay = videoOverlay,
        thumbnailContent = thumbnailContent,
        videoSurfaceOverride = videoSurfaceOverride,
        detailsContent = detailsContent,
    )
}
