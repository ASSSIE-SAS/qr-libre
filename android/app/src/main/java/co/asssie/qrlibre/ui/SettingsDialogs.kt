package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.AppVersionInfo

@Composable
internal fun SettingsUpdateDialog(
    info: AppVersionInfo?,
    onDismiss: () -> Unit,
) {
    if (info == null) return
    val context = LocalContext.current
    val forced = isNewerVersion(info.minimum, BuildConfig.VERSION_NAME)
    AlertDialog(
        onDismissRequest = { if (!forced) onDismiss() },
        title = { Text(stringResource(R.string.update_title)) },
        text = {
            Text(
                info.message.ifBlank {
                    stringResource(R.string.update_body, info.latest)
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    openUpdate(context, updateUrl(info, BuildConfig.LITE))
                    if (!forced) onDismiss()
                },
            ) {
                Text(stringResource(R.string.update_download))
            }
        },
        dismissButton =
            if (forced) {
                null
            } else {
                {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            },
    )
}

@Composable
internal fun SettingsDayScheduleDialog(
    visible: Boolean,
    startHour: Int,
    endHour: Int,
    onStartHourChange: (Int) -> Unit,
    onEndHourChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_day_schedule_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_day_schedule_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.settings_day_start_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                HourChipRow(
                    selected = startHour,
                    onSelect = onStartHourChange,
                )
                Text(
                    text = stringResource(R.string.settings_day_end_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                HourChipRow(
                    selected = endHour,
                    onSelect = onEndHourChange,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.settings_day_schedule_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors =
                    ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
