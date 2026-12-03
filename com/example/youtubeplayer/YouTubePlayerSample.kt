package com.example.youtubeplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Minimal standalone usage: drops a 16:9 YouTube-style video player into any Compose layout.
 */
@Composable
fun SimpleInlineYouTubePlayerSample(
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        YouTubeVideoPlayer(
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            title = "Big Buck Bunny",
            subtitle = "Blender Foundation",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )
    }
}

/**
 * Full YouTube-style watch experience sample:
 * - Playlist with Next / Previous navigation
 * - Swipe-down mini-player over a scrollable home feed
 * - Expanded video details & interactive "Up Next" queue
 * - Custom quality/caption hook examples (Media3 auto-discovers adaptive HLS/DASH tracks automatically when null)
 */
@Composable
fun YouTubeWatchScreenSample(
    modifier: Modifier = Modifier,
) {
    val samplePlaylist = remember {
        listOf(
            YouTubeVideoItem(
                id = "bbb",
                title = "Big Buck Bunny (Open Movie)",
                subtitle = "Blender Foundation • 1.2M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            ),
            YouTubeVideoItem(
                id = "elephants",
                title = "Elephants Dream",
                subtitle = "Blender Open Movie • 840K views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            ),
            YouTubeVideoItem(
                id = "sintel",
                title = "Sintel — Fantasy Short Film",
                subtitle = "Blender Studio • 2.4M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            ),
        )
    }

    val playerState = rememberYouTubePlayerState(
        items = samplePlaylist,
        config = YouTubePlayerConfig(
            controlsAutoHideTimeoutMs = 3_000L,
            doubleTapSeekMs = 10_000L,
            autoPlay = true,
        ),
    )

    val miniPlayerState = rememberYouTubeMiniPlayerState(
        initialMode = MiniPlayerMode.EXPANDED,
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        YouTubeMiniPlayerContainer(
            playerState = playerState,
            miniPlayerState = miniPlayerState,
            backgroundContent = {
                // Home Feed visible behind the mini-player when collapsed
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
                        Text(
                            text = "Tap any video to open the player, or tap the mini-player to re-expand.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                // Watch screen details & Up Next queue shown below the expanded player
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
fun YouTubePlaylistShortsSample(
    modifier: Modifier = Modifier,
) {
    val playlist = remember {
        listOf(
            YouTubeVideoItem(
                id = "bbb",
                title = "Big Buck Bunny (Open Movie)",
                subtitle = "Blender Foundation • 1.2M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                durationLabel = "9:56",
            ),
            YouTubeVideoItem(
                id = "elephants",
                title = "Elephants Dream",
                subtitle = "Blender Open Movie • 840K views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                durationLabel = "10:53",
            ),
            YouTubeVideoItem(
                id = "sintel",
                title = "Sintel — Fantasy Short Film",
                subtitle = "Blender Studio • 2.4M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                durationLabel = "14:48",
            ),
            YouTubeVideoItem(
                id = "tears",
                title = "Tears of Steel",
                subtitle = "Blender Institute • 1.9M views",
                mediaUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                durationLabel = "12:14",
            ),
        )
    }

    YouTubePlaylistPlayerScreen(
        playlist = playlist,
        playlistTitle = "Blender Open Movies",
        fullscreenOrientation = FullscreenOrientation.LANDSCAPE,
        modifier = modifier,
    )
}

