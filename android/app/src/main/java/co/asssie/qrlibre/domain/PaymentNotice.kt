package co.asssie.qrlibre.domain
import java.text.Normalizer
import java.util.Locale

/**
 * A payment the app can recognise well enough to read only its amount.
 *
 * [amountMinor] is in centavos, so 1.000 pesos is 100_000. The app never
 * invents a provider beyond the one whose push it actually recognises.
 */
data class PaymentNotice(val provider: String, val amountMinor: Long, val rawAmount: String)

/**
 * Direction of a notice, decided before anything is spoken.
 *
 * A payment soundbox only ever announces a credit: a debit must stay silent
 * even when its wording resembles an incoming transfer.
 */
enum class NoticeKind { CREDIT, DEBIT, UNKNOWN }

// The pushes recognised today. A provider gets its own exact package, marker
// and prefix rather than a looser text match, so a lookalike message from
// another app can never be read as this payment.
internal const val NEQUI_PACKAGE = "com.nequi.MobileApp"
private const val NEQUI_PROVIDER = "Nequi"
private const val DAVIPLATA_PROVIDER = "Daviplata"
private const val DAVIPLATA_INCOMING_PREFIX = "Recibiste $"
private const val DAVIPLATA_INCOMING_ORIGIN = " desde una cuenta Davivienda"

/** Synthetic package for a bank payment mirrored from an email observation. */
internal const val EMAIL_MIRROR_PACKAGE = "co.asssie.qrlibre.email"
private const val BRE_B_MARKER = "Bre-B"
private const val NEQUI_INCOMING_PREFIX = "Te enviaron $"

// Outgoing wording, folded to lowercase without accents. Any of these turns a
// notice into a debit: announcing a debit as money received is the bug this
// list exists to prevent. The old debit words stay in the list as well.
private val DEBIT_MARKERS = listOf(
    "envio de plata exitoso",
    "envio de plata por",
    "fue exitoso",
    "enviaste",
    "transferencia realizada",
    "pago realizado",
    "debito",
    "debit",
    "pagaste",
    "retiraste",
)

// A comma between digits is a decimal amount, never Colombian grouping. The
// notice may then be an outgoing one, so it fails safe to debit.
private val DECIMAL_COMMA = Regex("""\d\s*,\s*\d""")

// A whole-peso amount this large is not a real transfer and would not fit the
// centavos conversion either.
private const val MAX_PESOS_DIGITS = 15

/**
 * Decides whether a notice is an incoming payment, an outgoing one or unknown.
 *
 * [NoticeKind.CREDIT] is reserved for the exact recognised push shapes: the
 * Nequi Bre-B notice (`Bre-B` title and body starting with `Te enviaron $`) and
 * the Daviplata incoming notice (`Recibiste $… desde una cuenta Davivienda`).
 * Outgoing wording wins over that shape, so a notice that could be both is
 * always a [NoticeKind.DEBIT]. Matching ignores case and accents.
 */
fun classifyNotice(packageName: String, title: String, body: String): NoticeKind {
    val folded = fold("$title\n$body")
    if (DEBIT_MARKERS.any(folded::contains)) return NoticeKind.DEBIT
    if (DECIMAL_COMMA.containsMatchIn(body)) return NoticeKind.DEBIT

    val nequiPush = packageName == NEQUI_PACKAGE &&
        title.contains(BRE_B_MARKER) &&
        body.trim().startsWith(NEQUI_INCOMING_PREFIX)
    // A payment mirrored from an email observation carries the same sentence,
    // because the backend already read the bank's own wording and the app must
    // show it where the owner looks, whatever the bank is.
    val mirroredEmail = packageName == EMAIL_MIRROR_PACKAGE &&
        body.trim().startsWith(NEQUI_INCOMING_PREFIX)
    // Real Daviplata push (2026-12-17): "Recibiste $172 desde una cuenta
    // Davivienda." followed by promotional text. Only the exact package and
    // incoming wording qualify; the amount is read from the first sentence.
    val foldedBody = fold(body.trim())
    val daviplataPush = packageName == DAVIPLATA_PACKAGE &&
        foldedBody.startsWith(fold(DAVIPLATA_INCOMING_PREFIX)) &&
        foldedBody.contains(fold(DAVIPLATA_INCOMING_ORIGIN))
    val credit = nequiPush || mirroredEmail || daviplataPush
    return if (credit) NoticeKind.CREDIT else NoticeKind.UNKNOWN
}

