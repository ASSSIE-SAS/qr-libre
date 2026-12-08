package co.asssie.qrlibre.speaker

/** The last announcement either voice service made, persisted for both. */
data class AnnouncementRecord(
    val amountMinor: Long,
    val source: String,
    val atMillis: Long,
)

/** Storage behind [AnnouncementGate]; the app uses shared preferences. */
interface AnnouncementMemory {
    fun read(): AnnouncementRecord?
    fun write(record: AnnouncementRecord)
}

/**
 * Decides whether a payment is worth announcing when more than one channel can
 * see it.
 *
 * The same payment can reach the phone twice: a push notification and a bank
 * email. Each service announces on its own, so without a shared record the
 * merchant hears the amount twice. This gate suppresses only the second channel
 * for the same amount inside a short window; two payments from the same channel
 * keep their own deduplication.
 */
class AnnouncementGate(
    private val memory: AnnouncementMemory,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
) {

    enum class Source {
        NOTIFICATION,
        EMAIL,
    }

    @Synchronized
    fun shouldAnnounce(amountMinor: Long, source: Source, nowMillis: Long): Boolean {
        val last = memory.read()
        val repeats = last != null &&
            last.amountMinor == amountMinor &&
            last.source != source.name &&
            nowMillis >= last.atMillis &&
            nowMillis - last.atMillis <= windowMs
        memory.write(
            AnnouncementRecord(
                amountMinor = amountMinor,
                source = source.name,
                atMillis = nowMillis,
            ),
        )
        return !repeats
    }

    companion object {
        /** Long enough to cover a bank email, short enough not to hide a sale. */
        const val DEFAULT_WINDOW_MS = 90_000L
    }
}
