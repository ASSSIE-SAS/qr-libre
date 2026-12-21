package co.asssie.qrlibre.data.preferences

import android.content.Context

/**
 * Local, non-secret profile label shown in the home header. Only the part
 * before the @ of the email linked to the device is kept; the full address
 * stays out of the app preferences.
 */
internal class ProfileStore(
    context: Context,
) {
    private val prefs =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun name(): String? = prefs.getString(KEY_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun rememberEmail(email: String) {
        val local =
            email
                .trim()
                .lowercase()
                .substringBefore('@')
                .take(MAX_NAME_CHARS)
        if (local.isNotBlank()) {
            prefs.edit().putString(KEY_NAME, local).apply()
        }
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS = "profile"
        const val KEY_NAME = "user_name"
        const val MAX_NAME_CHARS = 40
    }
}
