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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * YouTube-style overlay controls layer featuring:
 * - Top bar (collapse/exit-fullscreen button, title, captions toggle, settings gear)
 * - Center transport bar (previous, play/pause/replay/retry or buffering spinner, next)
 * - Bottom bar (live elapsed/total timestamp, mute toggle, fullscreen toggle, YouTube red seek bar)
 * - Persistent buffering indicator even when controls are hidden
 */
@Composable
fun YouTubeControlsOverlay(
    state: YouTubePlayerState,
    modifier: Modifier = Modifier,
    showCollapseButton: Boolean = false,
    onCollapseClick: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    onPreviousClick: (() -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
) {
    var scrubPreviewMs by remember { mutableLongStateOf(0L) }
    val displayedPositionMs = if (state.isScrubbing) scrubPreviewMs else state.currentPositionMs

    val hasAnyCaptions = state.availableCaptions.any { !it.isOff }
    val canGoNext = state.hasNext || onNextClick != null
    val canGoPrevious = state.hasPrevious || onPreviousClick != null || state.currentPositionMs > 3_000L

    Box(modifier = modifier.fillMaxSize()) {
        // Show buffering spinner even when the controls overlay is hidden.
        if (state.isBuffering && !state.isControlsVisible) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
                color = Color.White,
                strokeWidth = 3.dp,
            )
        }

        AnimatedVisibility(
            visible = state.isControlsVisible,
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(240)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.60f),
                                0.35f to Color.Black.copy(alpha = 0.28f),
                                0.65f to Color.Black.copy(alpha = 0.28f),
                                1.0f to Color.Black.copy(alpha = 0.72f),
                            ),
                        ),
                    )
                    .padding(
                        horizontal = if (state.isFullscreen) 18.dp else 8.dp,
                        vertical = if (state.isFullscreen) 12.dp else 6.dp,
                    ),
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.isFullscreen || (showCollapseButton && onCollapseClick != null)) {
                        IconButton(
                            onClick = {
                                if (state.isFullscreen) {
                                    state.exitFullscreen()
                                } else {
                                    onCollapseClick?.invoke()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (state.isFullscreen) "Exit fullscreen" else "Minimize player",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                    ) {
                        val title = state.currentVideo?.title.orEmpty()
                        if (title.isNotEmpty()) {
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = if (state.isFullscreen) 16.sp else 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val subtitle = state.currentVideo?.subtitle.orEmpty()
                        if (state.isFullscreen && subtitle.isNotEmpty()) {
                            Text(
                                text = subtitle,
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Captions (CC) quick toggle
                    IconButton(
                        onClick = {
                            if (hasAnyCaptions) {
                                state.toggleCaptions(onCaptionSelected)
                            } else {
                                state.openSettings()
                            }
                        },
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (state.captionsEnabled) {
                                    Icons.Rounded.ClosedCaption
                                } else {
                                    Icons.Rounded.ClosedCaptionOff
                                },
                                contentDescription = if (state.captionsEnabled) "Disable captions" else "Enable captions",
                                tint = if (hasAnyCaptions || state.captionsEnabled) {
                                    Color.White
                                } else {
                                    Color.White.copy(alpha = 0.55f)
                                },
                                modifier = Modifier.size(24.dp),
                            )
                            if (state.captionsEnabled) {
                                Spacer(modifier = Modifier.height(1.dp))
                                Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .height(2.dp)
                                        .background(state.config.accentColor),
                                )
                            }
                        }
                    }

                    // Settings gear
                    IconButton(onClick = { state.openSettings() }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Playback settings",
                            tint = Color.White,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }

                // Center Transport Controls
                if (state.errorMessage != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = state.errorMessage ?: "Playback error",
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.White.copy(alpha = 0.2f))
                                .clickable { state.retry() }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry playback",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Retry",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(if (state.isFullscreen) 40.dp else 28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Previous track button
                        IconButton(
                            onClick = {
                                if (onPreviousClick != null) {
                                    state.notifyUserInteraction()
                                    onPreviousClick()
                                } else {
                                    state.skipToPrevious()
                                }
                            },
                            enabled = canGoPrevious,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.30f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous video",
                                tint = if (canGoPrevious) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(30.dp),
                            )
                        }

                        // Play / Pause / Replay / Buffering center pill
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f))
                                .clickable(enabled = !state.isBuffering) {
                                    state.togglePlayPause()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = Color.White,
                                    strokeWidth = 3.dp,
                                )
                            } else {
                                val (icon, description) = when {
                                    state.isEnded -> Icons.Rounded.Replay to "Replay video"
                                    state.isPlaying -> Icons.Rounded.Pause to "Pause"
                                    else -> Icons.Rounded.PlayArrow to "Play"
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = description,
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }

                        // Next track button
                        IconButton(
                            onClick = {
                                if (onNextClick != null) {
                                    state.notifyUserInteraction()
                                    onNextClick()
                                } else {
                                    state.skipToNext()
                                }
                            },
                            enabled = canGoNext,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.30f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next video",
                                tint = if (canGoNext) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }

                // Bottom Bar: Timestamp, Mute, Fullscreen & Seek Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatDuration(displayedPositionMs),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = " / ${formatDuration(state.durationMs)}",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Mute / Unmute toggle
                        IconButton(
                            onClick = { state.toggleMute() },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (state.isMuted) {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = if (state.isMuted) "Unmute" else "Mute",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp),
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Fullscreen toggle
                        IconButton(
                            onClick = { state.toggleFullscreen() },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (state.isFullscreen) {
                                    Icons.Rounded.FullscreenExit
                                } else {
                                    Icons.Rounded.Fullscreen
                                },
                                contentDescription = if (state.isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    YouTubeSeekBar(
                        currentPositionMs = displayedPositionMs,
                        bufferedPositionMs = state.bufferedPositionMs,
                        durationMs = state.durationMs,
                        accentColor = state.config.accentColor,
                        onScrubStart = {
                            state.isScrubbing = true
                            scrubPreviewMs = state.currentPositionMs
                            state.notifyUserInteraction()
                        },
                        onScrubChange = { previewMs ->
                            scrubPreviewMs = previewMs
                        },
                        onScrubFinished = { finalMs ->
                            state.isScrubbing = false
                            state.seekTo(finalMs)
                        },
                    )
                }
            }
        }
    }
}
