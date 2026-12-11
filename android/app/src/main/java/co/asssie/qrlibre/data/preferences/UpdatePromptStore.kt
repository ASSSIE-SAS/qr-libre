package co.asssie.qrlibre.data.preferences
import android.content.Context

/**
 * Remembers the last release the owner chose to skip, so the update dialog
 * asks once per version instead of on every launch. A forced update ignores
 * this value.
 */
internal class UpdatePromptStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dismissedVersion(): String? = prefs.getString(KEY_DISMISSED, null)

    fun dismiss(version: String) {
        prefs.edit().putString(KEY_DISMISSED, version).apply()
    }

    private companion object {
        const val PREFS = "update_prompt"
        const val KEY_DISMISSED = "dismissed_version"
    }
}
