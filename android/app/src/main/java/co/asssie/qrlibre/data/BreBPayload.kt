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
    if (!breBCrcValid(trimmed)) return false
    return trimmed.contains("CO.COM.RBM")
}

/**
 * Whether the trailing EMVCo CRC (tag `63`) matches the rest of the payload.
 *
 * Bre-B closes the payload with `6304` and the four hexadecimal digits of
 * CRC-16/CCITT-FALSE (poly `0x1021`, init `0xFFFF`) computed over every byte
 * before those four digits. A payload whose CRC does not match was altered in
 * transit or retyped, and must not be stored.
 */
fun breBCrcValid(payload: String): Boolean {
    if (payload.length < 8) return false
    val hex = payload.takeLast(4)
    if (hex.length != 4 || hex.any { it !in "0123456789ABCDEFabcdef" }) return false
    val body = payload.dropLast(4)
    if (!body.endsWith("6304")) return false
    val computed = crc16CcittFalse(body)
    return computed == hex.uppercase().toInt(16)
}

/** The merchant name (tag 59) and city (tag 60), when the payload carries them. */
data class BreBMerchant(val name: String?, val city: String?)

fun breBMerchant(payload: String): BreBMerchant {
    val top = readBreBTlv(payload) ?: return BreBMerchant(null, null)
    return BreBMerchant(
        name = top["59"]?.trim()?.takeIf { it.isNotEmpty() },
        city = top["60"]?.trim()?.takeIf { it.isNotEmpty() },
    )
}

private fun crc16CcittFalse(text: String): Int {
    var crc = 0xFFFF
    for (byte in text.toByteArray(Charsets.US_ASCII)) {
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
