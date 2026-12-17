package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.gmf.AccountUsage
import co.asssie.qrlibre.domain.gmf.RadarDebit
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

internal fun cupoStatus(usage: AccountUsage): CupoStatus = when {
    !usage.configured -> CupoStatus.NOT_CONFIGURED
    usage.remainingMinor == null -> CupoStatus.NO_EXEMPTION
    usage.remainingMinor <= 0L -> CupoStatus.EXHAUSTED
    else -> CupoStatus.REMAINING
}

/**
 * The limited account closest to paying 4x1000: the smallest remaining
 * allowance strictly above zero, or null when no account is still inside its
 * exemption.
 */
internal fun limitingUsage(usages: List<AccountUsage>): AccountUsage? =
    usages
        .filter { it.configured && it.remainingMinor != null && it.remainingMinor > 0L }
        .minByOrNull { it.remainingMinor!! }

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
