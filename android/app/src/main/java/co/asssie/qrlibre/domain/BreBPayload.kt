package co.asssie.qrlibre.domain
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
    if (!breBCrcValid(trimmed)) return false
    return trimmed.contains("CO.COM.RBM")
}

/**
 * Whether the trailing EMVCo CRC (tag `63`) matches the rest of the payload.
 *
 * Bre-B closes the payload with `6304` and the four hexadecimal digits of
 * CRC-16/CCITT-FALSE (poly `0x1021`, init `0xFFFF`) computed over every byte
 * before those four digits. The payload is UTF-8, so accented letters and `ñ`
 * count as their real encoded bytes, not as a lossy ASCII fallback, and the
 * edges are trimmed first so a shared newline is not part of the body.
 *
 * A payload whose CRC does not match was altered in transit or retyped, and
 * must not be stored.
 */
fun breBCrcValid(payload: String): Boolean {
    val trimmed = payload.trim()
    if (trimmed.length < 8) return false
    val hex = trimmed.takeLast(4)
    if (hex.length != 4 || hex.any { it !in "0123456789ABCDEFabcdef" }) return false
    val body = trimmed.dropLast(4)
    if (!body.endsWith("6304")) return false
    val computed = crc16CcittFalse(body)
    return computed == hex.uppercase().toInt(16)
}

/**
 * The merchant identity carried by the payload: name (tag 59), city (tag 60)
 * and the destination key or account read from the merchant-account templates
 * (tags 26..51), when each one is present.
 */
data class BreBMerchant(
    val name: String?,
    val city: String?,
    val key: String? = null,
)

/**
 * Reads the merchant identity from [payload], trimming the edges first.
 *
 * The payload a share or a screenshot carries often arrives with leading or
 * trailing whitespace; it is removed before the TLV walk so the fields and the
 * key still parse and the confirmation dialog shows the real destination.
 */
fun breBMerchant(payload: String): BreBMerchant {
    val trimmed = payload.trim()
    // Only a real Bre-B payload carries an EMVCo merchant identity. A pasted
    // key has no tags, and reading it as TLV invents values like `59=0`,
    // which showed up as "Actual: 0, 0" in the change dialog.
    val top = if (isBreBPayload(trimmed)) readBreBTlv(trimmed) else null
    return BreBMerchant(
        // A merchant name or city is spelled with letters; digits alone are a
        // parsing artifact, never an identity.
        name = top?.get("59")?.trim()?.takeIf { it.any { c -> c.isLetter() } },
        city = top?.get("60")?.trim()?.takeIf { it.any { c -> c.isLetter() } },
        // A key pasted by hand has no TLV to read it from; the same digit
        // rules `breBKey` applies are enough to show it in the dialog.
        key = breBKey(trimmed) ?: trimmed
            .replace(" ", "")
            .takeIf { it.length in 6..20 && it.all { c -> c.isDigit() } },
    )
}

private fun crc16CcittFalse(text: String): Int {
    var crc = 0xFFFF
    for (byte in text.toByteArray(Charsets.UTF_8)) {
        crc = crc xor (byte.toInt() and 0xFF shl 8)
        repeat(8) {
            crc = if (crc and 0x8000 != 0) {
                (crc shl 1 xor 0x1021) and 0xFFFF
            } else {
                (crc shl 1) and 0xFFFF
            }
        }
    }
    return crc
}

/** A flat EMVCo TLV read for the top-level merchant fields, or null if malformed. */
private fun readBreBTlv(text: String): Map<String, String>? {
    val fields = LinkedHashMap<String, String>()
    var index = 0
    while (index < text.length) {
        if (index + 4 > text.length) return null
        val tag = text.substring(index, index + 2)
        val length = text.substring(index + 2, index + 4).toIntOrNull() ?: return null
        val start = index + 4
        val end = start + length
        if (end > text.length) return null
        fields[tag] = text.substring(start, end)
        index = end
    }
    return fields
}
