package co.asssie.qrlibre.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.DisplayPairer
import co.asssie.qrlibre.bluetooth.DisplayPairingError
import co.asssie.qrlibre.bluetooth.DisplayPairingStep
import co.asssie.qrlibre.bluetooth.FoundDisplay
import co.asssie.qrlibre.bluetooth.bluetoothReceivePermissions
import co.asssie.qrlibre.bluetooth.hasBluetoothReceivePermissions
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.speaker.SpeakerService

/**
 * "Pantalla externa": scans for the display service, shows what it found, and
 * walks the owner through the system bond prompt and the single provisioning
 * write.
 *
 * The screen paints the [DisplayPairer] state; it never touches the GATT link
 * itself. Leaving the screen stops the scan and any half-open connection.
 */
@Composable
internal fun DisplayScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { PairingStore(context) }
    val pairer = remember(context) { DisplayPairer.get(context) }
    val state by pairer.state.collectAsStateWithLifecycle()
    var storedDisplay by remember { mutableStateOf(store.displayId()) }
    var receiveGranted by remember { mutableStateOf(hasBluetoothReceivePermissions(context)) }
    val permissions = bluetoothReceivePermissions
    val requestBluetooth = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        receiveGranted = hasBluetoothReceivePermissions(context)
    }

    DisposableEffect(pairer) {
        onDispose { pairer.stop() }
    }

    // The pairer persists the display on success; mirror it so "Desemparejar"
    // and a re-entry paint the same name without waiting for another read.
    LaunchedEffect(state.step, state.name) {
        if (state.step == DisplayPairingStep.PAIRED) {
            state.name?.let { storedDisplay = it }
        }
    }

    val showPaired = state.step == DisplayPairingStep.PAIRED ||
        (state.step == DisplayPairingStep.IDLE && storedDisplay != null)
    val pairedName = state.name ?: storedDisplay.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.display_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.display_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            if (!receiveGranted) {
                PermissionCard(
                    title = stringResource(R.string.display_permission_title),
                    body = stringResource(R.string.display_permission_body),
                    action = stringResource(R.string.display_permission_action),
                    onRequest = { requestBluetooth.launch(permissions.toTypedArray()) },
                )
                return@Column
            }

            if (showPaired) {
                Text(
                    text = stringResource(R.string.display_paired, pairedName),
                    style = MaterialTheme.typography.titleSmall,
                    color = QrLibreColors.Green,
                )
                Spacer(Modifier.height(16.dp))
                UnpairButton(
                    onClick = {
                        pairer.forget()
                        storedDisplay = null
                        // The voice may have been stopped while the display
                        // was bonded, and its preference listener is gone with
                        // it. Reconcile now so local announcing comes back.
                        SpeakerService.reconcile(context)
                    },
                )
                return@Column
            }

            when (state.step) {
                DisplayPairingStep.IDLE -> SearchAction { pairer.startScan() }

                DisplayPairingStep.SEARCHING -> {
                    Text(
                        text = stringResource(R.string.display_searching),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                DisplayPairingStep.FOUND -> {
                    Text(
                        text = stringResource(R.string.display_found_headline),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    DisplayList(state.found) { device -> pairer.connect(device.address) }
                    Spacer(Modifier.height(16.dp))
                    SearchAction { pairer.startScan() }
                }

                DisplayPairingStep.NONE_FOUND -> {
                    Text(
                        text = stringResource(R.string.display_none),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    SearchAction { pairer.startScan() }
                }

                DisplayPairingStep.CONNECTING -> {
                    Text(
                        text = stringResource(
                            R.string.display_connecting,
                            state.name.orEmpty(),
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                DisplayPairingStep.WAITING_CODE -> {
                    Text(
                        text = stringResource(R.string.display_code),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                DisplayPairingStep.FAILED -> {
                    val errorText = when (state.error) {
                        DisplayPairingError.PROVISIONING_TOO_LARGE ->
                            R.string.display_error_too_large
                        null -> R.string.display_error
                    }
                    Text(
                        text = stringResource(errorText),
                        style = MaterialTheme.typography.titleSmall,
                        color = QrLibreColors.DangerText,
                    )
                    Spacer(Modifier.height(16.dp))
                    SearchAction { pairer.startScan() }
                }

                DisplayPairingStep.PAIRED -> Unit
            }
        }
    }
}

@Composable
private fun SearchAction(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.display_search),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun DisplayList(
    devices: List<FoundDisplay>,
    onSelect: (FoundDisplay) -> Unit,
) {
    Column {
        devices.forEachIndexed { index, device ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) { onSelect(device) }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
