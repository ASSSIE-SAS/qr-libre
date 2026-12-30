package co.asssie.qrlibre.data.preferences

import android.content.Context
import java.io.File

/**
 * Non-secret profile data shown in the home header and the Mi cuenta screen:
 * display name, contact email and a small avatar copy. With an account signed
 * in, AccountSync keeps the name and the avatar the same on every phone.
 */
internal class ProfileStore(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun name(): String? =
        prefs.getString(KEY_DISPLAY_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }
            ?: prefs.getString(KEY_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setDisplayName(value: String) {
        val clean = value.trim().take(MAX_NAME_CHARS)
        val editor = prefs.edit()
        if (clean.isBlank()) {
            editor.remove(KEY_DISPLAY_NAME)
        } else {
            editor.putString(KEY_DISPLAY_NAME, clean)
        }
        editor.apply()
    }

    fun email(): String? = prefs.getString(KEY_EMAIL, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setEmail(value: String) {
        val clean = value.trim().lowercase().take(EMAIL_MAX_CHARS)
        val editor = prefs.edit()
        if (clean.isBlank()) {
            editor.remove(KEY_EMAIL)
        } else {
            editor.putString(KEY_EMAIL, clean)
        }
        editor.apply()
    }

    fun rememberEmail(email: String) {
        val normalized = email.trim().lowercase()
        setEmail(normalized)
        val local = normalized.substringBefore('@').take(MAX_NAME_CHARS)
        if (local.isNotBlank()) {
            prefs.edit().putString(KEY_NAME, local).apply()
        }
    }

    fun avatarFile(): File = File(appContext.filesDir, AVATAR_FILE)

    /** Replaces the avatar in one step, so a reader never sees half a file. */
    fun saveAvatar(image: ByteArray): Boolean =
        runCatching {
            val temporary = File(appContext.filesDir, "$AVATAR_FILE.tmp")
            temporary.writeBytes(image)
            temporary.renameTo(avatarFile())
        }.getOrDefault(false)

    /** Drops cached account name and email but keeps the local avatar. */
    fun clearAccountCache() {
        prefs
            .edit()
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_NAME)
            .remove(KEY_EMAIL)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
        avatarFile().delete()
    }

    private companion object {
        const val PREFS = "profile"
        const val KEY_NAME = "user_name"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_EMAIL = "email"
        const val AVATAR_FILE = "profile_avatar.jpg"
        const val MAX_NAME_CHARS = 40
        const val EMAIL_MAX_CHARS = 254
    }
}
