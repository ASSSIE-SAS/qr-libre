@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

/** Shown when there is no account session: what the account is for, then sign in. */
@Composable
internal fun LockedAccountContent(
    state: AccountScreenState,
    onOpenRegister: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.account_register_headline),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.account_locked_benefit),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (state.sessionExpired) {
            ValidationNotice(
                message = stringResource(R.string.account_session_ended),
                isError = true,
            )
        }
        Button(
            onClick = onOpenRegister,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.account_register_title))
        }
        AccentBand(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.account_locked_notice),
                style = MaterialTheme.typography.bodyMedium,
                color = QrLibreColors.OnLimeSoft,
            )
            Text(
                text = stringResource(R.string.account_locked_support),
                style = MaterialTheme.typography.bodySmall,
                color = QrLibreColors.OnLimeSoft,
            )
        }
    }
}
