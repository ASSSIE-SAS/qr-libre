package co.asssie.qrlibre.ui

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Whether the system wants animations. MIUI and AOSP expose the animator
 * duration scale; zero means the user turned animations off, and every screen
 * change then has to be instant instead of a slower fade.
 */
@Composable
internal fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
}

/**
 * Screen change used by the shell for pushed screens. [direction] is -1 going
 * back, 1 going forward.
 *
 * The curve is Material's emphasized decelerate: it launches quickly and
 * settles slowly, so the incoming screen reads as arriving instead of
 * blinking. The outgoing screen keeps a shorter, calmer fade so the two
 * never look like they fight, and both travel a real distance (a tenth of
 * the width) without crossing the whole screen.
 */
internal val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

internal fun sectionTransition(direction: Int, motionEnabled: Boolean): ContentTransform {
    if (!motionEnabled) return EnterTransition.None togetherWith ExitTransition.None
    val enter = fadeIn(tween(durationMillis = 260, easing = EmphasizedDecelerate)) +
        slideInHorizontally(
            animationSpec = tween(durationMillis = 340, easing = EmphasizedDecelerate),
        ) { width -> direction * width / 10 }
    val exit = fadeOut(tween(durationMillis = 200, easing = LinearOutSlowInEasing)) +
        slideOutHorizontally(
            animationSpec = tween(durationMillis = 340, easing = EmphasizedDecelerate),
        ) { width -> -direction * width / 20 }
    return enter togetherWith exit
}
