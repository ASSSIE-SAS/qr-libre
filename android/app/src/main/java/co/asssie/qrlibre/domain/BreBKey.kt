package co.asssie.qrlibre.domain
/** Merchant-account information templates in an EMVCo QR payload. */
private val MERCHANT_ACCOUNT_TAGS = 26..51

/** The Bre-B provider's globally unique identifier inside that template. */
private const val BRE_B_GUI = "CO.COM.RBM.LLA"

/** The accepted key length, once spaces are removed. */
private const val MIN_KEY_DIGITS = 6
private const val MAX_KEY_DIGITS = 20

/**
 * The Bre-B key carried by an EMVCo [payload], or null when there is none.
 *
 * The key lives in the merchant-account template (tag 26..51) whose GUI tag
 * `00` is `CO.COM.RBM.LLA`; its tag `01` holds the key. Only the outer TLV and
 * that template are read. The key is trimmed, inner spaces are removed, and it
 * must then be 6..20 digits; anything else yields null instead of a likely
 * wrong value. Malformed tags or lengths fail the whole payload closed.
 */
fun breBKey(payload: String): String? {
    val top = readTlv(payload.trim()) ?: return null
    for ((tag, value) in top) {
        val number = tag.toIntOrNull() ?: continue
        if (number !in MERCHANT_ACCOUNT_TAGS) continue

        val template = readTlv(value) ?: return null
        if (template["00"] != BRE_B_GUI) continue

        val key = template["01"]?.trim()?.replace(" ", "") ?: return null
        return key.takeIf(::isBreBKey)
    }
    return null
}

/** Six to twenty digits, so a short id or a stray token is not drawn as a key. */
private fun isBreBKey(key: String): Boolean =
    key.length in MIN_KEY_DIGITS..MAX_KEY_DIGITS && key.all { it in '0'..'9' }

/**
 * Reads a flat EMVCo TLV string into its two-digit tag/value pairs.
 *
 * Every tag and length must be exactly two digits and every value must fit in
 * the remaining text; a single malformed element returns null. The reader is
 * non-recursive: callers descend into the one template they care about.
 */
private fun readTlv(text: String): Map<String, String>? {
    val fields = LinkedHashMap<String, String>()
    var index = 0
    while (index < text.length) {
        if (index + 4 > text.length) return null
        val tag = text.substring(index, index + 2)
        val lengthText = text.substring(index + 2, index + 4)
        if (!tag.all(::isAsciiDigit) || !lengthText.all(::isAsciiDigit)) return null

        val start = index + 4
        val end = start + lengthText.toInt()
        if (end > text.length) return null

        fields[tag] = text.substring(start, end)
        index = end
    }
    return fields
}

private fun isAsciiDigit(ch: Char): Boolean = ch in '0'..'9'
