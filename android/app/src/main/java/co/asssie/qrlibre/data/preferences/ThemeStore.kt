package co.asssie.qrlibre.data.preferences

import android.content.Context
import co.asssie.qrlibre.data.events.ConfigEvents

/**
 * The owner's light/dark choice, which follows the account when there is one.
 * It defaults to the light theme the app has always shipped, so an existing install does not change
 * appearance until the switch is touched.
 */
class ThemeStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isDark(): Boolean = decodeDarkTheme(prefs.getString(KEY_THEME, null))

    fun setDark(enabled: Boolean) {
        prefs.edit()
            .putString(KEY_THEME, encodeDarkTheme(enabled))
            .apply()
        ConfigEvents.notifyChanged()
    }

    private companion object {
        const val PREFS_NAME = "theme"
        const val KEY_THEME = "dark_theme"
    }
}

internal fun encodeDarkTheme(enabled: Boolean): String = if (enabled) "dark" else "light"

internal fun decodeDarkTheme(value: String?): Boolean = value == "dark"
