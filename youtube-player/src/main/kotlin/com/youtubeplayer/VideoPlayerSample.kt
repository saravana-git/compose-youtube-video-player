package com.youtubeplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer
import com.youtubeplayer.components.MiniPlayerMode
import com.youtubeplayer.components.VideoPlayer
import com.youtubeplayer.components.VideoMiniPlayerContainer
import com.youtubeplayer.components.rememberVideoMiniPlayerState
import com.youtubeplayer.screen.MultipleVideoPlayerScreen
import com.youtubeplayer.screen.SingleVideoPlayerScreen
import com.youtubeplayer.screen.VideoListScreen

/**
 * Primary [VideoPlayer] component sample: host app injects its own [ExoPlayer], custom [VideoPlayerColors],
 * controlled fullscreen/queue callbacks, and custom Composable slots ([topBarActions],
 * [bottomBarActions], and [videoOverlay]).
 */
@Composable
fun ExternalExoPlayerSample(
    exoPlayer: ExoPlayer,
    modifier: Modifier = Modifier,
) {
    var isFullscreen by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableIntStateOf(0) }
    val queueSize = maxOf(exoPlayer.mediaItemCount, 1)

    val playerState = rememberVideoPlayerState(
        exoPlayer = exoPlayer,
        config = VideoPlayerConfig(
            autoHideControlsTimeoutMs = 3_000L,
            seekStepMs = 10_000L,
            enableDoubleTapSeek = true,
            enableVerticalSwipe = true,
            swipeThresholdDp = 60f,
            defaultSpeed = 1.0f,
        ),
    )

    VideoPlayer(
        exoPlayer = exoPlayer,
        title = "Custom Authenticated Stream",
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
        playerState = playerState,
        colors = VideoPlayerDefaults.colors(
            accentColor = Color(0xFFFF0000),
        ),
        currentIndex = currentIndex,
        queueSize = queueSize,
        isFullscreen = isFullscreen,
        onPrevious = {
            if (currentIndex > 0) {
                currentIndex--
                exoPlayer.seekTo(currentIndex, 0L)
            }
        },
        onNext = {
            if (currentIndex < queueSize - 1) {
                currentIndex++
                exoPlayer.seekTo(currentIndex, 0L)
            }
        },
        onToggleFullscreen = { target -> isFullscreen = target },
        onBack = { isFullscreen = false },
        topBarActions = {
            IconButton(onClick = { /* Cast or custom action */ }) {
                Icon(
                    imageVector = Icons.Rounded.Cast,
                    contentDescription = "Cast",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = { /* Favorite action */ }) {
                Icon(
                    imageVector = Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
        bottomBarActions = {
            Box(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.2f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "HD",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        videoOverlay = {
            Text(
                text = "PREVIEW",
                color = Color.White.copy(alpha = 0.35f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 48.dp, end = 12.dp),
            )
        },
    )
}

/**
 * Single-video screen sample using [SingleVideoPlayerScreen].
 */
@Composable
fun SimpleInlineVideoPlayerSample(
    modifier: Modifier = Modifier,
) {
    SingleVideoPlayerScreen(
        videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        title = "Big Buck Bunny",
        subtitle = "Blender Foundation",
        modifier = modifier,
    )
}

/**
 * Full YouTube-style watch experience sample with swipe-down mini-player and home feed.
 */
@Composable
fun VideoWatchScreenSample(
    modifier: Modifier = Modifier,
) {
    val samplePlaylist = remember {
        listOf(
            VideoItem(
                id = "bbb",
                title = "Big Buck Bunny (Open Movie)",
                subtitle = "Blender Foundation • 1.2M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                durationLabel = "9:56",
            ),
            VideoItem(
                id = "elephants",
                title = "Elephants Dream",
                subtitle = "Blender Open Movie • 840K views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                durationLabel = "10:53",
            ),
            VideoItem(
                id = "sintel",
                title = "Sintel — Fantasy Short Film",
                subtitle = "Blender Studio • 2.4M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                durationLabel = "14:48",
            ),
        )
    }

    val playerState = rememberVideoPlayerState(
        items = samplePlaylist,
        config = VideoPlayerConfig(
            autoHideControlsTimeoutMs = 3_000L,
            seekStepMs = 10_000L,
            autoPlay = true,
        ),
    )

    val miniPlayerState = rememberVideoMiniPlayerState(
        initialMode = MiniPlayerMode.EXPANDED,
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        VideoMiniPlayerContainer(
            playerState = playerState,
            miniPlayerState = miniPlayerState,
            backgroundContent = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Home Feed",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    itemsIndexed(samplePlaylist) { index, item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playerState.playItemAt(index)
                                    miniPlayerState.showExpanded()
                                },
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            },
            expandedDetailsContent = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                ) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = playerState.currentVideo?.title.orEmpty(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = playerState.currentVideo?.subtitle.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Up Next",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    itemsIndexed(samplePlaylist) { index, item ->
                        val isCurrent = index == playerState.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { playerState.playItemAt(index) }
                                .padding(vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCurrent) "▶ ${item.title}" else item.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                )
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

/**
 * Multi-video playlist screen sample:
 * - Portrait: video player pinned on top + scrollable playlist underneath
 * - Fullscreen: vertical swipe up/down (like YouTube Shorts) to jump to next/previous video
 */
@Composable
fun VideoPlaylistShortsSample(
    modifier: Modifier = Modifier,
) {
    val playlist = remember {
        listOf(
            VideoItem(
                id = "bbb",
                title = "Big Buck Bunny (Open Movie)",
                subtitle = "Blender Foundation • 1.2M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                durationLabel = "9:56",
            ),
            VideoItem(
                id = "elephants",
                title = "Elephants Dream",
                subtitle = "Blender Open Movie • 840K views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                durationLabel = "10:53",
            ),
            VideoItem(
                id = "sintel",
                title = "Sintel — Fantasy Short Film",
                subtitle = "Blender Studio • 2.4M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                durationLabel = "14:48",
            ),
            VideoItem(
                id = "tears",
                title = "Tears of Steel",
                subtitle = "Blender Institute • 1.9M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                durationLabel = "12:14",
            ),
        )
    }

    MultipleVideoPlayerScreen(
        playlist = playlist,
        playlistTitle = "Blender Open Movies",
        fullscreenOrientation = FullscreenOrientation.UNSPECIFIED,
        modifier = modifier,
    )
}

/**
 * YouTube Home-style [VideoListScreen] sample showcasing:
 * - Pinned toolbar with title, fixed actions, and overflow menu slots
 * - Scrollable search bar [headerSlot]
 * - Static thumbnail + smooth single-instance muted MP4 previews (auto-play + long-press)
 * - Four thumbnail corner overlay slots & custom bottom item slot
 * - Floating bottom video-count pill overlay
 */
@Composable
fun VideoListScreenSample(
    onOpenVideo: (VideoListItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var columns by remember { mutableIntStateOf(1) }

    val allVideos = remember {
        listOf(
            VideoListItem(
                id = "bbb",
                title = "Big Buck Bunny (Open Movie)",
                subtitle = "Blender Foundation • 1.2M views",
                previewUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                durationLabel = "9:56",
            ),
            VideoListItem(
                id = "elephants",
                title = "Elephants Dream",
                subtitle = "Blender Open Movie • 840K views",
                previewUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                durationLabel = "10:53",
            ),
            VideoListItem(
                id = "sintel",
                title = "Sintel — Fantasy Short Film",
                subtitle = "Blender Studio • 2.4M views",
                previewUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                durationLabel = "14:48",
            ),
        )
    }

    val filteredVideos = remember(allVideos, searchQuery) {
        if (searchQuery.isBlank()) allVideos
        else allVideos.filter { it.title.contains(searchQuery, ignoreCase = true) }
    }

    VideoListScreen(
        items = filteredVideos,
        onItemClick = onOpenVideo,
        modifier = modifier,
        config = VideoListConfig(
            autoPlayPreview = true,
            previewStartDelayMs = 350L,
            enableLongPressPreview = true,
            pinHeader = false,
            columns = columns,
        ),
        titleSlot = {
            Text(
                text = "Home",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        fixedMenuSlot = {
            IconButton(onClick = { /* Cast action */ }) {
                Icon(Icons.Rounded.Cast, contentDescription = "Cast")
            }
        },
        overflowMenuSlot = { dismiss ->
            DropdownMenuItem(
                text = { Text(if (columns == 1) "Switch to 2-column grid" else "Switch to feed view") },
                onClick = {
                    columns = if (columns == 1) 2 else 1
                    dismiss()
                },
            )
        },
        headerSlot = {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search videos…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        },
        thumbnailTopStartOverlay = { _, isPreviewPlaying ->
            if (isPreviewPlaying) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "PREVIEW",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
        bottomOverlaySlot = { scrollInfo ->
            val label = if (scrollInfo.currentVisibleItemIndex >= 0 && scrollInfo.totalItemCount > 0) {
                "${scrollInfo.currentVisibleItemIndex + 1} of ${scrollInfo.totalItemCount}"
            } else {
                "${scrollInfo.totalItemCount} videos"
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.9f),
                tonalElevation = 4.dp,
            ) {
                Text(
                    text = label,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        },
    )
}
