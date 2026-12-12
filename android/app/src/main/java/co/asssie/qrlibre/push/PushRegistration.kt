package co.asssie.qrlibre.push

import android.content.Context
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import kotlin.concurrent.thread

/**
 * FCM registration (#65). The token identifies this app on this phone: the
 * backend needs it to wake QR Libre, which needs no extra app installed.
 *
 * Sending it is best effort. Without Play Services, without Firebase
 * configured, or without network, nothing happens and the periodic poll keeps
 * announcing the payments.
 */
internal object PushRegistration {

    /** Asks FCM for the current token and sends it to the backend. */
    fun ensureRegistered(context: Context) {
        if (DeviceTokenStore(context).load() == null) return
        runCatching {
            FirebaseMessagingHolder.token(context) { token ->
                registerToken(context.applicationContext, token)
            }
        }
    }

    /** Sends one token, from `ensureRegistered` or from `onNewToken`. */
    fun registerToken(context: Context, token: String) {
        val device = DeviceTokenStore(context).load() ?: return
        thread(name = "fcm-token") {
            BackendClient().registerPush(device.token, token)
        }
    }
}

/**
 * The one Firebase call we need, wrapped so a build without the Firebase
 * configuration (google-services.json absent in a local checkout) fails quietly
 * instead of crashing at startup.
 */
private object FirebaseMessagingHolder {
    fun token(context: Context, onToken: (String) -> Unit) {
        com.google.firebase.messaging.FirebaseMessaging.getInstance().token
            .addOnCompleteListener { task ->
                if (task.isSuccessful) task.result?.let(onToken)
            }
    }
}
