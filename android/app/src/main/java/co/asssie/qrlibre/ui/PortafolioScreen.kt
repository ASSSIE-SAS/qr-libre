package co.asssie.qrlibre.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.gmf.GmfRules
import co.asssie.qrlibre.domain.gmf.RadarAccount
import co.asssie.qrlibre.domain.gmf.RadarDebit
import co.asssie.qrlibre.domain.gmf.RadarSummary
import co.asssie.qrlibre.domain.gmf.monthWindow
import co.asssie.qrlibre.domain.gmf.summarize
import co.asssie.qrlibre.email.EmailWatchSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

private data class PortafolioState(
    val accounts: List<RadarAccount>,
    val summary: RadarSummary?,
    val debits: List<RadarDebit>,
    val monthCredits: TodayVerifiedTotals?,
    val creditsByAccount: Map<String, TodayVerifiedTotals>,
)

/** Last loaded snapshot so a returning tab paints data on its first frame. */
private object PortafolioCache {
    var state: PortafolioState? = null
}

/**
 * Portfolio root: the month's estimated 4x1000 in the hero card and one card
 * per detected account. Tapping an account selects it for the detail screen.
 */
@Composable
internal fun PortafolioScreen(
    role: DeviceRole,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    rise: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
    riseActive: Boolean = false,
    onSelectTab: (RootTab) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val permissionMissing = LocalPermissionMissing.current
    val store = remember(context) { RadarStore(context) }
    val captureVersion by CaptureEvents.version.collectAsStateWithLifecycle()
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()

    var state by remember { mutableStateOf(PortafolioCache.state) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(role, captureVersion, configVersion) {
        state =
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val speakerRole = role == DeviceRole.SPEAKER
                val window = monthWindow(now)
                val monthRange = LocalDayRange(window.startMs, window.endExclusiveMs)
                if (speakerRole) {
                    // Accounts, outflows and the 4x1000 live on the capturing
                    // phone; the speaker only shows the synced month received.
                    val monthCredits =
                        runCatching {
                            historyWindowTotals(
                                role,
                                emptyList(),
                                SpeakerTotalStore(context).entries(now),
                                monthRange,
                            )
                        }.getOrNull()
                    PortafolioState(
                        accounts = emptyList(),
                        summary = null,
                        debits = emptyList(),
                        monthCredits = monthCredits,
                        creditsByAccount = emptyMap(),
                    ).also { PortafolioCache.state = it }
                } else {
                    // Existing installs keep credits from before accounts were listed;
                    // backfill from the saved history and email observations first.
                    val capturesDb = CapturesDb.get(context)
                    val recentCaptures = capturesDb.recentCaptures()
                    store.ensureAccountsFromCaptures(recentCaptures)
                    store.backfillDebitsFromCaptures(recentCaptures)
                    store.ensureAccountsFromObservations(EmailObservationsDb.get(context).recent())
                    store.keepOnlyLatestMarked()
                    val accounts = store.accounts()
                    val monthCaptures = capturesDb.capturesBetween(monthRange.startMs, monthRange.endMs)
                    val monthCredits =
                        runCatching {
                            historyWindowTotals(role, monthCaptures, emptyList(), monthRange)
                        }.getOrNull()
                    val creditsByAccount =
                        runCatching {
                            monthCreditsByAccount(monthCaptures)
                        }.getOrDefault(emptyMap())
                    val debits = store.debitsBetween(window.startMs, window.endExclusiveMs)
                    val year = Instant.ofEpochMilli(now).atZone(ZoneId.of("America/Bogota")).year
                    val rule = GmfRules.forYear(year)
                    val summary = rule?.let { summarize(accounts, debits, now, it) }
                    PortafolioState(
                        accounts = accounts,
                        summary = summary,
                        debits = debits,
                        monthCredits = monthCredits,
                        creditsByAccount = creditsByAccount,
                    ).also { PortafolioCache.state = it }
                }
            }
    }

    val loaded = state ?: return
    val riseModifier =
        if (riseActive) {
            Modifier.graphicsLayer { translationY = rise.value }
        } else {
            Modifier
        }
    val speakerRole = role == DeviceRole.SPEAKER
    val selectedKey = if (speakerRole) null else selected
    val selectedAccount =
        selectedKey?.let { key ->
            loaded.accounts.firstOrNull { it.entityKey == key }
        }
    if (selectedAccount != null) {
        val usage =
            loaded.summary?.usages?.firstOrNull {
                it.entityKey == selectedAccount.entityKey
            }
        PortafolioDetail(
            account = selectedAccount,
            usage = usage,
            credits =
                loaded.creditsByAccount[selectedAccount.entityKey]
                    ?: TodayVerifiedTotals(0L, 0L),
            debits = loaded.debits,
            store = store,
            hideBalance = hideBalance,
            onToggleHideBalance = onToggleHideBalance,
            onBack = { selected = null },
        )
        return
    }
    val navigationBottom =
        WindowInsets.navigationBars
            .asPaddingValues()
            .calculateBottomPadding()
    val listState = rememberLazyListState()
    val emailEnabled = EmailWatchSetting.isEnabled(context)
    val hasToken = DeviceTokenStore(context).hasToken()
    val showCoverageNote = showsEmailCoverageNote(BuildConfig.LITE, emailEnabled, hasToken)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 0.dp,
                bottom = FloatingBarClearance + navigationBottom,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            HistoryTitleRow(
                tab = HistoryTab.TODAY,
                hasList = false,
                onOpenSettings = onOpenSettings,
                onClearRequested = {},
            )
        }
        item(key = "hero") {
            // Tabs fused on top of the card, Lemon style: the pills are tall
            // and the card, drawn on top, rounds its corner over the inactive
            // half while merging with the active one.
            Box(modifier = Modifier.fillMaxWidth()) {
                if (!permissionMissing) {
                    InicioPortafolioTabRow(
                        selected = RootTab.PORTAFOLIO,
                        onSelect = onSelectTab,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = if (permissionMissing) 0.dp else TabsCardOverlap),
                ) {
                    PortafolioHero(
                        credits = loaded.monthCredits,
                        hideBalance = hideBalance,
                        onToggleHideBalance = onToggleHideBalance,
                    )
                }
            }
        }
        if (BuildConfig.LITE && !speakerRole) {
            item(key = "lite-note") {
                Text(
                    text = stringResource(R.string.portfolio_lite_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = QrLibreColors.Muted,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .then(riseModifier),
                )
            }
        }
        if (showCoverageNote && !speakerRole) {
            item(key = "coverage-note") {
                Text(
                    text = stringResource(R.string.portfolio_coverage_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = QrLibreColors.Muted,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .then(riseModifier),
                )
            }
        }
        if (speakerRole) {
            item(key = "speaker-note") {
                Box(modifier = riseModifier) {
                    SpeakerPortfolioNote()
                }
            }
        } else if (loaded.accounts.isEmpty()) {
            item(key = "empty") {
                Box(modifier = riseModifier) {
                    EmptyCard(stringResource(R.string.portfolio_empty))
                }
            }
        } else {
            // Lemon-style asset grid: two account cards per row.
            items(loaded.accounts.chunked(2), key = { it.first().entityKey }) { pair ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(riseModifier),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { account ->
                        val usage =
                            loaded.summary?.usages?.firstOrNull {
                                it.entityKey == account.entityKey
                            }
                        PortafolioAccountCard(
                            account = account,
                            usage = usage,
                            credits =
                                loaded.creditsByAccount[account.entityKey]
                                    ?: TodayVerifiedTotals(0L, 0L),
                            hideBalance = hideBalance,
                            isSelected = selected == account.entityKey,
                            onSelect = { selected = account.entityKey },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
