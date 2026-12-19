package co.asssie.qrlibre.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.data.preferences.SpeakerCreditStore
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.localDayRange
import co.asssie.qrlibre.domain.localWeekRange
import co.asssie.qrlibre.domain.millisUntilNextLocalDayStart
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.pairing.SpeakerUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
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
    onOpenReceipt: (() -> Unit)? = null,
    onSelectTab: ((RootTab) -> Unit)? = null,
    loadAllowed: () -> Boolean = { true },
    rise: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
    riseActive: Boolean = false,
) {
    val context = LocalContext.current
    val db = remember { CapturesDb.get(context) }
    val cutoffStore = remember(context) { DayCutoffStore(context) }
    val version by CaptureEvents.version.collectAsStateWithLifecycle()
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()
    var captures by remember { mutableStateOf<List<Capture>?>(null) }
    // Null means the total is not known yet (or the day read failed); the
    // screen never presents an unread total as a confirmed zero.
    var todayTotal by remember { mutableStateOf<Long?>(null) }
    var todayCount by remember { mutableStateOf<Long?>(null) }
    var weekTotal by remember { mutableStateOf<Long?>(null) }
    var weekCount by remember { mutableStateOf<Long?>(null) }
    var totalRanges by remember { mutableStateOf<Pair<LocalDayRange, LocalDayRange>?>(null) }
    var dayStartHour by remember { mutableStateOf(cutoffStore.startHour()) }
    var dayEndHour by remember { mutableStateOf(cutoffStore.endHour()) }
    // Bumped by a local day boundary, a resume and a system time/time-zone change.
    var dayTick by remember { mutableStateOf(0) }
    // Read on resume so the panel reflects a toggle done in Settings.
    var emailWatch by remember { mutableStateOf(EmailWatchSetting.isEnabled(context)) }
    val speakerMode = role == DeviceRole.SPEAKER
    var speakerCredits by remember { mutableStateOf<List<SpeakerCredit>?>(null) }

    LaunchedEffect(role, version, dayTick, dayStartHour, dayEndHour, speakerState.lastMessage?.counter) {
        // A prefetched page must not hit the DB until its tab is actually
        // reachable; waiting here keeps home swaps free of off-screen work.
        if (!loadAllowed()) {
            snapshotFlow { loadAllowed() }.first { it }
        }
        val loaded = withContext(Dispatchers.IO) {
            val rows = if (role == DeviceRole.SPEAKER) emptyList() else db.recentCaptures()
            val now = System.currentTimeMillis()
            val credits = if (role == DeviceRole.SPEAKER) {
                SpeakerCreditStore(context).entries(now)
            } else {
                null
            }
            val range = localDayRange(now, startHour = dayStartHour, endHour = dayEndHour)
            val weekRange = localWeekRange(now, startHour = dayStartHour)
            val daily: TodayVerifiedTotals?
            val weekly: TodayVerifiedTotals?
            if (role == DeviceRole.SPEAKER) {
                // The speaker phone only knows the verified amounts that
                // reached it over the encrypted link; its own ledger keeps
                // those totals local, just like the capture phone's history.
                val entries = SpeakerTotalStore(context).entries(now)
                daily = historyWindowTotals(role, emptyList(), entries, range)
                weekly = historyWindowTotals(role, emptyList(), entries, weekRange)
            } else {
                val today = try {
                    db.capturesBetween(range.startMs, range.endMs)
                } catch (_: Exception) {
                    // A failed read is unknown, not an empty day.
                    null
                }
                val week = try {
                    db.capturesBetween(weekRange.startMs, weekRange.endMs)
                } catch (_: Exception) {
                    null
                }
                // The total and the counter both come from the same verified
                // credit list, so a lookalike or an unverified import can never
                // inflate one figure without the other.
                fun totals(rowsInWindow: List<Capture>?, window: LocalDayRange): TodayVerifiedTotals? =
                    rowsInWindow?.let { day ->
                        historyWindowTotals(role, day, emptyList(), window)
                    }
                daily = totals(today, range)
                weekly = totals(week, weekRange)
            }
            LoadedHistory(
                recent = rows,
                total = daily?.totalMinor,
                count = daily?.count,
                weekTotal = weekly?.totalMinor,
                weekCount = weekly?.count,
                dayRange = range,
                weekRange = weekRange,
                speakerCredits = credits,
            )
        }
        captures = loaded.recent
        speakerCredits = loaded.speakerCredits
        todayTotal = loaded.total
        todayCount = loaded.count
        weekTotal = loaded.weekTotal
        weekCount = loaded.weekCount
        totalRanges = loaded.dayRange to loaded.weekRange
    }

    // In-process midnight refresh while the screen is composed. It restarts
    // after every refresh, so a resume or a clock change recomputes the delay
    // from the current time instead of keeping a mistimed sleep. The one-second
    // guard keeps the timer from firing just before the boundary, and the
    // coroutine is cancelled with the screen.
    LaunchedEffect(dayTick, dayStartHour) {
        while (true) {
            delay(
                millisUntilNextLocalDayStart(
                    System.currentTimeMillis(),
                    startHour = dayStartHour,
                ) + 1_000L,
            )
            dayTick++
        }
    }

    // A schedule or theme pushed from the capture phone updates the local
    // stores and this signal, so an open screen repaints without a restart.
    LaunchedEffect(configVersion) {
        dayStartHour = cutoffStore.startHour()
        dayEndHour = cutoffStore.endHour()
    }

    // Coming back from another app or settings may follow a manual clock,
    // time-zone change or a new day cut-off while the app was backgrounded.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        dayStartHour = cutoffStore.startHour()
        dayEndHour = cutoffStore.endHour()
        dayTick++
        emailWatch = EmailWatchSetting.isEnabled(context)
    }

    // System time and time-zone changes are protected broadcasts. The receiver
    // exists only while the screen is composed: registered at runtime,
    // unregistered on dispose, with no manifest entry and no permission.
    DisposableEffect(context) {
        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                dayTick++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            timeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            context.unregisterReceiver(timeReceiver)
        }
    }

    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    val list = captures
    // A notice that copies Nequi's wording but comes from another package is
    // an impostor; the credit rule already keeps it out of the day's total.
    val lookalike = remember(list) {
        if (speakerMode) false else list?.let(::hasNequiLookalike) == true
    }
    var query by rememberSaveable { mutableStateOf("") }
    var appFilter by rememberSaveable { mutableStateOf("") }
    val historyCredits = remember(list) {
        list?.let { rows -> visibleTabCaptures(rows, HistoryTab.ALL, ::classifyCapture) }
    }
    val filtered = remember(historyCredits, query, appFilter) {
        historyCredits?.let { rows ->
            filterCaptures(rows, HistoryFilter(query, appFilter.ifBlank { null }))
        }
    }
    val speakerFiltered = remember(speakerCredits, query, appFilter) {
        speakerCredits?.let { rows ->
            filterSpeakerCredits(rows, HistoryFilter(query, appFilter.ifBlank { null }))
        }
    }
    val apps = remember(historyCredits, speakerCredits, speakerMode) {
        if (speakerMode) {
            speakerCredits?.map { credit -> credit.app }?.distinct()?.sorted().orEmpty()
        } else {
            historyCredits?.map { capture -> capture.app }?.distinct()?.sorted().orEmpty()
        }
    }
    val hasItems = if (speakerMode) !speakerCredits.isNullOrEmpty() else !list.isNullOrEmpty()
    val historyLoading = if (speakerMode) speakerCredits == null else list == null
    // The stored rows stay untouched; the selected tab only decides what this
    // screen paints. Export, the detail view and the clear action still use
    // the full stored table. Only the credit count matters on "Hoy": it tells
    // the hero whether the day has anything to total and the quiet line
    // whether the day is empty.
    val todayCredits = remember(list) {
        list?.let { rows -> visibleTabCaptures(rows, HistoryTab.TODAY, ::classifyCapture) }
    }
    val hero = historyHeroFor(role)
    val presentation = remember(status, todayCredits, hero, speakerCredits, speakerMode) {
        resolveHistoryPresentation(
            status = status,
            hasCaptures = if (speakerMode) {
                !speakerCredits.isNullOrEmpty()
            } else {
                !todayCredits.isNullOrEmpty()
            },
            hero = hero,
            listenerRequired = !emailOnly,
        )
    }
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
    val navigationBottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .animateContentSize(),
        contentPadding = PaddingValues(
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
                // The pinned block is two zones: an opaque floor for the
                // title row, search field, chips and count band, then a
                // trailing fade strip with NO background of its own. Rows
                // scroll beneath the sticky header, so the strip lets them
                // show through while a pageColor-to-transparent gradient
                // dissolves them gradually; a single opaque background
                // sliced rows with a hard one-pixel edge at the bottom.
                val pageColor = MaterialTheme.colorScheme.background
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(pageColor)
                            .padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                    HistoryTitleRow(
                        tab = tab,
                        hasList = hasItems,
                        onOpenSettings = onOpenSettings,
                        onClearRequested = { confirmClear = true },
                    )
                    if (hasItems) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        placeholder = { Text(stringResource(R.string.history_search_hint)) },
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = appFilter.isBlank(),
                                onClick = { appFilter = "" },
                                label = { Text(stringResource(R.string.history_filter_all)) },
                            )
                        }
                        items(apps, key = { it }) { app ->
                            FilterChip(
                                selected = appFilter == app,
                                onClick = { appFilter = if (appFilter == app) "" else app },
                                label = { Text(app) },
                            )
                        }
                    }
                    }
                    // The count rides in the pinned block: it only leaves
                    // when the filter empties the list (the empty state
                    // below takes its place).
                    val toolbarCount = if (speakerMode) {
                        speakerFiltered.orEmpty().size
                    } else {
                        filtered.orEmpty().size
                    }
                    if (toolbarCount > 0) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.history_all_count,
                                toolbarCount,
                                toolbarCount,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    }
                    }
                    // Fade strip: no background here — the gradient must sit
                    // over the scrolling rows, not over an opaque floor.
                    // pageColor at the top (rows fully hidden) fading to
                    // transparent at the bottom (rows fully visible), the
                    // same dissolve the floating bar uses at its edges.
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .drawWithCache {
                                val fade = Brush.verticalGradient(
                                    colors = listOf(pageColor, Color.Transparent),
                                )
                                onDrawBehind { drawRect(fade) }
                            },
                    )
                }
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
                Box(modifier = Modifier.fillMaxWidth()) {
                if (onSelectTab != null) {
                    InicioPortafolioTabRow(
                        selected = RootTab.INICIO,
                        onSelect = onSelectTab,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (onSelectTab != null) TabsCardOverlap else 0.dp),
                ) {
                when (hero) {
                    HistoryHero.SPEAKER -> SpeakerHero(
                        connection = speakerState.connection,
                        peerName = peerName,
                        todayTotal = todayTotal,
                        todayCount = todayCount,
                        weekTotal = weekTotal,
                        weekCount = weekCount,
                        hideBalance = hideBalance,
                        onToggleHideBalance = onToggleHideBalance,
                        onSelectTab = onSelectTab,
                        onOpenSettings = onOpenSettings,
                        detailsExpanded = homeDetailsExpanded,
                        onOpenDetails = { homeDetailsExpanded = !homeDetailsExpanded },
                    )

                    HistoryHero.CAPTURE -> HeroCard(
                        status = status,
                        emailOnly = emailOnly,
                        emailWatch = emailWatch,
                        todayTotal = todayTotal,
                        todayCount = todayCount,
                        weekTotal = weekTotal,
                        weekCount = weekCount,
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
                        onOpenReceipt = onOpenReceipt,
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
                    modifier = if (riseActive) {
                        Modifier.graphicsLayer { translationY = rise.value }
                    } else {
                        Modifier
                    },
                ) {
                HomeDetailsCard(
                    role = role,
                    todayCount = todayCount,
                    weekTotal = weekTotal,
                    weekCount = weekCount,
                    selectedApps = selectedApps,
                    announcingLocally = announcingLocally,
                    peerName = peerName,
                    speakerLinked = speakerLinked,
                    displayBonded = displayBonded,
                    displayLinked = displayLinked,
                    localFallbackEnabled = localFallbackEnabled,
                    hideBalance = hideBalance,
                    emailOnly = emailOnly,
                    emailWatch = emailWatch,
                    dayRange = totalRanges?.first,
                    weekRange = totalRanges?.second,
                    latestEpochMs = todayCredits?.maxOfOrNull { it.epochMs },
                )
                }
            }
        }

        if (tab == HistoryTab.TODAY) {
            if (showsSinglePhoneRecovery(role, peerName)) {
                item {
                    Box(
                        modifier = if (riseActive) {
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
                val emptyMessage = when {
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
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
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
                ) {
                    Text(stringResource(R.string.history_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.history_cancel))
                }
            },
        )
    }
}
