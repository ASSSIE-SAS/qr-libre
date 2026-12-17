package co.asssie.qrlibre.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.localDayRange
import co.asssie.qrlibre.domain.localWeekRange
import co.asssie.qrlibre.domain.millisUntilNextLocalDayStart
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import co.asssie.qrlibre.speaker.AnnouncementGate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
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
    emailOnly: Boolean = false,
    onOpenNotificationSettings: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPairing: () -> Unit,
    onSelectTab: ((RootTab) -> Unit)? = null,
    riseKey: Int = 0,
) {
    val context = LocalContext.current
    val db = remember { CapturesDb.get(context) }
    // Lemon-style tab switch: the entering page's content rises into place.
    val risePx = with(LocalDensity.current) { 96.dp.toPx() }
    // Created at the offset on the key change so the first frame is already
    // raised: creating it at 0 and snapping later painted a flash at rest.
    val rise = remember(riseKey) { Animatable(if (riseKey > 0) risePx else 0f) }
    LaunchedEffect(riseKey) {
        if (riseKey > 0) {
            rise.animateTo(0f, tween(durationMillis = 220, easing = EmphasizedDecelerate))
        }
    }
    // The balance mask is a persisted owner choice: the screen paints it and
    // writes it on every tap, so leaving Inicio and coming back keeps it.
    val pairingStore = remember(context) { PairingStore(context) }
    val cutoffStore = remember(context) { DayCutoffStore(context) }
    var hideBalance by remember { mutableStateOf(pairingStore.hideBalance()) }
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

    LaunchedEffect(role, version, dayTick, dayStartHour, dayEndHour, speakerState.lastMessage?.counter) {
        val loaded = withContext(Dispatchers.IO) {
            val rows = db.recentCaptures()
            val now = System.currentTimeMillis()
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
            )
        }
        captures = loaded.recent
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
    val lookalike = remember(list) { list?.let(::hasNequiLookalike) == true }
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
    val apps = remember(historyCredits) {
        historyCredits?.map { capture -> capture.app }?.distinct()?.sorted().orEmpty()
    }
    // The stored rows stay untouched; the selected tab only decides what this
    // screen paints. Export, the detail view and the clear action still use
    // the full stored table. Only the credit count matters on "Hoy": it tells
    // the hero whether the day has anything to total and the quiet line
    // whether the day is empty.
    val todayCredits = remember(list) {
        list?.let { rows -> visibleTabCaptures(rows, HistoryTab.TODAY, ::classifyCapture) }
    }
    val hero = historyHeroFor(role)
    val presentation = remember(status, todayCredits, hero) {
        resolveHistoryPresentation(
            status = status,
            hasCaptures = !todayCredits.isNullOrEmpty(),
            hero = hero,
            listenerRequired = !emailOnly,
        )
    }
    val listState = rememberLazyListState()
    var openCapture by remember { mutableStateOf<Capture?>(null) }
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
                        hasList = !list.isNullOrEmpty(),
                        onOpenSettings = onOpenSettings,
                        onClearRequested = { confirmClear = true },
                    )
                    if (!list.isNullOrEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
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
                    val toolbarCount = filtered.orEmpty().size
                    if (toolbarCount > 0) {
                        AccentBand {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.history_all_count,
                                    toolbarCount,
                                    toolbarCount,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = QrLibreColors.HeroInk,
                            )
                        }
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
                    hasList = !list.isNullOrEmpty(),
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
                        onToggleHideBalance = {
                            val hidden = !hideBalance
                            hideBalance = hidden
                            pairingStore.setHideBalance(hidden)
                        },
                        onSelectTab = onSelectTab,
                        onOpenSettings = onOpenSettings,
                        rise = rise,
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
                        onToggleHideBalance = {
                            val hidden = !hideBalance
                            hideBalance = hidden
                            pairingStore.setHideBalance(hidden)
                        },
                        onOpenApps = onOpenApps,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        connectingGraceExpired = connectingGraceExpired,
                        onSelectTab = onSelectTab,
                        onOpenSettings = onOpenSettings,
                        rise = rise,
                    )
                }
                }
                }
            }
        }

        if (tab == HistoryTab.TODAY) {
            if (showsSinglePhoneRecovery(role, peerName)) {
                item {
                    StatusCard(
                        title = stringResource(R.string.hero_speaker_recovery_title),
                        body = stringResource(R.string.hero_speaker_recovery_body),
                        actionLabel = stringResource(R.string.hero_speaker_recovery_action),
                        onAction = onOpenPairing,
                    )
                }
            }
            item {
                // The data-freshness label lives here now, right-aligned in
                // the quiet row: one metadata line instead of a header stack.
                val latest = todayCredits?.maxOfOrNull { it.epochMs }
                val freshnessLabel = when (
                    val fresh = freshness(latest, System.currentTimeMillis())
                ) {
                    Freshness.None -> null
                    Freshness.JustNow -> stringResource(R.string.history_freshness_now)
                    is Freshness.Minutes -> pluralStringResource(
                        R.plurals.history_freshness_minutes,
                        fresh.value.toInt(),
                        fresh.value,
                    )
                    is Freshness.Hours -> pluralStringResource(
                        R.plurals.history_freshness_hours,
                        fresh.value.toInt(),
                        fresh.value,
                    )
                    is Freshness.Days -> pluralStringResource(
                        R.plurals.history_freshness_days,
                        fresh.value.toInt(),
                        fresh.value,
                    )
                }
                Box(
                    modifier = Modifier.graphicsLayer { translationY = rise.value },
                ) {
                    TotalCalculationDetails(
                        role = role,
                        dayRange = totalRanges?.first,
                        weekRange = totalRanges?.second,
                        freshnessLabel = freshnessLabel,
                    )
                }
            }
        }

        if (list == null) {
            // A mirror of the rows that are coming: the layout holds its
            // room and the pulse says "loading" without a bare spinner.
            items(skeletonRowCount(tab)) {
                CaptureListSkeletonRow()
            }
        } else if (showsPaymentCards(tab)) {
            // "Historial": the stored evidence list, newest first, detail on
            // tap. The search and app filter only change what is painted; the
            // stored rows, export and clear action are untouched.
            val visible = filtered.orEmpty()
            if (visible.isEmpty()) {
                item {
                    TabEmpty(
                        stringResource(
                            if (query.isBlank() && appFilter.isBlank()) {
                                R.string.history_all_empty
                            } else {
                                R.string.history_search_empty
                            },
                        ),
                    )
                }
            } else {
                items(visible, key = { capture -> capture.id }) { capture ->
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
                            withContext(Dispatchers.IO) { db.clear() }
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

/**
 * The speaker's hero: this phone sounds, it never captures. It shows the link
 * state and the totals built from the verified amounts it received locally.
 */
@Composable
private fun SpeakerHero(
    connection: SpeakerConnection,
    peerName: String?,
    todayTotal: Long?,
    todayCount: Long?,
    weekTotal: Long?,
    weekCount: Long?,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    topTabs: (@Composable () -> Unit)? = null,
    onSelectTab: ((RootTab) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    rise: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = rise.value }
            .clip(
                RoundedCornerShape(
                    topStart = 0.dp,
                    topEnd = 28.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp,
                ),
            )
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        topTabs?.invoke()
        Column(
            modifier = Modifier
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (connection == SpeakerConnection.CONNECTED) QrLibreColors.Text
                            else QrLibreColors.Muted,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.hero_speaker_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = QrLibreColors.Text,
                )
            }
            if (!peerName.isNullOrBlank()) {
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.titleMedium,
                    color = QrLibreColors.Text,
                )
            }
            SpeakerLinkLine(connection = connection, peerName = peerName)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.history_label_today),
                        style = MaterialTheme.typography.titleSmall,
                        color = QrLibreColors.Muted,
                    )
                    Text(
                        text = todayTotal?.let { heroAmountText(it, hideBalance) } ?: "—",
                        style = MaterialTheme.typography.headlineMedium,
                        color = QrLibreColors.Text,
                        maxLines = 1,
                    )
                    val quantity = todayCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
                    if (showsTodayCount(quantity, hideBalance)) {
                        Text(
                            text = when {
                                hideBalance && quantity != null ->
                                    pluralStringResource(
                                        R.plurals.hero_today_payments_spoken_hidden,
                                        quantity,
                                    )
                                quantity == 0 -> stringResource(R.string.hero_today_zero)
                                quantity != null ->
                                    pluralStringResource(R.plurals.hero_today_payments, quantity, todayCount)
                                else -> stringResource(R.string.hero_today_pending)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = QrLibreColors.Muted,
                        )
                    }
                }
                val toggleLabel = stringResource(
                    if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
                )
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier = Modifier.semantics { contentDescription = toggleLabel },
                ) {
                    Icon(
                        painter = painterResource(
                            if (hideBalance) R.drawable.ic_eye_off else R.drawable.ic_eye,
                        ),
                        contentDescription = null,
                        tint = QrLibreColors.Muted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            val weekAmount = weekTotal?.let { heroAmountText(it, hideBalance) } ?: "—"
            val weekQuantity = weekCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
            val weekPaymentsText = if (weekQuantity != null) {
                pluralStringResource(R.plurals.hero_today_payments, weekQuantity, weekCount)
            } else {
                stringResource(R.string.hero_today_pending)
            }
            if (showsWeekSummary(weekCount)) {
                Text(
                    text = stringResource(R.string.hero_week_summary, weekAmount, weekPaymentsText),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                )
            }
            Text(
                text = stringResource(R.string.hero_speaker_note),
                style = MaterialTheme.typography.bodySmall,
                color = QrLibreColors.Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (onSelectTab != null) {
                HeroActionRow(onSelectTab = onSelectTab, onOpenSettings = onOpenSettings)
            }
        }
    }
}

