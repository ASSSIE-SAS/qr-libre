package co.asssie.qrlibre.email

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Preference for the email watch service and the last sequence it announced.
 *
 * The cursor is separate from the manual sync cursor: a payment synced from the
 * validation screen is still announced by the watch if it has not spoken it.
 *
 * The cursor is stored together with the pairing it was read with (see
 * [cursorOwner]). The backend numbers each merchant's payments from 1, so a
 * cursor left over from another pairing would silently skip the new one's
 * first payments; [bindCursor] drops it, and [resetCursor] is called whenever
 * the device token is cleared or replaced.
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

    /**
     * Binds the cursor to [owner] and returns it. A cursor written for another
     * pairing is discarded, so the watch starts from zero (and primes) instead
     * of reusing a sequence that belongs to a different device token.
     */
    fun bindCursor(owner: String): Long {
        val storedOwner = prefs.getString(KEY_CURSOR_OWNER, null)
        val cursor = ownedCursor(storedOwner, lastSeq, owner)
        if (storedOwner != owner) {
            prefs.edit()
                .putString(KEY_CURSOR_OWNER, owner)
                .putLong(KEY_LAST_SEQ, cursor)
                .commit()
        }
        return cursor
    }

    /**
     * Forgets the cursor and the pairing it belonged to. The owner is set to
     * [NO_OWNER] rather than removed, so a late write from a watch still
     * running on the old token can never be adopted as a legacy cursor.
     */
    fun resetCursor() {
        prefs.edit()
            .remove(KEY_LAST_SEQ)
            .putString(KEY_CURSOR_OWNER, NO_OWNER)
            .commit()
    }

    companion object {
        private const val PREFS = "email_watch"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_SEQ = "last_seq"
        private const val KEY_CURSOR_OWNER = "cursor_owner"

        /** Owner after a reset; [cursorOwner] never produces it. */
        private const val NO_OWNER = ""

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

        /**
         * Call whenever the device token is cleared or replaced (unpair,
         * revoked token, new pairing): the next pairing must start from zero.
         */
        fun resetCursor(context: Context) {
            EmailWatchSetting(context).resetCursor()
        }
    }
}
