package co.asssie.qrlibre.ui

/**
 * Both "Hoy" figures for this day: the amount in centavos and how many
 * verified credits produced it. They are built from one list so the counter
 * and the pesos can never disagree about which rows count.
 */
internal data class TodayVerifiedTotals(
    val totalMinor: Long,
    val count: Long,
)
