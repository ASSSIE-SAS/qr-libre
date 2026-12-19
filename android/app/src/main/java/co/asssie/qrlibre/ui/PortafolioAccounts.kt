package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.gmf.AccountUsage
import co.asssie.qrlibre.domain.gmf.RadarAccount
import co.asssie.qrlibre.domain.gmf.RadarDebit

@Composable
internal fun PortafolioAccountCard(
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
        modifier =
            modifier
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
            style =
                MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(8.dp))
        Text(
            text =
                when {
                    usage == null -> stringResource(R.string.portfolio_hero_no_rule)
                    usage.configured ->
                        stringResource(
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

@Composable
internal fun MovementRow(
    debit: RadarDebit,
    hideBalance: Boolean,
) {
    val sourceLabel =
        if (debit.source == "email") {
            stringResource(R.string.portfolio_source_email)
        } else {
            stringResource(R.string.portfolio_source_app)
        }
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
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
