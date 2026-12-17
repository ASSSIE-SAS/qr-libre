package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.gmf.AccountUsage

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
