package co.asssie.qrlibre.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.millisUntilNextLocalDayStart
import co.asssie.qrlibre.email.EmailWatchSetting
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Compose state for [HistoryScreen]: loaded rows/totals, the day cut-off and
 * the email-watch flag. Kept out of the composable so the screen paints and
 * the loading rules stay separate.
 */
internal class HistoryScreenState(
    val context: Context,
    private val db: CapturesDb,
    private val cutoffStore: DayCutoffStore,
) {
    var captures by mutableStateOf<List<Capture>?>(null)

    // Null means the total is not known yet (or the day read failed); the
    // screen never presents an unread total as a confirmed zero.
    var todayTotal by mutableStateOf<Long?>(null)
    var todayCount by mutableStateOf<Long?>(null)
    var weekTotal by mutableStateOf<Long?>(null)
    var weekCount by mutableStateOf<Long?>(null)
    var totalRanges by mutableStateOf<Pair<LocalDayRange, LocalDayRange>?>(null)
    var dayStartHour by mutableStateOf(cutoffStore.startHour())
    var dayEndHour by mutableStateOf(cutoffStore.endHour())

    // Bumped by a local day boundary, a resume and a system time/time-zone change.
    var dayTick by mutableStateOf(0)

    // Read on resume so the panel reflects a toggle done in Settings.
    var emailWatch by mutableStateOf(EmailWatchSetting.isEnabled(context))
    var speakerCredits by mutableStateOf<List<SpeakerCredit>?>(null)

    /** Loads the stored history and totals; waits until the tab can load. */
    suspend fun load(
        role: DeviceRole,
        loadAllowed: () -> Boolean,
    ) {
        // A prefetched page must not hit the DB until its tab is actually
        // reachable; waiting here keeps home swaps free of off-screen work.
        if (!loadAllowed()) {
            snapshotFlow { loadAllowed() }.first { it }
        }
        val loaded = loadHistory(context, db, role, dayStartHour, dayEndHour)
        captures = loaded.recent
        speakerCredits = loaded.speakerCredits
        todayTotal = loaded.total
        todayCount = loaded.count
        weekTotal = loaded.weekTotal
        weekCount = loaded.weekCount
        totalRanges = loaded.dayRange to loaded.weekRange
    }

    fun refreshCutoff() {
        dayStartHour = cutoffStore.startHour()
        dayEndHour = cutoffStore.endHour()
    }

    fun tickDay() {
        dayTick++
    }

    fun refreshEmailWatch() {
        emailWatch = EmailWatchSetting.isEnabled(context)
    }
}

/**
 * Runs [HistoryScreen]'s periodic and lifecycle effects: history loading, the
 * midnight refresh, schedule/theme refreshes, resume checks and time-zone
 * changes. Kept with the state so the host composable only paints.
 */
@Composable
internal fun HistoryScreenDataEffects(
    state: HistoryScreenState,
    role: DeviceRole,
    lastCounter: Long?,
    loadAllowed: () -> Boolean,
) {
    val version by CaptureEvents.version.collectAsStateWithLifecycle()
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()

    LaunchedEffect(role, version, state.dayTick, state.dayStartHour, state.dayEndHour, lastCounter) {
        state.load(role, loadAllowed)
    }

    // In-process midnight refresh while the screen is composed. It restarts
    // after every refresh, so a resume or a clock change recomputes the delay
    // from the current time instead of keeping a mistimed sleep. The one-second
    // guard keeps the timer from firing just before the boundary, and the
    // coroutine is cancelled with the screen.
    LaunchedEffect(state.dayTick, state.dayStartHour) {
        while (true) {
            delay(
                millisUntilNextLocalDayStart(
                    System.currentTimeMillis(),
                    startHour = state.dayStartHour,
                ) + 1_000L,
            )
            state.tickDay()
        }
    }

    // A schedule or theme pushed from the capture phone updates the local
    // stores and this signal, so an open screen repaints without a restart.
    LaunchedEffect(configVersion) {
        state.refreshCutoff()
    }

    // Coming back from another app or settings may follow a manual clock,
    // time-zone change or a new day cut-off while the app was backgrounded.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        state.refreshCutoff()
        state.tickDay()
        state.refreshEmailWatch()
    }

    // System time and time-zone changes are protected broadcasts. The receiver
    // exists only while the screen is composed: registered at runtime,
    // unregistered on dispose, with no manifest entry and no permission.
    DisposableEffect(state.context) {
        val timeReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    receiverContext: Context?,
                    intent: Intent?,
                ) {
                    state.tickDay()
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
        ContextCompat.registerReceiver(
            state.context,
            timeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            state.context.unregisterReceiver(timeReceiver)
        }
    }
}

/** Remembers and returns the history screen's state holder. */
@Composable
internal fun rememberHistoryScreenState(
    context: Context,
    db: CapturesDb,
    cutoffStore: DayCutoffStore,
): HistoryScreenState =
    remember {
        HistoryScreenState(context, db, cutoffStore)
    }
