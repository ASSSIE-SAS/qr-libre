@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

@Composable
internal fun AccountDeleteButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(
            text = stringResource(R.string.account_delete),
            color = QrLibreColors.DangerText,
        )
    }
}

/** Explains what is erased, then asks for the emailed code. */
@Composable
internal fun AccountDeletionDialog(
    state: AccountDeletionState,
    email: String,
) {
    if (state.step == AccountDeletionStep.Hidden) return
    val asksCode = state.step == AccountDeletionStep.EnterCode
    AlertDialog(
        onDismissRequest = state::dismiss,
        title = { Text(stringResource(R.string.account_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (asksCode) DeletionCodeStep(state, email) else Text(stringResource(R.string.account_delete_body))
                state.error?.let { error ->
                    Text(
                        text = stringResource(error),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = if (asksCode) state::confirm else state::requestCode,
                enabled = if (asksCode) state.canConfirm else !state.busy,
            ) {
                val label = if (asksCode) R.string.account_delete_confirm else R.string.account_register_send
                Text(
                    text = stringResource(label),
                    color = QrLibreColors.DangerText,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = state::dismiss, enabled = !state.busy) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun DeletionCodeStep(
    state: AccountDeletionState,
    email: String,
) {
    Text(stringResource(R.string.account_delete_code_sent, email))
    OutlinedTextField(
        value = state.code,
        onValueChange = state::updateCode,
        label = { Text(stringResource(R.string.account_register_code_label)) },
        singleLine = true,
        enabled = !state.busy,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
    TextButton(onClick = state::requestCode, enabled = !state.busy) {
        Text(
            text = stringResource(R.string.legal_withdraw_code_resend),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
