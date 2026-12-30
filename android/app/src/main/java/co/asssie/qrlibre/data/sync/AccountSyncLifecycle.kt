package co.asssie.qrlibre.data.sync

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.network.BackendClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Groups the changes of one visit to Settings into a single upload. */
private const val SETTLE_MILLIS = 1_500L

/**
 * Syncs the account each time the app comes to the foreground and shortly
 * after a change made on this phone. [onApplied] runs on the main thread when
 * something arrived from the account.
 */
internal fun ComponentActivity.keepAccountInSync(onApplied: () -> Unit) {
    val storage = AccountSyncStorage(this)
    val sync = AccountSync(storage, BackendClient(signer = DeviceAttestation(applicationContext)))
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            var opening = true
            // Not collectLatest: a run changes the settings itself, and must
            // not cancel its own result. Changes in between are conflated.
            ConfigEvents.version.collect {
                if (!opening) delay(SETTLE_MILLIS)
                val applied = withContext(Dispatchers.IO) { sync.runIfNeeded(opening) }
                opening = false
                if (applied) onApplied()
            }
        }
    }
}

private fun AccountSync.runIfNeeded(opening: Boolean): Boolean {
    val applied = runCatching { (opening || hasPendingChanges()) && run() }.getOrDefault(false)
    if (applied) ConfigEvents.notifyChanged()
    return applied
}
