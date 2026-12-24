package co.asssie.qrlibre.domain

/** One observation read from the backend. No notification text is ever sent. */
data class EmailObservation(
    val seq: Long,
    val provider: String,
    val amountMinor: Long,
    val currency: String,
    val occurredAt: String?,
    val status: ObservationStatus,
    val direction: String = "credit",
    val accountLast4: String? = null,
    val counterparty: String? = null,
    val source: String? = null,
)

/**
 * What the backend says about one observation. Only [VERIFIED] may be spoken
 * or counted as money; anything else waits for the owner to check it by hand.
 * [STALE] is an email that reached the backend long after the payment: it is
 * shown as late and is never treated as verified.
 */
enum class ObservationStatus(
    val wire: String,
) {
    VERIFIED("verified"),
    UNVERIFIED("unverified"),
    STALE("stale"),
    ;

    companion object {
        /** An unknown, blank or missing status is never trusted as verified. */
        fun parse(raw: String?): ObservationStatus =
            when (raw) {
                VERIFIED.wire -> VERIFIED
                STALE.wire -> STALE
                else -> UNVERIFIED
            }
    }
}
