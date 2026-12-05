package co.asssie.qrlibre.email

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.asssie.qrlibre.data.DeviceTokenStore

/**
 * Brings the email watch back after a reboot when the owner had it on.
 *
 * The watch is a foreground service, so it already survives the UI being
 * closed; a reboot is the one case where nothing is left to restart it. The
 * receiver only asks when the preference is on and a device is still paired.
 * Android may refuse a foreground start in the background (or at boot on newer
 * releases); the service then stops instead of crashing, and the next time the
 * owner opens the app the watch is asked again.
 */
class EmailWatchBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!EmailWatchSetting.isEnabled(context)) return
        if (DeviceTokenStore(context).load() == null) return
        runCatching { EmailWatchSetting.start(context) }
    }
}
