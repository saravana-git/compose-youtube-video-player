package com.youtubeplayer.components

import com.youtubeplayer.*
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
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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
import kotlinx.coroutines.delay

/**
 * YouTube-style overlay controls layer featuring:
 * - Top bar with conditional back/collapse arrow (hidden in portrait unless requested), title,
 *   custom [topBarActions] slot, captions toggle, and settings gear
 * - Center transport bar (previous, play/pause/replay/retry or buffering spinner, next)
 * - Bottom bar with live timestamps, custom [bottomBarActions] slot, mute toggle, fullscreen toggle,
 *   and custom themed [YouTubeSeekBar]
 */
@Composable
fun YouTubeControlsOverlay(
    state: YouTubePlayerState,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    colors: YouTubePlayerColors = YouTubePlayerDefaults.colors(),
    isFullscreen: Boolean = state.isFullscreen,
    currentIndex: Int = state.currentIndex,
    queueSize: Int = maxOf(state.playlist.size, 1),
    showCollapseButton: Boolean = false,
    onCollapseClick: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onToggleFullscreen: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    onPreviousClick: (() -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomBarActions: (@Composable RowScope.() -> Unit)? = null,
) {
    var scrubPreviewMs by remember { mutableLongStateOf(0L) }
    val displayedPositionMs = if (state.isScrubbing) scrubPreviewMs else state.currentPositionMs

    val resolvedTitle = title ?: state.currentVideo?.title.orEmpty()
    val resolvedSubtitle = subtitle ?: state.currentVideo?.subtitle.orEmpty()

    val hasAnyCaptions = state.availableCaptions.any { !it.isOff }
    val canGoNext = currentIndex < queueSize - 1 || state.hasNext
    val canGoPrevious = currentIndex > 0 || state.hasPrevious || state.currentPositionMs > 3_000L

    val showTopLeadingButton = isFullscreen || (showCollapseButton && onCollapseClick != null)

    val topScrim = colors.overlayBackground.copy(alpha = (colors.overlayBackground.alpha * 0.85f).coerceIn(0f, 1f))
    val midScrim = colors.overlayBackground.copy(alpha = (colors.overlayBackground.alpha * 0.40f).coerceIn(0f, 1f))
    val bottomScrim = colors.overlayBackground

    // Delay the center buffering spinner by `loadingSpinnerDelayMs` (default 450ms) so fast
    // video switches and millisecond rebuffers never flash a jarring spinner over the poster/frame.
    var showDelayedBufferingSpinner by remember { mutableStateOf(false) }
    val shouldBufferSpinner = state.isBuffering && !state.areControlsVisible
    LaunchedEffect(shouldBufferSpinner, state.config.loadingSpinnerDelayMs) {
        if (shouldBufferSpinner) {
            val delayMs = state.config.loadingSpinnerDelayMs
            if (delayMs > 0L) delay(delayMs)
            showDelayedBufferingSpinner = true
        } else {
            showDelayedBufferingSpinner = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = showDelayedBufferingSpinner,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(100)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(44.dp),
                color = Color.White,
                strokeWidth = 3.dp,
            )
        }

        AnimatedVisibility(
            visible = state.areControlsVisible,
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
                                0.0f to topScrim,
                                0.35f to midScrim,
                                0.65f to midScrim,
                                1.0f to bottomScrim,
                            ),
                        ),
                    )
                    .padding(
                        horizontal = if (isFullscreen) 18.dp else 8.dp,
                        vertical = if (isFullscreen) 12.dp else 6.dp,
                    ),
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showTopLeadingButton) {
                        IconButton(
                            onClick = {
                                if (isFullscreen) {
                                    when {
                                        onBack != null -> onBack()
                                        onToggleFullscreen != null -> onToggleFullscreen()
                                        else -> state.exitFullscreen()
                                    }
                                } else {
                                    onCollapseClick?.invoke()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = if (isFullscreen && onBack != null) {
                                    Icons.AutoMirrored.Rounded.ArrowBack
                                } else {
                                    Icons.Rounded.KeyboardArrowDown
                                },
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Minimize player",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                    ) {
                        if (resolvedTitle.isNotEmpty()) {
                            Text(
                                text = resolvedTitle,
                                color = Color.White,
                                fontSize = if (isFullscreen) 16.sp else 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isFullscreen && resolvedSubtitle.isNotEmpty()) {
                            Text(
                                text = resolvedSubtitle,
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Consumer custom top bar actions slot (positioned next to CC & settings gear)
                    topBarActions?.invoke(this)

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
                                        .background(colors.accentColor),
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
                        horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 40.dp else 28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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

                // Bottom Bar: Timestamp, custom slot, Mute, Fullscreen & Seek Bar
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

                        // Consumer custom bottom bar actions slot (badges/buttons)
                        bottomBarActions?.invoke(this)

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

                        IconButton(
                            onClick = {
                                if (onToggleFullscreen != null) {
                                    state.notifyUserInteraction()
                                    onToggleFullscreen()
                                } else {
                                    state.toggleFullscreen()
                                }
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) {
                                    Icons.Rounded.FullscreenExit
                                } else {
                                    Icons.Rounded.Fullscreen
                                },
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    YouTubeSeekBar(
                        currentPositionMs = displayedPositionMs,
                        bufferedPositionMs = state.bufferedPositionMs,
                        durationMs = state.durationMs,
                        colors = colors,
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
