package co.asssie.qrlibre.speaker

import android.content.Context

/** Persists the shared announcement record both voice services read. */
class PrefsAnnouncementMemory(context: Context) : AnnouncementMemory {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): AnnouncementRecord? {
        if (!prefs.contains(KEY_AMOUNT)) return null
        return AnnouncementRecord(
            amountMinor = prefs.getLong(KEY_AMOUNT, 0L),
            source = prefs.getString(KEY_SOURCE, "") ?: "",
            atMillis = prefs.getLong(KEY_AT, 0L),
        )
    }

    override fun write(record: AnnouncementRecord) {
        prefs.edit()
            .putLong(KEY_AMOUNT, record.amountMinor)
            .putString(KEY_SOURCE, record.source)
            .putLong(KEY_AT, record.atMillis)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "announcement_gate"
        const val KEY_AMOUNT = "amount_minor"
        const val KEY_SOURCE = "source"
        const val KEY_AT = "at_millis"
    }
}
