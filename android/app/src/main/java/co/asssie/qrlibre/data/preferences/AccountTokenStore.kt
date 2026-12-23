package co.asssie.qrlibre.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class StoredAccount(
    val accountId: String,
    val email: String,
    val displayName: String?,
    val token: String,
)

/**
 * Stores the personal account session encrypted with a key that never leaves
 * the Android Keystore. Only the bearer token is encrypted; account id, email
 * and cached display name stay in local preferences. Clearing the session also
 * deletes the Keystore key so old ciphertext cannot be recovered.
 */
internal class AccountTokenStore(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasToken(): Boolean = prefs.contains(KEY_TOKEN)

    fun load(): StoredAccount? {
        val encrypted = prefs.getString(KEY_TOKEN, null) ?: return null
        val accountId = prefs.getString(KEY_ACCOUNT_ID, null)?.trim().orEmpty()
        val email = prefs.getString(KEY_EMAIL, null)?.trim().orEmpty()
        val token = decrypt(encrypted)
        val displayName =
            prefs.getString(KEY_DISPLAY_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }
        return if (token.isNullOrBlank() || accountId.isBlank() || email.isBlank()) {
            clear()
            null
        } else {
            StoredAccount(accountId, email, displayName, token)
        }
    }

    fun save(account: StoredAccount): Boolean {
        val encrypted = encrypt(account.token) ?: return false
        val cleanName = account.displayName?.trim()?.take(MAX_NAME_CHARS)
        val editor =
            prefs
                .edit()
                .putString(KEY_TOKEN, encrypted)
                .putString(KEY_ACCOUNT_ID, account.accountId)
                .putString(KEY_EMAIL, account.email.trim().lowercase())
        if (cleanName.isNullOrEmpty()) {
            editor.remove(KEY_DISPLAY_NAME)
        } else {
            editor.putString(KEY_DISPLAY_NAME, cleanName)
        }
        editor.apply()
        return true
    }

    fun updateDisplayName(name: String) {
        val clean = name.trim().take(MAX_NAME_CHARS)
        val editor = prefs.edit()
        if (clean.isEmpty()) {
            editor.remove(KEY_DISPLAY_NAME)
        } else {
            editor.putString(KEY_DISPLAY_NAME, clean)
        }
        editor.apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun encrypt(token: String): String? =
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val ciphertext = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(cipher.iv + ciphertext, Base64.NO_WRAP)
        }.getOrNull()

    private fun decrypt(value: String): String? =
        runCatching {
            val bytes = Base64.decode(value, Base64.NO_WRAP)
            require(bytes.size > IV_BYTES)
            val iv = bytes.copyOfRange(0, IV_BYTES)
            val ciphertext = bytes.copyOfRange(IV_BYTES, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator =
            KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE,
            )
        val builder =
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
        builder.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        builder.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        builder.setKeySize(256)
        generator.init(builder.build())
        return generator.generateKey()
    }

    private companion object {
        const val PREFS = "account_session"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "qr-libre-account-session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val MAX_NAME_CHARS = 80
        const val KEY_TOKEN = "token"
        const val KEY_ACCOUNT_ID = "account_id"
        const val KEY_EMAIL = "email"
        const val KEY_DISPLAY_NAME = "display_name"
    }
}
