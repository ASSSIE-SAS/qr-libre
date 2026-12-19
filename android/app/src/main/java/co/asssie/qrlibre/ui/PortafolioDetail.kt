package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.domain.gmf.AccountProduct
import co.asssie.qrlibre.domain.gmf.AccountUsage
import co.asssie.qrlibre.domain.gmf.RadarAccount
import co.asssie.qrlibre.domain.gmf.RadarDebit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PortafolioDetail(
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
    val navigationBottom =
        WindowInsets.navigationBars
            .asPaddingValues()
            .calculateBottomPadding()
    val backLabel = stringResource(R.string.portfolio_back)
    var configExpanded by rememberSaveable(account.entityKey) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier =
                        Modifier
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
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(start = 4.dp),
                )
                val eyeLabel =
                    stringResource(
                        if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
                    )
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier =
                        Modifier
                            .size(48.dp)
                            .semantics { contentDescription = eyeLabel },
                ) {
                    Icon(
                        painter =
                            painterResource(
                                if (hideBalance) R.drawable.ic_eye_off else R.drawable.ic_eye,
                            ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            DetailSummaryCard(
                credits = credits,
                spent = spent,
                activeUsage = activeUsage,
                usage = usage,
                hideBalance = hideBalance,
            )
            val productText =
                if (account.product == AccountProduct.DESCONOCIDO) {
                    stringResource(R.string.portfolio_unconfigured_short)
                } else {
                    stringResource(productLabel(account.product))
                }
            val configSummary =
                if (account.marked && account.product == AccountProduct.AHORRO) {
                    productText + " · " + stringResource(R.string.portfolio_marked_short)
                } else {
                    productText
                }
            FlatCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier =
                            Modifier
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
                            modifier =
                                Modifier
                                    .size(18.dp)
                                    .rotate(if (configExpanded) 90f else 0f),
                        )
                    }
                    AnimatedVisibility(visible = configExpanded) {
                        Column(
                            modifier =
                                Modifier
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
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            contentPadding =
                PaddingValues(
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

private fun productLabel(product: AccountProduct): Int =
    when (product) {
        AccountProduct.AHORRO -> R.string.portfolio_product_ahorro
        AccountProduct.CORRIENTE -> R.string.portfolio_product_corriente
        AccountProduct.BAJO_MONTO -> R.string.portfolio_product_bajo_monto
        AccountProduct.DESCONOCIDO -> R.string.portfolio_unconfigured
    }

private val productOptions =
    listOf(
        AccountProduct.AHORRO,
        AccountProduct.CORRIENTE,
        AccountProduct.BAJO_MONTO,
    )
