package co.asssie.qrlibre.push

import android.content.Intent
import androidx.core.content.ContextCompat
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.email.EMAIL_WATCH_ACTION_PUSH
import co.asssie.qrlibre.email.EmailWatchService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/**
 * UnifiedPush connector (#65, Fase 3). The distributor (the ntfy app) keeps the
 * connection and wakes QR Libre even when it is closed; the library's own
 * receiver forwards these events here.
 *
 * The push is **empty on purpose**: it only says that there is something new,
 * so the app always reads the payment through the authenticated API.
 */
class QrLibrePushService : PushService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The distributor gave us an endpoint: send it to the backend so it can
     * wake this phone. Only Web Push distributors hand out the keys, and the
     * backend needs them to sign; without keys nothing is registered and the
     * poll fallback keeps announcing.
     */
    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        val keys = endpoint.pubKeySet ?: return
        val device = DeviceTokenStore(this).load() ?: return
        scope.launch {
            BackendClient().registerPush(device.token, endpoint.url, keys.pubKey, keys.auth)
        }
    }

    /**
     * An empty message arrived: poll now instead of waiting for the next
     * interval. If the system refuses the foreground start (background
     * restrictions), the scheduled poll covers the notice, so nothing is lost.
     */
    override fun onMessage(message: PushMessage, instance: String) {
        val intent = Intent(this, EmailWatchService::class.java)
            .setAction(EMAIL_WATCH_ACTION_PUSH)
        runCatching { ContextCompat.startForegroundService(this, intent) }
    }

    /** No distributor, no network: the poll fallback is still in charge. */
    override fun onRegistrationFailed(reason: FailedReason, instance: String) = Unit

    /** The distributor dropped this instance: the backend drops a dead endpoint on its own. */
    override fun onUnregistered(instance: String) = Unit
}
