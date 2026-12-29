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
import co.asssie.qrlibre.data.update.UpdateInstaller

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
    // A compile-time constant: R8 drops the installer below from Play builds.
    if (BuildConfig.PLAY_STORE) {
        val openPlay = { openPlayListing(context) }
        val actions = UpdateActions(onDismiss, start = {}, openSettings = {}, openBrowser = openPlay)
        UpdateDialogFrame(info.copy(apk = null), forced, UpdateUiState.Ready, actions)
        return
    }
    val scope = rememberCoroutineScope()
    val installer = remember(context) { UpdateInstaller(context) }
    val inspector = remember(context) { AndroidApkInspector(context) }
    val starter =
        remember(context, installer, inspector) {
            UpdateFlowStarter(context, installer, inspector)
        }
    var state by remember(info) { mutableStateOf<UpdateUiState>(UpdateUiState.Ready) }
    DisposableEffect(installer) {
        onDispose { installer.dispose() }
    }
    val startUpdate: () -> Unit = {
        val callbacks = UpdateFlowCallbacks({ state = it }, onVersionChanged, onDismiss)
        starter.start(scope, info, state, callbacks)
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
            modifier = Modifier.height(22.dp),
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
            text = info.message.ifBlank { updateBodyText(info.latest) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        UpdateNotes(info.notes)
    }
}

@Composable
private fun updateBodyText(latest: String): String =
    if (BuildConfig.PLAY_STORE) {
        stringResource(R.string.update_body_play)
    } else {
        stringResource(R.string.update_body, latest)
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
private fun UpdateActionsRow(
    info: AppVersionInfo,
    state: UpdateUiState,
    forced: Boolean,
    actions: UpdateActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpdatePrimaryButton(info, state, forced, actions)
            if (!forced && canDismissUpdate(state, forced)) {
                TextButton(onClick = actions.onDismiss) {
                    Text(stringResource(R.string.update_later))
                }
            }
        }
        if (state is UpdateUiState.Failed) {
            TextButton(onClick = actions.openBrowser) {
                Text(stringResource(R.string.update_download_browser))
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
                    val label = if (BuildConfig.PLAY_STORE) R.string.update_open_play else R.string.update_download
                    Text(stringResource(label))
                }
            }
    }
}
