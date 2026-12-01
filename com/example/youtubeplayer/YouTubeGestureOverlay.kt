package com.example.youtubeplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Pure state machine helper for cumulative YouTube double-tap seek logic
 * (e.g., rapid taps accumulate 10s -> 20s -> 30s on the same side).
 */
internal data class DoubleTapSeekState(
    val direction: SeekDirection? = null,
    val accumulatedSeconds: Int = 0,
    val tapOrigin: Offset = Offset.Zero,
    val rippleNonce: Int = 0,
) {
    fun registerSeek(
        newDirection: SeekDirection,
        stepSeconds: Int,
        origin: Offset,
    ): DoubleTapSeekState {
        val nextSeconds = if (direction == newDirection) {
            accumulatedSeconds + stepSeconds
        } else {
            stepSeconds
        }
        return DoubleTapSeekState(
            direction = newDirection,
            accumulatedSeconds = nextSeconds,
            tapOrigin = origin,
            rippleNonce = rippleNonce + 1,
        )
    }
}

/**
 * Transparent gesture layer covering the video surface:
 * - Single tap toggles the controls overlay (or continues rapid cumulative seeking while an overlay is active)
 * - Double tap on left third seeks backward by [seekStepMs]
 * - Double tap on right third seeks forward by [seekStepMs]
 * - Double tap on center zone invokes [onCenterDoubleTap]
 * - Renders YouTube's iconic curved arc, expanding tap ripple, staggered animated chevrons, and seconds label
 */
