@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming: composables use PascalCase.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.data.update.AndroidApkInspector
import co.asssie.qrlibre.data.update.UpdateFailure
import co.asssie.qrlibre.data.update.UpdateInstaller
import kotlinx.coroutines.launch

private class UpdateActions(
    val onDismiss: () -> Unit,
    val start: () -> Unit,
    val openSettings: () -> Unit,
    val openBrowser: () -> Unit,
)

/** The single update dialog shared by app launch and Settings. */
@Composable
internal fun UpdateDialog(
    info: AppVersionInfo,
    forced: Boolean,
    onDismiss: () -> Unit,
    onVersionChanged: (AppVersionInfo) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installer = remember(context) { UpdateInstaller(context) }
    val inspector = remember(context) { AndroidApkInspector(context) }
    var state by remember(info) { mutableStateOf<UpdateUiState>(UpdateUiState.Ready) }
    DisposableEffect(installer) {
        onDispose { installer.dispose() }
    }
    val startUpdate: () -> Unit = {
        if (!installer.canRequestInstall()) {
            state = UpdateUiState.NeedsPermission
            installer.openPermissionSettings()
        } else {
            state = UpdateUiState.Downloading(0)
            val callbacks = UpdateFlowCallbacks({ state = it }, onVersionChanged)
            scope.launch { runUpdateFlow(context, info, installer, inspector, callbacks) }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (state == UpdateUiState.NeedsPermission && installer.canRequestInstall()) {
            startUpdate()
        }
    }
    val actions =
        UpdateActions(
            onDismiss = onDismiss,
            start = startUpdate,
            openSettings = { installer.openPermissionSettings() },
            openBrowser = { openUpdate(context, updateUrl(info, BuildConfig.LITE)) },
        )
    UpdateDialogFrame(info, forced, state, actions)
}

@Composable
private fun UpdateDialogFrame(
    info: AppVersionInfo,
    forced: Boolean,
    state: UpdateUiState,
    actions: UpdateActions,
) {
    Dialog(onDismissRequest = { if (canDismissUpdate(state, forced)) actions.onDismiss() }) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier =
                    Modifier
                        .padding(horizontal = 24.dp, vertical = 22.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                UpdateBrand()
                UpdateBody(info)
                UpdateStatus(state)
                UpdateActionsRow(info, state, forced, actions)
                Text(
                    text = stringResource(R.string.update_current_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UpdateBrand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Image(
            painter = painterResource(R.drawable.by_asssie_mono),
            contentDescription = stringResource(R.string.brand_by_asssie),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.height(14.dp),
        )
    }
}

@Composable
private fun UpdateBody(info: AppVersionInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.update_dialog_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = info.message.ifBlank { stringResource(R.string.update_body, info.latest) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        UpdateNotes(info.notes)
    }
}

@Composable
private fun UpdateNotes(notes: List<String>) {
    if (notes.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.update_notes_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        notes.forEach { note ->
            Text(
                text = "• $note",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UpdateStatus(state: UpdateUiState) {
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

@Composable
private fun UpdateActionsRow(
    info: AppVersionInfo,
    state: UpdateUiState,
    forced: Boolean,
    actions: UpdateActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        UpdatePrimaryButton(info, state, forced, actions)
        if (state is UpdateUiState.Failed) {
            TextButton(onClick = actions.openBrowser) {
                Text(stringResource(R.string.update_download_browser))
            }
        }
        if (!forced && canDismissUpdate(state, forced)) {
            TextButton(onClick = actions.onDismiss) {
                Text(stringResource(R.string.update_later))
            }
        }
    }
}

@Composable
private fun UpdatePrimaryButton(
    info: AppVersionInfo,
    state: UpdateUiState,
    forced: Boolean,
    actions: UpdateActions,
) {
    when (state) {
        is UpdateUiState.Downloading,
        UpdateUiState.Verifying,
        UpdateUiState.AwaitingUser,
        -> Unit
        UpdateUiState.NeedsPermission ->
            Button(onClick = actions.openSettings) {
                Text(stringResource(R.string.update_open_settings))
            }
        is UpdateUiState.Failed ->
            Button(onClick = actions.start) {
                Text(stringResource(R.string.update_retry))
            }
        UpdateUiState.Ready ->
            if (info.apk != null) {
                Button(onClick = actions.start) {
                    Text(stringResource(R.string.update_now))
                }
            } else {
                Button(
                    onClick = {
                        actions.openBrowser()
                        if (!forced) actions.onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.update_download))
                }
            }
    }
}
