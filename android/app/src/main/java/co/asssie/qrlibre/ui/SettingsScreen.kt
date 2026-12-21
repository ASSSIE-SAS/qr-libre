package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.persistence.OfficialInstall
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.pairingSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsScreen(
    selectedApps: Int,
    onOpenApps: () -> Unit,
    onOpenPairing: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenValidation: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenLegal: () -> Unit,
    onOpenData: () -> Unit,
    onBack: () -> Unit,
    darkTheme: Boolean = false,
    onDarkThemeChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val official = remember(context) { OfficialInstall.isOfficial(context) }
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
    val pairing =
        remember(pairingStore) {
            pairingSummary(pairingStore.role(), pairingStore.peer())
        }
    val followsParent = pairing.role == DeviceRole.SPEAKER && pairing.paired
    val parentName = pairing.peerName.orEmpty()
    val scheduleDetail =
        if (dayStartHour == dayEndHour) {
            stringResource(R.string.settings_day_schedule_full, formatDayStartHour(dayStartHour))
        } else {
            stringResource(
                R.string.settings_day_schedule_range,
                formatDayStartHour(dayStartHour),
                formatDayStartHour(dayEndHour),
            )
        }
    val scheduleRowDetail =
        if (followsParent) {
            stringResource(R.string.settings_follows_parent_value, scheduleDetail, parentName)
        } else {
            scheduleDetail
        }
    val themeRowDetail =
        if (followsParent) {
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
    var updateCheck by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var availableUpdate by remember { mutableStateOf<AppVersionInfo?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            val isLite = BuildConfig.LITE
            val isCapture = pairing.role == DeviceRole.CAPTURE
            val isSpeaker = pairing.role == DeviceRole.SPEAKER
            val pairingAvailable =
                speakerAvailable(
                    enabled = BuildConfig.SPEAKER_ENABLED,
                    role = pairing.role,
                    hasPeer = pairing.paired,
                )
            val validationAvailable =
                emailAvailable(
                    lite = BuildConfig.LITE,
                    enabled = BuildConfig.EMAIL_ENABLED,
                    linked = validationConnected,
                )
            val displayAvailableNow =
                displayAvailable(
                    lite = BuildConfig.LITE,
                    enabled = BuildConfig.DISPLAY_ENABLED,
                    bonded = displayId != null,
                )

            SettingsAccountSection(
                showEmail = !isLite,
                validationConnected = validationConnected,
                validationAvailable = validationAvailable,
                onOpenValidation = onOpenValidation,
            )

            val dailyRows =
                buildList<@Composable () -> Unit> {
                    if (isLite) {
                        add {
                            ValidationSettingsRow(
                                validationConnected = validationConnected,
                                validationAvailable = validationAvailable,
                                onOpenValidation = onOpenValidation,
                            )
                        }
                    }
                    if (!isLite && isCapture) {
                        add {
                            SettingsRow(
                                title = stringResource(R.string.apps_headline),
                                detail =
                                    pluralStringResource(
                                        R.plurals.apps_selected_summary,
                                        selectedApps,
                                        selectedApps,
                                    ),
                                onClick = onOpenApps,
                            )
                        }
                    }
                    if (isSpeaker) {
                        add {
                            PairingSettingsRow(
                                pairingAvailable = pairingAvailable,
                                pairing = pairing,
                                onOpenPairing = onOpenPairing,
                            )
                        }
                    }
                    if (followsParent) {
                        add {
                            SettingsReadOnlyRow(
                                title = stringResource(R.string.settings_day_schedule_title),
                                detail = scheduleRowDetail,
                            )
                        }
                        add {
                            SettingsReadOnlyRow(
                                title = stringResource(R.string.settings_theme_title),
                                detail = themeRowDetail,
                            )
                        }
                    } else {
                        add {
                            SettingsRow(
                                title = stringResource(R.string.settings_day_schedule_title),
                                detail = scheduleDetail,
                                onClick = {
                                    pickStart = dayStartHour
                                    pickEnd = dayEndHour
                                    showDayStartDialog = true
                                },
                            )
                        }
                        add {
                            SettingsToggleRow(
                                title = stringResource(R.string.settings_theme_title),
                                detail = themeRowDetail,
                                checked = darkTheme,
                                enabled = true,
                                onCheckedChange = onDarkThemeChange,
                            )
                        }
                    }
                }
            SettingsSectionCard(
                title = stringResource(R.string.settings_section_daily),
                rows = dailyRows,
            )

            if (!isLite) {
                val deviceRows =
                    buildList<@Composable () -> Unit> {
                        if (isCapture) {
                            add {
                                PairingSettingsRow(
                                    pairingAvailable = pairingAvailable,
                                    pairing = pairing,
                                    onOpenPairing = onOpenPairing,
                                )
                            }
                        }
                        if (displayAvailableNow) {
                            add {
                                DisplaySettingsRow(displayId = displayId, onOpenDisplay = onOpenDisplay)
                            }
                        }
                        add {
                            ValidationSettingsRow(
                                validationConnected = validationConnected,
                                validationAvailable = validationAvailable,
                                onOpenValidation = onOpenValidation,
                            )
                        }
                    }
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_devices),
                    rows = deviceRows,
                )
            }

            val legalRows =
                buildList<@Composable () -> Unit> {
                    if (official) {
                        add {
                            OfficialSealBadge(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .padding(horizontal = 20.dp, vertical = 14.dp),
                                showDetail = true,
                            )
                        }
                    }
                    add {
                        SettingsUpdateCheckRow(
                            updateCheck = updateCheck,
                            onCheck = {
                                val legalVersion = LegalStore(context).acceptedVersion()
                                if (!shouldCheckForUpdates(legalVersion)) {
                                    updateCheck = UpdateCheckState.Offline
                                } else {
                                    updateCheck = UpdateCheckState.Checking
                                    scope.launch {
                                        val info =
                                            withContext(Dispatchers.IO) {
                                                try {
                                                    BackendClient(signer = DeviceAttestation(context)).appVersion()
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
                    }
                    add {
                        SettingsRow(
                            title = stringResource(R.string.privacy_headline),
                            onClick = onOpenPrivacy,
                        )
                    }
                    add {
                        SettingsRow(
                            title = stringResource(R.string.legal_title),
                            onClick = onOpenLegal,
                        )
                    }
                    add {
                        SettingsRow(
                            title = stringResource(R.string.settings_tiktok_title),
                            detail = stringResource(R.string.settings_tiktok_detail),
                            onClick = { openTikTok(context) },
                        )
                    }
                }
            SettingsSectionCard(
                title = stringResource(R.string.settings_section_legal),
                rows = legalRows,
            )

            val dataRows =
                buildList<@Composable () -> Unit> {
                    add {
                        SettingsRow(
                            title = stringResource(R.string.settings_data_row_title),
                            detail = stringResource(R.string.settings_data_row_detail),
                            onClick = onOpenData,
                        )
                    }
                }
            SettingsSectionCard(
                title = stringResource(R.string.settings_section_data),
                rows = dataRows,
            )
            BrandFooter(
                onOpenTikTok = { openTikTok(context) },
                showTikTok = false,
                modifier = Modifier.padding(top = 22.dp),
            )
        }
    }

    availableUpdate?.let { update ->
        UpdateDialog(
            info = update,
            forced = isNewerVersion(update.minimum, BuildConfig.VERSION_NAME),
            onDismiss = { availableUpdate = null },
            onVersionChanged = { availableUpdate = it },
        )
    }
    SettingsDayScheduleDialog(
        visible = showDayStartDialog,
        startHour = pickStart,
        endHour = pickEnd,
        onStartHourChange = { pickStart = it },
        onEndHourChange = { pickEnd = it },
        onDismiss = { showDayStartDialog = false },
        onConfirm = {
            cutoffStore.setSchedule(pickStart, pickEnd)
            dayStartHour = pickStart
            dayEndHour = pickEnd
            showDayStartDialog = false
            CaptureBroadcaster.get(context).notifyConfigChanged()
        },
    )
}
