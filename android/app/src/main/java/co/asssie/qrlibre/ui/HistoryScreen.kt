package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerCreditStore
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.pairing.SpeakerUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HistoryScreen(
    status: ListenerUiState,
    tab: HistoryTab,
    role: DeviceRole,
    speakerState: SpeakerUiState,
    peerName: String?,
    announcingLocally: Boolean,
    speakerLinked: Boolean = false,
    displayBonded: Boolean = false,
    displayLinked: Boolean = false,
    connectingGraceExpired: Boolean = false,
    localFallbackEnabled: Boolean = false,
    selectedApps: Int,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    emailOnly: Boolean = false,
    onOpenNotificationSettings: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPairing: () -> Unit,
    onSelectTab: ((RootTab) -> Unit)? = null,
    loadAllowed: () -> Boolean = { true },
    rise: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
    riseActive: Boolean = false,
) {
    val context = LocalContext.current
    val db = remember { CapturesDb.get(context) }
    val cutoffStore = remember(context) { DayCutoffStore(context) }
    val screen = rememberHistoryScreenState(context, db, cutoffStore)
    val speakerMode = role == DeviceRole.SPEAKER

    HistoryScreenDataEffects(
        state = screen,
        role = role,
        lastCounter = speakerState.lastMessage?.counter,
        loadAllowed = loadAllowed,
    )

    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    val list = screen.captures
    var query by rememberSaveable { mutableStateOf("") }
    var appFilter by rememberSaveable { mutableStateOf("") }
    val derived =
        rememberHistoryDerived(
            list = list,
            speakerCredits = screen.speakerCredits,
            speakerMode = speakerMode,
            query = query,
            appFilter = appFilter,
        )
    val lookalike = derived.lookalike
    val filtered = derived.filtered
    val speakerFiltered = derived.speakerFiltered
    val apps = derived.apps
    val hasItems = derived.hasItems
    val historyLoading = derived.historyLoading
    val todayCredits = derived.todayCredits
    val listState = rememberLazyListState()
    var openCapture by remember { mutableStateOf<Capture?>(null) }
    var homeDetailsExpanded by rememberSaveable { mutableStateOf(false) }
    // System back closes the detail first; only an already-open list lets the
    // activity handle back and exit. The selected tab is untouched, so back
    // lands on the same half the capture was opened from.
    BackHandler(enabled = openCapture != null) { openCapture = null }
    val opened = openCapture
    if (opened != null) {
        CaptureDetailScreen(
            capture = opened,
            onBack = { openCapture = null },
            onSetVerdict = { verdict ->
                // Show the owner's tap immediately and persist it; the list
                // reloads after the database write notifies.
                openCapture = opened.copy(verdict = verdict)
                scope.launch {
                    withContext(Dispatchers.IO) { db.setVerdict(opened.id, verdict) }
                    CaptureEvents.notifyChanged()
                }
            },
        )
        return
    }

    // The bar floats over the content: the last row must clear the pill, the
    // fade band and its own breathing room so nothing readable ends up
    // dissolved under it. The navigation inset is added because the roots
    // scroll edge to edge now.
    val navigationBottom =
        WindowInsets.navigationBars
            .asPaddingValues()
            .calculateBottomPadding()
    LazyColumn(
        state = listState,
        modifier =
            Modifier
                .fillMaxSize()
                .animateContentSize(),
        contentPadding =
            PaddingValues(
                start = 20.dp,
                end = 20.dp,
                // Zero on purpose: a pinned header must sit flush at the top of
                // the viewport, or rows would peek through the strip of top
                // padding above it. The first item carries its own 16dp instead.
                top = 0.dp,
                bottom = FloatingBarClearance + navigationBottom,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tab == HistoryTab.ALL) {
            // The whole header is pinned on Historial: title, disclaimer,
            // actions, search, chips and count band stay still while only
            // the rows move beneath them.
            stickyHeader(key = "history-pinned-header") {
                HistoryPinnedHeader(
                    state =
                        HistoryHeaderState(
                            tab = tab,
                            hasList = hasItems,
                            query = query,
                            apps = apps,
                            appFilter = appFilter,
                            toolbarCount =
                                if (speakerMode) {
                                    speakerFiltered.orEmpty().size
                                } else {
                                    filtered.orEmpty().size
                                },
                        ),
                    onOpenSettings = onOpenSettings,
                    onClearRequested = { confirmClear = true },
                    onQueryChange = { query = it },
                    onAppFilterChange = { appFilter = it },
                )
            }
        } else {
            item {
                HistoryTitleRow(
                    tab = tab,
                    hasList = hasItems,
                    onOpenSettings = onOpenSettings,
                    onClearRequested = { confirmClear = true },
                )
            }
        }

        if (lookalike) {
            item { NequiLookalikeWarning() }
        }

        if (tab == HistoryTab.TODAY) {
            item {
                // Tabs fused on top of the hero card, Lemon style: the pills
                // are tall and the card, drawn on top, rounds its corner over
                // the inactive half while merging with the active one.
                val showTabs =
                    onSelectTab != null &&
                        status != ListenerUiState.PERMISSION_MISSING &&
                        status != ListenerUiState.NO_APPS
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (showTabs) {
                        InicioPortafolioTabRow(
                            selected = RootTab.INICIO,
                            onSelect = onSelectTab,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = if (showTabs) TabsCardOverlap else 0.dp),
                    ) {
                        when (historyHeroFor(role)) {
                            HistoryHero.SPEAKER ->
                                SpeakerHero(
                                    connection = speakerState.connection,
                                    peerName = peerName,
                                    todayTotal = screen.todayTotal,
                                    todayCount = screen.todayCount,
                                    weekTotal = screen.weekTotal,
                                    weekCount = screen.weekCount,
                                    hideBalance = hideBalance,
                                    onToggleHideBalance = onToggleHideBalance,
                                    onSelectTab = onSelectTab,
                                    onOpenSettings = onOpenSettings,
                                    detailsExpanded = homeDetailsExpanded,
                                    onOpenDetails = { homeDetailsExpanded = !homeDetailsExpanded },
                                )

                            HistoryHero.CAPTURE ->
                                HeroCard(
                                    status = status,
                                    emailOnly = emailOnly,
                                    emailWatch = screen.emailWatch,
                                    todayTotal = screen.todayTotal,
                                    todayCount = screen.todayCount,
                                    weekTotal = screen.weekTotal,
                                    weekCount = screen.weekCount,
                                    selectedApps = selectedApps,
                                    announcingLocally = announcingLocally,
                                    peerName = peerName,
                                    speakerLinked = speakerLinked,
                                    displayBonded = displayBonded,
                                    displayLinked = displayLinked,
                                    localFallbackEnabled = localFallbackEnabled,
                                    hideBalance = hideBalance,
                                    onToggleHideBalance = onToggleHideBalance,
                                    onOpenApps = onOpenApps,
                                    onOpenNotificationSettings = onOpenNotificationSettings,
                                    connectingGraceExpired = connectingGraceExpired,
                                    onSelectTab = onSelectTab,
                                    onOpenSettings = onOpenSettings,
                                    detailsExpanded = homeDetailsExpanded,
                                    onOpenDetails = { homeDetailsExpanded = !homeDetailsExpanded },
                                )
                        }
                    }
                }
            }
        }

        if (tab == HistoryTab.TODAY && homeDetailsExpanded) {
            item(key = "home-details") {
                Box(
                    modifier =
                        if (riseActive) {
                            Modifier.graphicsLayer { translationY = rise.value }
                        } else {
                            Modifier
                        },
                ) {
                    HomeDetailsCard(
                        role = role,
                        todayCount = screen.todayCount,
                        weekTotal = screen.weekTotal,
                        weekCount = screen.weekCount,
                        selectedApps = selectedApps,
                        announcingLocally = announcingLocally,
                        peerName = peerName,
                        speakerLinked = speakerLinked,
                        displayBonded = displayBonded,
                        displayLinked = displayLinked,
                        localFallbackEnabled = localFallbackEnabled,
                        hideBalance = hideBalance,
                        emailOnly = emailOnly,
                        emailWatch = screen.emailWatch,
                        dayRange = screen.totalRanges?.first,
                        weekRange = screen.totalRanges?.second,
                        latestEpochMs = todayCredits?.maxOfOrNull { it.epochMs },
                    )
                }
            }
        }

        if (tab == HistoryTab.TODAY) {
            if (showsSinglePhoneRecovery(role, peerName)) {
                item {
                    Box(
                        modifier =
                            if (riseActive) {
                                Modifier.graphicsLayer { translationY = rise.value }
                            } else {
                                Modifier
                            },
                    ) {
                        StatusCard(
                            title = stringResource(R.string.hero_speaker_recovery_title),
                            body = stringResource(R.string.hero_speaker_recovery_body),
                            actionLabel = stringResource(R.string.hero_speaker_recovery_action),
                            onAction = onOpenPairing,
                        )
                    }
                }
            }
        }

        if (historyLoading) {
            // A mirror of the rows that are coming: the layout holds its
            // room and the pulse says "loading" without a bare spinner.
            items(skeletonRowCount(tab)) {
                CaptureListSkeletonRow()
            }
        } else if (showsPaymentCards(tab)) {
            // "Historial": the stored evidence list, newest first, detail on
            // tap. The search and app filter only change what is painted; the
            // stored rows, export and clear action are untouched.
            val visibleCaptures = filtered.orEmpty()
            val visibleCredits = speakerFiltered.orEmpty()
            val visibleEmpty = if (speakerMode) visibleCredits.isEmpty() else visibleCaptures.isEmpty()
            if (visibleEmpty) {
                val emptyMessage =
                    when {
                        query.isNotBlank() || appFilter.isNotBlank() -> R.string.history_search_empty
                        speakerMode -> R.string.history_speaker_empty
                        else -> R.string.history_all_empty
                    }
                item {
                    TabEmpty(stringResource(emptyMessage))
                }
            } else if (speakerMode) {
                items(visibleCredits, key = { credit -> credit.uid }) { credit ->
                    SpeakerCreditRow(
                        credit = credit,
                        hideBalance = hideBalance,
                        modifier = Modifier.animateItem(),
                    )
                }
            } else {
                items(visibleCaptures, key = { capture -> capture.id }) { capture ->
                    CaptureListRow(
                        capture = capture,
                        onOpen = { openCapture = capture },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        } else {
            // "Hoy" is the hero alone: the day's total and the state of the
            // listener. The hero's count line already says "Todavía sin
            // pagos" on an empty day, and hides itself when the balance is
            // masked, so no quiet duplicate is painted under it.
        }
    }

    if (confirmClear) {
        HistoryClearDialog(
            onDismiss = { confirmClear = false },
            onConfirm = {
                confirmClear = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        if (speakerMode) {
                            SpeakerCreditStore(context).clear()
                            SpeakerTotalStore(context).clear()
                        } else {
                            db.clear()
                        }
                    }
                    CaptureEvents.notifyChanged()
                }
            },
        )
    }
}