/**
 * The single link line. An idle service with a stored peer is still looking
 * for it, so it must not claim the pairing is gone; only a phone with no peer
 * reads "Desemparejado".
 */
@Composable
private fun SpeakerLinkLine(connection: SpeakerConnection, peerName: String?) {
    val text = when (connection) {
        SpeakerConnection.CONNECTED ->
            peerName?.takeIf { it.isNotBlank() }?.let { name ->
                stringResource(R.string.hero_speaker_linked, name)
            } ?: stringResource(R.string.pairing_speaker_link_connected)

        SpeakerConnection.CONNECTING -> stringResource(R.string.hero_speaker_searching)

        SpeakerConnection.DISCONNECTED -> stringResource(R.string.hero_speaker_searching)

        SpeakerConnection.IDLE ->
            if (peerName.isNullOrBlank()) {
                stringResource(R.string.hero_speaker_unpaired)
            } else {
                stringResource(R.string.hero_speaker_searching)
            }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = when (connection) {
            SpeakerConnection.CONNECTED -> QrLibreColors.Text
            SpeakerConnection.CONNECTING,
            SpeakerConnection.DISCONNECTED,
            SpeakerConnection.IDLE,
            -> QrLibreColors.Muted
        },
    )
}

@Composable
private fun HeroCard(
    status: ListenerUiState,
    emailOnly: Boolean,
    emailWatch: Boolean,
    todayTotal: Long?,
    todayCount: Long?,
    weekTotal: Long?,
    weekCount: Long?,
    selectedApps: Int,
    announcingLocally: Boolean,
    peerName: String?,
    speakerLinked: Boolean,
    displayBonded: Boolean,
    displayLinked: Boolean,
    localFallbackEnabled: Boolean,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    connectingGraceExpired: Boolean = false,
    topTabs: (@Composable () -> Unit)? = null,
    onSelectTab: ((RootTab) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    rise: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
) {
    // The lite edition has no listener to set up: its money arrives through
    // the email watch, so the panel is always the money summary.
    if (emailOnly) {
        ActiveSummary(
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
            emailOnly = true,
            emailWatch = emailWatch,
            topTabs = topTabs,
            onSelectTab = onSelectTab,
            onOpenSettings = onOpenSettings,
            rise = rise,
        )
        return
    }
    when (status) {
        ListenerUiState.PERMISSION_MISSING -> Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            topTabs?.invoke()
            PermissionCard(onOpenNotificationSettings = onOpenNotificationSettings)
        }

        ListenerUiState.NO_APPS -> Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            topTabs?.invoke()
            SetupCard(
                title = stringResource(R.string.apps_headline),
                body = stringResource(R.string.apps_explanation),
                actionLabel = stringResource(R.string.hero_no_apps_action),
                onAction = onOpenApps,
            )
        }

        ListenerUiState.CONNECTING -> if (showsHeroWhileConnecting(connectingGraceExpired)) {
            // The stored totals do not need the listener, so the hero stays
            // up while the system binds it: the eye answers on the first tap
            // and the status line says where things stand.
            ActiveSummary(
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
                connecting = true,
                topTabs = topTabs,
                onSelectTab = onSelectTab,
                onOpenSettings = onOpenSettings,
                rise = rise,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                topTabs?.invoke()
                StatusCard(
                title = stringResource(R.string.hero_connecting),
                    body = stringResource(R.string.hero_connecting_body),
                    actionLabel = stringResource(R.string.hero_connecting_action),
                    onAction = onOpenNotificationSettings,
                )
            }
        }

        ListenerUiState.ACTIVE -> ActiveSummary(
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
            topTabs = topTabs,
            onSelectTab = onSelectTab,
            onOpenSettings = onOpenSettings,
            rise = rise,
        )
    }
}

