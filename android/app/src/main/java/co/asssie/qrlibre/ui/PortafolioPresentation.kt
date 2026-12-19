package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.creditNotices
import co.asssie.qrlibre.domain.dedupeCrossChannelCredits
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.gmf.AccountUsage
import co.asssie.qrlibre.domain.gmf.RadarDebit
import co.asssie.qrlibre.domain.parsePaymentNotice
import co.asssie.qrlibre.domain.radarAccountForPaymentNotice
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val movementStampFormat = DateTimeFormatter.ofPattern("d/MM HH:mm", Locale.ROOT)

/** Whether the account type needs the 350 UVT marked-account question. */
internal fun showsMarkedQuestion(entityKey: String): Boolean =
    entityKey != "nequi" && entityKey != "daviplata"

/** Formats a movement timestamp as `d/MM HH:mm` in the given zone. */
internal fun formatMovementStamp(
    occurredAtMs: Long,
    zone: ZoneId = ZoneId.of("America/Bogota"),
): String = Instant.ofEpochMilli(occurredAtMs).atZone(zone).format(movementStampFormat)

/** How the monthly 4x1000 allowance of one account reads on screen. */
internal enum class CupoStatus { REMAINING, EXHAUSTED, NO_EXEMPTION, NOT_CONFIGURED }

internal fun cupoStatus(usage: AccountUsage): CupoStatus {
    val remaining = usage.remainingMinor
    return when {
        !usage.configured -> CupoStatus.NOT_CONFIGURED
        remaining == null -> CupoStatus.NO_EXEMPTION
        remaining <= 0L -> CupoStatus.EXHAUSTED
        else -> CupoStatus.REMAINING
    }
}

/**
 * The limited account closest to paying 4x1000: the smallest remaining
 * allowance strictly above zero, or null when no account is still inside its
 * exemption.
 */
internal fun limitingUsage(usages: List<AccountUsage>): AccountUsage? =
    usages
        .filter { usage -> usage.configured && (usage.remainingMinor ?: 0L) > 0L }
        .minByOrNull { it.remainingMinor ?: Long.MAX_VALUE }

/**
 * The full edition shows an honest partial-coverage note unless email
 * validation is active and paired; the LITE edition already has its own note.
 */
internal fun showsEmailCoverageNote(
    lite: Boolean,
    emailEnabled: Boolean,
    hasToken: Boolean,
): Boolean = !lite && !(emailEnabled && hasToken)

/** Spent amount for an account: the summary usage when available, else its movements. */
internal fun spentFor(usage: AccountUsage?, movements: List<RadarDebit>): Long =
    usage?.spentMinor ?: movements.sumOf { it.amountMinor }

/**
 * Verified credits of the month grouped by the account they belong to. The
 * history total and each bank card use the same deduped, verified list, so a
 * payment mirrored by app and email never adds twice.
 */
internal fun monthCreditsByAccount(captures: List<Capture>): Map<String, TodayVerifiedTotals> {
    val classify: (Capture) -> NoticeKind = {
        classifyNotice(it.packageName, it.title, it.body)
    }
    val amountOf: (Capture) -> Long? = {
        parsePaymentNotice(it.packageName, it.title, it.body)?.amountMinor
    }
    val verifiedCredits = creditNotices(captures, classify).filter { it.verified }
    val uniqueCredits = dedupeCrossChannelCredits(verifiedCredits, amountOf)
    return uniqueCredits
        .groupBy { capture ->
            radarAccountForPaymentNotice(
                packageName = capture.packageName,
                title = capture.title,
                body = capture.body,
                providerVerified = capture.verified,
            )?.entityKey
        }
        .mapNotNull { (entityKey, rows) ->
            if (entityKey == null) {
                null
            } else {
                entityKey to TodayVerifiedTotals(
                    totalMinor = todayTotalMinor(rows.mapNotNull(amountOf)),
                    count = rows.size.toLong(),
                )
            }
        }
        .toMap()
}
