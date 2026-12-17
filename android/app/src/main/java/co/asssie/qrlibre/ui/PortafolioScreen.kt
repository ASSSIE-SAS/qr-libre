package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.gmf.AccountProduct
import co.asssie.qrlibre.domain.gmf.AccountUsage
import co.asssie.qrlibre.domain.gmf.GmfRules
import co.asssie.qrlibre.domain.gmf.RadarAccount
import co.asssie.qrlibre.domain.gmf.RadarDebit
import co.asssie.qrlibre.domain.gmf.RadarSummary
import co.asssie.qrlibre.domain.gmf.monthWindow
import co.asssie.qrlibre.domain.gmf.summarize
import co.asssie.qrlibre.email.EmailWatchSetting
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

private val productOptions = listOf(
    AccountProduct.AHORRO,
    AccountProduct.CORRIENTE,
    AccountProduct.BAJO_MONTO,
)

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
    val store = remember(context) { RadarStore(context) }
    val captureVersion by CaptureEvents.version.collectAsStateWithLifecycle()
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()

    var state by remember { mutableStateOf(PortafolioCache.state) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(role, captureVersion, configVersion) {
        state = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val speakerRole = role == DeviceRole.SPEAKER
            val window = monthWindow(now)
            val monthRange = LocalDayRange(window.startMs, window.endExclusiveMs)
            if (speakerRole) {
                // Accounts, outflows and the 4x1000 live on the capturing
                // phone; the speaker only shows the synced month received.
                val monthCredits = runCatching {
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
                val monthCredits = runCatching {
                    historyWindowTotals(role, monthCaptures, emptyList(), monthRange)
                }.getOrNull()
                val creditsByAccount = runCatching {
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
    val riseModifier = if (riseActive) {
        Modifier.graphicsLayer { translationY = rise.value }
    } else {
        Modifier
    }
    val speakerRole = role == DeviceRole.SPEAKER
    val selectedKey = if (speakerRole) null else selected
    val selectedAccount = selectedKey?.let { key ->
        loaded.accounts.firstOrNull { it.entityKey == key }
    }
    if (selectedAccount != null) {
        val usage = loaded.summary?.usages?.firstOrNull {
            it.entityKey == selectedAccount.entityKey
        }
        PortafolioDetail(
            account = selectedAccount,
            usage = usage,
            credits = loaded.creditsByAccount[selectedAccount.entityKey]
                ?: TodayVerifiedTotals(0L, 0L),
            debits = loaded.debits,
            store = store,
            hideBalance = hideBalance,
            onToggleHideBalance = onToggleHideBalance,
            onBack = { selected = null },
        )
        return
    }
    val navigationBottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val listState = rememberLazyListState()
    val emailEnabled = EmailWatchSetting.isEnabled(context)
    val hasToken = DeviceTokenStore(context).hasToken()
    val showCoverageNote = showsEmailCoverageNote(BuildConfig.LITE, emailEnabled, hasToken)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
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
                InicioPortafolioTabRow(
                    selected = RootTab.PORTAFOLIO,
                    onSelect = onSelectTab,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = TabsCardOverlap),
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
                    modifier = Modifier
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
                    modifier = Modifier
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(riseModifier),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { account ->
                        val usage = loaded.summary?.usages?.firstOrNull {
                            it.entityKey == account.entityKey
                        }
                        PortafolioAccountCard(
                            account = account,
                            usage = usage,
                            credits = loaded.creditsByAccount[account.entityKey]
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

@Composable
private fun SpeakerPortfolioNote() {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(QrLibreColors.LimeSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_portfolio),
                    contentDescription = null,
                    tint = QrLibreColors.OnLimeSoft,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.portfolio_speaker_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.portfolio_speaker_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PortafolioDetail(
    account: RadarAccount,
    usage: AccountUsage?,
    credits: TodayVerifiedTotals,
    debits: List<RadarDebit>,
    store: RadarStore,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val saveConfig: (AccountProduct, Boolean) -> Unit = { product, marked ->
        scope.launch {
            withContext(Dispatchers.IO) {
                store.setAccountConfig(account.entityKey, product, marked)
            }
        }
    }
    val movements = debits.filter { it.entityKey == account.entityKey }
    val spent = spentFor(usage, movements)
    val activeUsage = usage?.takeIf { it.configured }
    val navigationBottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val backLabel = stringResource(R.string.portfolio_back)
    var configExpanded by rememberSaveable(account.entityKey) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = backLabel },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
                val eyeLabel = stringResource(
                    if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
                )
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = eyeLabel },
                ) {
                    Icon(
                        painter = painterResource(
                            if (hideBalance) R.drawable.ic_eye_off else R.drawable.ic_eye,
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            FlatCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier.height(36.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.portfolio_hero_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            InfoTooltip(
                                title = stringResource(R.string.portfolio_hero_title),
                                buttonSize = 36.dp,
                                iconSize = 18.dp,
                            ) {
                                Text(
                                    text = receivedCountText(credits),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = stringResource(R.string.portfolio_received_how_body),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = heroAmountText(credits.totalMinor, hideBalance),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier.height(36.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = stringResource(R.string.portfolio_stat_outflows),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = heroAmountText(spent, hideBalance),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.height(36.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.portfolio_gmf_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                InfoTooltip(
                                    title = stringResource(R.string.portfolio_how_title),
                                    buttonSize = 36.dp,
                                    iconSize = 18.dp,
                                ) {
                                    Text(
                                        text = stringResource(R.string.portfolio_how_body),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            if (activeUsage != null) {
                                Text(
                                    text = heroAmountText(activeUsage.gmfMinor, hideBalance),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                when (cupoStatus(activeUsage)) {
                                    CupoStatus.REMAINING -> Text(
                                        text = stringResource(
                                            R.string.portfolio_remaining_short,
                                            heroAmountText(
                                                activeUsage.remainingMinor ?: 0L,
                                                hideBalance,
                                            ),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    CupoStatus.EXHAUSTED -> Text(
                                        text = stringResource(R.string.portfolio_exhausted_short),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    CupoStatus.NO_EXEMPTION -> Text(
                                        text = stringResource(R.string.portfolio_no_exemption),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    CupoStatus.NOT_CONFIGURED -> Unit
                                }
                            } else {
                                Text(
                                    text = "—",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (usage == null || !usage.configured) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = stringResource(
                                if (usage == null) R.string.portfolio_hero_no_rule
                                else R.string.portfolio_unconfigured,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            val productText = if (account.product == AccountProduct.DESCONOCIDO) {
                stringResource(R.string.portfolio_unconfigured_short)
            } else {
                stringResource(productLabel(account.product))
            }
            val configSummary = if (account.marked && account.product == AccountProduct.AHORRO) {
                productText + " · " + stringResource(R.string.portfolio_marked_short)
            } else {
                productText
            }
            FlatCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { configExpanded = !configExpanded }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.portfolio_product_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = configSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(if (configExpanded) 90f else 0f),
                        )
                    }
                    AnimatedVisibility(visible = configExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(productOptions, key = { it.name }) { product ->
                                    FilterChip(
                                        selected = account.product == product,
                                        onClick = {
                                            if (account.product != product) {
                                                saveConfig(
                                                    product,
                                                    if (product == AccountProduct.AHORRO) {
                                                        account.marked
                                                    } else {
                                                        false
                                                    },
                                                )
                                            }
                                        },
                                        label = { Text(stringResource(productLabel(product))) },
                                    )
                                }
                            }
                            if (account.product == AccountProduct.AHORRO &&
                                showsMarkedQuestion(account.entityKey)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.portfolio_marked_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = account.marked,
                                        onCheckedChange = { checked ->
                                            saveConfig(account.product, checked)
                                        },
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.portfolio_marked_single_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.portfolio_detail_movements),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = FloatingBarClearance + navigationBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        if (movements.isEmpty()) {
            item(key = "movements-empty") {
                EmptyCard(stringResource(R.string.portfolio_detail_empty))
            }
        } else {
            items(movements) { debit ->
                MovementRow(debit, hideBalance)
            }
        }
        }
    }
}

@Composable
private fun MovementRow(debit: RadarDebit, hideBalance: Boolean) {
    val sourceLabel = if (debit.source == "email") {
        stringResource(R.string.portfolio_source_email)
    } else {
        stringResource(R.string.portfolio_source_app)
    }
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = formatMovementStamp(debit.occurredAtMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = QrLibreColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                debit.counterparty?.takeIf { it.isNotBlank() }?.let { recipient ->
                    Text(
                        text = stringResource(R.string.portfolio_movement_to, recipient),
                        style = MaterialTheme.typography.bodyMedium,
                        color = QrLibreColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = heroAmountText(debit.amountMinor, hideBalance),
                style = MaterialTheme.typography.titleMedium,
                color = QrLibreColors.Text,
                maxLines = 1,
            )
        }
    }
}

private fun productLabel(product: AccountProduct): Int = when (product) {
    AccountProduct.AHORRO -> R.string.portfolio_product_ahorro
    AccountProduct.CORRIENTE -> R.string.portfolio_product_corriente
    AccountProduct.BAJO_MONTO -> R.string.portfolio_product_bajo_monto
    AccountProduct.DESCONOCIDO -> R.string.portfolio_unconfigured
}

@Composable
private fun PortafolioHero(
    credits: TodayVerifiedTotals?,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
) {
    // Lemon-style card: the month's incoming total sits in ink on a white
    // card; the count and the explanation live in the info tooltip.
    val title = stringResource(R.string.portfolio_hero_title)
    val eyeLabel = stringResource(
        if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(
                    topStart = 28.dp,
                    topEnd = 0.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp,
                ),
            )
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = QrLibreColors.Muted,
                )
                InfoTooltip(
                    title = title,
                    buttonSize = 36.dp,
                    iconSize = 18.dp,
                ) {
                    credits?.let {
                        Text(
                            text = receivedCountText(it),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        text = stringResource(R.string.portfolio_received_how_body),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = eyeLabel },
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
            Text(
                text = credits?.let { heroAmountText(it.totalMinor, hideBalance) } ?: "—",
                style = MaterialTheme.typography.displayMedium,
                color = QrLibreColors.Text,
            )
        }
    }
}

@Composable
private fun receivedCountText(credits: TodayVerifiedTotals): String {
    val count = credits.count
    return if (count <= 0L) {
        stringResource(R.string.portfolio_received_none)
    } else {
        pluralStringResource(
            R.plurals.portfolio_received_count,
            count.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
            count,
        )
    }
}

@Composable
private fun PortafolioAccountCard(
    account: RadarAccount,
    usage: AccountUsage?,
    credits: TodayVerifiedTotals,
    hideBalance: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Lemon-style account tile: the bank name leads, the month's incoming
    // total is the figure, and the 4x1000 status closes the card.
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onSelect)
            .semantics { selected = isSelected }
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = account.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = muted,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.portfolio_received_label),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = heroAmountText(credits.totalMinor, hideBalance),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                usage == null -> stringResource(R.string.portfolio_hero_no_rule)
                usage.configured -> stringResource(
                    R.string.portfolio_account_gmf,
                    heroAmountText(usage.gmfMinor, hideBalance),
                )
                else -> stringResource(R.string.portfolio_unconfigured_short)
            },
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
