package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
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
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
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
    onSelectTab: (RootTab) -> Unit,
    onOpenSettings: () -> Unit,
    riseKey: Int = 0,
) {
    val context = LocalContext.current
    val store = remember(context) { RadarStore(context) }
    val risePx = with(LocalDensity.current) { 96.dp.toPx() }
    // Created at the offset on the key change so the first frame is already
    // raised: creating it at 0 and snapping later painted a flash at rest.
    val rise = remember(riseKey) { Animatable(if (riseKey > 0) risePx else 0f) }
    LaunchedEffect(riseKey) {
        if (riseKey > 0) {
            rise.animateTo(0f, tween(durationMillis = 220, easing = EmphasizedDecelerate))
        }
    }
    val captureVersion by CaptureEvents.version.collectAsStateWithLifecycle()
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()

    var state by remember { mutableStateOf(PortafolioCache.state) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var showHow by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(captureVersion, configVersion) {
        state = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val accounts = store.accounts()
            val window = monthWindow(now)
            val debits = store.debitsBetween(window.startMs, window.endExclusiveMs)
            val year = Instant.ofEpochMilli(now).atZone(ZoneId.of("America/Bogota")).year
            val rule = GmfRules.forYear(year)
            val summary = rule?.let { summarize(accounts, debits, now, it) }
            PortafolioState(accounts = accounts, summary = summary, debits = debits)
                .also { PortafolioCache.state = it }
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
    val names = remember(loaded.accounts) {
        loaded.accounts.associate { it.entityKey to it.displayName }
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
                        summary = loaded.summary,
                        names = names,
                        showHow = showHow,
                        onToggleHow = { showHow = !showHow },
                        rise = rise,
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
                        .padding(horizontal = 4.dp)
                        .graphicsLayer { translationY = rise.value },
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
                        .padding(horizontal = 4.dp)
                        .graphicsLayer { translationY = rise.value },
                )
            }
        }
        if (loaded.accounts.isEmpty()) {
            item(key = "empty") {
                Box(modifier = Modifier.graphicsLayer { translationY = rise.value }) {
                    EmptyCard(stringResource(R.string.portfolio_empty))
                }
            }
        } else {
            // Lemon-style asset grid: two account cards per row.
            items(loaded.accounts.chunked(2), key = { it.first().entityKey }) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { translationY = rise.value },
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
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .graphicsLayer { translationY = rise.value },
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
                modifier = Modifier.fillMaxWidth(),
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
                    style = MaterialTheme.typography.titleLarge,
                    color = QrLibreColors.Text,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        item(key = "detail-header") {
            FlatCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.portfolio_account_spent,
                            formatCop(spentFor(usage, movements)),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = QrLibreColors.Muted,
                    )
                    when {
                        usage == null -> Text(
                            text = stringResource(R.string.portfolio_hero_no_rule),
                            style = MaterialTheme.typography.bodyMedium,
                            color = QrLibreColors.Muted,
                        )
                        usage.configured -> Text(
                            text = stringResource(
                                R.string.portfolio_account_gmf,
                                formatCop(usage.gmfMinor),
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = QrLibreColors.Text,
                        )
                        else -> Text(
                            text = stringResource(R.string.portfolio_unconfigured),
                            style = MaterialTheme.typography.bodyMedium,
                            color = QrLibreColors.Muted,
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.portfolio_product_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = QrLibreColors.Muted,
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
                                color = QrLibreColors.Text,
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
        item(key = "how") {
            FlatCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.portfolio_how_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = QrLibreColors.Text,
                    )
                    Text(
                        text = stringResource(R.string.portfolio_how_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.Muted,
                    )
                }
            }
        }
        item(key = "movements-title") {
            Text(
                text = stringResource(R.string.portfolio_detail_movements),
                style = MaterialTheme.typography.titleMedium,
                color = QrLibreColors.Text,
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
    summary: RadarSummary?,
    names: Map<String, String>,
    showHow: Boolean,
    onToggleHow: () -> Unit,
    rise: Animatable<Float, AnimationVector1D>,
) {
    // Lemon-style card: the month's figure sits in ink on a white card and
    // the explanation hides behind the info glyph, like the reference wallet.
    val howLabel = stringResource(R.string.portfolio_action_como)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = rise.value }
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
            modifier = Modifier
                .fillMaxWidth(),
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
            if (summary == null) {
                Text(
                    text = stringResource(R.string.portfolio_hero_no_rule),
                    style = MaterialTheme.typography.titleMedium,
                    color = QrLibreColors.Text,
                )
            } else {
                Text(
                    text = formatCop(summary.totalGmfMinor),
                    style = MaterialTheme.typography.displayMedium,
                    color = QrLibreColors.Text,
                )
                val limiting = limitingUsage(summary.usages)
                val exhausted = summary.usages.firstOrNull {
                    cupoStatus(it) == CupoStatus.EXHAUSTED
                }
                if (limiting != null) {
                    val name = names[limiting.entityKey] ?: limiting.entityKey
                    Text(
                        text = stringResource(
                            R.string.portfolio_remaining,
                            formatCop(limiting.remainingMinor ?: 0L),
                            name,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = QrLibreColors.Muted,
                    )
                } else if (exhausted != null) {
                    val name = names[exhausted.entityKey] ?: exhausted.entityKey
                    Text(
                        text = stringResource(R.string.portfolio_exhausted, name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = QrLibreColors.Muted,
                    )
                }
            }
            if (showHow) {
                Text(
                    text = stringResource(R.string.portfolio_how_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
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
                    text = stringResource(R.string.portfolio_unconfigured),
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
