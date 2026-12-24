package co.asssie.qrlibre.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Sets FLAG_SECURE on the activity window for as long as the caller stays in
 * the composition, and clears it when the caller leaves. Only a screen that
 * shows a secret uses it; the rest of the app keeps normal screenshots.
 */
@Composable
internal fun SecureWindowWhileShown() {
    val window = (LocalContext.current as? Activity)?.window
    DisposableEffect(window) {
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
