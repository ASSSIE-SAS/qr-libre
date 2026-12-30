@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

@Composable
internal fun AccountValidationCard(
    state: AccountScreenState,
    onOpenValidation: () -> Unit,
    onUnlink: () -> Unit,
) {
    val error = state.profileError
    val loading = state.profileLoading || (state.profile == null && error == null)
    AccountSectionLabel(stringResource(R.string.account_email_validation))
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                loading -> ValidationLoadingRow()
                error != null -> {
                    val context = LocalContext.current
                    ValidationErrorState(
                        message = profileErrorMessage(context, error),
                        busy = state.busy,
                        onRetry = state::retryLoadProfile,
                    )
                }
                else -> ValidationReadyContent(state = state, onOpenValidation = onOpenValidation, onUnlink = onUnlink)
            }
        }
    }
}

@Composable
private fun ValidationLoadingRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.account_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ValidationErrorState(
    message: String,
    busy: Boolean,
    onRetry: () -> Unit,
) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = QrLibreColors.DangerText,
    )
    AccountNeutralButton(
        text = stringResource(R.string.account_retry),
        onClick = onRetry,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ValidationReadyContent(
    state: AccountScreenState,
    onOpenValidation: () -> Unit,
    onUnlink: () -> Unit,
) {
    val validationEmail = accountValidationEmail(state.profile)
    ValidationStatusRow(validationEmail)
    Text(
        text = stringResource(R.string.account_validation_helper),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.unlinkError) {
        Text(
            text = stringResource(R.string.account_unlink_error),
            style = MaterialTheme.typography.bodySmall,
            color = QrLibreColors.DangerText,
        )
    }
    ValidationAction(
        validationEmail = validationEmail,
        busy = state.busy,
        onOpenValidation = onOpenValidation,
        onUnlink = onUnlink,
    )
}

@Composable
private fun ValidationStatusRow(validationEmail: String?) {
    if (validationEmail == null) {
        Text(
            text = stringResource(R.string.account_email_validation_none),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = validationEmail,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(10.dp))
        AccountStatusPill(
            text = stringResource(R.string.account_validation_linked),
            positive = true,
        )
    }
}

@Composable
private fun ValidationAction(
    validationEmail: String?,
    busy: Boolean,
    onOpenValidation: () -> Unit,
    onUnlink: () -> Unit,
) {
    if (validationEmail != null) {
        TextButton(
            onClick = onUnlink,
            enabled = !busy,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.account_unlink),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    } else {
        Button(
            onClick = onOpenValidation,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.account_link_merchant))
        }
    }
}
