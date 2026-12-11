package co.asssie.qrlibre.data.persistence
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Seals short secrets with an AES-256-GCM key that never leaves the Android
 * Keystore. Values written before this existed are plain base64url and stay
 * readable; [open] returns them unchanged so an upgrade does not unpair a
 * phone, and a legacy value is re-sealed the next time it is written.
 *
 * AES-256 is a symmetric cipher: Shor does not break it, and Grover only
 * halves its margin, so it keeps about 128-bit security in a post-quantum
 * setting. The post-quantum weak links are the asymmetric pieces around it
 * (the TLS handshake and the APK signature), not this at-rest encryption.
 */
internal object KeystoreSecrets {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "qr-libre-pairing-secret"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val PREFIX = "v2:"

    fun isSealed(value: String): Boolean = value.startsWith(PREFIX)

    /** Encrypts [plaintext], or returns null when the Keystore is unavailable. */
    fun seal(plaintext: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        PREFIX + Base64.encodeToString(cipher.iv + ciphertext, Base64.NO_WRAP)
    }.getOrNull()

    /**
     * Decrypts a sealed value and returns a legacy plaintext value unchanged.
     * A sealed value that cannot be decrypted (lost key) yields null so the
     * caller treats the data as missing instead of trusting garbage.
     */
    fun open(value: String): String? {
        if (!isSealed(value)) return value
        return runCatching {
            val bytes = Base64.decode(value.removePrefix(PREFIX), Base64.NO_WRAP)
            require(bytes.size > IV_BYTES)
            val iv = bytes.copyOfRange(0, IV_BYTES)
            val ciphertext = bytes.copyOfRange(IV_BYTES, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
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
}
