package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

@Composable
internal fun SpeakerPortfolioNote() {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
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
internal fun PortafolioHero(
    credits: TodayVerifiedTotals?,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
) {
    // Lemon-style card: the month's incoming total sits in ink on a white
    // card; the count and the explanation live in the info tooltip.
    val title = stringResource(R.string.portfolio_hero_title)
    val eyeLabel =
        stringResource(
            if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(
                    RoundedCornerShape(
                        topStart = 28.dp,
                        topEnd = 0.dp,
                        bottomStart = 24.dp,
                        bottomEnd = 24.dp,
                    ),
                ).background(MaterialTheme.colorScheme.surface)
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
internal fun receivedCountText(credits: TodayVerifiedTotals): String {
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
