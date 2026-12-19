package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.creditNotices
import co.asssie.qrlibre.domain.dedupeCrossChannelCredits

/** One completed read of the table for the screen; null fields are unknown. */
internal data class LoadedHistory(
    val recent: List<Capture>,
    val total: Long?,
    val count: Long?,
    val weekTotal: Long?,
    val weekCount: Long?,
    val dayRange: LocalDayRange,
    val weekRange: LocalDayRange,
    val speakerCredits: List<SpeakerCredit>? = null,
)

/**
 * Both "Hoy" figures for this day: the amount in centavos and how many
 * verified credits produced it. They are built from one list so the counter
 * and the pesos can never disagree about which rows count.
 */
internal data class TodayVerifiedTotals(
    val totalMinor: Long,
    val count: Long,
)

/**
 * The verified credits and the figures "Hoy" paints for them. The counter is
 * simply the number of verified credits and the amount is their parsed sum, so
 * both come from the same [verified] filter and a lookalike or an unverified
 * import can never move one without the other.
 */
internal fun todayVerifiedTotals(
    captures: List<Capture>,
    classify: (Capture) -> NoticeKind,
    amountOf: (Capture) -> Long?,
): TodayVerifiedTotals {
    val verifiedCredits = creditNotices(captures, classify).filter { it.verified }
    val uniqueCredits = dedupeCrossChannelCredits(verifiedCredits, amountOf)
    return TodayVerifiedTotals(
        totalMinor = todayTotalMinor(uniqueCredits.mapNotNull(amountOf)),
        count = uniqueCredits.size.toLong(),
    )
}
