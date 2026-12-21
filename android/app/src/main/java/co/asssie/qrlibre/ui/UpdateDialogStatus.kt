@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming: composables use PascalCase.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.update.UpdateFailure

@Composable
internal fun UpdateStatus(state: UpdateUiState) {
    val text = statusText(state)
    if (text.isEmpty()) return
    val color =
        if (state is UpdateUiState.Failed) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = color)
        if (state is UpdateUiState.Downloading) {
            val progress = state.percent.coerceIn(0, 100) / 100f
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else if (state == UpdateUiState.Verifying) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun statusText(state: UpdateUiState): String =
    when (state) {
        UpdateUiState.Ready -> ""
        is UpdateUiState.Downloading ->
            if (state.percent > 0) {
                stringResource(R.string.update_downloading_percent, state.percent)
            } else {
                stringResource(R.string.update_downloading)
            }
        UpdateUiState.Verifying -> stringResource(R.string.update_verifying)
        UpdateUiState.AwaitingUser -> stringResource(R.string.update_installing)
        UpdateUiState.NeedsPermission -> stringResource(R.string.update_permission_needed)
        is UpdateUiState.Failed -> stringResource(failureMessage(state.failure))
    }

private fun failureMessage(failure: UpdateFailure): Int =
    when (failure) {
        UpdateFailure.Network,
        UpdateFailure.Http,
        UpdateFailure.VersionChanged,
        -> R.string.update_error_network
        UpdateFailure.Size,
        UpdateFailure.Hash,
        UpdateFailure.Verify,
        -> R.string.update_error_verify
        UpdateFailure.Storage -> R.string.update_error_file
        UpdateFailure.Install -> R.string.update_error_install
    }
