package co.asssie.qrlibre.email

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Preference for the email watch service and the last sequence it announced.
 *
 * The cursor is separate from the manual sync cursor: a payment synced from the
 * validation screen is still announced by the watch if it has not spoken it.
 */
internal class EmailWatchSetting(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    var lastSeq: Long
        get() = prefs.getLong(KEY_LAST_SEQ, 0)
        set(value) {
            prefs.edit().putLong(KEY_LAST_SEQ, value.coerceAtLeast(0)).apply()
        }

    companion object {
        private const val PREFS = "email_watch"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_SEQ = "last_seq"

        fun start(context: Context) {
            EmailWatchSetting(context).enabled = true
            ContextCompat.startForegroundService(
                context,
                Intent(context, EmailWatchService::class.java),
            )
        }

        fun stop(context: Context) {
            EmailWatchSetting(context).enabled = false
            context.stopService(Intent(context, EmailWatchService::class.java))
        }

        fun isEnabled(context: Context): Boolean = EmailWatchSetting(context).enabled
    }
}
