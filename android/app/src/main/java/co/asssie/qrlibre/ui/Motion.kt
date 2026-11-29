package co.asssie.qrlibre.ui

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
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
 * Screen change used by the shell: the outgoing screen fades out a little
 * faster than the incoming one fades and slides in, so the two never look like
 * they fight. [direction] is -1 going back, 1 going forward.
 *
 * A short distance (a twentieth of the width) keeps the motion perceptible
 * without making the content travel across the screen.
 */
internal fun sectionTransition(direction: Int, motionEnabled: Boolean): ContentTransform {
    if (!motionEnabled) return EnterTransition.None togetherWith ExitTransition.None
    val enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
        slideInHorizontally(
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        ) { width -> direction * width / 20 }
    val exit = fadeOut(tween(durationMillis = 130, easing = FastOutSlowInEasing)) +
        slideOutHorizontally(
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        ) { width -> -direction * width / 28 }
    return enter togetherWith exit
}
