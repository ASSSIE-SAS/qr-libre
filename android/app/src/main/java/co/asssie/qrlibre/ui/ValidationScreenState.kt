package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.PairResult
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.preferences.AccountTokenStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.email.EmailWatchSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal enum class ValidationMode {
    ACCOUNT,
    LEGACY,
}

internal fun validationMode(hasAccount: Boolean) = if (hasAccount) ValidationMode.ACCOUNT else ValidationMode.LEGACY

/** Resource of the user-facing error for a pairing/merchant verify result. */
internal fun validationPairErrorRes(result: PairResult): Int? =
    when (result) {
        is PairResult.Success -> null
        PairResult.InvalidCode -> R.string.validation_code_invalid
        PairResult.Conflict -> R.string.validation_merchant_conflict
        PairResult.UpgradeRequired -> R.string.validation_upgrade_required
        is PairResult.RateLimited -> null
        PairResult.Unavailable -> R.string.validation_network
    }

/**
 * State and actions of [ValidationScreen]: the pairing/email flow, the manual
 * sync and the local/remote disconnect. Kept outside the composable so the
 * screen only paints and wires callbacks.
 */
internal class ValidationScreenState(
    val context: Context,
    val scope: CoroutineScope,
) {
    val tokenStore = DeviceTokenStore(context)
    val accountStore = AccountTokenStore(context)
    val observationsDb = EmailObservationsDb.get(context)
    val client = BackendClient(signer = DeviceAttestation(context))

    var device by mutableStateOf(tokenStore.load())
    var accountSession by mutableStateOf(accountStore.load())
    var code by mutableStateOf("")
    var email by mutableStateOf("")
    var otp by mutableStateOf("")
    var codeSent by mutableStateOf(false)
    var operatorMode by mutableStateOf(false)
    var resendRemaining by mutableStateOf(0)
    var emailWatch by mutableStateOf(EmailWatchSetting.isEnabled(context))
    var ingestAddress by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var feedback by mutableStateOf<String?>(null)
    var showHelp by mutableStateOf(false)
    var confirmLocalDelete by mutableStateOf(false)

    /** Refreshes the account session when the screen enters. */
    fun refreshAccountSession() {
        accountSession = accountStore.load()
    }

    /** Reads the forwarding address for the stored token, if any. */
    suspend fun refreshIngestAddress() {
        ingestAddress =
            device?.let { stored ->
                withContext(Dispatchers.IO) { client.ingestAddress(stored.token) }
            }
    }

    /** Counts down the resend cooldown one second at a time. */
    suspend fun tickResend() {
        if (resendRemaining > 0) {
            delay(1_000)
            resendRemaining -= 1
        }
    }

    fun updateCode(value: String) {
        code =
            value
                .filter { it in '0'..'9' || it in 'A'..'Z' || it in 'a'..'z' || it == '-' }
                .uppercase()
                .take(12)
        error = null
    }

    fun updateOtp(value: String) {
        otp = value.filter { it in '0'..'9' }.take(6)
        error = null
    }

    fun updateEmail(value: String) {
        email = value
        error = null
    }

    fun changeOperatorMode(enabled: Boolean) {
        operatorMode = enabled
        error = null
        feedback = null
    }

    fun toggleHelp() {
        showHelp = !showHelp
    }

    fun toggleWatch(enabled: Boolean) {
        if (enabled) {
            EmailWatchSetting.start(context)
        } else {
            EmailWatchSetting.stop(context)
        }
        emailWatch = enabled
    }

    fun requestLocalDelete() {
        confirmLocalDelete = true
    }

    fun dismissLocalDelete() {
        confirmLocalDelete = false
    }

    fun handleUnauthorized() {
        EmailWatchSetting.stop(context)
        emailWatch = false
        tokenStore.clear()
        EmailWatchSetting.resetCursor(context)
        observationsDb.clear()
        device = null
        error = context.getString(R.string.validation_revoked)
    }

    fun changeEmail() {
        codeSent = false
        otp = ""
        resendRemaining = 0
        error = null
        feedback = null
    }
}
