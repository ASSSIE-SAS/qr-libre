package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.attest.ensureDeviceAttestation
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.network.AppNotice
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.preferences.AppNoticeStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.network.RevokeResult
import co.asssie.qrlibre.data.preferences.SelectedApps
import co.asssie.qrlibre.data.events.SelectionEvents
import co.asssie.qrlibre.data.network.SelfRevokeConfirmResult
import co.asssie.qrlibre.data.network.SelfRevokeStartResult
import co.asssie.qrlibre.data.preferences.UpdatePromptStore
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.email.shouldPromptLegalAcceptanceOnLaunch
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.notifications.resolveListenerUiState
import co.asssie.qrlibre.notifications.shouldOpenAccessSettings
import co.asssie.qrlibre.speaker.SpeakerService
import co.asssie.qrlibre.speaker.shouldAnnounceAsFallback
import co.asssie.qrlibre.speaker.shouldAnnounceLocally
import com.journeyapps.barcodescanner.ScanContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var dest by rememberSaveable { mutableStateOf(Dest.HISTORY) }
    // Where back from Validación lands: Settings when it was opened there,
    // Home when the lite onboarding sent the owner straight to pairing.
    var validationParent by rememberSaveable { mutableStateOf(Dest.SETTINGS) }
    // Where back from the receipt screen lands: Settings or the QR tab shell.
    var receiptParent by rememberSaveable { mutableStateOf(Dest.SETTINGS) }
    val context = LocalContext.current
    // Acceptance of the legal version is persisted, and the store is cheap:
    // one instance reads it on every gate check instead of caching a stale
    // answer in composition state.
    val legalStore = remember(context) { LegalStore(context) }
    // True only while Legal was opened because a data feature asked for it, so
    // «Acepto» can continue to that feature and «Ahora no» can step back.
    var pendingValidation by rememberSaveable { mutableStateOf(false) }
    var pendingReceipt by rememberSaveable { mutableStateOf(false) }
    var revokingLegal by remember { mutableStateOf(false) }
    var revokeLegalError by remember { mutableStateOf<String?>(null) }
    val appScope = rememberCoroutineScope()
    // True once the backend emailed the code that confirms the withdrawal.
    var withdrawCodeSent by remember { mutableStateOf(false) }
    // Forgets the linked account on this phone, only once the backend has
    // revoked the merchant (or no longer knows this phone).
    val clearLinkedAccount: () -> Unit = {
        EmailWatchSetting.stop(context)
        EmailWatchSetting.resetCursor(context)
        DeviceTokenStore(context).clear()
        EmailObservationsDb.get(context).clear()
        legalStore.clear()
        withdrawCodeSent = false
        pendingValidation = false
        pendingReceipt = false
        dest = Dest.SETTINGS
    }
    LaunchedEffect(Unit) {
        if (shouldPromptLegalAcceptanceOnLaunch(
                EmailWatchSetting.isEnabled(context),
                DeviceTokenStore(context).hasToken(),
                legalStore.acceptedVersion(),
            )
        ) {
            pendingValidation = true
            dest = Dest.LEGAL
        }
    }
    // The single gate in front of email validation. Everything else (Inicio,
    // Historial, QR) is local and never asks; this only decides where the
    // Validación entry points actually go.
    val requestValidation: () -> Unit = {
        pendingReceipt = false
        if (LegalGate.canUseDataFeatures(legalStore.acceptedVersion())) {
            dest = Dest.VALIDATION
        } else {
            pendingValidation = true
            dest = Dest.LEGAL
        }
    }
    // Receipt validation opens the camera directly from wherever it was
    // requested and reports the result in a modal, without a dedicated screen.
    var receiptOutcome by remember { mutableStateOf<ReceiptOutcome?>(null) }
    var receiptUnpaired by remember { mutableStateOf(false) }
    var receiptBusy by remember { mutableStateOf(false) }
    val receiptScanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (contents == null || receiptBusy) return@rememberLauncherForActivityResult
        val stored = DeviceTokenStore(context).load()
        if (stored == null) {
            receiptUnpaired = true
            return@rememberLauncherForActivityResult
        }
        receiptBusy = true
        appScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    val client = BackendClient(signer = DeviceAttestation(context))
                    runCatching {
                        ensureDeviceAttestation(
                            context,
                            client,
                            stored.deviceId,
                            stored.token,
                        )
                    }
                    validateReceipt(context, client, stored.token, contents)
                } catch (_: Exception) {
                    ReceiptOutcome.Unavailable
                }
            }
            receiptOutcome = outcome
            receiptBusy = false
        }
    }
    val launchReceiptScan: () -> Unit = {
        if (!receiptBusy) {
            val stored = DeviceTokenStore(context).load()
            if (stored == null) {
                receiptUnpaired = true
            } else {
                try {
                    receiptScanner.launch(receiptScanOptions(context))
                } catch (_: Exception) {
                    receiptOutcome = ReceiptOutcome.Unavailable
                }
            }
        }
    }
    // The same gate in front of receipt validation. The parent remembers where
    // the legal screen was opened from so back or «Ahora no» returns there.
    val requestReceipt: (Dest) -> Unit = { parent ->
        receiptParent = parent
        pendingValidation = false
        if (LegalGate.canUseDataFeatures(legalStore.acceptedVersion())) {
            pendingReceipt = false
            launchReceiptScan()
        } else {
            pendingReceipt = true
            dest = Dest.LEGAL
        }
    }
    // The bottom bar's selection. Kept apart from [dest] so Settings and the
    // other pushed screens return to the root tab they were opened from.
    var rootTab by rememberSaveable { mutableStateOf(RootTab.INICIO) }
    // The bar selection follows the finger immediately, while the shell's
    // rootTab changes only when the pager has settled. Updating rootTab mid
    // swipe recomposed both heavy pages and stalled the settle; the bar reads
    // its own state so only the bar redraws during the gesture.
    val barTab = remember { mutableStateOf(rootTab) }
    // Pill taps swap Inicio <-> Cuentas instantly and the entering content
    // rises into place, like the reference wallet. Finger swipes keep the
    // horizontal pager motion.
    val rise = remember { Animatable(0f) }
    val density = LocalDensity.current
    val risePx = with(density) { 96.dp.toPx() }
    var riseTab by remember { mutableStateOf<RootTab?>(null) }
    val selectRootTab: (RootTab) -> Unit = remember {
        { next ->
            barTab.value = next
            rootTab = next
        }
    }
    // Stable callbacks keep the two home pages skippable when the shell
    // recomposes (a tab change, the bar state): passing fresh lambdas made
    // Compose redraw and reload the screens mid-transition.
    val openSettings: () -> Unit = remember { { dest = gearDestination(Dest.HISTORY) } }
    val openApps: () -> Unit = remember { { dest = Dest.APPS } }
    val openPairing: () -> Unit = remember { { dest = Dest.PAIRING } }
    // The pager prefetches the page after its target, so a home swap also
    // composes Historial off-screen. Its DB load waits until the owner is on
    // QR or Historial, where that page is actually next in line.
    // Settled page, separate from rootTab: a tab tap sets rootTab at once,
    // but the history list only loads once its page has actually landed.
    var settledTab by remember { mutableStateOf(rootTab) }
    val historyListAllowed: () -> Boolean = remember {
        { settledTab == RootTab.HISTORIAL }
    }
    var showOnboarding by rememberSaveable { mutableStateOf(!onboardingSeen) }
    if (showOnboarding) {
        if (BuildConfig.LITE) {
            LiteOnboardingScreen(
                onSkip = {
                    onOnboardingSeen()
                    showOnboarding = false
                },
                onFinish = { openPairing ->
                    onOnboardingSeen()
                    if (openPairing) {
                        validationParent = Dest.HISTORY
                        requestValidation()
                    }
                    showOnboarding = false
                },
            )
        } else {
            OnboardingScreen(
                notificationAccess = notificationAccess,
                pairingAvailable = BuildConfig.SPEAKER_ENABLED,
                displayAvailable = BuildConfig.DISPLAY_ENABLED,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onSkip = {
                    onOnboardingSeen()
                    showOnboarding = false
                },
                onFinish = { openPairing ->
                    onOnboardingSeen()
                    if (openPairing) {
                        dest = Dest.PAIRING
                    }
                    showOnboarding = false
                },
            )
        }
        return
    }
    // A new release is a public fact: one request on launch, no identifiers.
    // Offline or failed checks leave the app exactly as it is. The check is
    // gated on the accepted legal version, re-read when the destination
    // changes so accepting it enables the check without restarting the app.
    val acceptedLegalVersion = remember(dest) { legalStore.acceptedVersion() }
    val appNoticeStore = remember(context) { AppNoticeStore(context) }
    var appNotice by remember { mutableStateOf<AppNotice?>(null) }
    var updateInfo by remember { mutableStateOf<AppVersionInfo?>(null) }
    var showUpdate by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(acceptedLegalVersion) {
        // Local mode (no accepted legal version) keeps the network silent: no
        // request is made until the owner opts in to internet use.
        if (!shouldCheckForUpdates(acceptedLegalVersion)) return@LaunchedEffect
        val info = withContext(Dispatchers.IO) { BackendClient(signer = DeviceAttestation(context)).appVersion() }
            ?: return@LaunchedEffect
        appNotice = noticeToShow(info.notice, appNoticeStore.dismissedId())
        if (!isNewerVersion(info.latest, BuildConfig.VERSION_NAME)) return@LaunchedEffect
        val forced = isNewerVersion(info.minimum, BuildConfig.VERSION_NAME)
        if (!forced && !UpdatePromptStore(context).shouldPrompt(info.latest)) {
            return@LaunchedEffect
        }
        updateInfo = info
        showUpdate = true
    }
    val motionEnabled = rememberMotionEnabled()
    // The keyboard is measured in pixels. The apps list keeps collapsing its
    // chrome while it is up; the root bottom bar stays above the keyboard.
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    // SelectedApps notifies SelectionEvents centrally, so read the count keyed
    // by that version instead of snapshotting the preferences once.
    val selectionVersion by SelectionEvents.version.collectAsStateWithLifecycle()
    val selectedApps = remember(selectionVersion) {
        SelectedApps(context).selected().size
    }
    val listenerStatus = remember(notificationAccess, listenerConnected, selectedApps) {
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
    val pairingStore = remember(context) { PairingStore(context) }
    // Shared between Inicio and Cuentas so the eye masks money on both.
    var hideBalance by remember { mutableStateOf(pairingStore.hideBalance()) }
    val toggleHideBalance: () -> Unit = remember {
        {
            val hidden = !hideBalance
            hideBalance = hidden
            pairingStore.setHideBalance(hidden)
        }
    }
    val role = remember(dest) { pairingStore.role() }
    val peer = remember(dest) { pairingStore.peer() }
    val peerName = peer?.name
    // Local announcing is a persisted choice, so it is re-read with the role
    // and peer whenever the destination changes.
    val announceLocalEnabled = remember(dest) { pairingStore.announceLocal() }
    val displayBonded = remember(dest) { pairingStore.displayAddress() != null }
    val announcingLocally = shouldAnnounceLocally(
        role = role,
        peer = peer,
        enabled = announceLocalEnabled,
        displayBonded = displayBonded,
    )
    // A paired speaker that is not connected receives nothing; with the local
    // fallback on, this phone announces the notice itself.
    val localFallbackEnabled = shouldAnnounceAsFallback(
        role = role,
        peer = peer,
        enabled = announceLocalEnabled,
        displayBonded = displayBonded,
        delivered = false,
    )
    // The service owns the link; the screen only paints its published state.
    val speakerState by SpeakerService.state.collectAsStateWithLifecycle()
    val captureBroadcaster = remember(context) { CaptureBroadcaster.get(context) }
    val speakerLinked by captureBroadcaster.speakerLinked.collectAsStateWithLifecycle()
    val displayLinked by captureBroadcaster.displayLinked.collectAsStateWithLifecycle()

    // A granted-but-unbound listener is not something the user can wait out.
    // Once a capture phone sits on Inicio in CONNECTING for the grace period,
    // the shell opens the screen where the access can be re-enabled. The
    // single-shot flag lives here, not in HistoryScreen, so leaving and
    // re-entering the screen cannot fire a second redirect. The timer only
    // runs while the app is RESUMED: a backgrounded app must never start an
    // activity, and the elapsed time does not grow while it is stopped.
    var accessSettingsOpened by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val heroForRole = historyHeroFor(role)
    LaunchedEffect(dest, rootTab, heroForRole, listenerStatus, accessSettingsOpened, lifecycleOwner) {
        if (
            dest != Dest.HISTORY ||
            rootTab != RootTab.INICIO ||
            heroForRole != HistoryHero.CAPTURE ||
            listenerStatus != ListenerUiState.CONNECTING ||
            accessSettingsOpened
        ) {
            return@LaunchedEffect
        }
        var elapsedMs = 0L
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (!shouldOpenAccessSettings(listenerStatus, elapsedMs, accessSettingsOpened)) {
                delay(ACCESS_REDIRECT_TICK_MS)
                elapsedMs += ACCESS_REDIRECT_TICK_MS
            }
            // A later resume re-enters this block; the flag must hold then too.
            if (!accessSettingsOpened) {
                accessSettingsOpened = true
                onOpenNotificationSettings()
            }
        }
    }

    // A share lands on the QR tab from wherever the app was, including a
    // pushed Settings screen. The payload was already stored by the activity,
    // so the screen only needs to re-read it.
    LaunchedEffect(breBShare) {
        if (breBShare != null) {
            dest = Dest.HISTORY
            barTab.value = RootTab.QR
            rootTab = RootTab.QR
        }
    }

    // Back walks one level down to Historial and only then lets the activity
    // finish. HistoryScreen still owns back for an open capture detail.
    BackHandler(enabled = dest != Dest.HISTORY) {
        if (dest == Dest.LEGAL && pendingReceipt) {
            // Back inside the receipt gate matches «Ahora no»: drop the
            // pending request and return to whoever asked for it.
            pendingReceipt = false
            dest = receiptParent
        } else if (dest == Dest.LEGAL && pendingValidation) {
            // Back inside the gate matches «Ahora no»: drop the pending
            // request and return to whoever asked for validation.
            pendingValidation = false
            dest = validationParent
        } else if (dest == Dest.VALIDATION) {
            dest = validationParent
        } else {
            backDestination(dest)?.let { dest = it }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // A Box, not a Column: the three root tabs scroll edge to edge and
        // the floating bar overlays them, so content flows under the pill and
        // dissolves into the page instead of ending with a hard cut above it.
        Box(
            modifier = Modifier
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
                targetState = dest,
                modifier = Modifier
                    .fillMaxSize()
                    // The page background is opaque under the navigation bar and
                    // the activity draws edge to edge, so a pushed screen must
                    // keep its last row (an action button, a note) above that
                    // bar instead of behind it. The three roots already sit
                    // above the floating bar, which pads itself.
                    .then(
                        if (dest == Dest.HISTORY) {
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
                        // One finger walks the whole strip: the pager follows
                        // the drag and settles on a page, while rootTab stays
                        // the single source of truth for the bar, the shell
                        // (share redirects, back handling) and this state.
                        val pagerState = rememberPagerState(initialPage = rootTab.ordinal) {
                            RootTab.entries.size
                        }
                        // A settle only speaks for the user when the shell is
                        // not itself driving the pager: during (or right
                        // after) a programmatic scroll toward target T, an
                        // arriving target change is a stale event of the
                        // cancelled animation and must not revert the
                        // selection.
                        val programmaticTarget = remember { mutableStateOf<Int?>(null) }
                        LaunchedEffect(pagerState) {
                            // targetPage, not settledPage: the bar must answer
                            // the finger the moment the pager commits to a
                            // page (mid-drag crossing or right at release).
                            // Only the lightweight bar state changes here; the
                            // shell's rootTab moves on settle below, so the
                            // swipe never recomposes the two heavy pages.
                            snapshotFlow { pagerState.targetPage }.collect { page ->
                                if (programmaticTarget.value == null) {
                                    val targeted = RootTab.entries[page]
                                    if (barTab.value != targeted) barTab.value = targeted
                                }
                            }
                        }
                        LaunchedEffect(pagerState) {
                            snapshotFlow {
                                pagerState.isScrollInProgress to pagerState.settledPage
                            }.collect { (scrolling, settled) ->
                                if (!scrolling && programmaticTarget.value == null) {
                                    val landed = RootTab.entries[settled]
                                    if (barTab.value != landed) barTab.value = landed
                                    if (settledTab != landed) settledTab = landed
                                    if (landed != rootTab) rootTab = landed
                                }
                            }
                        }
                        LaunchedEffect(rootTab) {
                            val target = rootTab.ordinal
                            if (pagerState.settledPage != target) {
                                // Only a live drag owns the pager: an idle tab
                                // tap starts its slide at once, without an
                                // extra snapshot-flow hop that read as a hitch.
                                if (pagerState.isScrollInProgress) {
                                    snapshotFlow { pagerState.isScrollInProgress }.first { !it }
                                }
                                if (pagerState.settledPage != target) {
                                    programmaticTarget.value = target
                                    try {
                                        // Inicio <-> Cuentas: swap instantly and
                                        // let the entering content rise into place,
                                        // like the reference wallet's pill change.
                                        // Other tabs slide sideways.
                                        val settled = pagerState.settledPage
                                        val homePair = target <= RootTab.PORTAFOLIO.ordinal &&
                                            settled <= RootTab.PORTAFOLIO.ordinal
                                        val adjacent = kotlin.math.abs(target - settled) == 1
                                        if (homePair) {
                                            if (motionEnabled) {
                                                riseTab = rootTab
                                                rise.snapTo(risePx)
                                                pagerState.scrollToPage(target)
                                                rise.animateTo(
                                                    0f,
                                                    tween(
                                                        durationMillis = 360,
                                                        easing = EmphasizedDecelerate,
                                                    ),
                                                )
                                            } else {
                                                riseTab = null
                                                rise.snapTo(0f)
                                                pagerState.scrollToPage(target)
                                            }
                                        } else if (motionEnabled && adjacent) {
                                            riseTab = null
                                            rise.snapTo(0f)
                                            pagerState.animateScrollToPage(
                                                target,
                                                animationSpec = tween(
                                                    durationMillis = 300,
                                                    easing = EmphasizedDecelerate,
                                                ),
                                            )
                                        } else {
                                            // A jump over a non-adjacent tab walks
                                            // through intermediate pages and
                                            // stutters; bottom-bar jumps land
                                            // directly instead.
                                            riseTab = null
                                            rise.snapTo(0f)
                                            pagerState.scrollToPage(target)
                                        }
                                    } finally {
                                        // Only this scroll's own finally may clear
                                        // its target: a newer scroll may already
                                        // have replaced the value.
                                        if (programmaticTarget.value == target) {
                                            programmaticTarget.value = null
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            // Inicio and Portafolio stay composed next to each
                            // other so switching tabs never reloads from the DB
                            // (that reload painted a blank frame first).
                            beyondViewportPageCount = 1,
                            // The default snap spring crawls on this device's
                            // vendor scale; a short emphasized tween makes the
                            // release settle crisp instead of drifting.
                            flingBehavior = PagerDefaults.flingBehavior(
                                pagerState,
                                snapAnimationSpec = tween(
                                    durationMillis = 260,
                                    easing = EmphasizedDecelerate,
                                ),
                            ),
                        ) { page ->
                            val tab = RootTab.entries[page]
                            when (tab) {
                                // "Inicio" is the day's answer: the hero alone,
                                // with the capture states and the quiet empty line.
                                // The development banner belongs to Inicio only.
                                RootTab.INICIO -> Column(modifier = Modifier.fillMaxSize()) {
                                    if (devBannerVisible(BuildConfig.DEV_BUILD)) {
                                        DevBanner()
                                    }
                                    appNotice?.let { notice ->
                                        AppNoticeBanner(
                                            notice = notice,
                                            onDismiss = {
                                                appNoticeStore.dismiss(notice.id)
                                                appNotice = null
                                            },
                                        )
                                    }
                                    HistoryScreen(
                                        status = listenerStatus,
                                        tab = HistoryTab.TODAY,
                                        role = role,
                                        speakerState = speakerState,
                                        peerName = peerName,
                                        announcingLocally = announcingLocally,
                                        speakerLinked = speakerLinked,
                                        displayBonded = displayBonded,
                                        displayLinked = displayLinked,
                                        connectingGraceExpired = accessSettingsOpened,
                                        localFallbackEnabled = localFallbackEnabled,
                                        selectedApps = selectedApps,
                                        hideBalance = hideBalance,
                                        onToggleHideBalance = toggleHideBalance,
                                        emailOnly = BuildConfig.LITE,
                                        onOpenNotificationSettings = onOpenNotificationSettings,
                                        onOpenApps = openApps,
                                        onOpenSettings = openSettings,
                                        onOpenPairing = openPairing,
                                        onOpenReceipt = { requestReceipt(Dest.HISTORY) },
                                        onSelectTab = selectRootTab,
                                        rise = rise,
                                        riseActive = riseTab == RootTab.INICIO,
                                    )
                                }

                                // "Historial" lists incoming payments, newest
                                // first, with detail on tap.
                                RootTab.HISTORIAL -> HistoryScreen(
                                    status = listenerStatus,
                                    tab = HistoryTab.ALL,
                                    loadAllowed = historyListAllowed,
                                    role = role,
                                    speakerState = speakerState,
                                    peerName = peerName,
                                    announcingLocally = announcingLocally,
                                    speakerLinked = speakerLinked,
                                    displayBonded = displayBonded,
                                    displayLinked = displayLinked,
                                    connectingGraceExpired = accessSettingsOpened,
                                    localFallbackEnabled = localFallbackEnabled,
                                    selectedApps = selectedApps,
                                    hideBalance = hideBalance,
                                    onToggleHideBalance = toggleHideBalance,
                                    onOpenNotificationSettings = onOpenNotificationSettings,
                                    onOpenApps = openApps,
                                    onOpenSettings = openSettings,
                                    onOpenPairing = openPairing,
                                )

                                RootTab.QR -> QrScreen(
                                    onOpenSettings = { dest = gearDestination(target) },
                                    onOpenReceipt = {
                                        rootTab = RootTab.QR
                                        barTab.value = RootTab.QR
                                        requestReceipt(Dest.HISTORY)
                                    },
                                    share = breBShare,
                                    onShareConsumed = onShareConsumed,
                                )

                                RootTab.PORTAFOLIO -> Column(modifier = Modifier.fillMaxSize()) {
                                    if (devBannerVisible(BuildConfig.DEV_BUILD)) {
                                        DevBanner()
                                    }
                                    PortafolioScreen(
                                        role = role,
                                        hideBalance = hideBalance,
                                        onToggleHideBalance = toggleHideBalance,
                                        rise = rise,
                                        riseActive = riseTab == RootTab.PORTAFOLIO,
                                        onSelectTab = selectRootTab,
                                        onOpenSettings = openSettings,
                                    )
                                }
                            }
                        }
                    }

                    Dest.SETTINGS -> SettingsScreen(
                        selectedApps = selectedApps,
                        onOpenApps = { dest = Dest.APPS },
                        onOpenPairing = { dest = Dest.PAIRING },
                        onOpenDisplay = { dest = Dest.DISPLAY },
                        onOpenValidation = {
                            validationParent = Dest.SETTINGS
                            requestValidation()
                        },
                        onOpenReceipt = { requestReceipt(Dest.SETTINGS) },
                        onOpenPrivacy = { dest = Dest.PRIVACY },
                        onOpenLegal = {
                            // Reached from Settings, so this is never a gate:
                            // accept here just returns to Settings.
                            pendingValidation = false
                            pendingReceipt = false
                            dest = Dest.LEGAL
                        },
                        onOpenData = { dest = Dest.DATA },
                        onBack = { backDestination(Dest.SETTINGS)?.let { dest = it } },
                        darkTheme = darkTheme,
                        onDarkThemeChange = onDarkThemeChange,
                    )

                    Dest.DATA -> DataScreen(
                        onBack = { backDestination(Dest.DATA)?.let { dest = it } },
                    )

                    Dest.PAIRING -> PairingScreen(
                        onBack = { backDestination(Dest.PAIRING)?.let { dest = it } },
                    )

                    Dest.DISPLAY -> DisplayScreen(
                        onBack = { backDestination(Dest.DISPLAY)?.let { dest = it } },
                    )

                    Dest.APPS -> AppsScreen(
                        imeVisible = imeVisible,
                        onBack = { backDestination(Dest.APPS)?.let { dest = it } },
                    )

                    Dest.PRIVACY -> PrivacyScreen(
                        displayAvailable = displayAvailable(
                            lite = BuildConfig.LITE,
                            enabled = BuildConfig.DISPLAY_ENABLED,
                            bonded = pairingStore.displayId() != null,
                        ),
                        onBack = { backDestination(Dest.PRIVACY)?.let { dest = it } },
                    )

                    Dest.LEGAL -> LegalScreen(
                        acceptedVersion = legalStore.acceptedVersion(),
                        acceptedAt = legalStore.acceptedAt(),
                        gate = pendingValidation || pendingReceipt,
                        onAccept = {
                            legalStore.markAccepted(LegalGate.LEGAL_VERSION)
                            appScope.launch {
                                val stored = withContext(Dispatchers.IO) {
                                    DeviceTokenStore(context).load()
                                }
                                if (stored != null) {
                                    val consent = withContext(Dispatchers.IO) {
                                        BackendClient(signer = DeviceAttestation(context)).recordConsent(
                                            stored.token,
                                            LegalGate.LEGAL_VERSION,
                                        )
                                    }
                                    if (consent == ConsentResult.Recorded) {
                                        legalStore.markSynced(LegalGate.LEGAL_VERSION)
                                    }
                                    if (EmailWatchSetting.isEnabled(context)) {
                                        runCatching { EmailWatchSetting.start(context) }
                                    }
                                }
                            }
                            if (pendingReceipt) {
                                pendingReceipt = false
                                pendingValidation = false
                                dest = receiptParent
                                launchReceiptScan()
                            } else if (pendingValidation) {
                                pendingValidation = false
                                dest = Dest.VALIDATION
                            } else {
                                dest = Dest.SETTINGS
                            }
                        },
                        onDecline = {
                            val wasReceipt = pendingReceipt
                            pendingReceipt = false
                            pendingValidation = false
                            dest = if (wasReceipt) receiptParent else validationParent
                        },
                        onBack = {
                            val wasReceipt = pendingReceipt
                            val wasValidation = pendingValidation
                            pendingReceipt = false
                            pendingValidation = false
                            revokeLegalError = null
                            withdrawCodeSent = false
                            dest = when {
                                wasReceipt -> receiptParent
                                wasValidation -> validationParent
                                else -> Dest.SETTINGS
                            }
                        },
                        hasLinkedAccount = remember(dest, revokingLegal) {
                            DeviceTokenStore(context).hasToken()
                        },
                        revoking = revokingLegal,
                        revokeError = revokeLegalError,
                        withdrawCodeSent = withdrawCodeSent,
                        onWithdrawAuthorization = {
                            if (!revokingLegal) {
                                revokingLegal = true
                                revokeLegalError = null
                                appScope.launch {
                                    val outcome = withContext(Dispatchers.IO) {
                                        val stored = DeviceTokenStore(context).load()
                                            ?: return@withContext SelfRevokeStartResult.Revoked
                                        BackendClient(signer = DeviceAttestation(context)).requestMerchantRevoke(stored.token)
                                    }
                                    revokingLegal = false
                                    when (outcome) {
                                        SelfRevokeStartResult.CodeSent -> {
                                            withdrawCodeSent = true
                                        }
                                        SelfRevokeStartResult.Revoked, SelfRevokeStartResult.Unauthorized -> {
                                            clearLinkedAccount()
                                        }
                                        SelfRevokeStartResult.NoEmail -> {
                                            revokeLegalError =
                                                context.getString(R.string.legal_withdraw_no_email)
                                        }
                                        SelfRevokeStartResult.UpgradeRequired -> {
                                            revokeLegalError =
                                                context.getString(R.string.validation_upgrade_required)
                                        }
                                        SelfRevokeStartResult.Unavailable -> {
                                            revokeLegalError =
                                                context.getString(R.string.legal_withdraw_failed)
                                        }
                                    }
                                }
                            }
                        },
                        onConfirmWithdrawCode = { code ->
                            if (!revokingLegal) {
                                revokingLegal = true
                                revokeLegalError = null
                                appScope.launch {
                                    val outcome = withContext(Dispatchers.IO) {
                                        val stored = DeviceTokenStore(context).load()
                                            ?: return@withContext SelfRevokeConfirmResult.Revoked
                                        BackendClient(signer = DeviceAttestation(context)).confirmMerchantRevoke(stored.token, code)
                                    }
                                    revokingLegal = false
                                    when (outcome) {
                                        SelfRevokeConfirmResult.Revoked -> {
                                            clearLinkedAccount()
                                        }
                                        // A wrong code revokes nothing: keep every
                                        // local setting and let the owner retry.
                                        SelfRevokeConfirmResult.WrongCode -> {
                                            revokeLegalError =
                                                context.getString(R.string.validation_code_invalid)
                                        }
                                        SelfRevokeConfirmResult.UpgradeRequired -> {
                                            revokeLegalError =
                                                context.getString(R.string.validation_upgrade_required)
                                        }
                                        SelfRevokeConfirmResult.Unavailable -> {
                                            revokeLegalError =
                                                context.getString(R.string.legal_withdraw_failed)
                                        }
                                    }
                                }
                            }
                        },
                        onCancelWithdrawCode = {
                            withdrawCodeSent = false
                            revokeLegalError = null
                        },
                    )

                    Dest.VALIDATION -> ValidationScreen(
                        onBack = { dest = validationParent },
                    )

                }
            }

            // The bar belongs to the three roots only: pushed screens keep
            // their own back header and never show it. It floats over the
            // content, which scrolls under it and fades into the page.
            if (dest == Dest.HISTORY) {
                FloatingBarOverflow(Modifier.matchParentSize())
                QrLibreBottomBar(
                    selected = { barTab.value },
                    onSelect = selectRootTab,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    if (crashReport != null) {
        AlertDialog(
            onDismissRequest = onDismissCrash,
            title = { Text(stringResource(R.string.crash_report_title)) },
            text = { Text(stringResource(R.string.crash_report_body)) },
            confirmButton = {
                TextButton(onClick = { onReportCrash(crashReport) }) {
                    Text(stringResource(R.string.crash_report_send))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCrash) {
                    Text(stringResource(R.string.crash_report_dismiss))
                }
            },
        )
    }

    if (receiptUnpaired) {
        ReceiptUnpairedDialog(
            onOpenValidation = {
                receiptUnpaired = false
                validationParent = dest
                requestValidation()
            },
            onDismiss = { receiptUnpaired = false },
        )
    }
    receiptOutcome?.let { outcome ->
        ReceiptResultDialog(
            outcome = outcome,
            onDismiss = { receiptOutcome = null },
        )
    }

    val pendingUpdate = updateInfo
    if (showUpdate && pendingUpdate != null) {
        val forced = isNewerVersion(pendingUpdate.minimum, BuildConfig.VERSION_NAME)
        val dismiss = {
            UpdatePromptStore(context).dismiss(pendingUpdate.latest)
            showUpdate = false
        }
        val laterButton: (@Composable () -> Unit)? = if (forced) {
            null
        } else {
            {
                TextButton(onClick = dismiss) {
                    Text(stringResource(R.string.update_later))
                }
            }
        }
        AlertDialog(
            onDismissRequest = { if (!forced) dismiss() },
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                Text(
                    pendingUpdate.message.ifBlank {
                        stringResource(R.string.update_body, pendingUpdate.latest)
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        openUpdate(context, updateUrl(pendingUpdate, BuildConfig.LITE))
                        if (!forced) dismiss()
                    },
                ) {
                    Text(stringResource(R.string.update_download))
                }
            },
            dismissButton = laterButton,
        )
    }
}

/**
 * Granularity of the CONNECTING grace timer. A plain delay loop keeps the
 * elapsed time off the snapshot state, so a waiting screen does not recompose
 * once per tick.
 */
private const val ACCESS_REDIRECT_TICK_MS = 1_000L
