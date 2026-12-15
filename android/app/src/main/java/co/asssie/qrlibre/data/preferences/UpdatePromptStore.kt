package co.asssie.qrlibre.data.preferences
import android.content.Context
import co.asssie.qrlibre.ui.promptDue

/**
 * Remembers the last release the owner chose to skip, so the update dialog
 * asks once per version instead of on every launch. A forced update ignores
 * this value.
 */
internal class UpdatePromptStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dismissedVersion(): String? = prefs.getString(KEY_DISMISSED, null)

    fun dismiss(version: String) {
        prefs.edit()
            .putString(KEY_DISMISSED, version)
            .putLong(KEY_DISMISSED_AT, System.currentTimeMillis())
            .apply()
    }

    fun shouldPrompt(latest: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        promptDue(
            dismissedVersion = dismissedVersion(),
            dismissedAtMs = prefs.getLong(KEY_DISMISSED_AT, 0L),
            latest = latest,
            nowMs = nowMs,
        )

    private companion object {
        const val PREFS = "update_prompt"
        const val KEY_DISMISSED = "dismissed_version"
        const val KEY_DISMISSED_AT = "dismissed_at"
    }
}
