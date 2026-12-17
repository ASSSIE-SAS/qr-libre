package co.asssie.qrlibre.data.preferences

import android.content.Context
import co.asssie.qrlibre.pairing.CaptureFrame
import java.net.URLDecoder
import java.net.URLEncoder

/** One verified credit the speaker phone received over the link. */
data class SpeakerCredit(
    val uid: String,
    val app: String,
    val pkg: String,
    val epochMs: Long,
    val amountMinor: Long,
)

/** Result of trying to add one credit to the speaker ledger. */
enum class CreditRecordOutcome { RECORDED, DUPLICATE, REJECTED }

/** Stable credit identity; old senders without `uid` fall back to shape+time. */
fun cryptoUid(frame: CaptureFrame): String = frame.uid.ifBlank {
    "x:${frame.id}:${frame.epochMs}:${frame.amountMinor ?: 0}"
}

internal fun encodeSpeakerCredits(entries: List<SpeakerCredit>): String =
    entries.joinToString(";") { entry ->
        listOf(
            encodeField(entry.uid),
            encodeField(entry.app),
            encodeField(entry.pkg),
            entry.epochMs.toString(),
            entry.amountMinor.toString(),
        ).joinToString(":")
    }

internal fun decodeSpeakerCredits(raw: String?): List<SpeakerCredit> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(';').mapNotNull { part ->
        val fields = part.split(':')
        if (fields.size != 5) return@mapNotNull null
        val uid = decodeField(fields[0]) ?: return@mapNotNull null
        val app = decodeField(fields[1]) ?: return@mapNotNull null
        val pkg = decodeField(fields[2]) ?: return@mapNotNull null
        val epochMs = fields[3].toLongOrNull() ?: return@mapNotNull null
        val amountMinor = fields[4].toLongOrNull() ?: return@mapNotNull null
        if (uid.isBlank() || epochMs <= 0L || amountMinor <= 0L) return@mapNotNull null
        SpeakerCredit(uid, app, pkg, epochMs, amountMinor)
    }
}

private fun encodeField(value: String): String = URLEncoder.encode(value, "UTF-8")

private fun decodeField(value: String): String? = try {
    URLDecoder.decode(value, "UTF-8")
} catch (_: IllegalArgumentException) {
    null
}

/**
 * Persists the speaker's synced and live verified credits. Only amounts, app
 * labels and timestamps already received over the encrypted link stay here:
 * the notification text never crosses Bluetooth. Entries are deduplicated by
 * [SpeakerCredit.uid] so a repeated backfill after reconnecting counts once.
 */
class SpeakerCreditStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun entries(nowMs: Long = System.currentTimeMillis()): List<SpeakerCredit> {
        val cutoff = nowMs - RETENTION_MS
        return decodeSpeakerCredits(prefs.getString(KEY_ENTRIES, null))
            .filter { it.epochMs >= cutoff }
            .sortedByDescending { it.epochMs }
    }

    /** Adds a new credit once; a repeated uid reports duplicate. */
    fun record(
        credit: SpeakerCredit,
        nowMs: Long = System.currentTimeMillis(),
    ): CreditRecordOutcome {
        if (credit.uid.isBlank() || credit.epochMs <= 0L || credit.amountMinor <= 0L) {
            return CreditRecordOutcome.REJECTED
        }
        val existing = entries(nowMs)
        if (existing.any { it.uid == credit.uid }) return CreditRecordOutcome.DUPLICATE
        val updated = (existing + credit)
            .sortedBy { it.epochMs }
            .takeLast(MAX_ENTRIES)
        prefs.edit()
            .putString(KEY_ENTRIES, encodeSpeakerCredits(updated))
            .apply()
        return CreditRecordOutcome.RECORDED
    }

    fun clear() {
        prefs.edit().remove(KEY_ENTRIES).apply()
    }

    private companion object {
        const val PREFS_NAME = "speaker_credits"
        const val KEY_ENTRIES = "entries"
        const val RETENTION_MS = 30L * 24L * 60L * 60L * 1000L
        const val MAX_ENTRIES = 200
    }
}
