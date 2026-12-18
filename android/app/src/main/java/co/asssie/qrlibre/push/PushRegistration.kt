package co.asssie.qrlibre.push

import android.content.Context
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.PushToken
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
        val appContext = context.applicationContext
        PushToken.fetch { token -> registerToken(appContext, token) }
    }

    /**
     * Sends one token, from `ensureRegistered` or from `onNewToken`. A token
     * that arrives once the phone is no longer linked is deleted instead.
     */
    fun registerToken(context: Context, token: String) {
        val device = DeviceTokenStore(context).load()
        if (device == null) {
            PushToken.delete()
            return
        }
        thread(name = "fcm-token") {
            BackendClient(signer = DeviceAttestation(context)).registerPush(device.token, token)
        }
    }
}
