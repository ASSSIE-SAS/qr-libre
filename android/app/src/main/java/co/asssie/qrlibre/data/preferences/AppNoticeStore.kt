package co.asssie.qrlibre.data.preferences

import android.content.Context

/** Remembers which remote notice the owner already dismissed. */
internal class AppNoticeStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dismissedId(): String? = prefs.getString(KEY_DISMISSED, null)

    fun dismiss(id: String) {
        prefs.edit().putString(KEY_DISMISSED, id).apply()
    }

    private companion object {
        const val PREFS = "app_notice"
        const val KEY_DISMISSED = "dismissed_id"
    }
}
