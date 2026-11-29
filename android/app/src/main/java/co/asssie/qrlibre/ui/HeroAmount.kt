package co.asssie.qrlibre.ui

/** Six bullets, one per hidden weight of the "$ 2.000" figure, never a digit. */
private const val HIDDEN_AMOUNT = "••••••"

/** What a hidden amount says out loud instead of the figure. */
private const val HIDDEN_AMOUNT_DESCRIPTION = "Saldo oculto"

/**
 * The big hero figure: the formatted total when visible, a fixed bullet mask
 * when the owner hid the balance. The mask has the same weight as an amount so
 * the card does not jump, and it never encodes the hidden value.
 */
fun heroAmountText(amountMinor: Long, hidden: Boolean): String =
    if (hidden) HIDDEN_AMOUNT else formatCop(amountMinor)

/**
 * The spoken form of the hero figure. Hidden, it carries no amount at all, so
 * a screen reader cannot announce what the owner chose to hide. Visible, it
 * names the figure so the total is not read as a bare number.
 */
fun heroAmountDescription(amountMinor: Long, hidden: Boolean): String =
    if (hidden) HIDDEN_AMOUNT_DESCRIPTION else "Saldo de hoy: " + formatCop(amountMinor)
