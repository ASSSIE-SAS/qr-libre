package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.events.SelectionEvents
import co.asssie.qrlibre.data.preferences.SelectedApps
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.notifications.resolveListenerUiState
import co.asssie.qrlibre.notifications.shouldOpenAccessSettings
import co.asssie.qrlibre.speaker.SpeakerService
import co.asssie.qrlibre.speaker.shouldAnnounceAsFallback
import co.asssie.qrlibre.speaker.shouldAnnounceLocally
import kotlinx.coroutines.delay

@Composable
internal fun QrLibreApp(
    notificationAccess: Boolean,
    listenerConnected: Boolean,
    onOpenNotificationSettings: () -> Unit,
    breBShare: BreBShare? = null,
    onShareConsumed: () -> Unit = {},
    crashReport: String? = null,
    onReportCrash: (String) -> Unit = {},
    onDismissCrash: () -> Unit = {},
    onboardingSeen: Boolean = true,
    onOnboardingSeen: () -> Unit = {},
    darkTheme: Boolean = false,
    onDarkThemeChange: (Boolean) -> Unit = {},
) {
    val state = rememberQrLibreAppState(onboardingSeen)
    val density = LocalDensity.current

    if (state.showOnboarding) {
        QrLibreOnboardingGate(
            state = state,
            notificationAccess = notificationAccess,
            onOpenNotificationSettings = onOpenNotificationSettings,
            onOnboardingSeen = onOnboardingSeen,
        )
        return
    }

    val motionEnabled = rememberMotionEnabled()
    // The keyboard is measured in pixels. The apps list keeps collapsing its
    // chrome while it is up; the root bottom bar stays above the keyboard.
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    // SelectedApps notifies SelectionEvents centrally, so read the count keyed
    // by that version instead of snapshotting the preferences once.
    val selectionVersion by SelectionEvents.version.collectAsStateWithLifecycle()
    val selectedApps =
        remember(selectionVersion) {
            SelectedApps(state.context).selected().size
        }
    val listenerStatus =
        remember(notificationAccess, listenerConnected, selectedApps) {
            resolveListenerUiState(
                accessGranted = notificationAccess,
                listenerConnected = listenerConnected,
                selectedApps = selectedApps,
            )
        }
    // The Historial hero depends on the persisted role, not on the listener:
    // a speaker never captures. The role and the peer are re-read whenever the
    // destination changes, so a role chosen on the pairing screen shows up on
    // the way back without another activity resume.
    val pairingStore = state.pairingStore
    val role = remember(state.dest) { pairingStore.role() }
    val peer = remember(state.dest) { pairingStore.peer() }
    val peerName = peer?.name
    // Local announcing is a persisted choice, so it is re-read with the role
    // and peer whenever the destination changes.
    val announceLocalEnabled = remember(state.dest) { pairingStore.announceLocal() }
    val displayBonded = remember(state.dest) { pairingStore.displayAddress() != null }
    val announcingLocally =
        shouldAnnounceLocally(
            role = role,
            peer = peer,
            enabled = announceLocalEnabled,
            displayBonded = displayBonded,
        )
    // A paired speaker that is not connected receives nothing; with the local
    // fallback on, this phone announces the notice itself.
    val localFallbackEnabled =
        shouldAnnounceAsFallback(
            role = role,
            peer = peer,
            enabled = announceLocalEnabled,
            displayBonded = displayBonded,
            delivered = false,
        )
    // The service owns the link; the screen only paints its published state.
    val speakerState by SpeakerService.state.collectAsStateWithLifecycle()
    val captureBroadcaster = remember(state.context) { CaptureBroadcaster.get(state.context) }
    val speakerLinked by captureBroadcaster.speakerLinked.collectAsStateWithLifecycle()
    val displayLinked by captureBroadcaster.displayLinked.collectAsStateWithLifecycle()

    // A granted-but-unbound listener is not something the user can wait out.
    // Once a capture phone sits on Inicio in CONNECTING for the grace period,
    // the shell opens the screen where the access can be re-enabled. The
    // single-shot flag lives here, not in HistoryScreen, so leaving and
    // re-entering the screen cannot fire a second redirect. The timer only
    // runs while the app is RESUMED: a backgrounded app must never start an
    // activity, and the elapsed time does not grow while it is stopped.
    val lifecycleOwner = LocalLifecycleOwner.current
    val heroForRole = historyHeroFor(role)
    LaunchedEffect(
        state.dest,
        state.rootTab,
        heroForRole,
        listenerStatus,
        state.accessSettingsOpened,
        lifecycleOwner,
    ) {
        if (
            state.dest != Dest.HISTORY ||
            state.rootTab != RootTab.INICIO ||
            heroForRole != HistoryHero.CAPTURE ||
            listenerStatus != ListenerUiState.CONNECTING ||
            state.accessSettingsOpened
        ) {
            return@LaunchedEffect
        }
        var elapsedMs = 0L
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (!shouldOpenAccessSettings(listenerStatus, elapsedMs, state.accessSettingsOpened)) {
                delay(ACCESS_REDIRECT_TICK_MS)
                elapsedMs += ACCESS_REDIRECT_TICK_MS
            }
            // A later resume re-enters this block; the flag must hold then too.
            if (!state.accessSettingsOpened) {
                state.accessSettingsOpened = true
                onOpenNotificationSettings()
            }
        }
    }

    // A share lands on the QR tab from wherever the app was, including a
    // pushed Settings screen. The payload was already stored by the activity,
    // so the screen only needs to re-read it.
    LaunchedEffect(breBShare) {
        if (breBShare != null) {
            state.dest = Dest.HISTORY
            state.barTab.value = RootTab.QR
            state.rootTab = RootTab.QR
        }
    }

    // Back walks one level down to Historial and only then lets the activity
    // finish. HistoryScreen still owns back for an open capture detail.
    BackHandler(enabled = state.dest != Dest.HISTORY) {
        state.handleBack()
    }

    QrLibreAppShell(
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
        imeVisible = imeVisible,
        breBShare = breBShare,
        onShareConsumed = onShareConsumed,
        onOpenNotificationSettings = onOpenNotificationSettings,
        darkTheme = darkTheme,
        onDarkThemeChange = onDarkThemeChange,
    )
    QrLibreAppDialogs(
        state = state,
        crashReport = crashReport,
        onReportCrash = onReportCrash,
        onDismissCrash = onDismissCrash,
    )
}

/**
 * Granularity of the CONNECTING grace timer. A plain delay loop keeps the
 * elapsed time off the snapshot state, so a waiting screen does not recompose
 * once per tick.
 */
private const val ACCESS_REDIRECT_TICK_MS = 1_000L
