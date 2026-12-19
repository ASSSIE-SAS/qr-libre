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
    val context = state.context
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
        val dismiss = { state.dismissUpdate(pendingUpdate) }
        val laterButton: (@Composable () -> Unit)? =
            if (forced) {
                null
            } else {
                {
                    TextButton(onClick = dismiss) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            }
        AlertDialog(
            onDismissRequest = { if (!forced) dismiss() },
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                Text(
                    pendingUpdate.message.ifBlank {
                        stringResource(R.string.update_body, pendingUpdate.latest)
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        openUpdate(context, updateUrl(pendingUpdate, BuildConfig.LITE))
                        if (!forced) dismiss()
                    },
                ) {
                    Text(stringResource(R.string.update_download))
                }
            },
            dismissButton = laterButton,
        )
    }
}
