package co.asssie.qrlibre.data.preferences

import android.content.Context
import co.asssie.qrlibre.domain.LocalDayRange

/** One verified credit amount the speaker phone received over the link. */
data class SpeakerTotalEntry(
    val epochMs: Long,
    val amountMinor: Long,
)

/** The speaker's own total and count for one business day or week. */
data class SpeakerWindowTotals(
    val totalMinor: Long,
    val count: Long,
)

/**
 * Sums the accepted frames inside [range]. Only positive amounts count, and
 * the total saturates instead of wrapping.
 */
fun speakerWindowTotals(
    entries: List<SpeakerTotalEntry>,
    range: LocalDayRange,
): SpeakerWindowTotals {
    val inside = entries.filter { entry ->
        entry.amountMinor > 0L &&
            entry.epochMs >= range.startMs &&
            entry.epochMs < range.endMs
    }
    val total = inside.fold(0L) { total, entry ->
        val sum = total + entry.amountMinor
        if (entry.amountMinor > 0L && sum < total) Long.MAX_VALUE else sum
    }
    return SpeakerWindowTotals(totalMinor = total, count = inside.size.toLong())
}

internal fun encodeSpeakerTotals(entries: List<SpeakerTotalEntry>): String =
    entries.joinToString(";") { "${it.epochMs}:${it.amountMinor}" }

internal fun decodeSpeakerTotals(raw: String?): List<SpeakerTotalEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(';').mapNotNull { part ->
        val separator = part.indexOf(':')
        if (separator <= 0 || separator == part.lastIndex) return@mapNotNull null
        val epochMs = part.substring(0, separator).toLongOrNull() ?: return@mapNotNull null
        val amountMinor = part.substring(separator + 1).toLongOrNull() ?: return@mapNotNull null
        if (epochMs <= 0L || amountMinor <= 0L) return@mapNotNull null
        SpeakerTotalEntry(epochMs = epochMs, amountMinor = amountMinor)
    }
}

/**
 * Adds one entry unless the same (instant, amount) is already present, so a
 * legacy entry from before the credit ledger is never counted twice by the
 * first backfill.
 */
internal fun mergeSpeakerTotals(
    entries: List<SpeakerTotalEntry>,
    epochMs: Long,
    amountMinor: Long,
): List<SpeakerTotalEntry> {
    if (epochMs <= 0L || amountMinor <= 0L) return entries
    if (entries.any { it.epochMs == epochMs && it.amountMinor == amountMinor }) return entries
    return (entries + SpeakerTotalEntry(epochMs, amountMinor))
        .sortedBy { it.epochMs }
        .takeLast(SPEAKER_MAX_ENTRIES)
}

/**
 * Persists the speaker's local ledger. It follows the empty-content push rule:
 * only amounts and timestamps already received over the encrypted link stay
 * here, never notification text. The ledger keeps enough history for the
 * weekly total and prunes older entries so it cannot grow without bound.
 */
class SpeakerTotalStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun entries(nowMs: Long = System.currentTimeMillis()): List<SpeakerTotalEntry> {
        val cutoff = nowMs - RETENTION_MS
        return decodeSpeakerTotals(prefs.getString(KEY_ENTRIES, null))
            .filter { it.epochMs >= cutoff }
    }

    fun record(
        epochMs: Long,
        amountMinor: Long,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (amountMinor <= 0L) return
        val current = entries(nowMs)
        val updated = mergeSpeakerTotals(current, epochMs, amountMinor)
        if (updated == current) return
        prefs.edit()
            .putString(KEY_ENTRIES, encodeSpeakerTotals(updated))
            .apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_ENTRIES).apply()
    }

    private companion object {
        const val PREFS_NAME = "speaker_totals"
        const val KEY_ENTRIES = "entries"
        const val RETENTION_MS = 31L * 24L * 60L * 60L * 1000L
    }
}

private const val SPEAKER_MAX_ENTRIES = 1000
