package co.asssie.qrlibre.notifications

import android.content.Context
import android.util.Log
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.data.preferences.PairingStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Process-wide watchdog for the notification listener binding.
 *
 * A granted listener can stay unbound after a force-stop, a reboot, an app
 * update or a MIUI battery sweep. The old watchdog belonged to
 * `SpeakerService` local mode, so it never ran on a capture phone paired to a
 * speaker/display or with local announcing off; only the single request from
 * `MainActivity.onResume` remained, and MIUI can ignore it.
 *
 * Starting with the application process covers every activation (activity,
 * email watch, boot receiver). The policy only fires for a full capture phone
 * with access granted and no live binding; when it fires it asks once per
 * [REBIND_WATCHDOG_INTERVAL_MS] and logs only the fact.
 */
internal object ListenerRebindWatchdog {
    private const val TAG = "QrLibreRebind"
    private var job: Job? = null

    @Synchronized
    fun ensureStarted(context: Context) {
        if (BuildConfig.LITE) return
        if (job?.isActive == true) return
        val app = context.applicationContext
        val store = PairingStore(app)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        job = scope.launch {
            while (isActive) {
                val needsRebind = shouldRunRebindWatchdog(
                    lite = BuildConfig.LITE,
                    accessGranted = NotificationAccess.isGranted(app),
                    listenerConnected = ListenerConnection.connected.value,
                    role = store.role(),
                )
                if (needsRebind && NotificationAccess.requestRebind(app)) {
                    Log.d(TAG, "listener rebind requested")
                }
                delay(REBIND_WATCHDOG_INTERVAL_MS)
            }
        }
    }
}
