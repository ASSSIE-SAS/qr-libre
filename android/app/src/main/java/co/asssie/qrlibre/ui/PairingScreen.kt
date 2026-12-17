package co.asssie.qrlibre.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.bluetooth.bluetoothReceivePermissions
import co.asssie.qrlibre.bluetooth.bluetoothSendPermissions
import co.asssie.qrlibre.bluetooth.hasBluetoothReceivePermissions
import co.asssie.qrlibre.bluetooth.hasBluetoothSendPermissions
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.preferences.SpeakerCreditStore
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.pairing.CaptureFrame
import co.asssie.qrlibre.pairing.PairingPayload
import co.asssie.qrlibre.pairing.PairingStatus
import co.asssie.qrlibre.pairing.PairingSummary
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import co.asssie.qrlibre.pairing.decodePairingPayload
import co.asssie.qrlibre.pairing.encode
import co.asssie.qrlibre.pairing.encodeBase64Url
import co.asssie.qrlibre.pairing.pairingQrMatrix
import co.asssie.qrlibre.pairing.pairingSummary
import co.asssie.qrlibre.pairing.showsPairingSetup
import co.asssie.qrlibre.speaker.SpeakerService
import co.asssie.qrlibre.speaker.hasNotificationPermission
import co.asssie.qrlibre.speaker.notificationPermissions
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.text.SimpleDateFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import co.asssie.qrlibre.domain.Capture

