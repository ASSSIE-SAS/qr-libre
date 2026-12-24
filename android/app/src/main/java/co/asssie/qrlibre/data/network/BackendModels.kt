package co.asssie.qrlibre.data.network

import co.asssie.qrlibre.BuildConfig

/**
 * The only network host the app talks to. It is fixed at build time on purpose:
 * release builds always use https://api.asssie.co; debug builds may override it
 * with -Pqrlibre.apiBaseUrl for staging tests. It is never settable at runtime:
 * a user-supplied URL would turn a stolen device token into an exfiltration path.
 */
internal val BACKEND_BASE_URL = BuildConfig.API_BASE_URL
internal const val PAIRING_CODE_LENGTH = 10

internal data class PairedDevice(
    val deviceId: String,
    val merchantId: String,
    val token: String,
)

/** One observation read from the backend. No notification text is ever sent. */
internal data class EmailObservation(
    val seq: Long,
    val provider: String,
    val amountMinor: Long,
    val currency: String,
    val occurredAt: String?,
    val status: ObservationStatus,
    val direction: String = "credit",
    val accountLast4: String? = null,
    val counterparty: String? = null,
    val source: String? = null,
)

/** Result of asking the backend for an Android Key Attestation challenge. */
internal sealed interface AttestChallengeResult {
    data class Success(
        val challenge: String,
    ) : AttestChallengeResult

    object UpgradeRequired : AttestChallengeResult

    object Unavailable : AttestChallengeResult
}

/** Result of registering the device's attested key chain. */
internal sealed interface AttestRegisterResult {
    object Registered : AttestRegisterResult

    object InvalidChallenge : AttestRegisterResult

    object Unauthorized : AttestRegisterResult

    object Rejected : AttestRegisterResult

    object UpgradeRequired : AttestRegisterResult

    object Unavailable : AttestRegisterResult
}

/**
 * What the backend says about one observation. Only [VERIFIED] may be spoken
 * or counted as money; anything else waits for the owner to check it by hand.
 * [STALE] is an email that reached the backend long after the payment: it is
 * shown as late and is never treated as verified.
 */
internal enum class ObservationStatus(
    val wire: String,
) {
    VERIFIED("verified"),
    UNVERIFIED("unverified"),
    STALE("stale"),
    ;

    companion object {
        /** An unknown, blank or missing status is never trusted as verified. */
        fun parse(raw: String?): ObservationStatus =
            when (raw) {
                VERIFIED.wire -> VERIFIED
                STALE.wire -> STALE
                else -> UNVERIFIED
            }
    }
}

/** Optional message the version service asks every installed app to show. */
internal data class AppNotice(
    val id: String,
    val text: String,
)

/** What the backend says about the current release. */
internal data class AppVersionInfo(
    val minimum: String,
    val latest: String,
    val updateUrl: String,
    val message: String,
    val notice: AppNotice? = null,
    val notes: List<String> = emptyList(),
    val apk: UpdateApk? = null,
)

/*
 * Two server answers are not network failures and must never be retried
 * silently:
 * - `UpgradeRequired` (HTTP 426): this build is below the minimum version the
 *   backend accepts. Every route except the version check answers it.
 * - `RateLimited` (HTTP 429): too many pairing attempts. `retryAfterSeconds`
 *   is the server's `Retry-After` when it sent a number of seconds.
 */

internal sealed interface PairResult {
    data class Success(
        val device: PairedDevice,
    ) : PairResult

    object InvalidCode : PairResult

    /** HTTP 409: the merchant belongs to another account or the account already has one. */
    object Conflict : PairResult

    object UpgradeRequired : PairResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : PairResult

    object Unavailable : PairResult
}

internal sealed interface RequestCodeResult {
    object Sent : RequestCodeResult

    object InvalidEmail : RequestCodeResult

    /** HTTP 409: the account already has a different linked merchant. */
    object Conflict : RequestCodeResult

    object Disabled : RequestCodeResult

    object UpgradeRequired : RequestCodeResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : RequestCodeResult

    object Unavailable : RequestCodeResult
}

internal sealed interface ObservationsResult {
    data class Success(
        val observations: List<EmailObservation>,
    ) : ObservationsResult

    object Unauthorized : ObservationsResult

    object UpgradeRequired : ObservationsResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : ObservationsResult

    object Unavailable : ObservationsResult
}

internal sealed interface RevokeResult {
    object Revoked : RevokeResult

    object Unauthorized : RevokeResult

    /** HTTP 426: this build is below the minimum version the server accepts. */
    object UpgradeRequired : RevokeResult

    object Unavailable : RevokeResult
}

/**
 * First step of withdrawing the merchant's authorization. The backend no
 * longer revokes on this call: it emails a six-digit code that
 * [BackendClient.confirmMerchantRevoke] must send back.
 */
internal sealed interface SelfRevokeStartResult {
    /** The code went to the merchant's registered email. */
    object CodeSent : SelfRevokeStartResult

    /** An older backend that still revoked on the first call. */
    object Revoked : SelfRevokeStartResult

    /** HTTP 409: the merchant has no email to confirm against. */
    object NoEmail : SelfRevokeStartResult

    object Unauthorized : SelfRevokeStartResult

    object UpgradeRequired : SelfRevokeStartResult

    object Unavailable : SelfRevokeStartResult
}

/** Second step: the emailed code either revokes the merchant or is refused. */
internal sealed interface SelfRevokeConfirmResult {
    object Revoked : SelfRevokeConfirmResult

    /** The code is malformed, wrong or expired: nothing was revoked. */
    object WrongCode : SelfRevokeConfirmResult

    object UpgradeRequired : SelfRevokeConfirmResult

    object Unavailable : SelfRevokeConfirmResult
}

internal data class LinkedDevice(
    val id: String,
    val label: String,
    val createdAt: String?,
    val lastSeenAt: String?,
)

internal sealed interface DevicesResult {
    data class Success(
        val devices: List<LinkedDevice>,
    ) : DevicesResult

    object Unauthorized : DevicesResult

    object UpgradeRequired : DevicesResult

    object Unavailable : DevicesResult
}

internal sealed interface ConsentResult {
    object Recorded : ConsentResult

    object Unauthorized : ConsentResult

    object Unavailable : ConsentResult
}

/** Personal account session returned by `POST /v1/account/verify`. */
internal data class AccountSession(
    val accountId: String,
    val email: String,
    val token: String,
    val displayName: String?,
)

/** Business (validation) email linked to a personal account. */
internal data class AccountMerchant(
    val id: String,
    val email: String,
)

/** Account profile returned by `GET/PUT /v1/account/me`. */
internal data class AccountProfile(
    val accountId: String,
    val email: String,
    val displayName: String?,
    val merchant: AccountMerchant?,
)

internal sealed interface AccountVerifyResult {
    data class Success(
        val session: AccountSession,
    ) : AccountVerifyResult

    object InvalidCode : AccountVerifyResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : AccountVerifyResult

    object UpgradeRequired : AccountVerifyResult

    object Unavailable : AccountVerifyResult
}

internal sealed interface AccountProfileResult {
    data class Success(
        val profile: AccountProfile,
    ) : AccountProfileResult

    object Unauthorized : AccountProfileResult

    object UpgradeRequired : AccountProfileResult

    object Unavailable : AccountProfileResult

    object Conflict : AccountProfileResult
}

internal sealed interface AccountActionResult {
    object Done : AccountActionResult

    object Unauthorized : AccountActionResult

    object Unavailable : AccountActionResult
}
