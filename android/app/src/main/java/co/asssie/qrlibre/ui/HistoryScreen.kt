package co.asssie.qrlibre.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import co.asssie.qrlibre.data.Capture
import co.asssie.qrlibre.data.CaptureEvents
import co.asssie.qrlibre.data.CapturesDb
import co.asssie.qrlibre.data.DeviceRole
import co.asssie.qrlibre.data.NoticeKind
import co.asssie.qrlibre.data.Verdict
import co.asssie.qrlibre.data.classifyNotice
import co.asssie.qrlibre.data.localDayRange
import co.asssie.qrlibre.data.millisUntilNextLocalMidnight
import co.asssie.qrlibre.data.parsePaymentNotice
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(
    status: ListenerUiState,
    role: DeviceRole,
    speakerState: SpeakerUiState,
    peerName: String?,
    announcingLocally: Boolean,
    selectedApps: Int,
    onOpenNotificationSettings: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val db = remember { CapturesDb.get(context) }
    val version by CaptureEvents.version.collectAsStateWithLifecycle()
    var captures by remember { mutableStateOf<List<Capture>?>(null) }
    // Every stored row of the local day, unfiltered. The raw-notices panel
    // shows these, while the main list keeps only credits.
    var todayCaptures by remember { mutableStateOf<List<Capture>?>(null) }
    // Null means the total is not known yet (or the day read failed); the
    // screen never presents an unread total as a confirmed zero.
    var todayTotal by remember { mutableStateOf<Long?>(null) }
    var todayCount by remember { mutableStateOf<Long?>(null) }
    // Bumped by a local midnight, a resume and a system time/time-zone change.
    var dayTick by remember { mutableStateOf(0) }

    LaunchedEffect(version, dayTick) {
        val loaded = withContext(Dispatchers.IO) {
            val rows = db.recentCaptures()
            val range = localDayRange(System.currentTimeMillis())
            val today = try {
                db.capturesBetween(range.startMs, range.endMs)
            } catch (_: Exception) {
                // A failed read is unknown, not an empty day.
                null
            }
            val credits = today?.let { day -> creditNotices(day, ::classifyCapture) }
            val total = credits?.let { creditRows ->
                // A credit whose amount cannot be parsed contributes nothing;
                // it is never replaced by a guessed value.
                todayTotalMinor(
                    creditRows.mapNotNull { capture ->
                        parsePaymentNotice(capture.packageName, capture.title, capture.body)
                            ?.amountMinor
                    },
                )
            }
            LoadedHistory(rows, today, total, credits?.size?.toLong())
        }
        captures = loaded.recent
        todayCaptures = loaded.today
        todayTotal = loaded.total
        todayCount = loaded.count
    }

    // In-process midnight refresh while the screen is composed. It restarts
    // after every refresh, so a resume or a clock change recomputes the delay
    // from the current time instead of keeping a mistimed sleep. The one-second
    // guard keeps the timer from firing just before the boundary, and the
    // coroutine is cancelled with the screen.
    LaunchedEffect(dayTick) {
        while (true) {
            delay(millisUntilNextLocalMidnight(System.currentTimeMillis()) + 1_000L)
            dayTick++
        }
    }

    // Coming back from another app or settings may follow a manual clock or
    // time-zone change while the app was backgrounded.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        dayTick++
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
    // The stored rows stay untouched; only the main list reads through the
    // credits filter. Export, the captured-notices panel and detail still use
    // the full stored table.
    val visible = remember(list) {
        list?.let { rows -> creditNotices(rows, ::classifyCapture) }
    }
    val hero = historyHeroFor(role)
    // The bell badge counts every raw row of the local day, so it is non-zero
    // whenever the panel has something to show.
    val noticesBadge = noticesBadgeCount(todayCaptures.orEmpty())
    val presentation = remember(status, visible, hero) {
        resolveHistoryPresentation(
            status = status,
            hasCaptures = !visible.isNullOrEmpty(),
            hero = hero,
        )
    }
    // Rows exist but not one of them is a credit: the billboard must explain
    // the rule instead of claiming nothing was ever captured.
    val noPaymentsYet = list != null && list.isNotEmpty() && visible?.isEmpty() == true
    val listState = rememberLazyListState()
    var openCapture by remember { mutableStateOf<Capture?>(null) }
    var panelOpen by remember { mutableStateOf(false) }
    // System back closes the detail first; only an already-open list lets the
    // activity handle back and exit. The bottom sheet owns its own back.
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

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .animateContentSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val settingsLabel = stringResource(R.string.settings_open)
            val noticesLabel = stringResource(R.string.history_notices_bell)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.history_label_today),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.history_headline),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.history_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { panelOpen = true },
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            contentDescription = noticesLabel
                        },
                ) {
                    Box {
                        Icon(
                            painter = painterResource(R.drawable.ic_bell),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        if (noticesBadge > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 2.dp, end = 2.dp)
                                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                    .clip(CircleShape)
                                    .background(QrLibreColors.Lime)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = noticesBadge.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        letterSpacing = 0.sp,
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = QrLibreColors.OnLime,
                                )
                            }
                        }
                    }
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
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        item {
            when (hero) {
                HistoryHero.SPEAKER -> SpeakerHero(
                    connection = speakerState.connection,
                    peerName = peerName,
                )

                HistoryHero.CAPTURE -> HeroCard(
                    status = status,
                    todayTotal = todayTotal,
                    todayCount = todayCount,
                    selectedApps = selectedApps,
                    announcingLocally = announcingLocally,
                    peerName = peerName,
                    onOpenApps = onOpenApps,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                )
            }
        }

        if (list == null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        } else {
            if (presentation.showCaptures) {
                items(visible.orEmpty(), key = { capture -> capture.id }) { capture ->
                    CaptureCard(
                        capture = capture,
                        onOpen = { openCapture = capture },
                        modifier = Modifier.animateItem(),
                    )
                }
                item {
                    TextButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = QrLibreColors.DangerText,
                        ),
                    ) {
                        Text(stringResource(R.string.history_clear))
                    }
                }
            } else if (noPaymentsYet) {
                item { NoPaymentsYet(onOpenPanel = { panelOpen = true }) }
            } else if (presentation.showEmptyHistory) {
                item {
                    EmptyHistory(
                        onOpenApps = onOpenApps,
                        onOpenPanel = { panelOpen = true },
                    )
                }
            }
        }
    }

    if (panelOpen) {
        CapturedNoticesSheet(
            captures = todayCaptures.orEmpty(),
            loading = todayCaptures == null,
            onOpen = { capture ->
                panelOpen = false
                openCapture = capture
            },
            onDismiss = { panelOpen = false },
        )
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
 * The speaker's hero: this phone sounds, it never captures. Only the link to
 * the capture phone matters here, so no listener state, capture count or
 * selected-app count is painted.
 */
@Composable
private fun SpeakerHero(connection: SpeakerConnection, peerName: String?) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.hero_speaker_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (!peerName.isNullOrBlank()) {
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            SpeakerLinkLine(connection = connection, peerName = peerName)
            Text(
                text = stringResource(R.string.hero_speaker_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            SpeakerConnection.CONNECTED -> MaterialTheme.colorScheme.primary
            SpeakerConnection.CONNECTING,
            SpeakerConnection.DISCONNECTED,
            SpeakerConnection.IDLE,
            -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@Composable
private fun HeroCard(
    status: ListenerUiState,
    todayTotal: Long?,
    todayCount: Long?,
    selectedApps: Int,
    announcingLocally: Boolean,
    peerName: String?,
    onOpenApps: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    when (status) {
        ListenerUiState.PERMISSION_MISSING -> PermissionCard(
            onOpenNotificationSettings = onOpenNotificationSettings,
        )

        ListenerUiState.NO_APPS -> SetupCard(
            title = stringResource(R.string.apps_headline),
            body = stringResource(R.string.apps_explanation),
            actionLabel = stringResource(R.string.hero_no_apps_action),
            onAction = onOpenApps,
        )

        ListenerUiState.CONNECTING -> StatusCard(
            title = stringResource(R.string.hero_connecting),
            body = stringResource(R.string.hero_connecting_body),
            actionLabel = stringResource(R.string.hero_connecting_action),
            onAction = onOpenNotificationSettings,
        )

        ListenerUiState.ACTIVE -> ActiveSummary(
            todayTotal = todayTotal,
            todayCount = todayCount,
            selectedApps = selectedApps,
            announcingLocally = announcingLocally,
            peerName = peerName,
        )
    }
}

/** Compact permission card: the single primary action is the system grant. */
@Composable
private fun PermissionCard(onOpenNotificationSettings: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.permission_missing_headline),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.permission_missing),
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                onClick = onOpenNotificationSettings,
                modifier = Modifier.padding(top = 4.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onPrimary,
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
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
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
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
 * card: lime surface, near-black ink, a small uppercase label, the big daily
 * total and two muted lines. The small line alphas ship only because the
 * contrast test pins each one over the lime surface at 4.5:1.
 */
@Composable
private fun ActiveSummary(
    todayTotal: Long?,
    todayCount: Long?,
    selectedApps: Int,
    announcingLocally: Boolean,
    peerName: String?,
) {
    // An em dash means "not known yet": neither the total nor the count is
    // reported as a confirmed zero before the SQL read.
    val totalText = todayTotal?.let(::formatCop) ?: "—"
    val paymentsText = todayCount?.let { count ->
        val quantity = count.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        pluralStringResource(R.plurals.hero_today_payments, quantity, count)
    } ?: stringResource(R.string.hero_today_pending)
    val appsText = pluralStringResource(R.plurals.hero_apps_count, selectedApps, selectedApps)
    // Where this phone's notices go: out loud here, to the paired speaker, or
    // nowhere yet while it is still unpaired.
    val statusText = when {
        announcingLocally -> stringResource(R.string.hero_announcing_local)
        !peerName.isNullOrBlank() -> stringResource(R.string.hero_sending_to_speaker)
        else -> stringResource(R.string.hero_listening)
    }
    val statusLine = stringResource(R.string.hero_status_line, statusText, appsText)
    // One merged accessibility node: TalkBack reads the status, the total, the
    // payment count and the app count in a single pass instead of disconnected
    // fragments.
    val spokenSummary = stringResource(
        R.string.hero_active_summary,
        statusText,
        totalText,
        paymentsText,
        appsText,
    )
    val ink = QrLibreColors.HeroInk
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = QrLibreColors.HeroSurface,
            contentColor = ink,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clearAndSetSemantics { contentDescription = spokenSummary },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.history_label_today),
                style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = QrLibreColorValues.HeroMutedAlpha),
            )
            Text(
                text = totalText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 48.sp,
                    lineHeight = 52.sp,
                    letterSpacing = (-1.5).sp,
                ),
                color = ink,
            )
            Text(
                text = paymentsText,
                style = MaterialTheme.typography.bodyMedium,
                color = ink.copy(alpha = QrLibreColorValues.HeroMutedAlpha),
            )
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = ink.copy(alpha = QrLibreColorValues.HeroStatusAlpha),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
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
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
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

@Composable
private fun CapturedNoticesAction(onOpen: () -> Unit) {
    TextButton(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Text(
            text = stringResource(R.string.history_view_captured),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun EmptyHistory(onOpenApps: () -> Unit, onOpenPanel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_bell),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = stringResource(R.string.history_empty_title),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.history_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp),
        )
        TextButton(onClick = onOpenApps) {
            Text(stringResource(R.string.history_choose_apps))
        }
        CapturedNoticesAction(onOpen = onOpenPanel)
    }
}

