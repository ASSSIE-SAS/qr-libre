package co.asssie.qrlibre.data

/**
 * A payment the app can recognise well enough to read only its amount.
 *
 * [amountMinor] is in centavos, so 1.000 pesos is 100_000. The app never
 * invents a provider beyond the one whose push it actually recognises.
 */
data class PaymentNotice(val provider: String, val amountMinor: Long, val rawAmount: String)

// The only push recognised today. A new provider gets its own exact package,
// marker and prefix rather than a looser text match, so a lookalike message
// from another app can never be read as this payment.
private const val NEQUI_PACKAGE = "com.nequi.MobileApp"
private const val NEQUI_PROVIDER = "Nequi"
private const val BRE_B_MARKER = "Bre-B"
private const val NEQUI_INCOMING_PREFIX = "Te enviaron $"

// Words that turn what looks like an incoming transfer into a debit. Checked
// on the body because the push can keep the same headline for a charge.
private val DEBIT_MARKERS = listOf("débito", "debito", "debit", "pagaste", "retiraste")

// A whole-peso amount this large is not a real transfer and would not fit the
// centavos conversion either.
private const val MAX_PESOS_DIGITS = 15

/**
 * Recognises the one Nequi Bre-B incoming-transfer push and extracts its amount.
 *
 * Returns null for every other source, headline, wording, grouping or
 * direction. The body must start with `Te enviaron $` and the phone must be
 * Nequi's own package, so a copied sentence from another app is never read.
 * The amount runs up to the sentence period: `Te enviaron $1.000.` yields
 * `1.000`, 1_000 pesos and `amountMinor = 100_000`.
 */
fun parsePaymentNotice(packageName: String, title: String, body: String): PaymentNotice? {
    if (packageName != NEQUI_PACKAGE) return null
    if (!title.contains(BRE_B_MARKER)) return null

    val text = body.trim()
    if (!text.startsWith(NEQUI_INCOMING_PREFIX)) return null
    if (mentionsDebit(text)) return null

    val rest = text.removePrefix(NEQUI_INCOMING_PREFIX)
    val run = rest.takeWhile { it in '0'..'9' || it == '.' }
    // The sentence period closes the amount; without it the number is cut off
    // and the value is not trustworthy.
    if (run.length < 2 || !run.endsWith('.')) return null
    val rawAmount = run.dropLast(1)

    val pesos = parseGroupedPesos(rawAmount) ?: return null
    if (pesos <= 0 || pesos > Long.MAX_VALUE / 100) return null

    return PaymentNotice(
        provider = NEQUI_PROVIDER,
        amountMinor = pesos * 100,
        rawAmount = rawAmount,
    )
}

/**
 * The sentence the phone says for [notice]: the received payment and only its
 * amount, with no thousands separator, so the engine says "mil pesos" instead
 * of reading the dots.
 *
 * The prefix is used only for the exact push [parsePaymentNotice] recognises;
 * every other notice keeps the ordinary sentence and never sounds like a
 * payment.
 */
fun spokenAmount(notice: PaymentNotice): String =
    "Pago recibido, ${notice.amountMinor / 100} pesos"

/**
 * Colombian grouping: an optional first group of up to three digits, then
 * groups of exactly three separated by dots. Anything else — a comma, a short
 * group, a trailing separator — fails instead of guessing a value.
 */
private fun parseGroupedPesos(rawAmount: String): Long? {
    val groups = rawAmount.split('.')
    if (groups.any { it.isEmpty() }) return null
    if (groups.first().length !in 1..3) return null
    if (groups.drop(1).any { it.length != 3 }) return null

    val digits = groups.joinToString("")
    if (digits.length > MAX_PESOS_DIGITS) return null
    return digits.toLongOrNull()
}

private fun mentionsDebit(text: String): Boolean {
    val lower = text.lowercase()
    return DEBIT_MARKERS.any(lower::contains)
}
