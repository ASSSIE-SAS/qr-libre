package co.asssie.qrlibre.data

/**
 * The shortest and longest Bre-B payload accepted on import.
 *
 * Imported payloads come from a bank image or a share, never from the owner
 * typing. The bounds are still generous: a Bre-B EMVCo string is a few hundred
 * characters, and the ceiling only stops a runaway share from being stored.
 */
internal const val BREB_PAYLOAD_MIN_LENGTH = 16
internal const val BREB_PAYLOAD_MAX_LENGTH = 4096

/**
 * Whether [text] is a Bre-B EMVCo payload this app may store.
 *
 * This is deliberately a shape check, not a parser: the bank's QR scanner
 * expects the exact bytes the bank issued, so the string is never rewritten.
 * A payload is accepted only when, once trimmed, it starts with the EMVCo
 * "0002" header, fits the length bounds, and carries both the "6304" CRC tag
 * and the "CO.COM.RBM" Bre-B provider marker. Anything else is not stored.
 */
fun isBreBPayload(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.length < BREB_PAYLOAD_MIN_LENGTH) return false
    if (trimmed.length > BREB_PAYLOAD_MAX_LENGTH) return false
    if (!trimmed.startsWith("0002")) return false
    if (!trimmed.contains("6304")) return false
    return trimmed.contains("CO.COM.RBM")
}
