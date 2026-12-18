package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.data.transfer.jsonString
import co.asssie.qrlibre.domain.CaptureSource
/**
 * One captured notification as it is stored and shown on the capture phone.
 *
 * [title] and [body] are local-only. They are never serialised into a
 * Bluetooth frame: [CaptureFrame] is the wire type and carries no raw text.
 */
data class CaptureMessage(
    val id: Long,
    val app: String,
    val title: String,
    val body: String,
    val epochMs: Long,
    val verdict: String?,
    val amountMinor: Long? = null,
    /** The source package; used by the local verifier and sent on the wire. */
    val packageName: String = "",
    /** True only when the source package passed the trusted-installer check. */
    val providerVerified: Boolean = false,
    /** Whether the notice came from a push notification or a mirrored email. */
    val source: CaptureSource = CaptureSource.NOTIFICATION,
)

/**
 * The only fields that cross the Bluetooth link.
 *
 * [amountMinor] is non-null only when the capture phone recognised an incoming
 * payment. The speaker uses that as its only announcement gate, so a debit,
 * marketing notice or unknown notice stays silent. [counter] is a persistent
 * monotonic value per emitter; the receiver persists the last one it accepted
 * and drops anything that is not greater, which rejects replayed frames.
 */
data class CaptureFrame(
    val id: Long,
    val app: String,
    val pkg: String,
    val providerVerified: Boolean,
    val epochMs: Long,
    val verdict: String?,
    val amountMinor: Long?,
    val counter: Long,
    /** True for a synced credit sent after connecting; never spoken aloud. */
    val backfill: Boolean = false,
    /** Stable credit identity shared by live frames and backfill. */
    val uid: String = "",
)

/**
 * Compact JSON with the stable wire key order.
 *
 * The keys are deliberately limited to what the receiver needs to decide and
 * show: no `title`, no `body`, no raw notification text. Strings use the same
 * escaping as the export document.
 */
fun encodeCaptureFrame(frame: CaptureFrame): String =
    "{" +
        "\"id\":${frame.id}," +
        "\"app\":${jsonString(frame.app)}," +
        "\"pkg\":${jsonString(frame.pkg)}," +
        "\"provider_verified\":${frame.providerVerified}," +
        "\"epoch_ms\":${frame.epochMs}," +
        "\"verdict\":${jsonVerdict(frame.verdict)}," +
        "\"amount_minor\":${jsonAmount(frame.amountMinor)}," +
        "\"counter\":${frame.counter}," +
        "\"backfill\":${frame.backfill}," +
        "\"uid\":${jsonString(frame.uid)}" +
        "}"

/** The verdict field: a quoted wire token or a bare JSON null. */
private fun jsonVerdict(verdict: String?): String =
    if (verdict == null) "null" else jsonString(verdict)

/** The amount field: whole centavos or a bare JSON null when unknown. */
private fun jsonAmount(amountMinor: Long?): String =
    amountMinor?.toString() ?: "null"
