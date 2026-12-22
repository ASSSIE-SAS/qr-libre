@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming: composables use PascalCase.

package co.asssie.qrlibre.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.pairing.SpeakerUiState
import kotlinx.coroutines.flow.first

@Composable
internal fun QrLibreHomePager(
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
    breBShare: BreBShare?,
    onShareConsumed: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val density = LocalDensity.current
    val risePx = with(density) { 96.dp.toPx() }
    // One finger walks the whole strip: the pager follows
    // the drag and settles on a page, while rootTab stays
    // the single source of truth for the bar, the shell
    // (share redirects, back handling) and this state.
    val pagerState =
        rememberPagerState(initialPage = state.rootTab.ordinal) {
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
                if (state.barTab.value != targeted) state.barTab.value = targeted
            }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow {
            pagerState.isScrollInProgress to pagerState.settledPage
        }.collect { (scrolling, settled) ->
            if (!scrolling && programmaticTarget.value == null) {
                val landed = RootTab.entries[settled]
                if (state.barTab.value != landed) state.barTab.value = landed
                if (state.settledTab != landed) state.settledTab = landed
                if (landed != state.rootTab) state.rootTab = landed
            }
        }
    }
    LaunchedEffect(state.rootTab) {
        val target = state.rootTab.ordinal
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
                    val homePair =
                        target <= RootTab.PORTAFOLIO.ordinal &&
                            settled <= RootTab.PORTAFOLIO.ordinal
                    val adjacent = kotlin.math.abs(target - settled) == 1
                    if (homePair) {
                        if (motionEnabled) {
                            state.riseTab = state.rootTab
                            state.rise.snapTo(risePx)
                            pagerState.scrollToPage(target)
                            state.rise.animateTo(
                                0f,
                                tween(
                                    durationMillis = 360,
                                    easing = EmphasizedDecelerate,
                                ),
                            )
                        } else {
                            state.riseTab = null
                            state.rise.snapTo(0f)
                            pagerState.scrollToPage(target)
                        }
                    } else if (motionEnabled && adjacent) {
                        state.riseTab = null
                        state.rise.snapTo(0f)
                        pagerState.animateScrollToPage(
                            target,
                            animationSpec =
                                tween(
                                    durationMillis = 300,
                                    easing = EmphasizedDecelerate,
                                ),
                        )
                    } else {
                        // A jump over a non-adjacent tab walks
                        // through intermediate pages and
                        // stutters; bottom-bar jumps land
                        // directly instead.
                        state.riseTab = null
                        state.rise.snapTo(0f)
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
    CompositionLocalProvider(
        LocalPermissionMissing provides
            (listenerStatus == ListenerUiState.PERMISSION_MISSING || listenerStatus == ListenerUiState.NO_APPS),
        LocalReceiptEntryAction provides state.openReceiptChooser,
    ) {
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
            flingBehavior =
                PagerDefaults.flingBehavior(
                    pagerState,
                    snapAnimationSpec =
                        tween(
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
                RootTab.INICIO ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (devBannerVisible(BuildConfig.DEV_BUILD)) {
                            DevBanner()
                        }
                        state.appNotice?.let { notice ->
                            AppNoticeBanner(
                                notice = notice,
                                onDismiss = {
                                    state.appNoticeStore.dismiss(notice.id)
                                    state.appNotice = null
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
                            connectingGraceExpired = state.accessSettingsOpened,
                            localFallbackEnabled = localFallbackEnabled,
                            selectedApps = selectedApps,
                            hideBalance = state.hideBalance,
                            onToggleHideBalance = state.toggleHideBalance,
                            emailOnly = BuildConfig.LITE,
                            onOpenNotificationSettings = onOpenNotificationSettings,
                            onOpenApps = state.openApps,
                            onOpenSettings = state.openSettings,
                            onOpenPairing = state.openPairing,
                            onSelectTab = state.selectRootTab,
                            rise = state.rise,
                            riseActive = state.riseTab == RootTab.INICIO,
                        )
                    }

                // "Historial" lists incoming payments, newest
                // first, with detail on tap.
                RootTab.HISTORIAL ->
                    HistoryScreen(
                        status = listenerStatus,
                        tab = HistoryTab.ALL,
                        loadAllowed = state.historyListAllowed,
                        role = role,
                        speakerState = speakerState,
                        peerName = peerName,
                        announcingLocally = announcingLocally,
                        speakerLinked = speakerLinked,
                        displayBonded = displayBonded,
                        displayLinked = displayLinked,
                        connectingGraceExpired = state.accessSettingsOpened,
                        localFallbackEnabled = localFallbackEnabled,
                        selectedApps = selectedApps,
                        hideBalance = state.hideBalance,
                        onToggleHideBalance = state.toggleHideBalance,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onOpenApps = state.openApps,
                        onOpenSettings = state.openSettings,
                        onOpenPairing = state.openPairing,
                    )

                RootTab.QR ->
                    QrScreen(
                        onOpenSettings = { state.dest = gearDestination(Dest.HISTORY) },
                        share = breBShare,
                        onShareConsumed = onShareConsumed,
                    )

                RootTab.PORTAFOLIO ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (devBannerVisible(BuildConfig.DEV_BUILD)) {
                            DevBanner()
                        }
                        PortafolioScreen(
                            role = role,
                            hideBalance = state.hideBalance,
                            onToggleHideBalance = state.toggleHideBalance,
                            rise = state.rise,
                            riseActive = state.riseTab == RootTab.PORTAFOLIO,
                            onSelectTab = state.selectRootTab,
                            onOpenSettings = state.openSettings,
                        )
                    }
            }
        }
    }
}
