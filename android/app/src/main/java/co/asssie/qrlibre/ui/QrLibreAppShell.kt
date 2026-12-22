package co.asssie.qrlibre.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.pairing.SpeakerUiState

@Composable
internal fun QrLibreAppShell(
    state: QrLibreAppState,
    listenerStatus: ListenerUiState,
    selectedApps: Int,
    role: DeviceRole,
    peerName: String?,
    announcingLocally: Boolean,
    speakerLinked: Boolean,
    displayBonded: Boolean,
    displayLinked: Boolean,
    localFallbackEnabled: Boolean,
    speakerState: SpeakerUiState,
    motionEnabled: Boolean,
    imeVisible: Boolean,
    breBShare: BreBShare?,
    onShareConsumed: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
) {
    val context = state.context
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // A Box, not a Column: the three root tabs scroll edge to edge and
        // the floating bar overlays them, so content flows under the pill and
        // dissolves into the page instead of ending with a hard cut above it.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    // Landscape three-button navigation and display cutouts live on
                    // the left or right edge: the top is already handled above and
                    // the bottom belongs to the content, which adds it below. The
                    // navigation bar is opaque here, so content that ignores its
                    // inset (a fixed action row, for example) ends up hidden.
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                    ),
        ) {
            AnimatedContent(
                targetState = state.dest,
                modifier =
                    Modifier
                        .fillMaxSize()
                        // The page background is opaque under the navigation bar and
                        // the activity draws edge to edge, so a pushed screen must
                        // keep its last row (an action button, a note) above that
                        // bar instead of behind it. The three roots already sit
                        // above the floating bar, which pads itself.
                        .then(
                            if (state.dest == Dest.HISTORY) {
                                Modifier
                            } else {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            },
                        ),
                transitionSpec = {
                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    sectionTransition(direction, motionEnabled)
                },
                label = "dest-content",
            ) { target ->
                when (target) {
                    Dest.HISTORY -> {
                        QrLibreHomePager(
                            state = state,
                            listenerStatus = listenerStatus,
                            selectedApps = selectedApps,
                            role = role,
                            peerName = peerName,
                            announcingLocally = announcingLocally,
                            speakerLinked = speakerLinked,
                            displayBonded = displayBonded,
                            displayLinked = displayLinked,
                            localFallbackEnabled = localFallbackEnabled,
                            speakerState = speakerState,
                            motionEnabled = motionEnabled,
                            breBShare = breBShare,
                            onShareConsumed = onShareConsumed,
                            onOpenNotificationSettings = onOpenNotificationSettings,
                        )
                    }

                    Dest.SETTINGS ->
                        ProvideOpenAccount(onOpenAccount = { state.dest = Dest.ACCOUNT }) {
                            SettingsScreen(
                                selectedApps = selectedApps,
                                onOpenApps = { state.dest = Dest.APPS },
                                onOpenPairing = { state.dest = Dest.PAIRING },
                                onOpenDisplay = { state.dest = Dest.DISPLAY },
                                onOpenValidation = {
                                    state.validationParent = Dest.SETTINGS
                                    state.requestValidation()
                                },
                                onOpenPrivacy = { state.dest = Dest.PRIVACY },
                                onOpenLegal = {
                                    // Reached from Settings, so this is never a gate:
                                    // accept here just returns to Settings.
                                    state.pendingValidation = false
                                    state.dest = Dest.LEGAL
                                },
                                onOpenData = { state.dest = Dest.DATA },
                                onBack = { backDestination(Dest.SETTINGS)?.let { state.dest = it } },
                                darkTheme = darkTheme,
                                onDarkThemeChange = onDarkThemeChange,
                            )
                        }

                    Dest.ACCOUNT ->
                        AccountScreen(
                            onBack = { backDestination(Dest.ACCOUNT)?.let { state.dest = it } },
                            onOpenValidation = {
                                state.validationParent = Dest.ACCOUNT
                                state.requestValidation()
                            },
                            onOpenRegister = { state.dest = Dest.ACCOUNT_REGISTER },
                        )

                    Dest.ACCOUNT_REGISTER ->
                        AccountRegistrationScreen(
                            onBack = { backDestination(Dest.ACCOUNT_REGISTER)?.let { state.dest = it } },
                            onRegistered = { state.dest = Dest.ACCOUNT },
                        )

                    Dest.DATA ->
                        DataScreen(
                            onBack = { backDestination(Dest.DATA)?.let { state.dest = it } },
                        )

                    Dest.PAIRING ->
                        PairingScreen(
                            onBack = { backDestination(Dest.PAIRING)?.let { state.dest = it } },
                        )

                    Dest.DISPLAY ->
                        DisplayScreen(
                            onBack = { backDestination(Dest.DISPLAY)?.let { state.dest = it } },
                        )

                    Dest.APPS ->
                        AppsScreen(
                            imeVisible = imeVisible,
                            onBack = { backDestination(Dest.APPS)?.let { state.dest = it } },
                        )

                    Dest.PRIVACY ->
                        PrivacyScreen(
                            displayAvailable =
                                displayAvailable(
                                    lite = BuildConfig.LITE,
                                    enabled = BuildConfig.DISPLAY_ENABLED,
                                    bonded = state.pairingStore.displayId() != null,
                                ),
                            onBack = { backDestination(Dest.PRIVACY)?.let { state.dest = it } },
                        )

                    Dest.LEGAL ->
                        LegalScreen(
                            acceptedVersion = state.legalStore.acceptedVersion(),
                            acceptedAt = state.legalStore.acceptedAt(),
                            gate = state.pendingValidation,
                            onAccept = state::acceptLegal,
                            onDecline = state::declineLegal,
                            onBack = state::backFromLegal,
                            hasLinkedAccount =
                                remember(state.dest, state.revokingLegal) {
                                    DeviceTokenStore(state.context).hasToken()
                                },
                            revoking = state.revokingLegal,
                            revokeError = state.revokeLegalError,
                            withdrawCodeSent = state.withdrawCodeSent,
                            onWithdrawAuthorization = state::withdrawAuthorization,
                            onConfirmWithdrawCode = state::confirmWithdrawCode,
                            onCancelWithdrawCode = state::cancelWithdrawCode,
                        )

                    Dest.VALIDATION ->
                        ValidationScreen(
                            onBack = { state.dest = state.validationParent },
                        )
                }
            }

            // The bar belongs to the three roots only: pushed screens keep
            // their own back header and never show it. It floats over the
            // content, which scrolls under it and fades into the page.
            if (state.dest == Dest.HISTORY) {
                FloatingBarOverflow(Modifier.matchParentSize())
                QrLibreBottomBar(
                    selected = { state.barTab.value },
                    onSelect = state.selectRootTab,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            ReceiptValidationOverlayHost(state)
        }
    }
}
