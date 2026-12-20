package co.asssie.qrlibre.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R

/** Modal dialogs owned by the app shell: crash and updates. */
@Composable
internal fun QrLibreAppDialogs(
    state: QrLibreAppState,
    crashReport: String?,
    onReportCrash: (String) -> Unit,
    onDismissCrash: () -> Unit,
) {
    if (crashReport != null) {
        AlertDialog(
            onDismissRequest = onDismissCrash,
            title = { Text(stringResource(R.string.crash_report_title)) },
            text = { Text(stringResource(R.string.crash_report_body)) },
            confirmButton = {
                TextButton(onClick = { onReportCrash(crashReport) }) {
                    Text(stringResource(R.string.crash_report_send))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCrash) {
                    Text(stringResource(R.string.crash_report_dismiss))
                }
            },
        )
    }

    val pendingUpdate = state.updateInfo
    if (state.showUpdate && pendingUpdate != null) {
        val forced = isNewerVersion(pendingUpdate.minimum, BuildConfig.VERSION_NAME)
        UpdateDialog(
            info = pendingUpdate,
            forced = forced,
            onDismiss = { state.dismissUpdate(pendingUpdate) },
            onVersionChanged = { state.updateInfo = it },
        )
    }
}
