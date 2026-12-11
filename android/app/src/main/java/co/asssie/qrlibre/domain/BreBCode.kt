package co.asssie.qrlibre.domain
/**
 * The shortest and longest Bre-B payload accepted from the owner.
 *
 * The payload is the bank's own QR string, not a format this app owns, so the
 * only checks are the ones that can be made without knowing that format: a
 * sane minimum, a hard ceiling and no surrounding whitespace.
 */
internal const val BREB_CODE_MIN_LENGTH = 8
internal const val BREB_CODE_MAX_LENGTH = 4096

/**
 * The payload as it must be stored, or null when it cannot be used.
 *
 * Only surrounding whitespace is removed. The remainder is returned verbatim:
 * it is never parsed, normalised, re-encoded or rewritten, because the bank's
 * QR scanner expects the exact string the bank issued. Blank input, anything
 * shorter than [BREB_CODE_MIN_LENGTH] and anything longer than
 * [BREB_CODE_MAX_LENGTH] are rejected.
 */
fun normalizeBreBCode(raw: String?): String? {
    val trimmed = raw?.trim() ?: return null
    if (trimmed.length < BREB_CODE_MIN_LENGTH) return null
    if (trimmed.length > BREB_CODE_MAX_LENGTH) return null
    return trimmed
}

/**
 * The value written to preferences for [raw]; null means nothing is stored.
 *
 * Kept as a pure codec so the preference can be unit-tested without Android.
 */
fun encodeBreBCode(raw: String?): String? = normalizeBreBCode(raw)

/**
 * The payload read back from preferences, or null when it is missing or
 * unusable. A stored value goes through the same checks as a fresh one.
 */
fun decodeBreBCode(stored: String?): String? = normalizeBreBCode(stored)
