package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.DevicesResult
import co.asssie.qrlibre.data.network.LinkedDevice
import co.asssie.qrlibre.data.network.RevokeResult
import co.asssie.qrlibre.data.preferences.StoredDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lists all active devices paired to the current merchant and lets the owner
 * revoke another phone from the app without touching the current session.
 */
@Composable
internal fun LinkedDevicesSection(
    stored: StoredDevice,
    client: BackendClient,
    onUnauthorized: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<LinkedDevice>?>(null) }
    var loadError by remember { mutableStateOf(false) }
    var busyDeviceId by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var pendingRevoke by remember { mutableStateOf<LinkedDevice?>(null) }
    var authError by remember { mutableStateOf<BreBAuthError?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(stored.deviceId, reloadTick) {
        loadError = false
        val result = withContext(Dispatchers.IO) { client.listDevices(stored.token) }
        when (result) {
            is DevicesResult.Success -> devices = result.devices
            DevicesResult.Unauthorized -> onUnauthorized()
            DevicesResult.UpgradeRequired, DevicesResult.Unavailable -> loadError = true
        }
    }

    fun executeRevoke(target: LinkedDevice) {
        if (busyDeviceId != null) return
        busyDeviceId = target.id
        actionError = null
        scope.launch {
            val res = withContext(Dispatchers.IO) { client.revokeMyDevice(stored.token, target.id) }
            busyDeviceId = null
            when (res) {
                RevokeResult.Revoked -> reloadTick += 1
                RevokeResult.Unauthorized -> onUnauthorized()
                RevokeResult.UpgradeRequired -> {
                    actionError = context.getString(R.string.validation_upgrade_required)
                }
                RevokeResult.Unavailable -> {
                    actionError = context.getString(R.string.validation_devices_revoke_failed)
                }
            }
        }
    }

    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.validation_devices_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            when {
                loadError -> Text(
                    text = stringResource(R.string.validation_devices_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                devices == null -> Text(
                    text = stringResource(R.string.validation_devices_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                devices.orEmpty().isEmpty() -> Text(
                    text = stringResource(R.string.validation_devices_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    devices.orEmpty().forEach { entry ->
                        val isSelf = entry.id == stored.deviceId
                        val name = entry.label.ifBlank {
                            stringResource(R.string.validation_device_unnamed)
                        }
                        val dates = formatDeviceDates(
                            createdAt = entry.createdAt,
                            lastSeenAt = entry.lastSeenAt,
                            createdLabel = stringResource(R.string.validation_device_created),
                            lastSeenLabel = stringResource(R.string.validation_device_last_seen),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSelf) {
                                        stringResource(R.string.validation_device_this_phone, name)
                                    } else {
                                        name
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (dates.isNotEmpty()) {
                                    Text(
                                        text = dates,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (!isSelf) {
                                Spacer(Modifier.width(8.dp))
                                TextButton(
                                    enabled = busyDeviceId == null,
                                    onClick = {
                                        authError = null
                                        pendingRevoke = entry
                                    },
                                ) {
                                    Text(
                                        text = stringResource(R.string.validation_device_revoke),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (actionError != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = actionError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.DangerText,
                )
            }
        }
    }

    val target = pendingRevoke
    if (target != null) {
        val targetName = target.label.ifBlank { stringResource(R.string.validation_device_unnamed) }
        AlertDialog(
            onDismissRequest = { pendingRevoke = null },
            title = { Text(stringResource(R.string.validation_device_revoke_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.validation_device_revoke_body, targetName))
                    if (authError != null) {
                        val msgRes = when (authError!!) {
                            BreBAuthError.NO_SCREEN_LOCK -> R.string.breb_auth_no_screen_lock
                            BreBAuthError.LOCKED_OUT -> R.string.breb_auth_locked_out
                            BreBAuthError.UNAVAILABLE -> R.string.breb_auth_unavailable
                        }
                        Text(
                            text = stringResource(msgRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = QrLibreColors.DangerText,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val activity = context as? FragmentActivity
                        if (activity != null && hasScreenLock(activity)) {
                            authenticateToChangeBreb(
                                activity = activity,
                                titleRes = R.string.validation_device_revoke_title,
                                onSuccess = {
                                    pendingRevoke = null
                                    executeRevoke(target)
                                },
                                onError = { authError = it },
                            )
                        } else {
                            pendingRevoke = null
                            executeRevoke(target)
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.validation_device_revoke),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevoke = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private fun formatDeviceDates(
    createdAt: String?,
    lastSeenAt: String?,
    createdLabel: String,
    lastSeenLabel: String,
): String {
    val parts = buildList {
        shortIsoDate(createdAt)?.let { add("$createdLabel $it") }
        shortIsoDate(lastSeenAt)?.let { add("$lastSeenLabel $it") }
    }
    return parts.joinToString(" · ")
}

private fun shortIsoDate(raw: String?): String? {
    val date = raw?.trim()?.take(10) ?: return null
    val pieces = date.split("-")
    return if (pieces.size == 3) "${pieces[2]}/${pieces[1]}/${pieces[0]}" else null
}
