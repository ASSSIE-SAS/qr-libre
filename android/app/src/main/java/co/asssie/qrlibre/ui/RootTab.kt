package co.asssie.qrlibre.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import co.asssie.qrlibre.R

/**
 * The four root surfaces the bottom bar switches between.
 *
 * Every other destination (Settings, Apps and their children) is pushed on top
 * of one of these, so the bar is only painted while a root is showing.
 */
internal enum class RootTab(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    INICIO(R.string.nav_home, R.drawable.ic_home),
    PORTAFOLIO(R.string.nav_portfolio, R.drawable.ic_portfolio),
    QR(R.string.nav_qr, R.drawable.ic_qr),
    HISTORIAL(R.string.nav_history, R.drawable.ic_list),
}
