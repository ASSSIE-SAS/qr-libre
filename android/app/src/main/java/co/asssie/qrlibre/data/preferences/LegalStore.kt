package co.asssie.qrlibre.data.preferences
import android.content.Context
import co.asssie.qrlibre.domain.LegalGate

/** Persists which legal version the user accepted, and when. */
class LegalStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun acceptedVersion(): Int = preferences.getInt(KEY_VERSION, 0)

    fun acceptedAt(): Long = preferences.getLong(KEY_AT, 0L)

    fun syncedVersion(): Int = preferences.getInt(KEY_SYNCED_VERSION, 0)

    fun markAccepted(
        version: Int = LegalGate.LEGAL_VERSION,
        at: Long = System.currentTimeMillis(),
    ) {
        preferences.edit().putInt(KEY_VERSION, version).putLong(KEY_AT, at).apply()
    }

    fun markSynced(version: Int) {
        preferences.edit().putInt(KEY_SYNCED_VERSION, version).apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "legal"
        const val KEY_VERSION = "accepted_version"
        const val KEY_AT = "accepted_at"
        const val KEY_SYNCED_VERSION = "synced_version"
    }
}
