package co.asssie.qrlibre.data.preferences
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.network.PushToken
import co.asssie.qrlibre.data.persistence.EmailObservationsDb

internal data class StoredDevice(
    val token: String,
    val deviceId: String,
    val merchantId: String,
    val label: String,
)

/**
 * Whether [error] means the stored token is lost for good: the bytes are
 * damaged, or the key that sealed them no longer exists. Anything else is the
 * Keystore not answering, and the same token may open on the next try.
 */
internal fun isUnreadableToken(error: Exception): Boolean =
    error is AEADBadTagException || error is IllegalArgumentException

/**
 * Stores the device token encrypted with a key that never leaves the Android
 * Keystore. The device id, merchant id and sync cursor are not secrets; only
 * the bearer token is encrypted. `clear` also deletes the Keystore key, so an
 * old ciphertext cannot be recovered, and the push token, because Google has no
 * reason to know this phone once it is not linked.
 */
internal class DeviceTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    fun hasToken(): Boolean = prefs.contains(KEY_TOKEN)

    /**
     * The linked device, or null. Only a token that can never be read again
     * ends the pairing: the Keystore also fails for a moment, typically right
     * after a reboot, and that must not unlink a shop in silence. A null with
     * [hasToken] still true is that moment.
     */
    fun load(): StoredDevice? {
        val encrypted = prefs.getString(KEY_TOKEN, null) ?: return null
        val deviceId = prefs.getString(KEY_DEVICE_ID, null) ?: return null
        val merchantId = prefs.getString(KEY_MERCHANT_ID, null) ?: return null
        val label = prefs.getString(KEY_DEVICE_LABEL, null).orEmpty()
        val token = open(encrypted) ?: return null
        return StoredDevice(token, deviceId, merchantId, label)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun open(encrypted: String): String? =
        try {
            decrypt(encrypted)
        } catch (error: Exception) {
            if (isUnreadableToken(error)) clear()
            null
        }

    fun save(device: StoredDevice, lastSeq: Long): Boolean {
        val encrypted = encrypt(device.token) ?: encryptWithNewKey(device.token) ?: return false
        // A new pairing may belong to another merchant: the observations kept
        // for the previous one must never be mirrored into this history.
        forgetObservations()
        prefs.edit()
            .putString(KEY_TOKEN, encrypted)
            .putString(KEY_DEVICE_ID, device.deviceId)
            .putString(KEY_MERCHANT_ID, device.merchantId)
            .putString(KEY_DEVICE_LABEL, device.label)
            .putLong(KEY_LAST_SEQ, lastSeq.coerceAtLeast(0))
            .apply()
        return true
    }

    fun lastSeq(): Long = prefs.getLong(KEY_LAST_SEQ, 0)

    fun setLastSeq(value: Long) {
        prefs.edit().putLong(KEY_LAST_SEQ, value.coerceAtLeast(0)).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
        forgetObservations()
        PushToken.delete()
        DeviceAttestation(appContext).reset()
        deleteKey()
    }

    /** A broken key would refuse every new pairing: start with a new one. */
    private fun encryptWithNewKey(token: String): String? {
        deleteKey()
        return encrypt(token)
    }

    private fun deleteKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    /**
     * The local copy of the observations belongs to the pairing that fetched
     * it, so it goes whenever that pairing is replaced or forgotten.
     */
    private fun forgetObservations() {
        EmailObservationsDb.get(appContext).clear()
    }

    private fun encrypt(token: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(cipher.iv + ciphertext, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        require(bytes.size > IV_BYTES)
        val iv = bytes.copyOfRange(0, IV_BYTES)
        val ciphertext = bytes.copyOfRange(IV_BYTES, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS = "email_validation"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "qr-libre-email-validation"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val KEY_TOKEN = "token"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_MERCHANT_ID = "merchant_id"
        const val KEY_DEVICE_LABEL = "device_label"
        const val KEY_LAST_SEQ = "last_seq"
    }
}
