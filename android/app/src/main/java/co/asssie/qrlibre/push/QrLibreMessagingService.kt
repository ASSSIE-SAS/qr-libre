package co.asssie.qrlibre.push

import android.content.Intent
import androidx.core.content.ContextCompat
import co.asssie.qrlibre.email.EMAIL_WATCH_ACTION_PUSH
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.email.EmailWatchService
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.email.shouldPollOnPush
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * FCM entry point (#65). Google Play Services keeps the connection and wakes
 * the app even when it is closed; this service is declared in the manifest and
 * receives the events.
 *
 * The push is **empty on purpose** (data only, `{"type": "observation"}`): the
 * app always reads the payment through the authenticated API.
 */
class QrLibreMessagingService : FirebaseMessagingService() {

    /** FCM rotates the token; the backend must always hold the current one. */
    override fun onNewToken(token: String) {
        PushRegistration.registerToken(this, token)
    }

    /**
     * A content-less message arrived: poll now instead of waiting for the next
     * interval. When the watch is off or no device is linked the push has
     * nothing to wake, so the service is never started: a foreground service
     * that would only take its early exit once left the startForeground()
     * contract unfulfilled and crashed the app. If the system refuses the
     * foreground start (background restrictions), the scheduled poll covers
     * the notice, so nothing is lost.
     */
    override fun onMessageReceived(message: RemoteMessage) {
        val poll = shouldPollOnPush(
            watchEnabled = EmailWatchSetting.isEnabled(this),
            hasToken = DeviceTokenStore(this).hasToken(),
            acceptedLegalVersion = LegalStore(this).acceptedVersion(),
        )
        if (!poll) return
        val intent = Intent(this, EmailWatchService::class.java)
            .setAction(EMAIL_WATCH_ACTION_PUSH)
        runCatching { ContextCompat.startForegroundService(this, intent) }
    }
}
