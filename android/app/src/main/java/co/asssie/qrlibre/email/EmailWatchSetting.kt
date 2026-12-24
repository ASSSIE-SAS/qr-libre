package co.asssie.qrlibre.email

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.speaker.hasNotificationPermission
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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
        // On by default: a merchant who just paired expects the email notices to
        // sound without flipping a switch first. Pairing still gates it (the
        // service needs a device token), and the toggle can turn it off.
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    var lastSeq: Long
        get() = prefs.getLong(KEY_LAST_SEQ, 0)
        set(value) {
            prefs.edit().putLong(KEY_LAST_SEQ, value.coerceAtLeast(0)).apply()
        }

    /** Whether the bound pairing already drained the backend's old history. */
    var primed: Boolean
        get() = prefs.getBoolean(KEY_PRIMED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PRIMED, value).apply()
        }

    /**
     * When the running watch lost the server, or null with no known outage.
     * The service writes it and clears it when it starts and stops.
     */
    var offlineSince: Long?
        get() = prefs.getLong(KEY_OFFLINE_SINCE, 0).takeIf { it > 0 }
        set(value) {
            prefs.edit().putLong(KEY_OFFLINE_SINCE, value ?: 0).apply()
        }

    /** [offlineSince] now and on every change, for the screens. */
    fun offlineSinceUpdates(): Flow<Long?> =
        callbackFlow {
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == KEY_OFFLINE_SINCE) trySend(offlineSince)
                }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            send(offlineSince)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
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
                .remove(KEY_PRIMED)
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
            .remove(KEY_PRIMED)
            .putString(KEY_CURSOR_OWNER, NO_OWNER)
            .commit()
    }

    companion object {
        private const val PREFS = "email_watch"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_SEQ = "last_seq"
        private const val KEY_CURSOR_OWNER = "cursor_owner"
        private const val KEY_PRIMED = "primed"
        private const val KEY_OFFLINE_SINCE = "offline_since"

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

internal fun canStartEmailWatch(acceptedLegalVersion: Int): Boolean =
    LegalGate.canUseDataFeatures(acceptedLegalVersion)

/**
 * Whether an empty push has anything to wake. The push's only job is to make
 * a running watch poll right now; with the watch off or no device linked
 * there is nothing to poll, and starting the foreground service would only
 * take its early exit — the exit that crashed 0.8.13 when it ran before
 * [android.app.Service.startForeground] fulfilled the
 * startForegroundService() contract.
 */
internal fun shouldWakeWatchOnPush(watchEnabled: Boolean, hasDevice: Boolean): Boolean =
    watchEnabled && hasDevice

internal fun shouldPromptLegalAcceptanceOnLaunch(
    watchEnabled: Boolean,
    hasToken: Boolean,
    acceptedLegalVersion: Int,
): Boolean = watchEnabled && hasToken && LegalGate.needsAcceptance(acceptedLegalVersion)

/**
 * Posts a status notification on the email-watch alert channel so background
 * restrictions or a required legal re-acceptance never silence the watch
 * without telling the owner.
 */
internal fun notifyEmailWatchAlert(
    context: Context,
    @StringRes titleRes: Int,
    @StringRes textRes: Int,
) {
    if (!hasNotificationPermission(context)) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    manager.createNotificationChannel(
        NotificationChannel(
            ALERT_CHANNEL_ID,
            context.getString(R.string.email_watch_alert_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.email_watch_alert_channel_description)
        },
    )
    val open = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val body = context.getString(textRes)
    val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_bell)
        .setContentTitle(context.getString(titleRes))
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setContentIntent(open)
        .setAutoCancel(true)
        .setCategory(Notification.CATEGORY_STATUS)
        .build()
    manager.notify(ALERT_NOTIFICATION_ID, notification)
}

private const val ALERT_CHANNEL_ID = "email_watch_alerts"
private const val ALERT_NOTIFICATION_ID = 43
