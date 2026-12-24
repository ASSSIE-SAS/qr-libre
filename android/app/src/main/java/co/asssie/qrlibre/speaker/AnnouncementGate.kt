package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.domain.ANNOUNCEMENT_PAIRING_WINDOW_MS

/**
 * Pairs a payment that arrives twice (a push notification and a bank email)
 * into a single announcement, without hiding two distinct payments.
 *
 * Each announcement is remembered by amount and channel. A new announcement of
 * the same amount from the *other* channel is paired with the remembered one
 * and stays silent; a same-channel repeat is not the gate's business because
 * the notification id and the email cursor already dedupe those. Entries older
 * than [WINDOW_MS] are dropped, so the same amount an hour later is money
 * again.
 *
 * The list lives in memory: both announcing services run in the same process,
 * and neither replays a payment after the process restarts.
 */
object AnnouncementGate {

    enum class Source { NOTIFICATION, EMAIL, RECEIPT }

    /** Long enough for a bank email to land, short enough not to hide a sale. */
    const val WINDOW_MS = ANNOUNCEMENT_PAIRING_WINDOW_MS

    private data class Entry(
        val amountMinor: Long,
        val source: String,
        val atMillis: Long,
    )

    private val entries = mutableListOf<Entry>()

    @Synchronized
    fun shouldAnnounce(amountMinor: Long, source: Source, nowMillis: Long): Boolean {
        entries.removeAll { nowMillis - it.atMillis > WINDOW_MS }
        val pairIndex = entries.indexOfFirst {
            it.amountMinor == amountMinor && it.source != source.name
        }
        if (pairIndex >= 0) {
            entries.removeAt(pairIndex)
            return false
        }
        entries.add(Entry(amountMinor, source.name, nowMillis))
        return true
    }

    /**
     * Records a manual receipt validation. The owner asked for this scan on
     * purpose, so an earlier notification entry (which may have stayed silent)
     * must not hide it; any later channel for the same payment pairs with it.
     */
    @Synchronized
    fun recordManualValidation(
        amountMinor: Long,
        nowMillis: Long,
    ) {
        entries.removeAll { nowMillis - it.atMillis > WINDOW_MS }
        entries.removeAll { it.amountMinor == amountMinor }
        entries.add(Entry(amountMinor, Source.RECEIPT.name, nowMillis))
    }

    /** Clears the pairing state; exposed for tests and process-level resets. */
    @Synchronized
    fun reset() {
        entries.clear()
    }
}