/**
 * Recognises the Nequi Bre-B and Daviplata incoming pushes and extracts their
 * amount.
 *
 * Returns null unless [classifyNotice] calls the push a credit, which already
 * covers the package, headline, wording and direction. The amount runs up to
 * the sentence period: `Te enviaron $1.000.` yields `1.000`, 1_000 pesos and
 * `amountMinor = 100_000`.
 */
fun parsePaymentNotice(packageName: String, title: String, body: String): PaymentNotice? {
    if (classifyNotice(packageName, title, body) != NoticeKind.CREDIT) return null
    if (packageName == DAVIPLATA_PACKAGE) return parseDaviplataCredit(body)

    val rest = body.trim().removePrefix(NEQUI_INCOMING_PREFIX)
    val run = rest.takeWhile { it in '0'..'9' || it == '.' }
    // The sentence period closes the amount; without it the number is cut off
    // and the value is not trustworthy.
    if (run.length < 2 || !run.endsWith('.')) return null
    val rawAmount = run.dropLast(1)

    val pesos = parseGroupedPesos(rawAmount) ?: return null
    if (pesos <= 0 || pesos > Long.MAX_VALUE / 100) return null

    return PaymentNotice(
        provider = if (packageName == EMAIL_MIRROR_PACKAGE) {
            // The mirror row keeps the bank name in its title.
            title.trim().ifBlank { "Banco" }
        } else {
            NEQUI_PROVIDER
        },
        amountMinor = pesos * 100,
        rawAmount = rawAmount,
    )
}

/**
 * Reads the Daviplata incoming push: `Recibiste $172 desde una cuenta
 * Davivienda.` followed by marketing text. The amount ends at the space before
 * the origin sentence, not at a sentence period.
 */
private fun parseDaviplataCredit(body: String): PaymentNotice? {
    val trimmed = body.trim()
    val dollarIndex = trimmed.indexOf('$')
    if (dollarIndex < 0) return null

    val after = trimmed.substring(dollarIndex + 1)
    val run = after.takeWhile { it in '0'..'9' || it == '.' }
    if (run.isEmpty()) return null

    val remainder = fold(after.substring(run.length))
    if (!remainder.startsWith(fold(DAVIPLATA_INCOMING_ORIGIN))) return null

    val pesos = parseGroupedPesos(run) ?: return null
    if (pesos <= 0 || pesos > Long.MAX_VALUE / 100) return null

    return PaymentNotice(
        provider = DAVIPLATA_PROVIDER,
        amountMinor = pesos * 100,
        rawAmount = run,
    )
}

/**
 * An outgoing transfer the app recognises well enough to read its amount.
 *
 * [amountMinor] is in centavos, so 500 pesos is 50_000.
 */
internal data class DebitNotice(val entityKey: String, val amountMinor: Long)

/**
 * Recognises the Nequi outgoing-transfer push and extracts its amount.
 *
 * Returns null unless the package is Nequi's own, the title or body says the
 * transfer succeeded and the body carries the `envío de plata por $` amount.
 */
internal fun parseDebitNotice(packageName: String, title: String, body: String): DebitNotice? {
    if (packageName == DAVIPLATA_PACKAGE) return parseDaviplataDebit(body)
    if (packageName != NEQUI_PACKAGE) return null

    val folded = fold("$title\n$body")
    if (!folded.contains("envio de plata exitoso")) return null

    val foldedBody = fold(body)
    val marker = "envio de plata por $"
    val markerIndex = foldedBody.indexOf(marker)
    if (markerIndex < 0) return null

    val dollarIndex = body.indexOf('$', markerIndex)
    if (dollarIndex < 0) return null

    val rest = body.substring(dollarIndex + 1)
    val run = rest.takeWhile { it in '0'..'9' || it == '.' }.removeSuffix(".")
    if (run.isEmpty()) return null

    val pesos = parseGroupedPesos(run) ?: return null
    if (pesos <= 0) return null

    return DebitNotice(entityKey = "nequi", amountMinor = pesos * 100)
}

