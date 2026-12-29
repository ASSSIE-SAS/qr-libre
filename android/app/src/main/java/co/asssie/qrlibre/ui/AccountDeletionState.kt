package co.asssie.qrlibre.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.AccountDeletionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class AccountDeletionStep { Hidden, Explain, EnterCode }

/** The two server calls behind the flow, replaceable in tests. */
internal class AccountDeletionCalls(
    val requestCode: () -> AccountDeletionResult,
    val confirm: (String) -> AccountDeletionResult,
)

/** The message for a result that did not advance the flow, or null. */
@StringRes
internal fun deletionErrorRes(result: AccountDeletionResult): Int? =
    when (result) {
        AccountDeletionResult.WrongCode -> R.string.account_register_invalid_code
        AccountDeletionResult.RateLimited -> R.string.account_register_limit
        AccountDeletionResult.UpgradeRequired -> R.string.validation_upgrade_required
        AccountDeletionResult.Unavailable -> R.string.account_register_unavailable
        AccountDeletionResult.CodeSent,
        AccountDeletionResult.Deleted,
        AccountDeletionResult.Unauthorized,
        -> null
    }

/**
 * Deleting the personal account: explain, email a code, confirm it. Local data
 * is only cleared by [onDeleted], after the server confirmed the deletion.
 */
internal class AccountDeletionState(
    private val scope: CoroutineScope,
    private val calls: AccountDeletionCalls,
    private val onDeleted: suspend () -> Unit,
    private val onUnauthorized: () -> Unit,
) {
    var step by mutableStateOf(AccountDeletionStep.Hidden)
        private set
    var code by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set

    @get:StringRes
    var error by mutableStateOf<Int?>(null)
        private set

    val canConfirm: Boolean
        get() = !busy && code.length == CODE_LENGTH

    fun open() {
        code = ""
        error = null
        step = AccountDeletionStep.Explain
    }

    fun dismiss() {
        if (!busy) step = AccountDeletionStep.Hidden
    }

    fun updateCode(value: String) {
        code = sanitizeRegistrationCode(value)
        error = null
    }

    fun requestCode() = run(calls.requestCode)

    fun confirm() {
        if (!canConfirm) return
        val typed = code
        run { calls.confirm(typed) }
    }

    private fun run(call: () -> AccountDeletionResult) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { call() }
            if (result == AccountDeletionResult.Deleted) onDeleted()
            busy = false
            apply(result)
        }
    }

    private fun apply(result: AccountDeletionResult) {
        error = deletionErrorRes(result)
        when (result) {
            AccountDeletionResult.CodeSent -> {
                code = ""
                step = AccountDeletionStep.EnterCode
            }
            AccountDeletionResult.Deleted -> step = AccountDeletionStep.Hidden
            AccountDeletionResult.Unauthorized -> {
                step = AccountDeletionStep.Hidden
                onUnauthorized()
            }
            else -> Unit
        }
    }

    private companion object {
        const val CODE_LENGTH = 6
    }
}
