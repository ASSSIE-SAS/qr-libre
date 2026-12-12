package co.asssie.qrlibre.push

import android.content.Context
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import org.unifiedpush.android.connector.UnifiedPush

/**
 * Registers the app as a UnifiedPush connector (#65, Fase 3).
 *
 * Idempotent and harmless when the distributor (the ntfy app) is not
 * installed: the registration broadcast goes nowhere, nothing is sent, and the
 * poll keeps announcing. The VAPID key is the backend's public key: it ties
 * this registration to the server that may push, so a stranger with the
 * endpoint cannot make the phone announce anything.
 */
internal object PushRegistration {

    /** Backend VAPID public key (RFC 8292), 87 chars, base64url, uncompressed. */
    const val VAPID_PUBLIC_KEY =
        "BNu8iD-sqzwwBaIyNtOu_1EgmFuSGyp2edYVYpIc7KQ8KsoXHIxYNX6BPB1GX64vgLFkUMyWmrmjsdVyCCabUcU"

    /** Asks the distributor for an endpoint when the phone is paired. */
    fun ensureRegistered(context: Context) {
        if (DeviceTokenStore(context).load() == null) return
        runCatching {
            UnifiedPush.register(
                context = context.applicationContext,
                messageForDistributor = "QR Libre",
                vapid = VAPID_PUBLIC_KEY,
            )
        }
    }
}