/** The QR is rasterised once per payload; 1024px keeps the modules sharp. */
private const val QR_PIXELS = 1024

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
    val requestBluetooth = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        bluetoothGranted = hasBluetoothSendPermissions(context)
        reconcileBluetooth(context)
    }
    val requestReceiveBluetooth = rememberLauncherForActivityResult(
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
    val requestNotifications = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        notificationGranted = hasNotificationPermission(context)
    }

    // The scanner activity owns the camera permission prompt. The result is
    // checked against the pairing codec; an unknown code saves nothing.
    var scanError by remember { mutableStateOf(false) }
    val scanOptions = remember(context) {
        ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt(context.getString(R.string.pairing_scan))
            .setBeepEnabled(false)
            .setOrientationLocked(false)
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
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
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            val setupVisible = showsPairingSetup(role, peer, showSetup)
            Text(
                text = stringResource(
                    if (setupVisible) R.string.pairing_two_phones_intro
                    else R.string.pairing_intro,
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
                    toggleTitle = stringResource(
                        if (displayBonded) R.string.announce_local_fallback_display_title
                        else R.string.announce_local_title,
                    ),
                    toggleDetail = stringResource(
                        if (displayBonded) R.string.announce_local_display_fallback
                        else R.string.announce_local_local_detail,
                    ),
                    onConfigure = { showSetup = true },
                )
                return@Column
            }

            val paired = summary.paired
            if (!paired) {
                FlatCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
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
                DeviceRole.CAPTURE -> CaptureSection(
                    payload = payload,
                    summary = summary,
                    onUnpair = onUnpair,
                    bluetoothNeedsPermission =
                        bluetoothPermissions.isNotEmpty() && !bluetoothGranted,
                    onRequestBluetooth = {
                        requestBluetooth.launch(bluetoothPermissions.toTypedArray())
                    },
                    announcementToggle = if (!BuildConfig.LITE && (summary.paired || displayBonded)) {
                        {
                            LocalAnnounceToggle(
                                title = stringResource(
                                    if (displayBonded) R.string.announce_local_fallback_display_title
                                    else R.string.announce_local_fallback_title,
                                ),
                                detail = stringResource(
                                    if (displayBonded) R.string.announce_local_display_fallback
                                    else R.string.announce_local_delegated_fallback,
                                ),
                                checked = announceLocal,
                                onCheckedChange = updateAnnounceLocal,
                            )
                        }
                    } else {
                        null
                    },
                )

                DeviceRole.SPEAKER -> SpeakerSection(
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

@Composable
private fun DefaultSinglePhoneCard(
    showAnnounceToggle: Boolean,
    announceLocal: Boolean,
    onAnnounceLocalChange: (Boolean) -> Unit,
    toggleTitle: String,
    toggleDetail: String,
    onConfigure: () -> Unit,
) {
    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(QrLibreColors.Green),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.pairing_default_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.pairing_default_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.pairing_default_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showAnnounceToggle) {
                LocalAnnounceToggle(
                    title = toggleTitle,
                    detail = toggleDetail,
                    checked = announceLocal,
                    onCheckedChange = onAnnounceLocalChange,
                )
            }
            SecondaryActionButton(
                text = stringResource(R.string.pairing_configure_action),
                onClick = onConfigure,
            )
            Text(
                text = stringResource(R.string.pairing_configure_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LocalAnnounceToggle(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun SecondaryActionButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun RoleOption(
    title: String,
    body: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) QrLibreColors.LimeSoft else MaterialTheme.colorScheme.surface,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The whole row is the control; the radio only paints the state so
        // TalkBack announces one selectable item, not a nested button.
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = QrLibreColors.Green,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CaptureSection(
    payload: PairingPayload?,
    summary: PairingSummary,
    onUnpair: () -> Unit,
    bluetoothNeedsPermission: Boolean,
    onRequestBluetooth: () -> Unit,
    announcementToggle: (@Composable () -> Unit)? = null,
) {
    PairingStatusLine(summary)
    if (announcementToggle != null) {
        Spacer(Modifier.height(12.dp))
        FlatCard(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
            ) {
                announcementToggle()
            }
        }
    }
    if (summary.canUnpair) {
        Spacer(Modifier.height(12.dp))
        UnpairButton(onUnpair)
    }
    if (bluetoothNeedsPermission) {
        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = stringResource(R.string.pairing_bluetooth_permission_title),
            body = stringResource(R.string.pairing_bluetooth_permission_body),
            action = stringResource(R.string.pairing_bluetooth_permission_action),
            onRequest = onRequestBluetooth,
        )
    }
    // One peer is the limit: a given code has nothing left to claim, so the QR
    // only appears while this phone is unpaired.
    if (!summary.showsQr) return
    if (payload == null) return

    val encodedPayload = remember(payload) { payload.encode() }
    var qr by remember(payload) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(encodedPayload) {
        qr = withContext(Dispatchers.Default) {
            runCatching { pairingQrImage(encodedPayload) }.getOrNull()
        }
    }
    Spacer(Modifier.height(12.dp))
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val rendered = qr
            if (rendered != null) {
                Image(
                    bitmap = rendered,
                    contentDescription = stringResource(R.string.pairing_qr_label),
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth(0.92f)
                        .aspectRatio(1f)
                        .padding(8.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth(0.92f)
                        .aspectRatio(1f),
                )
            }
            Text(
                text = stringResource(R.string.pairing_qr_name, payload.deviceName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.pairing_qr_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SpeakerSection(
    summary: PairingSummary,
    receiverState: SpeakerUiState,
    scanError: Boolean,
    bluetoothNeedsPermission: Boolean,
    onRequestBluetooth: () -> Unit,
    notificationNeedsPermission: Boolean,
    onRequestNotifications: () -> Unit,
    onScan: () -> Unit,
    onUnpair: () -> Unit,
) {
    PairingStatusLine(summary)
    if (summary.canUnpair) {
        Spacer(Modifier.height(10.dp))
        UnpairButton(onUnpair)
    }
    if (bluetoothNeedsPermission) {
        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = stringResource(R.string.pairing_bluetooth_permission_title),
            body = stringResource(R.string.pairing_speaker_permission_body),
            action = stringResource(R.string.pairing_bluetooth_permission_action),
            onRequest = onRequestBluetooth,
        )
    }
    if (notificationNeedsPermission) {
        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = stringResource(R.string.pairing_speaker_notification_permission_title),
            body = stringResource(R.string.pairing_speaker_notification_permission_body),
            action = stringResource(R.string.pairing_speaker_notification_permission_action),
            onRequest = onRequestNotifications,
        )
        Text(
            text = stringResource(R.string.pairing_speaker_notification_hidden),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    Spacer(Modifier.height(12.dp))
    SpeakerLinkLine(receiverState.connection)
    // One peer is the limit: once this phone is paired there is nothing left to
    // scan, so the action and its guidance only appear while unpaired.
    if (summary.showsScanAction) {
        Spacer(Modifier.height(12.dp))
        FlatCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onScan,
                    enabled = summary.scanEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pairing_scan),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(
                    text = stringResource(R.string.pairing_scan_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (scanError) {
                    Text(
                        text = stringResource(R.string.pairing_scan_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    Text(
                        text = stringResource(R.string.pairing_speaker_android_11),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
            }
        }
    }
    if (summary.paired) {
        Spacer(Modifier.height(16.dp))
        SpeakerLastMessage(receiverState)
        if (receiverState.droppedFrames > 0) {
            Text(
                text = stringResource(
                    R.string.pairing_speaker_dropped,
                    receiverState.droppedFrames,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
    Text(
        text = stringResource(R.string.pairing_speaker_open_notice),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp),
    )
}

/** One line for the live link, with the colour the rest of the app uses. */
@Composable
private fun SpeakerLinkLine(connection: SpeakerConnection) {
    val text = when (connection) {
        SpeakerConnection.IDLE -> stringResource(R.string.pairing_speaker_link_idle)
        SpeakerConnection.CONNECTING -> stringResource(R.string.pairing_speaker_link_connecting)
        SpeakerConnection.CONNECTED -> stringResource(R.string.pairing_speaker_link_connected)
        SpeakerConnection.DISCONNECTED -> stringResource(R.string.pairing_speaker_link_disconnected)
    }
    val dotColor = when (connection) {
        SpeakerConnection.CONNECTED -> QrLibreColors.Green
        SpeakerConnection.DISCONNECTED -> QrLibreColors.DangerText
        SpeakerConnection.IDLE, SpeakerConnection.CONNECTING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The last frame that passed signature verification. An unverified frame never
 * reaches this card; the dropped counter below it is the only trace it leaves.
 */
@Composable
private fun SpeakerLastMessage(receiverState: SpeakerUiState) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.pairing_speaker_last_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val message = receiverState.lastMessage
            if (message == null) {
                Text(
                    text = stringResource(R.string.pairing_speaker_no_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SpeakerMessageBody(message)
            }
        }
    }
}

@Composable
private fun SpeakerMessageBody(message: CaptureFrame) {
    Text(
        text = stringResource(
            R.string.pairing_speaker_last_meta,
            message.app,
            speakerTime(message.epochMs),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // The wire carries no title or body. Only a parsed credit has an amount;
    // everything else stays silent here too.
    message.amountMinor?.takeIf { it > 0 }?.let { amount ->
        Text(
            text = formatCop(amount),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun speakerTime(epochMs: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))

@Composable
private fun PairingStatusLine(summary: PairingSummary) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (summary.paired) {
                            QrLibreColors.Green
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = pairingStatusText(summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
internal fun UnpairButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = QrLibreColors.DangerText),
    ) {
        Text(
            text = stringResource(R.string.pairing_unpair),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/**
 * Plain explanation plus the system request. Every permission here is
 * optional: Bluetooth off only stops the forward, and a hidden notification
 * only hides the visible handle, so the copy always says what still works.
 */
@Composable
internal fun PermissionCard(
    title: String,
    body: String,
    action: String,
    onRequest: () -> Unit,
) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = action,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

private fun reconcileBluetooth(context: Context) {
    try {
        CaptureBroadcaster.get(context).start()
    } catch (_: Exception) {
        // Bluetooth is optional: the capture path never depends on it.
    }
}

/** The screen-level status line; the settings row has its own shorter copy. */
@Composable
internal fun pairingStatusText(summary: PairingSummary): String = when (summary.status) {
    PairingStatus.CAPTURE_UNPAIRED -> stringResource(R.string.pairing_status_capture_unpaired)
    PairingStatus.CAPTURE_PAIRED ->
        stringResource(R.string.pairing_status_capture_paired, summary.peerName.orEmpty())

    PairingStatus.SPEAKER_UNPAIRED -> stringResource(R.string.pairing_status_speaker_unpaired)
    PairingStatus.SPEAKER_PAIRED ->
        stringResource(R.string.pairing_status_speaker_paired, summary.peerName.orEmpty())
}

/** One line for the Settings entry, independent of the full screen copy. */
@Composable
internal fun pairingSettingsDetail(summary: PairingSummary): String = when (summary.status) {
    PairingStatus.CAPTURE_UNPAIRED ->
        stringResource(R.string.pairing_settings_capture_unpaired)

    PairingStatus.CAPTURE_PAIRED ->
        stringResource(R.string.pairing_settings_capture_paired, summary.peerName.orEmpty())

    PairingStatus.SPEAKER_UNPAIRED ->
        stringResource(R.string.pairing_settings_speaker_unpaired)

    PairingStatus.SPEAKER_PAIRED ->
        stringResource(R.string.pairing_settings_speaker_paired, summary.peerName.orEmpty())
}

/**
 * Turns the QR matrix into a bitmap on the white card colour. Dark modules use
 * the near-black ink so the code keeps maximum contrast against `#FFFFFF` and
 * stays a standard dark-on-light code.
 */
private fun pairingQrImage(encodedPayload: String) =
    pairingQrMatrix(encodedPayload, QR_PIXELS).let { matrix ->
        val dark = QrLibreColorValues.Text.toInt()
        val light = QrLibreColorValues.Card.toInt()
        val pixels = IntArray(matrix.width * matrix.height)
        var index = 0
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[index++] = if (matrix.get(x, y)) dark else light
            }
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
