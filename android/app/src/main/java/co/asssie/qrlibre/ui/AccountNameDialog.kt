@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

@Composable
internal fun AccountNameDialog(state: AccountScreenState) {
    val context = LocalContext.current
    val fallbackName = stringResource(R.string.profile_default_name)
    AlertDialog(
        onDismissRequest = { if (!state.nameSaving) state.cancelNameEditing() },
        title = { Text(stringResource(R.string.account_edit_name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.nameDraft,
                    onValueChange = state::updateNameDraft,
                    label = { Text(stringResource(R.string.account_name_label)) },
                    placeholder = { Text(fallbackName) },
                    singleLine = true,
                    enabled = !state.nameSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.nameError?.let { error ->
                    Text(
                        text = profileErrorMessage(context, error),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = state::saveName,
                enabled = state.canSaveName(),
            ) {
                Text(
                    stringResource(
                        if (state.nameSaving) R.string.account_saving else R.string.account_save,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = state::cancelNameEditing,
                enabled = !state.nameSaving,
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
