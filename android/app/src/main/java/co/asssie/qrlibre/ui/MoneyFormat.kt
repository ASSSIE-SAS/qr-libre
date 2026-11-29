package co.asssie.qrlibre.ui

/**
 * Colombian peso text for a stored amount in centavos.
 *
 * The app never shows decimals: `3500000` is 35.000 pesos and reads `$ 35.000`
 * with dots only as thousands separators. Formatting is done by hand instead of
 * with [String.format], so the result does not depend on the phone locale.
 */
fun formatCop(amountMinor: Long): String = "\$ " + groupedPesos(amountMinor / 100)

/**
 * The day's received total from the parsed credit amounts, in centavos.
 *
 * An empty or all-skipped day is a true zero. A total that would overflow
 * saturates at [Long.MAX_VALUE] instead of wrapping into a smaller number, so a
 * nonsense sum can never be displayed as a plausible payment.
 */
fun todayTotalMinor(credits: List<Long>): Long = credits.fold(0L) { total, amount ->
    val sum = total + amount
    when {
        amount > 0 && sum < total -> Long.MAX_VALUE
        amount < 0 && sum > total -> Long.MIN_VALUE
        else -> sum
    }
}

/** Inserts a dot every three digits, keeping a leading minus in place. */
private fun groupedPesos(pesos: Long): String {
    val text = pesos.toString()
    val negative = text.startsWith('-')
    val digits = if (negative) text.substring(1) else text
    val grouped = buildString {
        digits.forEachIndexed { index, digit ->
            if (index > 0 && (digits.length - index) % 3 == 0) append('.')
            append(digit)
        }
    }
    return if (negative) "-$grouped" else grouped
}
