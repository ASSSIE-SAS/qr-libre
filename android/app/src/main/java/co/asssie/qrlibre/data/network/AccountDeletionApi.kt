package co.asssie.qrlibre.data.network

import org.json.JSONObject
import java.net.HttpURLConnection

private const val DELETION_CODE_LENGTH = 6
private const val HTTP_UNPROCESSABLE = 422

/** Outcome of either step of deleting the personal account. */
internal enum class AccountDeletionResult {
    /** The confirmation code went to the account's email. */
    CodeSent,

    /** The account and its linked merchant no longer exist on the server. */
    Deleted,

    /** Malformed, wrong or expired code: nothing was deleted. */
    WrongCode,

    /** Another code was requested moments ago. */
    RateLimited,
    Unauthorized,
    UpgradeRequired,
    Unavailable,
}

/** Emails the code that [confirmAccountDeletion] must send back. */
internal fun BackendClient.requestAccountDeletion(accountToken: String): AccountDeletionResult =
    postDeletion(accountToken, "/v1/account/delete", "{}")

/** Deletes the account. It cannot be undone. */
internal fun BackendClient.confirmAccountDeletion(
    accountToken: String,
    code: String,
): AccountDeletionResult {
    val normalized = code.trim()
    val wellFormed = normalized.length == DELETION_CODE_LENGTH && normalized.all { it in '0'..'9' }
    if (accountToken.isNotBlank() && !wellFormed) return AccountDeletionResult.WrongCode
    val body = JSONObject().put("code", normalized).toString()
    return postDeletion(accountToken, "/v1/account/delete/confirm", body)
}

private fun BackendClient.postDeletion(
    accountToken: String,
    path: String,
    body: String,
): AccountDeletionResult {
    if (accountToken.isBlank()) return AccountDeletionResult.Unauthorized
    return when (signedPostRaw(accountToken, path, body)?.first) {
        HttpURLConnection.HTTP_ACCEPTED -> AccountDeletionResult.CodeSent
        HttpURLConnection.HTTP_NO_CONTENT -> AccountDeletionResult.Deleted
        HttpURLConnection.HTTP_UNAUTHORIZED -> AccountDeletionResult.Unauthorized
        HTTP_UNPROCESSABLE -> AccountDeletionResult.WrongCode
        HTTP_TOO_MANY_REQUESTS -> AccountDeletionResult.RateLimited
        HTTP_UPGRADE_REQUIRED -> AccountDeletionResult.UpgradeRequired
        else -> AccountDeletionResult.Unavailable
    }
}