/** Compact permission card: the single primary action is the system grant. */
@Composable
private fun PermissionCard(onOpenNotificationSettings: () -> Unit) {
    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.permission_missing_headline),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.permission_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onOpenNotificationSettings,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(stringResource(R.string.permission_grant_action))
            }
        }
    }
}

/** Compact first-run card with one primary setup action. */
@Composable
private fun SetupCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
            Button(
                onClick = onAction,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}

/**
 * Compact active summary shaped like the reference "money grows every day"
 * card, moved to the light theme: a white card with a hairline border, a small
 * muted uppercase label, the big daily total in near-black and two muted lines.
 * Lime is no longer the card surface; it stays for the bell badge and the
 * active-state accents elsewhere.
 */
@Composable
private fun ActiveSummary(
    todayTotal: Long?,
    todayCount: Long?,
    weekTotal: Long?,
    weekCount: Long?,
    selectedApps: Int,
    announcingLocally: Boolean,
    peerName: String?,
    speakerLinked: Boolean,
    displayBonded: Boolean,
    displayLinked: Boolean,
    localFallbackEnabled: Boolean,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    emailOnly: Boolean = false,
    emailWatch: Boolean = false,
    connecting: Boolean = false,
    topTabs: (@Composable () -> Unit)? = null,
    onSelectTab: ((RootTab) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    rise: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
) {
    // An em dash means "not known yet": neither the total nor the count is
    // reported as a confirmed zero before the SQL read. A known total goes
    // through the presentation helpers so the visible figure and the spoken
    // one can never disagree about the mask.
    val totalText = todayTotal?.let { heroAmountText(it, hideBalance) } ?: "—"
    val quantity = todayCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
    val paymentsText = when {
        // Hidden balance: the visible line masks the counts too, so no digit
        // under the bullets can imply the masked total.
        hideBalance && quantity != null ->
            pluralStringResource(R.plurals.hero_today_payments_spoken_hidden, quantity)
        // A known-zero day reads as "nothing yet", not "$ 0 ... en 0 pagos":
        // one calm phrase instead of two zeros stacked.
        quantity == 0 -> stringResource(R.string.hero_today_zero)
        quantity != null -> pluralStringResource(R.plurals.hero_today_payments, quantity, todayCount)
        else -> stringResource(R.string.hero_today_pending)
    }
    val appsText = pluralStringResource(R.plurals.hero_apps_count, selectedApps, selectedApps)
    // Where this phone's notices go right now: out loud here, to the speaker
    // only while that link is up, or nowhere while it waits for one. While
    // the system binds the listener, that is the honest status instead.
    val statusText = when {
        connecting -> stringResource(R.string.hero_connecting)
        else -> when (
            heroStatus(
                emailOnly = emailOnly,
                emailWatch = emailWatch,
                announcingLocally = announcingLocally,
                peerPaired = !peerName.isNullOrBlank(),
                speakerConnected = speakerLinked,
                displayBonded = displayBonded,
                displayConnected = displayLinked,
                localFallbackEnabled = localFallbackEnabled,
            )
        ) {
            HeroStatus.EMAIL_WATCH_ON -> stringResource(R.string.hero_email_watch_on)
            HeroStatus.EMAIL_WATCH_OFF -> stringResource(R.string.hero_email_watch_off)
            HeroStatus.ANNOUNCING_LOCAL -> stringResource(R.string.hero_announcing_local)
            HeroStatus.SENDING_TO_SPEAKER -> stringResource(R.string.hero_sending_to_speaker)
            HeroStatus.SHOWING_ON_DISPLAY -> stringResource(R.string.hero_showing_on_display)
            HeroStatus.LISTENING -> stringResource(R.string.hero_listening)
        }
    }
    val statusLine = if (emailOnly) {
        statusText
    } else {
        stringResource(R.string.hero_status_line, statusText, appsText)
    }
    // One merged accessibility node: TalkBack reads the status, the total, the
    // payment count and the app count in a single pass instead of disconnected
    // fragments. While the balance is hidden the counts lose their digits too,
    // so no number in the merged description can imply the masked total.
    val amountDescription = todayTotal?.let { heroAmountDescription(it, hideBalance) }
        ?: stringResource(R.string.hero_amount_pending)
    val spokenPayments = if (!hideBalance) {
        paymentsText
    } else if (quantity != null) {
        pluralStringResource(R.plurals.hero_today_payments_spoken_hidden, quantity)
    } else {
        stringResource(R.string.hero_today_pending)
    }
    val spokenApps = if (hideBalance) {
        pluralStringResource(R.plurals.hero_apps_count_spoken_hidden, selectedApps)
    } else {
        appsText
    }
    val spokenSummary = if (emailOnly) {
        stringResource(
            R.string.hero_active_summary_email,
            statusText,
            amountDescription,
            spokenPayments,
        )
    } else {
        stringResource(
            R.string.hero_active_summary,
            statusText,
            amountDescription,
            spokenPayments,
            spokenApps,
        )
    }
    val weekAmount = weekTotal?.let { heroAmountText(it, hideBalance) } ?: "—"
    val weekQuantity = weekCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
    val weekPaymentsText = if (weekQuantity != null) {
        pluralStringResource(R.plurals.hero_today_payments, weekQuantity, weekCount)
    } else {
        stringResource(R.string.hero_today_pending)
    }
    val weekText = stringResource(R.string.hero_week_summary, weekAmount, weekPaymentsText)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = rise.value }
            .clip(
                RoundedCornerShape(
                    topStart = 0.dp,
                    topEnd = 28.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp,
                ),
            )
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        topTabs?.invoke()
        Column(
            modifier = Modifier
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.history_label_today),
                    style = MaterialTheme.typography.titleSmall,
                    color = QrLibreColors.Muted,
                )
                Spacer(Modifier.weight(1f))
                val toggleLabel = stringResource(
                    if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
                )
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            contentDescription = toggleLabel
                        },
                ) {
                    Icon(
                        painter = painterResource(
                            if (hideBalance) R.drawable.ic_eye_off else R.drawable.ic_eye,
                        ),
                        contentDescription = null,
                        tint = QrLibreColors.Muted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics { contentDescription = spokenSummary },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = totalText,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 44.sp,
                        lineHeight = 48.sp,
                        letterSpacing = (-1.5).sp,
                    ),
                    color = QrLibreColors.Text,
                    maxLines = 1,
                )
                if (showsTodayCount(quantity, hideBalance)) {
                    Text(
                        text = paymentsText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = QrLibreColors.Muted,
                    )
                }
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (showsWeekSummary(weekCount)) {
                Text(
                    text = weekText,
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (onSelectTab != null) {
                HeroActionRow(onSelectTab = onSelectTab, onOpenSettings = onOpenSettings)
            }
        }
    }
}

