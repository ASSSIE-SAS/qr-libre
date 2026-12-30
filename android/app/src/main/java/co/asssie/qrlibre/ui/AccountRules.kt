package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.network.AccountActionResult
import co.asssie.qrlibre.data.network.AccountProfile
import co.asssie.qrlibre.data.network.AccountProfileResult

/** Mi cuenta only becomes editable once a real account session exists. */
internal fun accountCanEdit(hasAccount: Boolean): Boolean = hasAccount

/** Cached account name for headers; blank strings fall back to the default. */
internal fun accountHeaderName(cached: String?): String? = cached?.trim()?.takeIf { it.isNotEmpty() }

/** Legacy phones keep using the validation email as local profile; accounts do not. */
internal fun shouldRememberLegacyValidationEmail(hasAccount: Boolean): Boolean = !hasAccount

/** Keeps only the six digits of an account OTP field while typing. */
internal fun sanitizeRegistrationCode(value: String): String = value.filter { it in '0'..'9' }.take(6)

/** The business email linked to the account, if the profile has one. */
internal fun accountValidationEmail(profile: AccountProfile?): String? =
    profile
        ?.merchant
        ?.email
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

/** True when the typed name differs from the last saved name and is not blank. */
internal fun accountNameDirty(
    current: String,
    saved: String,
): Boolean = current.isNotBlank() && current.trim() != saved.trim()

/** Whether the profile has a linked merchant email that can be unlinked. */
internal fun accountHasLinkedMerchant(profile: AccountProfile?): Boolean = accountValidationEmail(profile) != null

/** An unauthorized profile response drops back to the locked Mi cuenta state. */
internal fun accountLockedAfter(result: AccountProfileResult): Boolean = result == AccountProfileResult.Unauthorized

/** A successful unlink clears the local device pairing and its history. */
internal fun accountUnlinkClearsDevice(result: AccountActionResult): Boolean = result == AccountActionResult.Done

/** An unauthorized unlink drops the account session back to the locked state. */
internal fun accountUnlinkLocksSession(result: AccountActionResult) = result == AccountActionResult.Unauthorized
