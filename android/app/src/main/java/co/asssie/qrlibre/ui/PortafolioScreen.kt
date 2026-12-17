package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    onSelectTab: (RootTab) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context) { RadarStore(context) }
    val captureVersion by CaptureEvents.version.collectAsStateWithLifecycle()
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()

    var state by remember { mutableStateOf(PortafolioCache.state) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var showHow by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(role, captureVersion, configVersion) {
        state = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            // Existing installs keep credits from before accounts were listed;
            // backfill from the saved history and email observations first.
            val capturesDb = CapturesDb.get(context)
            store.ensureAccountsFromCaptures(capturesDb.recentCaptures())
            store.ensureAccountsFromObservations(EmailObservationsDb.get(context).recent())
            val accounts = store.accounts()
            val window = monthWindow(now)
            val monthRange = LocalDayRange(window.startMs, window.endExclusiveMs)
            val monthCredits = runCatching {
                if (role == DeviceRole.SPEAKER) {
                    historyWindowTotals(
                        role,
                        emptyList(),
                        SpeakerTotalStore(context).entries(now),
                        monthRange,
                    )
                } else {
                    historyWindowTotals(
                        role,
                        capturesDb.capturesBetween(monthRange.startMs, monthRange.endMs),
                        emptyList(),
                        monthRange,
                    )
                }
            }.getOrNull()
            val debits = store.debitsBetween(window.startMs, window.endExclusiveMs)
            val year = Instant.ofEpochMilli(now).atZone(ZoneId.of("America/Bogota")).year
            val rule = GmfRules.forYear(year)
            val summary = rule?.let { summarize(accounts, debits, now, it) }
            PortafolioState(
                accounts = accounts,
                summary = summary,
                debits = debits,
                monthCredits = monthCredits,
            ).also { PortafolioCache.state = it }
        }
    }

    val loaded = state ?: return
    val selectedKey = selected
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
            debits = loaded.debits,
            store = store,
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
                        showHow = showHow,
                        onToggleHow = { showHow = !showHow },
                    )
                }
            }
        }
        if (BuildConfig.LITE) {
            item(key = "lite-note") {
                Text(
                    text = stringResource(R.string.portfolio_lite_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = QrLibreColors.Muted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
            }
        }
        if (showCoverageNote) {
            item(key = "coverage-note") {
                Text(
                    text = stringResource(R.string.portfolio_coverage_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = QrLibreColors.Muted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
            }
        }
        if (loaded.accounts.isEmpty()) {
            item(key = "empty") {
                Box {
                    EmptyCard(stringResource(R.string.portfolio_empty))
                }
            }
        } else {
            // Lemon-style asset grid: two account cards per row.
            items(loaded.accounts.chunked(2), key = { it.first().entityKey }) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { account ->
                        val usage = loaded.summary?.usages?.firstOrNull {
                            it.entityKey == account.entityKey
                        }
                        PortafolioAccountCard(
                            account = account,
                            usage = usage,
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
        item(key = "estimate-note") {
            Text(
                text = stringResource(R.string.portfolio_estimated_note),
                style = MaterialTheme.typography.bodySmall,
                color = QrLibreColors.Muted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun PortafolioDetail(
    account: RadarAccount,
    usage: AccountUsage?,
    debits: List<RadarDebit>,
    store: RadarStore,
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 0.dp,
            bottom = FloatingBarClearance + navigationBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "top-bar") {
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
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        item(key = "summary") {
            FlatCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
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
                                text = formatCop(spent),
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
                                    text = formatCop(activeUsage.gmfMinor),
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
                                            formatCop(activeUsage.remainingMinor ?: 0L),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    CupoStatus.EXHAUSTED -> Text(
                                        text = stringResource(R.string.portfolio_exhausted_short),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    CupoStatus.NO_EXEMPTION -> Text(
                                        text = stringResource(R.string.portfolio_no_exemption),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        }
        item(key = "product-config") {
            FlatCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.portfolio_product_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(productOptions, key = { it.name }) { product ->
                            FilterChip(
                                selected = account.product == product,
                                onClick = {
                                    if (account.product != product) {
                                        saveConfig(product, account.marked)
                                    }
                                },
                                label = { Text(stringResource(productLabel(product))) },
                            )
                        }
                    }
                    if (showsMarkedQuestion(account.entityKey)) {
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
                    }
                }
            }
        }
        item(key = "movements-title") {
            Text(
                text = stringResource(R.string.portfolio_detail_movements),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (movements.isEmpty()) {
            item(key = "movements-empty") {
                EmptyCard(stringResource(R.string.portfolio_detail_empty))
            }
        } else {
            items(movements) { debit ->
                MovementRow(debit)
            }
        }
    }
}

@Composable
private fun MovementRow(debit: RadarDebit) {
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
                )
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                )
            }
            Text(
                text = formatCop(debit.amountMinor),
                style = MaterialTheme.typography.titleMedium,
                color = QrLibreColors.Text,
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
    showHow: Boolean,
    onToggleHow: () -> Unit,
) {
    // Lemon-style card: the month's incoming total sits in ink on a white
    // card and the explanation hides behind the info glyph.
    val howLabel = stringResource(R.string.portfolio_action_como)
    val count = credits?.count
    val countText = when {
        count == null -> null
        count == 0L -> stringResource(R.string.hero_today_zero)
        else -> pluralStringResource(
            R.plurals.hero_today_payments,
            count.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
            count,
        )
    }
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.portfolio_hero_title),
                style = MaterialTheme.typography.titleSmall,
                color = QrLibreColors.Muted,
            )
            Spacer(Modifier.width(2.dp))
            IconButton(
                onClick = onToggleHow,
                modifier = Modifier
                    .size(36.dp)
                    .semantics { contentDescription = howLabel },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    tint = QrLibreColors.Muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = credits?.let { formatCop(it.totalMinor) } ?: "—",
            style = MaterialTheme.typography.displayMedium,
            color = QrLibreColors.Text,
        )
        countText?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = QrLibreColors.Muted,
            )
        }
        if (showHow) {
            Text(
                text = stringResource(R.string.portfolio_received_how_body),
                style = MaterialTheme.typography.bodySmall,
                color = QrLibreColors.Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun PortafolioAccountCard(
    account: RadarAccount,
    usage: AccountUsage?,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Lemon-style asset tile for the two-column grid.
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onSelect)
            .semantics { selected = isSelected }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = account.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = QrLibreColors.Muted,
                maxLines = 1,
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = QrLibreColors.Muted,
                modifier = Modifier.size(16.dp),
            )
        }
        if (usage != null) {
            Text(
                text = formatCop(usage.spentMinor),
                style = MaterialTheme.typography.titleLarge,
                color = QrLibreColors.Text,
                maxLines = 1,
            )
            if (usage.configured) {
                Text(
                    text = stringResource(
                        R.string.portfolio_account_gmf,
                        formatCop(usage.gmfMinor),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                )
            }
            when (cupoStatus(usage)) {
                CupoStatus.REMAINING -> Text(
                    text = stringResource(
                        R.string.portfolio_remaining_short,
                        formatCop(usage.remainingMinor ?: 0L),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                )
                CupoStatus.EXHAUSTED -> Text(
                    text = stringResource(R.string.portfolio_exhausted_short),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                )
                CupoStatus.NO_EXEMPTION -> Text(
                    text = stringResource(R.string.portfolio_no_exemption),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                )
                CupoStatus.NOT_CONFIGURED -> Text(
                    text = stringResource(R.string.portfolio_unconfigured_short),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.portfolio_hero_no_rule),
                style = MaterialTheme.typography.bodySmall,
                color = QrLibreColors.Muted,
            )
        }
    }
}
