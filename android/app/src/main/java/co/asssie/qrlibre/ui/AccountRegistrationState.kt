package co.asssie.qrlibre.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.asssie.qrlibre.data.network.AccountVerifyResult
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.RequestCodeResult
import co.asssie.qrlibre.data.network.isValidEmail
import co.asssie.qrlibre.data.preferences.StoredAccount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface AccountRegistrationError {
    object EmailInvalid : AccountRegistrationError

    object CodeInvalid : AccountRegistrationError

    object AccountHasMerchant : AccountRegistrationError

    object Disabled : AccountRegistrationError

    object UpgradeRequired : AccountRegistrationError

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : AccountRegistrationError

    object Unavailable : AccountRegistrationError

    object SaveFailed : AccountRegistrationError

    object SendLimitReached : AccountRegistrationError
}

internal enum class AccountRegistrationFeedback {
    CodeSent,
}

private const val MAX_EMAIL_CHARS = 254

/**
 * State and actions of [AccountRegistrationScreen]. The screen only paints;
 * this class maps backend answers to user-facing states and persists the
 * returned account session through [persistAccount].
 */
internal class AccountRegistrationState(
    private val scope: CoroutineScope,
    private val client: BackendClient,
    private val persistAccount: (StoredAccount) -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    var email by mutableStateOf("")
    var otp by mutableStateOf("")
    var codeSent by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<AccountRegistrationError?>(null)
    var feedback by mutableStateOf<AccountRegistrationFeedback?>(null)
    var resendRemaining by mutableStateOf(0)

    fun updateEmail(value: String) {
        email = value.take(MAX_EMAIL_CHARS)
        error = null
        feedback = null
    }

    fun updateOtp(value: String) {
        otp = sanitizeRegistrationCode(value)
        error = null
    }

    fun changeEmail() {
        codeSent = false
        otp = ""
        resendRemaining = 0
        error = null
        feedback = null
    }

    suspend fun tickResend() {
        if (resendRemaining > 0) {
            delay(1_000)
            resendRemaining -= 1
        }
    }

    fun sendCode(
        codeRequests: Int,
        onCodeRequest: () -> Unit,
    ) {
        if (busy) return
        val normalized = email.trim().lowercase()
        when {
            codeRequests >= OTP_SEND_LIMIT -> {
                error = AccountRegistrationError.SendLimitReached
            }
            !isValidEmail(normalized) -> {
                error = AccountRegistrationError.EmailInvalid
            }
            else -> launchSendCode(normalized, onCodeRequest)
        }
    }

    fun verifyCode(onRegistered: () -> Unit) {
        if (busy) return
        val normalizedEmail = email.trim().lowercase()
        val normalizedCode = otp.trim()
        when {
            !isValidEmail(normalizedEmail) -> {
                error = AccountRegistrationError.EmailInvalid
            }
            normalizedCode.length != 6 -> {
                error = AccountRegistrationError.CodeInvalid
            }
            else -> launchVerifyCode(normalizedEmail, normalizedCode, onRegistered)
        }
    }

    private fun launchSendCode(
        normalized: String,
        onCodeRequest: () -> Unit,
    ) {
        busy = true
        error = null
        feedback = null
        scope.launch {
            val result = withContext(ioDispatcher) { client.requestAccountCode(normalized) }
            busy = false
            val failure = requestError(result)
            if (failure != null) {
                error = failure
                return@launch
            }
            codeSent = true
            otp = ""
            resendRemaining = 60
            feedback = AccountRegistrationFeedback.CodeSent
            onCodeRequest()
        }
    }

    private fun launchVerifyCode(
        normalizedEmail: String,
        normalizedCode: String,
        onRegistered: () -> Unit,
    ) {
        busy = true
        error = null
        feedback = null
        scope.launch {
            val result =
                withContext(ioDispatcher) {
                    client.verifyAccountCode(normalizedEmail, normalizedCode)
                }
            busy = false
            when (result) {
                is AccountVerifyResult.Success -> persistVerified(result, onRegistered)
                AccountVerifyResult.InvalidCode -> error = AccountRegistrationError.CodeInvalid
                is AccountVerifyResult.RateLimited ->
                    error = AccountRegistrationError.RateLimited(result.retryAfterSeconds)
                AccountVerifyResult.UpgradeRequired ->
                    error = AccountRegistrationError.UpgradeRequired
                AccountVerifyResult.Unavailable ->
                    error = AccountRegistrationError.Unavailable
            }
        }
    }

    private suspend fun persistVerified(
        result: AccountVerifyResult.Success,
        onRegistered: () -> Unit,
    ) {
        val session = result.session
        val displayName =
            session.displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: session.email.substringBefore('@')
        val stored =
            StoredAccount(
                accountId = session.accountId,
                email = session.email,
                displayName = displayName,
                token = session.token,
            )
        val saved = withContext(ioDispatcher) { persistAccount(stored) }
        if (!saved) {
            error = AccountRegistrationError.SaveFailed
            return
        }
        onRegistered()
    }

    private fun requestError(result: RequestCodeResult): AccountRegistrationError? =
        when (result) {
            RequestCodeResult.Sent -> null
            RequestCodeResult.InvalidEmail -> AccountRegistrationError.EmailInvalid
            RequestCodeResult.Conflict -> AccountRegistrationError.AccountHasMerchant
            RequestCodeResult.Disabled -> AccountRegistrationError.Disabled
            RequestCodeResult.UpgradeRequired -> AccountRegistrationError.UpgradeRequired
            is RequestCodeResult.RateLimited ->
                AccountRegistrationError.RateLimited(result.retryAfterSeconds)
            RequestCodeResult.Unavailable -> AccountRegistrationError.Unavailable
        }
}
