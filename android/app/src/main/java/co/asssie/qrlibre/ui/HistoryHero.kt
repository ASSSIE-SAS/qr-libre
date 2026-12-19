package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.pairing.SpeakerConnection

/**
 * The speaker's hero: this phone sounds, it never captures. It shows the link
 * state and the totals built from the verified amounts it received locally.
 */
@Composable
internal fun SpeakerHero(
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
    detailsExpanded: Boolean = false,
    onOpenDetails: () -> Unit = {},
) {
    val connected = connection == SpeakerConnection.CONNECTED
    val statusText =
        when (connection) {
            SpeakerConnection.CONNECTED ->
                peerName?.takeIf { it.isNotBlank() }?.let { name ->
                    stringResource(R.string.hero_speaker_linked, name)
                } ?: stringResource(R.string.pairing_speaker_link_connected)

            SpeakerConnection.CONNECTING,
            SpeakerConnection.DISCONNECTED,
            SpeakerConnection.IDLE,
            ->
                peerName?.takeIf { it.isNotBlank() }?.let { name ->
                    stringResource(R.string.hero_speaker_searching_peer, name)
                } ?: if (connection == SpeakerConnection.IDLE) {
                    stringResource(R.string.hero_speaker_unpaired)
                } else {
                    stringResource(R.string.hero_speaker_searching)
                }
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(
                    RoundedCornerShape(
                        topStart = 0.dp,
                        topEnd = 28.dp,
                        bottomStart = 24.dp,
                        bottomEnd = 24.dp,
                    ),
                ).background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        topTabs?.invoke()
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SpeakerStatusChip(connected = connected, text = statusText)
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
                val toggleLabel =
                    stringResource(
                        if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
                    )
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier =
                        Modifier
                            .size(48.dp)
                            .semantics {
                                contentDescription = toggleLabel
                            },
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
                text = todayTotal?.let { heroAmountText(it, hideBalance) } ?: "—",
                style =
                    MaterialTheme.typography.displayMedium.copy(
                        fontSize = 44.sp,
                        lineHeight = 48.sp,
                        letterSpacing = (-1.5).sp,
                    ),
                color = QrLibreColors.Text,
                maxLines = 1,
            )
            DetailsLink(onClick = onOpenDetails, expanded = detailsExpanded)
        }
    }
}

@Composable
internal fun SpeakerStatusChip(
    connected: Boolean,
    text: String,
) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(if (connected) QrLibreColors.LimeSoft else QrLibreColors.Elevated)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (connected) QrLibreColors.Green else QrLibreColors.Muted),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color =
                if (connected) {
                    QrLibreColors.OnLimeSoft
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Composable
internal fun DetailsLink(
    onClick: () -> Unit,
    expanded: Boolean = false,
) {
    // No ripple: tapping only toggles the inline details, a gray press
    // highlight over the card read as a glitch.
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(R.string.home_details_action),
            style = MaterialTheme.typography.labelLarge,
            color = QrLibreColors.Muted,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = QrLibreColors.Muted,
            modifier =
                Modifier
                    .size(16.dp)
                    .rotate(if (expanded) 90f else 0f),
        )
    }
}
