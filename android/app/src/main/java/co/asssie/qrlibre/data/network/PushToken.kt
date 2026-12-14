package co.asssie.qrlibre.data.network

import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging

/**
 * The only Firebase calls the app makes. They are wrapped so a build without
 * the Firebase configuration (google-services.json absent in a local checkout)
 * fails quietly instead of crashing.
 *
 * Automatic registration is off in the manifest, so Google gives this phone an
 * identifier only when [fetch] is called, which happens after pairing.
 */
internal object PushToken {

    fun fetch(onToken: (String) -> Unit) {
        runCatching {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) task.result?.let(onToken)
            }
        }
    }

    /**
     * Deletes the token and the Firebase installation behind it. Best effort:
     * without network nothing is deleted and unlinking goes on anyway.
     */
    fun delete() {
        runCatching {
            FirebaseMessaging.getInstance().deleteToken().addOnCompleteListener {
                runCatching { FirebaseInstallations.getInstance().delete() }
            }
        }
    }
}