@Composable
private fun HeroActionRow(
    onSelectTab: (RootTab) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        LemonActionButton(R.drawable.ic_list, stringResource(R.string.nav_history)) {
            onSelectTab(RootTab.HISTORIAL)
        }
        LemonActionButton(R.drawable.ic_qr, stringResource(R.string.nav_qr)) {
            onSelectTab(RootTab.QR)
        }
        LemonActionButton(R.drawable.ic_settings, stringResource(R.string.settings_title)) {
            onOpenSettings()
        }
    }
}

/**
 * One quiet line under the hero. The long explanations stay behind a tap so
 * the total stays the only protagonist of "Hoy".
 */
@Composable
private fun TotalCalculationDetails(
    role: DeviceRole,
    dayRange: LocalDayRange?,
    weekRange: LocalDayRange?,
    freshnessLabel: String? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.hero_calculation_details),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(14.dp)
                    .rotate(if (expanded) 90f else 0f),
            )
            freshnessLabel?.let {
                Spacer(Modifier.weight(1f))
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        if (role == DeviceRole.SPEAKER) R.string.hero_total_source_speaker
                        else R.string.hero_total_source_local,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                dayRange?.let {
                    Text(
                        text = if (isFullLocalDay(it, ZoneId.systemDefault())) {
                            stringResource(R.string.hero_day_period_full, formatLocalDate(it.startMs))
                        } else {
                            stringResource(R.string.hero_day_period, formatTotalPeriod(it))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                weekRange?.let {
                    Text(
                        text = stringResource(R.string.hero_week_period, formatTotalPeriod(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.hero_week_scope),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The title block of the screen: big "Historial" headline (only on the ALL
 * tab, "Inicio" already answers with its hero), the disclaimer chip and the
 * trash/settings actions. On Historial it rides inside the pinned header so
 * the whole header stays still while only the rows move.
 */
@Composable
internal fun HistoryTitleRow(
    tab: HistoryTab,
    hasList: Boolean,
    onOpenSettings: () -> Unit,
    onClearRequested: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settingsLabel = stringResource(R.string.settings_open)
    Row(
        modifier = modifier
            .fillMaxWidth()
            // The list's top padding is 0 so the pinned header can sit
            // flush; the title row owns the 16dp here.
            .padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // "Inicio" is one answer per screen: the hero already says
            // it, so only "Historial" carries a big headline here.
            if (tab == HistoryTab.ALL) {
                Text(
                    text = stringResource(R.string.history_headline_history),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            // The disclaimer is one compact lime chip, not a long
            // gray sentence: a glance reads it and moves on.
            HistoryNoteChip()
        }
        // The chip ends here and the gear owns its own 48dp of
        // breathing room: they can never crowd each other again.
        Spacer(Modifier.width(12.dp))
        if (tab == HistoryTab.ALL && hasList) {
            val clearLabel = stringResource(R.string.history_clear)
            IconButton(
                onClick = onClearRequested,
                modifier = Modifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = clearLabel
                    },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = null,
                    tint = QrLibreColors.DangerText,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(48.dp)
                .semantics {
                    contentDescription = settingsLabel
                },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * The one-line disclaimer under the header: a compact lime chip with a bell,
 * so the honest caveat reads at a glance instead of as a gray sentence.
 */
@Composable
private fun HistoryNoteChip() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(QrLibreColors.LimeSoft)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_bell),
            contentDescription = null,
            tint = QrLibreColors.OnLimeSoft,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.history_note),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = QrLibreColors.OnLimeSoft,
        )
    }
}

/** A plain surface card with one primary action, used by CONNECTING. */
@Composable
private fun StatusCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                onClick = onAction,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}

/** "Historial"'s empty card: no stored avisos of any kind yet. */
@Composable
private fun TabEmpty(message: String) {
    FlatCard {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
        )
    }
}

/**
 * The warning shown when a notice copies Nequi's incoming-transfer wording but
 * comes from another package. It is plain text, not a stored row, and never
 * changes a count: the credit rule already keeps the impostor out of "Hoy".
 */
@Composable
private fun NequiLookalikeWarning() {
    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = NEQUI_LOOKALIKE_WARNING,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = QrLibreColors.DangerText,
            )
            Text(
                text = NEQUI_LOOKALIKE_BODY,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * One stored capture inside the "Historial" tab: app, date and time, and a
 * three-line preview. This tab lists credits, debits and marketing alike; only
 * "Hoy" reads through the credit rule.
 */
@Composable
private fun CaptureListRow(
    capture: Capture,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.history_open_detail),
                onClick = onOpen,
            )
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = capture.app,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = formatTimestamp(capture.epochMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = capture.body.ifEmpty { capture.title },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        val label = captureLabel(capture)
        if (label != CaptureLabel.NONE) {
            Text(
                text = stringResource(captureLabelText(label)),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun captureLabelText(label: CaptureLabel): Int = when (label) {
    CaptureLabel.UNVERIFIED -> R.string.history_label_unverified
    CaptureLabel.EMAIL -> R.string.history_label_email
    CaptureLabel.IMPORTED -> R.string.history_label_imported
    CaptureLabel.NONE -> error("no label")
}

/** One completed read of the table for the screen; null fields are unknown. */
private data class LoadedHistory(
    val recent: List<Capture>,
    val total: Long?,
    val count: Long?,
    val weekTotal: Long?,
    val weekCount: Long?,
    val dayRange: LocalDayRange,
    val weekRange: LocalDayRange,
)

/**
 * Both "Hoy" figures for this day: the amount in centavos and how many
 * verified credits produced it. They are built from one list so the counter
 * and the pesos can never disagree about which rows count.
 */
internal data class TodayVerifiedTotals(
    val totalMinor: Long,
    val count: Long,
)

/**
 * Pairs matching verified notification and email credits 1-to-1 within
 * [windowMs] so a payment observed on both channels is counted once in "Hoy"
 * while keeping two distinct same-amount payments counted separately.
 */
internal fun dedupeCrossChannelCredits(
    credits: List<Capture>,
    amountOf: (Capture) -> Long?,
    windowMs: Long = AnnouncementGate.WINDOW_MS,
): List<Capture> {
    val unmatchedEmails = mutableListOf<Int>()
    val dropEmailIndices = mutableSetOf<Int>()
    credits.forEachIndexed { index, capture ->
        if (capture.source == CaptureSource.EMAIL) {
            unmatchedEmails += index
        }
    }
    credits.forEach { capture ->
        if (capture.source != CaptureSource.NOTIFICATION) return@forEach
        val amount = amountOf(capture)?.takeIf { it > 0L } ?: return@forEach
        var bestIdx: Int? = null
        var bestDiff = Long.MAX_VALUE
        for (emailIndex in unmatchedEmails) {
            if (emailIndex in dropEmailIndices) continue
            val email = credits[emailIndex]
            if (amountOf(email) != amount) continue
            val diff = abs(capture.epochMs - email.epochMs)
            if (diff <= windowMs && diff < bestDiff) {
                bestDiff = diff
                bestIdx = emailIndex
            }
        }
        if (bestIdx != null) {
            dropEmailIndices += bestIdx
        }
    }
    return credits.filterIndexed { index, _ -> index !in dropEmailIndices }
}

/**
 * The verified credits and the figures "Hoy" paints for them. The counter is
 * simply the number of verified credits and the amount is their parsed sum, so
 * both come from the same [verified] filter and a lookalike or an unverified
 * import can never move one without the other.
 */
internal fun todayVerifiedTotals(
    captures: List<Capture>,
    classify: (Capture) -> NoticeKind,
    amountOf: (Capture) -> Long?,
): TodayVerifiedTotals {
    val verifiedCredits = creditNotices(captures, classify).filter { it.verified }
    val uniqueCredits = dedupeCrossChannelCredits(verifiedCredits, amountOf)
    return TodayVerifiedTotals(
        totalMinor = todayTotalMinor(uniqueCredits.mapNotNull(amountOf)),
        count = uniqueCredits.size.toLong(),
    )
}

/**
 * The message shown when a notice copies Nequi's wording but comes from a
 * different package. Kept as a constant so the exact wording is testable.
 */
internal const val NEQUI_LOOKALIKE_WARNING = "Hay una app que se hace pasar por Nequi"

internal const val NEQUI_LOOKALIKE_BODY =
    "Un aviso con el texto de Nequi llegó desde otra app. No lo cuentes como pago."

/**
 * True when a live notification copies Nequi's incoming-transfer wording but
 * its provider signature was not verified. This covers both a different
 * package and a sideloaded lookalike that shares Nequi's package. Imported
 * rows are exempt: they came from a chosen file, not from a running app.
 */
internal fun hasNequiLookalike(captures: List<Capture>): Boolean = captures.any { capture ->
    capture.source == CaptureSource.NOTIFICATION &&
        !capture.verified &&
        classifyNotice(NEQUI_PACKAGE, capture.title, capture.body) == NoticeKind.CREDIT
}

/** The production classification rule shared by the list and its counter. */
private fun classifyCapture(capture: Capture): NoticeKind =
    classifyNotice(capture.packageName, capture.title, capture.body)

private fun formatTimestamp(epochMs: Long): String =
    SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(epochMs))
