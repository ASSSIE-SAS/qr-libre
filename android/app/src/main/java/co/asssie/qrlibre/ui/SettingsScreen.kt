package co.asssie.qrlibre.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.data.transfer.ImportSummary
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.transfer.exportCaptures
import co.asssie.qrlibre.data.transfer.exportFileName
import co.asssie.qrlibre.data.transfer.parseImport
import co.asssie.qrlibre.data.transfer.readImportText
import co.asssie.qrlibre.pairing.PairingSummary
import co.asssie.qrlibre.pairing.pairingSummary
import co.asssie.qrlibre.speaker.SpeakerService
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data object UpToDate : UpdateCheckState
    data object Failed : UpdateCheckState
    data object Offline : UpdateCheckState
}

@Composable
internal fun SettingsScreen(
    selectedApps: Int,
    onOpenApps: () -> Unit,
    onOpenPairing: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenValidation: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenLegal: () -> Unit,
    onBack: () -> Unit,
    darkTheme: Boolean = false,
    onDarkThemeChange: (Boolean) -> Unit = {},
    loadCaptures: suspend () -> List<Capture>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by CaptureEvents.version.collectAsStateWithLifecycle()
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()
    // Read on entry, so returning from Emparejamiento shows the current role
    // and peer. Leaving Settings drops this state with the composition.
    val validationStore = remember(context) { DeviceTokenStore(context) }
    val validationConnected = remember(validationStore) { validationStore.hasToken() }
    val pairingStore = remember(context) { PairingStore(context) }
    val cutoffStore = remember(context) { DayCutoffStore(context) }
    var dayStartHour by remember(cutoffStore) {
        mutableStateOf(cutoffStore.startHour())
    }
    var dayEndHour by remember(cutoffStore) {
        mutableStateOf(cutoffStore.endHour())
    }
    var pickStart by remember { mutableStateOf(dayStartHour) }
    var pickEnd by remember { mutableStateOf(dayEndHour) }
    var showDayStartDialog by remember { mutableStateOf(false) }
    val pairing = remember(pairingStore) {
        pairingSummary(pairingStore.role(), pairingStore.peer())
    }
    val followsParent = pairing.role == DeviceRole.SPEAKER && pairing.paired
    val parentName = pairing.peerName.orEmpty()
    val scheduleDetail = if (dayStartHour == dayEndHour) {
        stringResource(R.string.settings_day_schedule_full, formatDayStartHour(dayStartHour))
    } else {
        stringResource(
            R.string.settings_day_schedule_range,
            formatDayStartHour(dayStartHour),
            formatDayStartHour(dayEndHour),
        )
    }
    val scheduleRowDetail = if (followsParent) {
        stringResource(R.string.settings_follows_parent_value, scheduleDetail, parentName)
    } else {
        scheduleDetail
    }
    val themeRowDetail = if (followsParent) {
        stringResource(
            R.string.settings_follows_parent_value,
            stringResource(
                if (darkTheme) R.string.settings_theme_on else R.string.settings_theme_off,
            ),
            parentName,
        )
    } else {
        stringResource(R.string.settings_theme_detail)
    }

    LaunchedEffect(configVersion) {
        dayStartHour = cutoffStore.startHour()
        dayEndHour = cutoffStore.endHour()
    }
    // Read on every entry so returning from the display screen shows the name
    // the pairer just persisted.
    val displayId = pairingStore.displayId()
    // A bonded display is another destination, so local announcing has no
    // effect while it is stored, exactly like a paired speaker.
    val displayBonded = pairingStore.displayAddress() != null
    // The switch paints the effective state: a paired capture delegates, so it
    // reads off even while the stored preference stays on for a later unpair.
    var announceLocal by remember(pairingStore) { mutableStateOf(pairingStore.announceLocal()) }
    val announceAvailable = pairing.peerName == null && !displayBonded
    // Read on entry and whenever the table changes, so the action never offers
    // a stale list. Leaving Settings drops this state with the composition.
    var captures by remember { mutableStateOf<List<Capture>?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<ExportFeedback?>(null) }
    // The rows the user confirmed in the picker, so the written file is exactly
    // the snapshot the button described even if the table changes while the
    // system dialog is open.
    var pendingExport by remember { mutableStateOf<List<Capture>?>(null) }
    var updateCheck by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var availableUpdate by remember { mutableStateOf<AppVersionInfo?>(null) }

    LaunchedEffect(version) {
        captures = try {
            loadCaptures()
        } catch (_: Exception) {
            // A failed read is unknown, not an empty history. The action stays
            // disabled rather than claiming there is nothing to export.
            null
        }
    }

    val createDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val rows = pendingExport
        pendingExport = null
        if (uri == null || rows == null) {
            // Cancelled in the system picker: no success and no error message.
            exporting = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                try {
                    val document = exportCaptures(rows).toByteArray(Charsets.UTF_8)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(document)
                        out.flush()
                    } != null
                } catch (_: Exception) {
                    false
                }
            }
            exporting = false
            feedback = if (written) ExportFeedback.DONE else ExportFeedback.FAILED
        }
    }

    val rows = captures

    var importing by remember { mutableStateOf(false) }
    var importFeedback by remember { mutableStateOf<ImportFeedback?>(null) }
    val openDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            importing = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    // The stream is read through the bounded reader: an
                    // oversized file fails with the friendly message instead
                    // of building an unbounded string in memory.
                    val parsed = context.contentResolver.openInputStream(uri)?.use { input ->
                        readImportText(input)?.let(::parseImport)
                    } ?: return@withContext null
                    CapturesDb.get(context)
                        .importCaptures(parsed.captures)
                        .copy(invalid = parsed.invalid)
                } catch (_: Exception) {
                    null
                }
            }
            importing = false
            importFeedback = result?.let { ImportFeedback.Done(it) } ?: ImportFeedback.Failed
            if (result != null) CaptureEvents.notifyChanged()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            val isLite = BuildConfig.LITE
            val isCapture = pairing.role == DeviceRole.CAPTURE
            val isSpeaker = pairing.role == DeviceRole.SPEAKER
            val pairingAvailable = speakerAvailable(
                enabled = BuildConfig.SPEAKER_ENABLED,
                role = pairing.role,
                hasPeer = pairing.paired,
            )
            val validationAvailable = emailAvailable(
                lite = BuildConfig.LITE,
                enabled = BuildConfig.EMAIL_ENABLED,
                linked = validationConnected,
            )
            val displayAvailableNow = displayAvailable(
                lite = BuildConfig.LITE,
                enabled = BuildConfig.DISPLAY_ENABLED,
                bonded = displayId != null,
            )

            SettingsSection(stringResource(R.string.settings_section_daily))

            if (isLite) {
                ValidationSettingsRow(
                    validationConnected = validationConnected,
                    validationAvailable = validationAvailable,
                    onOpenValidation = onOpenValidation,
                )
                SettingsDivider()
            }
            if (!isLite && isCapture) {
                SettingsRow(
                    title = stringResource(R.string.apps_headline),
                    detail = pluralStringResource(
                        R.plurals.apps_selected_summary,
                        selectedApps,
                        selectedApps,
                    ),
                    onClick = onOpenApps,
                )
                SettingsDivider()
            }
            if (isSpeaker) {
                PairingSettingsRow(
                    pairingAvailable = pairingAvailable,
                    pairing = pairing,
                    onOpenPairing = onOpenPairing,
                )
                SettingsDivider()
            }

            if (followsParent) {
                SettingsReadOnlyRow(
                    title = stringResource(R.string.settings_day_schedule_title),
                    detail = scheduleRowDetail,
                )
                SettingsDivider()
                SettingsReadOnlyRow(
                    title = stringResource(R.string.settings_theme_title),
                    detail = themeRowDetail,
                )
                SettingsDivider()
            } else {
                SettingsRow(
                    title = stringResource(R.string.settings_day_schedule_title),
                    detail = scheduleDetail,
                    onClick = {
                        pickStart = dayStartHour
                        pickEnd = dayEndHour
                        showDayStartDialog = true
                    },
                )
                SettingsDivider()
                SettingsToggleRow(
                    title = stringResource(R.string.settings_theme_title),
                    detail = themeRowDetail,
                    checked = darkTheme,
                    enabled = true,
                    onCheckedChange = onDarkThemeChange,
                )
                SettingsDivider()
            }

            if (!isLite && isCapture) {
                SettingsToggleRow(
                    title = stringResource(R.string.announce_local_title),
                    detail = when {
                        // The stored choice also decides whether this phone
                        // covers for a speaker or a display that is not
                        // connected.
                        pairing.peerName != null && announceLocal ->
                            stringResource(R.string.announce_local_delegated_fallback)

                        pairing.peerName != null ->
                            stringResource(R.string.announce_local_delegated)

                        displayBonded && announceLocal ->
                            stringResource(R.string.announce_local_display_fallback)

                        displayBonded ->
                            stringResource(R.string.announce_local_display)

                        else -> null
                    },
                    checked = announceLocal && announceAvailable,
                    enabled = announceAvailable,
                    onCheckedChange = { enabled ->
                        pairingStore.setAnnounceLocal(enabled)
                        announceLocal = enabled
                        // The service owns the voice, so the toggle is applied
                        // by reconciling it now instead of on the next launch.
                        SpeakerService.reconcile(context)
                    },
                )
                SettingsDivider()
            }

            if (!isLite) {
                SettingsSection(stringResource(R.string.settings_section_devices))
                if (isCapture) {
                    PairingSettingsRow(
                        pairingAvailable = pairingAvailable,
                        pairing = pairing,
                        onOpenPairing = onOpenPairing,
                    )
                    SettingsDivider()
                }
                if (displayAvailableNow) {
                    DisplaySettingsRow(displayId = displayId, onOpenDisplay = onOpenDisplay)
                    SettingsDivider()
                }
                ValidationSettingsRow(
                    validationConnected = validationConnected,
                    validationAvailable = validationAvailable,
                    onOpenValidation = onOpenValidation,
                )
                SettingsDivider()
            }

            SettingsSection(stringResource(R.string.settings_section_legal))
            SettingsRow(
                title = stringResource(R.string.settings_check_updates),
                detail = when (updateCheck) {
                    UpdateCheckState.Idle ->
                        stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)
                    UpdateCheckState.Checking ->
                        stringResource(R.string.settings_update_checking)
                    UpdateCheckState.UpToDate ->
                        stringResource(R.string.settings_update_up_to_date, BuildConfig.VERSION_NAME)
                    UpdateCheckState.Failed ->
                        stringResource(R.string.settings_update_failed)
                    UpdateCheckState.Offline ->
                        stringResource(R.string.settings_update_offline)
                },
                enabled = updateCheck != UpdateCheckState.Checking,
                onClick = {
                    val legalVersion = LegalStore(context).acceptedVersion()
                    if (!shouldCheckForUpdates(legalVersion)) {
                        updateCheck = UpdateCheckState.Offline
                    } else {
                        updateCheck = UpdateCheckState.Checking
                        scope.launch {
                            val info = withContext(Dispatchers.IO) {
                                try {
                                    BackendClient().appVersion()
                                } catch (_: Exception) {
                                    null
                                }
                            }
                            if (info == null) {
                                updateCheck = UpdateCheckState.Failed
                            } else if (isNewerVersion(info.latest, BuildConfig.VERSION_NAME)) {
                                updateCheck = UpdateCheckState.Idle
                                availableUpdate = info
                            } else {
                                updateCheck = UpdateCheckState.UpToDate
                            }
                        }
                    }
                },
            )
            SettingsDivider()
            SettingsRow(
                title = stringResource(R.string.privacy_headline),
                onClick = onOpenPrivacy,
            )
            SettingsDivider()
            SettingsRow(
                title = stringResource(R.string.legal_title),
                onClick = onOpenLegal,
            )
            SettingsDivider()

            SettingsSection(stringResource(R.string.settings_section_data))
            // The document is built from the rows loaded on entry. The system
            // picker owns the destination; no storage permission and no share
            // sheet are involved.
            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        val snapshot = rows
                        if (!snapshot.isNullOrEmpty()) {
                            feedback = null
                            pendingExport = snapshot
                            exporting = true
                            try {
                                createDocument.launch(
                                    exportFileName(System.currentTimeMillis()),
                                )
                            } catch (_: Exception) {
                                // No document provider to handle the request.
                                pendingExport = null
                                exporting = false
                                feedback = ExportFeedback.FAILED
                            }
                        }
                    },
                    enabled = !rows.isNullOrEmpty() && !exporting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.settings_export),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                when {
                    feedback == ExportFeedback.DONE -> Text(
                        text = stringResource(R.string.settings_export_done),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.Green,
                    )

                    feedback == ExportFeedback.FAILED -> Text(
                        text = stringResource(R.string.settings_export_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )

                    rows != null && rows.isEmpty() -> Text(
                        text = stringResource(R.string.settings_export_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    rows != null -> Text(
                        text = stringResource(R.string.settings_export_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        importFeedback = null
                        importing = true
                        try {
                            openDocument.launch(arrayOf("*/*"))
                        } catch (_: Exception) {
                            importing = false
                            importFeedback = ImportFeedback.Failed
                        }
                    },
                    enabled = !importing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.settings_import),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                when (val result = importFeedback) {
                    is ImportFeedback.Done -> Text(
                        text = stringResource(
                            R.string.settings_import_done,
                            result.summary.imported,
                            result.summary.skipped,
                            result.summary.invalid,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.Green,
                    )

                    ImportFeedback.Failed -> Text(
                        text = stringResource(R.string.settings_import_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )

                    null -> Text(
                        text = stringResource(R.string.settings_import_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    availableUpdate?.let { info ->
        val forced = isNewerVersion(info.minimum, BuildConfig.VERSION_NAME)
        AlertDialog(
            onDismissRequest = { if (!forced) availableUpdate = null },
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
                        if (!forced) availableUpdate = null
                    },
                ) {
                    Text(stringResource(R.string.update_download))
                }
            },
            dismissButton = if (forced) {
                null
            } else {
                {
                    TextButton(onClick = { availableUpdate = null }) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            },
        )
    }
    if (showDayStartDialog) {
        AlertDialog(
            onDismissRequest = { showDayStartDialog = false },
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
                        selected = pickStart,
                        onSelect = { pickStart = it },
                    )
                    Text(
                        text = stringResource(R.string.settings_day_end_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    HourChipRow(
                        selected = pickEnd,
                        onSelect = { pickEnd = it },
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        cutoffStore.setSchedule(pickStart, pickEnd)
                        dayStartHour = pickStart
                        dayEndHour = pickEnd
                        showDayStartDialog = false
                        CaptureBroadcaster.get(context).notifyConfigChanged()
                    },
                ) {
                    Text(stringResource(R.string.settings_day_schedule_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDayStartDialog = false },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun HourChipRow(selected: Int, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = (selected - 4).coerceAtLeast(0),
    )
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items((0..23).toList()) { hour ->
            FilterChip(
                selected = hour == selected,
                onClick = { onSelect(hour) },
                label = { Text(formatDayStartHour(hour)) },
            )
        }
    }
}

@Composable
private fun SettingsSection(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
    )
}

/** A value that comes from the paired capture phone and cannot be edited here. */
@Composable
private fun SettingsReadOnlyRow(title: String, detail: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = 14.dp),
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
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ValidationSettingsRow(
    validationConnected: Boolean,
    validationAvailable: Boolean,
    onOpenValidation: () -> Unit,
) {
    SettingsRow(
        title = stringResource(R.string.validation_title),
        detail = stringResource(
            when {
                validationConnected -> R.string.validation_detail_connected
                validationAvailable -> R.string.validation_detail
                else -> R.string.settings_coming_soon
            },
        ),
        enabled = validationAvailable,
        onClick = { if (validationAvailable) onOpenValidation() },
    )
}

@Composable
private fun PairingSettingsRow(
    pairingAvailable: Boolean,
    pairing: PairingSummary,
    onOpenPairing: () -> Unit,
) {
    SettingsRow(
        title = stringResource(R.string.pairing_title),
        detail = if (pairingAvailable) {
            pairingSettingsDetail(pairing)
        } else {
            stringResource(R.string.settings_coming_soon)
        },
        enabled = pairingAvailable,
        onClick = { if (pairingAvailable) onOpenPairing() },
    )
}

@Composable
private fun DisplaySettingsRow(displayId: String?, onOpenDisplay: () -> Unit) {
    SettingsRow(
        title = stringResource(R.string.display_title),
        detail = if (displayId != null) {
            stringResource(R.string.display_settings_paired, displayId)
        } else {
            stringResource(R.string.display_settings_unpaired)
        },
        onClick = onOpenDisplay,
    )
}

private fun formatDayStartHour(hour: Int): String =
    String.format(Locale.ROOT, "%02d:00", hour)

private enum class ExportFeedback { DONE, FAILED }

private sealed interface ImportFeedback {
    data class Done(val summary: ImportSummary) : ImportFeedback
    data object Failed : ImportFeedback
}

@Composable
private fun SettingsRow(
    title: String,
    onClick: () -> Unit,
    detail: String? = null,
    enabled: Boolean = true,
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp),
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
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    detail: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 14.dp),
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
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // The row owns the toggle and its accessibility state; the switch is
        // only its visual indicator, so it is not focusable on its own.
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
