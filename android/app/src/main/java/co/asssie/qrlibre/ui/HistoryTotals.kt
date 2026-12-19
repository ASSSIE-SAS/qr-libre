package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.creditNotices
import co.asssie.qrlibre.domain.dedupeCrossChannelCredits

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

/**
 * The message shown when a notice copies Nequi's wording but comes from a
 * different package. Kept as a constant so the exact wording is testable.
 */
internal const val NEQUI_LOOKALIKE_WARNING = "Hay una app que se hace pasar por Nequi"

internal const val NEQUI_LOOKALIKE_BODY =
    "Un aviso con el texto de Nequi llegó desde otra app. No lo cuentes como pago."

/**
 * True when a live notification copies Nequi's incoming-transfer wording but
 * its provider signature was not verified. This covers both a different
 * package and a sideloaded lookalike that shares Nequi's package. Imported
 * rows are exempt: they came from a chosen file, not from a running app.
 */
internal fun hasNequiLookalike(captures: List<Capture>): Boolean =
    captures.any { capture ->
        capture.source == CaptureSource.NOTIFICATION &&
            !capture.verified &&
            classifyNotice(NEQUI_PACKAGE, capture.title, capture.body) == NoticeKind.CREDIT
    }

/** The production classification rule shared by the list and its counter. */
internal fun classifyCapture(capture: Capture): NoticeKind = classifyNotice(capture.packageName, capture.title, capture.body)