/**
 * The state for a stored history whose rows are all debits or marketing: the
 * payments list is empty but the raw rows are still one tap away.
 */
@Composable
private fun NoPaymentsYet(onOpenPanel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_bell),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = stringResource(R.string.history_no_payments_title),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.history_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        CapturedNoticesAction(onOpen = onOpenPanel)
    }
}

/**
 * Every stored capture of the local day, credits and the rest, on demand. The
 * list is the raw evidence; only the main screen filters it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CapturedNoticesSheet(
    captures: List<Capture>,
    loading: Boolean,
    onOpen: (Capture) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.history_captured_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            when {
                loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }

                captures.isEmpty() -> Text(
                    text = stringResource(R.string.history_captured_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )

                else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(captures, key = { capture -> capture.id }) { capture ->
                        CapturedNoticeRow(capture = capture, onOpen = { onOpen(capture) })
                    }
                }
            }
        }
    }
}

/** One raw capture inside the sheet: app, time and a three-line preview. */
@Composable
private fun CapturedNoticeRow(capture: Capture, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.history_open_detail),
                onClick = onOpen,
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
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
    }
}

/** One completed read of the table for the screen; null fields are unknown. */
private data class LoadedHistory(
    val recent: List<Capture>,
    val today: List<Capture>?,
    val total: Long?,
    val count: Long?,
)

/** The production classification rule shared by the list and its counter. */
private fun classifyCapture(capture: Capture): NoticeKind =
    classifyNotice(capture.packageName, capture.title, capture.body)

@Composable
private fun CaptureCard(
    capture: Capture,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.history_open_detail),
                onClick = onOpen,
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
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
            when (capture.verdict) {
                Verdict.PAYMENT -> Text(
                    text = stringResource(R.string.verdict_marker_payment),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = QrLibreColors.Lime,
                )

                Verdict.NOT_PAYMENT -> Text(
                    text = stringResource(R.string.verdict_marker_not_payment),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                null -> Unit
            }
            if (capture.title.isNotEmpty()) {
                Text(
                    text = capture.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (capture.body.isNotEmpty()) {
                Text(
                    text = capture.body,
                    style = MonoBody,
                    color = QrLibreColors.LimeText,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun formatTimestamp(epochMs: Long): String =
    SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(epochMs))
