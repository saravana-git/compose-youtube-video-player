package com.example.youtubeplayer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

internal const val ENTER_FULLSCREEN_SWIPE_THRESHOLD = 0.45f
internal const val EXIT_FULLSCREEN_SWIPE_THRESHOLD = 0.42f

/**
 * Computed visual transform values for YouTube's interactive swipe-up-to-enter-fullscreen
 * and swipe-down-to-exit-fullscreen gesture animations.
 */
@Immutable
internal data class FullscreenSwipeVisuals(
    val scale: Float = 1f,
    val translationYDp: Dp = 0.dp,
    val cornerRadiusDp: Dp = 0.dp,
    val backdropAlpha: Float = 1f,
    val hintText: String? = null,
    val isReadyToCommit: Boolean = false,
    val isExitingGesture: Boolean = false,
)

/**
 * Pure animation curve helper mapping swipe drag progress (`0f..1f`) to YouTube-style
 * scale, vertical lift/pull, rounded corners, backdrop fade, and action hint text.
 */
internal fun computeFullscreenSwipeVisuals(
    isFullscreen: Boolean,
    enterProgress: Float,
    exitProgress: Float,
): FullscreenSwipeVisuals {
    val safeEnter = enterProgress.coerceIn(0f, 1f)
    val safeExit = exitProgress.coerceIn(0f, 1f)

    return when {
        !isFullscreen && safeEnter > 0.001f -> {
            val ready = safeEnter >= ENTER_FULLSCREEN_SWIPE_THRESHOLD
            FullscreenSwipeVisuals(
                scale = 1f + safeEnter * 0.10f,
                translationYDp = (-26f * safeEnter).dp,
                cornerRadiusDp = (10f * safeEnter).dp,
                backdropAlpha = (safeEnter * 0.65f).coerceIn(0f, 0.65f),
                hintText = when {
                    ready -> "Release for fullscreen"
                    safeEnter > 0.08f -> "Swipe up for fullscreen"
                    else -> null
                },
                isReadyToCommit = ready,
                isExitingGesture = false,
            )
        }

        isFullscreen && safeExit > 0.001f -> {
            val ready = safeExit >= EXIT_FULLSCREEN_SWIPE_THRESHOLD
            FullscreenSwipeVisuals(
                scale = 1f - safeExit * 0.22f,
                translationYDp = (88f * safeExit).dp,
                cornerRadiusDp = (22f * safeExit).dp,
                backdropAlpha = (1f - safeExit * 0.55f).coerceIn(0.45f, 1f),
                hintText = when {
                    ready -> "Release to exit fullscreen"
                    safeExit > 0.08f -> "Swipe down to exit"
                    else -> null
                },
                isReadyToCommit = ready,
                isExitingGesture = true,
            )
        }

        else -> FullscreenSwipeVisuals(
            backdropAlpha = if (isFullscreen) 1f else 0f,
        )
    }
}

/**
 * Floating translucent pill shown during YouTube's swipe-up-for-fullscreen and
 * swipe-down-to-exit-fullscreen gestures.
 */
@Composable
internal fun YouTubeFullscreenSwipeHintOverlay(
    visuals: FullscreenSwipeVisuals,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val label = visuals.hintText
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = label != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(if (visuals.isExitingGesture) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (visuals.isReadyToCommit) {
                            accentColor.copy(alpha = 0.90f)
                        } else {
                            Color.Black.copy(alpha = 0.72f)
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (visuals.isExitingGesture) {
                        if (visuals.isReadyToCommit) Icons.Rounded.FullscreenExit else Icons.Rounded.KeyboardArrowDown
                    } else {
                        if (visuals.isReadyToCommit) Icons.Rounded.Fullscreen else Icons.Rounded.KeyboardArrowUp
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label.orEmpty(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Handles YouTube-style fullscreen behaviour:
 * - Locks the host [Activity] to sensor landscape when entering fullscreen
 * - Hides system status and navigation bars using transient swipe-to-reveal immersive mode
 * - Restores orientation and system bars on exit or disposal
 * - Intercepts the system Back button to exit fullscreen first
 */
@Composable
fun YouTubeFullscreenEffect(
    isFullscreen: Boolean,
    onExitFullscreen: () -> Unit,
    orientation: FullscreenOrientation = FullscreenOrientation.LANDSCAPE,
) {
    val context = LocalContext.current
    val view = LocalView.current

    BackHandler(enabled = isFullscreen) {
        onExitFullscreen()
    }

    DisposableEffect(isFullscreen, orientation) {
        val activity = context.findActivity()
        val window = activity?.window
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        if (isFullscreen && activity != null && window != null) {
            activity.requestedOrientation = when (orientation) {
                FullscreenOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                FullscreenOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                FullscreenOrientation.UNSPECIFIED -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        } else if (activity != null && window != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.show(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            if (isFullscreen && activity != null && window != null) {
                activity.requestedOrientation = originalOrientation
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
