package co.asssie.qrlibre.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.bluetoothReceivePermissions
import co.asssie.qrlibre.bluetooth.bluetoothSendPermissions
import co.asssie.qrlibre.bluetooth.hasBluetoothReceivePermissions
import co.asssie.qrlibre.bluetooth.hasBluetoothSendPermissions
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.preferences.SpeakerCreditStore
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.pairing.decodePairingPayload
import co.asssie.qrlibre.pairing.encodeBase64Url
import co.asssie.qrlibre.pairing.pairingSummary
import co.asssie.qrlibre.pairing.showsPairingSetup
import co.asssie.qrlibre.speaker.SpeakerService
import co.asssie.qrlibre.speaker.hasNotificationPermission
import co.asssie.qrlibre.speaker.notificationPermissions
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

@Composable
internal fun PairingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { PairingStore(context) }
    var role by remember { mutableStateOf(store.role()) }
    var peer by remember { mutableStateOf(store.peer()) }
    val summary = pairingSummary(role, peer)
    // The normal single-phone mode is the default: pairing is only shown when
    // the owner asks for it or a two-phone setup is already active.
    var showSetup by remember {
        mutableStateOf(role != DeviceRole.CAPTURE || peer != null)
    }
    var announceLocal by remember { mutableStateOf(store.announceLocal()) }
    val displayBonded = store.displayAddress() != null
    // Android 12+ asks for Bluetooth at runtime. Capture still works without
    // it; only the forward to the speaker stays off.
    var bluetoothGranted by remember { mutableStateOf(hasBluetoothSendPermissions(context)) }
    var receiveGranted by remember { mutableStateOf(hasBluetoothReceivePermissions(context)) }
    val bluetoothPermissions = bluetoothSendPermissions
    val receivePermissions = bluetoothReceivePermissions
    val requestBluetooth =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            bluetoothGranted = hasBluetoothSendPermissions(context)
            reconcileBluetooth(context)
        }
    val requestReceiveBluetooth =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            receiveGranted = hasBluetoothReceivePermissions(context)
            // The service owns the link; re-asking lets a now-granted permission
            // restart the scan without the screen touching the GATT client.
            SpeakerService.reconcile(context)
        }
    // Android 13+ hides the fixed notification until this is granted. The
    // service still runs and speaks; only the handle disappears.
    val notificationPermissionList = notificationPermissions
    var notificationGranted by remember {
        mutableStateOf(hasNotificationPermission(context))
    }
    val requestNotifications =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) {
            notificationGranted = hasNotificationPermission(context)
        }

    // The scanner activity owns the camera permission prompt. The result is
    // checked against the pairing codec; an unknown code saves nothing.
    var scanError by remember { mutableStateOf(false) }
    val scanOptions =
        remember(context) {
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(context.getString(R.string.pairing_scan))
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        }
    val scan =
        rememberLauncherForActivityResult(ScanContract()) { result ->
            val contents = result.contents
            if (contents != null) {
                val decoded = decodePairingPayload(contents)
                if (decoded == null) {
                    scanError = true
                } else {
                    store.savePeer(
                        PairedPeer(
                            name = decoded.deviceName,
                            secretBase64Url = encodeBase64Url(decoded.secret),
                            serviceUuid = decoded.serviceUuid,
                        ),
                    )
                    peer = store.peer()
                    scanError = false
                    // Drop the previous pairing's message and hand the new peer to
                    // the service, which is the only owner of the link.
                    SpeakerService.forgetLastMessage(context)
                    SpeakerTotalStore(context).clear()
                    SpeakerCreditStore(context).clear()
                    SpeakerService.reconcile(context)
                }
            }
        }

    val receiverState by SpeakerService.state.collectAsStateWithLifecycle()
    LaunchedEffect(role, bluetoothGranted, receiveGranted) {
        reconcileBluetooth(context)
        SpeakerService.reconcile(context)
    }

    // Minted once per capture role and persisted by the store, so a rotation,
    // a recomposition or a role round-trip reuses the same secret. The speaker
    // role never mints one.
    var payload by remember(role) {
        mutableStateOf(
            if (role == DeviceRole.CAPTURE) {
                store.localPayloadOrCreate(Build.MODEL)
            } else {
                null
            },
        )
    }

    val updateAnnounceLocal: (Boolean) -> Unit = { enabled ->
        store.setAnnounceLocal(enabled)
        announceLocal = enabled
        SpeakerService.reconcile(context)
    }

    val chooseRole: (DeviceRole) -> Unit = { newRole ->
        if (role != newRole) {
            role = newRole
            store.setRole(newRole)
            SpeakerTotalStore(context).clear()
            SpeakerCreditStore(context).clear()
            // A role change forgets a peer made for the other direction.
            peer = store.peer()
            reconcileBluetooth(context)
            SpeakerService.reconcile(context)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.pairing_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            val setupVisible = showsPairingSetup(role, peer, showSetup)
            Text(
                text =
                    stringResource(
                        if (setupVisible) {
                            R.string.pairing_two_phones_intro
                        } else {
                            R.string.pairing_intro
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))

            if (!setupVisible) {
                DefaultSinglePhoneCard(
                    showAnnounceToggle = !BuildConfig.LITE,
                    announceLocal = announceLocal,
                    onAnnounceLocalChange = updateAnnounceLocal,
                    toggleTitle =
                        stringResource(
                            if (displayBonded) {
                                R.string.announce_local_fallback_display_title
                            } else {
                                R.string.announce_local_title
                            },
                        ),
                    toggleDetail =
                        stringResource(
                            if (displayBonded) {
                                R.string.announce_local_display_fallback
                            } else {
                                R.string.announce_local_local_detail
                            },
                        ),
                    onConfigure = { showSetup = true },
                )
                return@Column
            }

            val paired = summary.paired
            if (!paired) {
                FlatCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pairing_configure_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.pairing_role_question),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RoleOption(
                                title = stringResource(R.string.pairing_role_capture_title),
                                body = stringResource(R.string.pairing_role_capture_body),
                                selected = role == DeviceRole.CAPTURE,
                                onSelect = { chooseRole(DeviceRole.CAPTURE) },
                            )
                            RoleOption(
                                title = stringResource(R.string.pairing_role_speaker_title),
                                body = stringResource(R.string.pairing_role_speaker_body),
                                selected = role == DeviceRole.SPEAKER,
                                onSelect = { chooseRole(DeviceRole.SPEAKER) },
                            )
                        }
                        Text(
                            text = stringResource(R.string.pairing_role_change_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.pairing_two_phones_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(20.dp))

            val onUnpair = {
                store.clearPeer()
                SpeakerTotalStore(context).clear()
                SpeakerCreditStore(context).clear()
                if (role == DeviceRole.CAPTURE && store.rotateLocalPayload()) {
                    // A photographed QR must stop working once the peer is
                    // forgotten. The next capture use mints a new identity.
                    payload = store.localPayloadOrCreate(Build.MODEL)
                    // Put the new identity on air now; the next QR scan looks
                    // for it and the forgotten speaker must lose its link.
                    reconcileBluetooth(context)
                }
                peer = null
                if (role == DeviceRole.CAPTURE) showSetup = false
                // No peer means there is nothing to listen to: stop the
                // foreground service before it can scan again.
                SpeakerService.reconcile(context)
            }

            when (role) {
                DeviceRole.CAPTURE ->
                    CaptureSection(
                        payload = payload,
                        summary = summary,
                        onUnpair = onUnpair,
                        bluetoothNeedsPermission =
                            bluetoothPermissions.isNotEmpty() && !bluetoothGranted,
                        onRequestBluetooth = {
                            requestBluetooth.launch(bluetoothPermissions.toTypedArray())
                        },
                        announcementToggle =
                            if (!BuildConfig.LITE && (summary.paired || displayBonded)) {
                                {
                                    LocalAnnounceToggle(
                                        title =
                                            stringResource(
                                                if (displayBonded) {
                                                    R.string.announce_local_fallback_display_title
                                                } else {
                                                    R.string.announce_local_fallback_title
                                                },
                                            ),
                                        detail =
                                            stringResource(
                                                if (displayBonded) {
                                                    R.string.announce_local_display_fallback
                                                } else {
                                                    R.string.announce_local_delegated_fallback
                                                },
                                            ),
                                        checked = announceLocal,
                                        onCheckedChange = updateAnnounceLocal,
                                    )
                                }
                            } else {
                                null
                            },
                    )

                DeviceRole.SPEAKER ->
                    SpeakerSection(
                        summary = summary,
                        receiverState = receiverState,
                        scanError = scanError,
                        bluetoothNeedsPermission =
                            receivePermissions.isNotEmpty() && !receiveGranted,
                        onRequestBluetooth = {
                            requestReceiveBluetooth.launch(receivePermissions.toTypedArray())
                        },
                        notificationNeedsPermission =
                            notificationPermissionList.isNotEmpty() && !notificationGranted,
                        onRequestNotifications = {
                            requestNotifications.launch(
                                notificationPermissionList.firstOrNull().orEmpty(),
                            )
                        },
                        onScan = {
                            scanError = false
                            try {
                                scan.launch(scanOptions)
                            } catch (_: Exception) {
                                // No scanner activity to handle the request.
                                scanError = true
                            }
                        },
                        onUnpair = onUnpair,
                    )
            }

            if (role == DeviceRole.SPEAKER) {
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.pairing_use_single_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryActionButton(
                    text = stringResource(R.string.pairing_use_single_action),
                    onClick = {
                        showSetup = false
                        chooseRole(DeviceRole.CAPTURE)
                    },
                )
            } else if (!paired) {
                Spacer(Modifier.height(12.dp))
                SecondaryActionButton(
                    text = stringResource(R.string.pairing_configure_cancel),
                    onClick = { showSetup = false },
                )
            }
        }
    }
}