private const val DAVIPLATA_DEBIT_PREFIX = "Pasaste $"

/**
 * Recognises the Daviplata outgoing notification, e.g. "Pasaste $100 a otro
 * DaviPlata. Para saber mas, consulta tus movimientos." Only the verified
 * Daviplata package reaches here, and the amount uses Colombian grouping.
 */
private fun parseDaviplataDebit(body: String): DebitNotice? {
    val trimmed = body.trim()
    if (!fold(trimmed).startsWith(fold(DAVIPLATA_DEBIT_PREFIX))) return null
    val dollarIndex = trimmed.indexOf('$')
    if (dollarIndex < 0) return null
    val after = trimmed.substring(dollarIndex + 1)
    val run = after.takeWhile { it in '0'..'9' || it == '.' }.removeSuffix(".")
    if (run.isEmpty()) return null
    val pesos = parseGroupedPesos(run) ?: return null
    if (pesos <= 0) return null
    return DebitNotice(entityKey = "daviplata", amountMinor = pesos * 100)
}

/**
 * The sentence the phone says for [notice]: the received payment and only its
 * amount, with no thousands separator, so the engine says "mil pesos" instead
 * of reading the dots.
 *
 * [template] is the localized `Payment received, %1$d pesos` shape. The amount
 * is formatted with [Locale.ROOT] so every language keeps plain ASCII digits;
 * the template decides the currency word. The template is used only for the
 * exact push [parsePaymentNotice] recognises; every other notice is never
 * spoken at all.
 */
fun spokenAmount(notice: PaymentNotice, template: String): String =
    String.format(Locale.ROOT, template, notice.amountMinor / 100)

// A money run: `$` followed by digits, grouping separators and possibly
// decimals. The last captured character is a digit, so a sentence period is
// left in place.
private val MONEY_AMOUNT = Regex("""\$\s*(\d(?:[\d.,]*\d)?)""")

// A `$` with no number after it, e.g. a lone currency symbol.
private val LONE_DOLLAR = Regex("""\$\s*""")

/**
 * Collapses a currency word repeated right after an amount, e.g.
 * `$1.000 pesos` becoming `1000 pesos pesos` after the symbol is replaced.
 * Latin words use word boundaries; the Chinese word has none, so it relies on
 * adjacency alone.
 */
private fun repeatedCurrency(currency: String): Regex {
    val word = Regex.escape(currency)
    return if (currency.any { it.code > 0x2FF }) {
        Regex("""$word(?:\s*$word)+""", RegexOption.IGNORE_CASE)
    } else {
        Regex("""\b$word\b(?:\s+\b$word\b)+""", RegexOption.IGNORE_CASE)
    }
}

/**
 * Turns any money string into something safe to speak.
 *
 * A raw `$` is read as "dólares" by engines without a Colombian voice, which
 * turns a debit into an incoming payment. Every amount becomes digits plus the
 * localized [currency] word (`$1.000` reads "1000 pesos"), a lone symbol becomes
 * the word, and a currency word already written next to the amount is not
 * repeated. No `$` survives, so no spoken sentence can claim dollars.
 */
fun sanitizeSpokenMoney(raw: String, currency: String): String {
    val repeated = repeatedCurrency(currency)
    return MONEY_AMOUNT.replace(raw) { match ->
        val digits = match.groupValues[1].filter { it.isDigit() }
        if (digits.isEmpty()) currency else "$digits $currency"
    }
        .let { LONE_DOLLAR.replace(it, "$currency ") }
        .let { repeated.replace(it, currency) }
        .replace(Regex("\\s+"), " ")
        .trim()
}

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

/** Lowercase without accents, so `Envío` and `ENVIO` match the same marker. */
private fun fold(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
