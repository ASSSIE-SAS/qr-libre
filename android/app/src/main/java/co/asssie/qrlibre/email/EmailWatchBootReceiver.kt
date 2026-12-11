package co.asssie.qrlibre.email

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.LegalStore
/**
 * Brings the email watch back after a reboot when the owner had it on.
 *
 * The watch is a foreground service, so it already survives the UI being
 * closed; a reboot is the one case where nothing is left to restart it. The
 * receiver only asks when the preference is on, a device is still paired and
 * the current legal version has been accepted. When Android restricts a
 * background start on newer releases, a status notification tells the owner
 * to reopen the app instead of falling back to a time-limited `dataSync` type.
 */
class EmailWatchBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!EmailWatchSetting.isEnabled(context)) return
        if (DeviceTokenStore(context).load() == null) return
        if (!canStartEmailWatch(LegalStore(context).acceptedVersion())) {
            notifyEmailWatchAlert(
                context,
                R.string.email_watch_legal_title,
                R.string.email_watch_legal_text,
            )
            return
        }
        try {
            EmailWatchSetting.start(context)
        } catch (_: Exception) {
            notifyEmailWatchAlert(
                context,
                R.string.email_watch_boot_paused_title,
                R.string.email_watch_boot_paused_text,
            )
        }
    }
}