@Composable
fun YouTubeGestureOverlay(
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (SeekDirection, Long) -> Unit,
    modifier: Modifier = Modifier,
    onCenterDoubleTap: (() -> Unit)? = null,
    seekStepMs: Long = 10_000L,
    continuationWindowMs: Long = 750L,
    enabled: Boolean = true,
) {
    var seekState by remember { mutableStateOf(DoubleTapSeekState()) }
    var hideTriggerNonce by remember { mutableIntStateOf(0) }

    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val latestOnCenterDoubleTap by rememberUpdatedState(onCenterDoubleTap)
    val stepSeconds = (seekStepMs / 1_000L).toInt().coerceAtLeast(1)

    // Auto-dismiss seek indicator after continuation window expires.
    LaunchedEffect(hideTriggerNonce) {
        if (seekState.direction != null) {
            delay(continuationWindowMs)
            seekState = DoubleTapSeekState()
        }
    }

    fun triggerSeek(direction: SeekDirection, origin: Offset) {
        seekState = seekState.registerSeek(
            newDirection = direction,
            stepSeconds = stepSeconds,
            origin = origin,
        )
        hideTriggerNonce++
        val deltaMs = if (direction == SeekDirection.FORWARD) seekStepMs else -seekStepMs
        latestOnDoubleTapSeek(direction, deltaMs)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (enabled) {
                    Modifier.pointerInput(seekStepMs) {
                        detectTapGestures(
                            onTap = { offset ->
                                val activeDir = seekState.direction
                                val zoneWidth = size.width.toFloat()
                                val tappedDirection = when {
                                    offset.x < zoneWidth * 0.38f -> SeekDirection.BACKWARD
                                    offset.x > zoneWidth * 0.62f -> SeekDirection.FORWARD
                                    else -> null
                                }
                                // Just like YouTube: single taps on the active side keep adding ±10s!
                                if (activeDir != null && activeDir == tappedDirection) {
                                    triggerSeek(activeDir, offset)
                                } else {
                                    latestOnSingleTap()
                                }
                            },
                            onDoubleTap = { offset ->
                                val width = size.width.toFloat()
                                when {
                                    offset.x < width * 0.38f -> triggerSeek(SeekDirection.BACKWARD, offset)
                                    offset.x > width * 0.62f -> triggerSeek(SeekDirection.FORWARD, offset)
                                    else -> latestOnCenterDoubleTap?.invoke() ?: latestOnSingleTap()
                                }
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        val currentDirection = seekState.direction

        // Left (Rewind) visual feedback
        AnimatedVisibility(
            visible = currentDirection == SeekDirection.BACKWARD,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.46f),
        ) {
            DoubleTapSeekFeedback(
                direction = SeekDirection.BACKWARD,
                seconds = seekState.accumulatedSeconds,
                tapOrigin = seekState.tapOrigin,
                rippleNonce = seekState.rippleNonce,
            )
        }

        // Right (Forward) visual feedback
        AnimatedVisibility(
            visible = currentDirection == SeekDirection.FORWARD,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.46f),
        ) {
            DoubleTapSeekFeedback(
                direction = SeekDirection.FORWARD,
                seconds = seekState.accumulatedSeconds,
                tapOrigin = seekState.tapOrigin,
                rippleNonce = seekState.rippleNonce,
            )
        }
    }
}

@Composable
internal fun DoubleTapSeekFeedback(
    direction: SeekDirection,
    seconds: Int,
    tapOrigin: Offset,
    rippleNonce: Int,
) {
    val rippleProgress = remember { Animatable(0f) }

    LaunchedEffect(rippleNonce) {
        rippleProgress.snapTo(0f)
        rippleProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 480, easing = LinearEasing),
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Curved YouTube-style arc clipped to this half of the player.
            val arcPath = Path().apply {
                val oval = if (direction == SeekDirection.BACKWARD) {
                    Rect(
                        left = -size.width * 0.85f,
                        top = -size.height * 0.25f,
                        right = size.width * 0.96f,
                        bottom = size.height * 1.25f,
                    )
                } else {
                    Rect(
                        left = size.width * 0.04f,
                        top = -size.height * 0.25f,
                        right = size.width * 1.85f,
                        bottom = size.height * 1.25f,
                    )
                }
                addOval(oval)
            }

            clipPath(arcPath) {
                drawRect(color = Color.White.copy(alpha = 0.16f))

                // Expanding translucent ripple centered near the user's tap point.
                val localCenter = if (direction == SeekDirection.BACKWARD) {
                    Offset(
                        x = tapOrigin.x.coerceIn(0f, size.width),
                        y = tapOrigin.y.coerceIn(0f, size.height),
                    )
                } else {
                    Offset(
                        x = (size.width * 0.55f),
                        y = tapOrigin.y.coerceIn(0f, size.height),
                    )
                }
                val maxRadius = size.maxDimension * 0.95f
                val progress = rippleProgress.value
                drawCircle(
                    color = Color.White.copy(alpha = (1f - progress) * 0.26f),
                    radius = maxRadius * progress,
                    center = localCenter,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedSeekChevrons(direction = direction)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "$seconds seconds",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun AnimatedSeekChevrons(direction: SeekDirection) {
    val infiniteTransition = rememberInfiniteTransition(label = "seekChevrons")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "chevronPhase",
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 3) {
            // Forward lights left-to-right (0 -> 1 -> 2); Backward lights right-to-left (2 -> 1 -> 0).
            val order = if (direction == SeekDirection.FORWARD) i else (2 - i)
            val distance = ((phase - order) % 3f + 3f) % 3f
            val alpha = when {
                distance < 1f -> 0.35f + 0.65f * distance
                distance < 2f -> 1f - 0.65f * (distance - 1f)
                else -> 0.35f
            }.coerceIn(0.25f, 1f)

            Canvas(modifier = Modifier.size(width = 14.dp, height = 18.dp)) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    if (direction == SeekDirection.FORWARD) {
                        moveTo(w * 0.25f, h * 0.15f)
                        lineTo(w * 0.8f, h * 0.5f)
                        lineTo(w * 0.25f, h * 0.85f)
                    } else {
                        moveTo(w * 0.75f, h * 0.15f)
                        lineTo(w * 0.2f, h * 0.5f)
                        lineTo(w * 0.75f, h * 0.85f)
                    }
                }
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = alpha),
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}
