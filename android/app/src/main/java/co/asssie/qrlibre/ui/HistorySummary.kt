package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.asssie.qrlibre.R

/**
 * Compact active summary shaped like the reference "money grows every day"
 * card, moved to the light theme: a white card with a hairline border, a small
 * muted uppercase label, the big daily total in near-black and two muted lines.
 * Lime is no longer the card surface; it stays for the bell badge and the
 * active-state accents elsewhere.
 */
@Composable
internal fun ActiveSummary(
    todayTotal: Long?,
    todayCount: Long?,
    weekTotal: Long?,
    weekCount: Long?,
    selectedApps: Int,
    announcingLocally: Boolean,
    peerName: String?,
    speakerLinked: Boolean,
    displayBonded: Boolean,
    displayLinked: Boolean,
    localFallbackEnabled: Boolean,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    emailOnly: Boolean = false,
    emailWatch: Boolean = false,
    connecting: Boolean = false,
    topTabs: (@Composable () -> Unit)? = null,
    onSelectTab: ((RootTab) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onOpenReceipt: (() -> Unit)? = null,
    detailsExpanded: Boolean = false,
    onOpenDetails: () -> Unit = {},
) {
    // An em dash means "not known yet": neither the total nor the count is
    // reported as a confirmed zero before the SQL read. A known total goes
    // through the presentation helpers so the visible figure and the spoken
    // one can never disagree about the mask.
    val totalText = todayTotal?.let { heroAmountText(it, hideBalance) } ?: "—"
    val quantity = todayCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
    val paymentsText = when {
        // Hidden balance: the visible line masks the counts too, so no digit
        // under the bullets can imply the masked total.
        hideBalance && quantity != null ->
            pluralStringResource(R.plurals.hero_today_payments_spoken_hidden, quantity)
        // A known-zero day reads as "nothing yet", not "$ 0 ... en 0 pagos":
        // one calm phrase instead of two zeros stacked.
        quantity == 0 -> stringResource(R.string.hero_today_zero)
        quantity != null -> pluralStringResource(R.plurals.hero_today_payments, quantity, todayCount)
        else -> stringResource(R.string.hero_today_pending)
    }
    val appsText = pluralStringResource(R.plurals.hero_apps_count, selectedApps, selectedApps)
    // Where this phone's notices go right now: out loud here, to the speaker
    // only while that link is up, or nowhere while it waits for one. While
    // the system binds the listener, that is the honest status instead.
    val statusText = when {
        connecting -> stringResource(R.string.hero_connecting)
        else -> when (
            heroStatus(
                emailOnly = emailOnly,
                emailWatch = emailWatch,
                announcingLocally = announcingLocally,
                peerPaired = !peerName.isNullOrBlank(),
                speakerConnected = speakerLinked,
                displayBonded = displayBonded,
                displayConnected = displayLinked,
                localFallbackEnabled = localFallbackEnabled,
            )
        ) {
            HeroStatus.EMAIL_WATCH_ON -> stringResource(R.string.hero_email_watch_on)
            HeroStatus.EMAIL_WATCH_OFF -> stringResource(R.string.hero_email_watch_off)
            HeroStatus.ANNOUNCING_LOCAL -> stringResource(R.string.hero_announcing_local)
            HeroStatus.SENDING_TO_SPEAKER -> stringResource(R.string.hero_sending_to_speaker)
            HeroStatus.SHOWING_ON_DISPLAY -> stringResource(R.string.hero_showing_on_display)
            HeroStatus.LISTENING -> stringResource(R.string.hero_listening)
        }
    }
    val statusLine = if (emailOnly) {
        statusText
    } else {
        stringResource(R.string.hero_status_line, statusText, appsText)
    }
    // One merged accessibility node: TalkBack reads the status, the total, the
    // payment count and the app count in a single pass instead of disconnected
    // fragments. While the balance is hidden the counts lose their digits too,
    // so no number in the merged description can imply the masked total.
    val amountDescription = todayTotal?.let { heroAmountDescription(it, hideBalance) }
        ?: stringResource(R.string.hero_amount_pending)
    val spokenPayments = if (!hideBalance) {
        paymentsText
    } else if (quantity != null) {
        pluralStringResource(R.plurals.hero_today_payments_spoken_hidden, quantity)
    } else {
        stringResource(R.string.hero_today_pending)
    }
    val spokenApps = if (hideBalance) {
        pluralStringResource(R.plurals.hero_apps_count_spoken_hidden, selectedApps)
    } else {
        appsText
    }
    val spokenSummary = if (emailOnly) {
        stringResource(
            R.string.hero_active_summary_email,
            statusText,
            amountDescription,
            spokenPayments,
        )
    } else {
        stringResource(
            R.string.hero_active_summary,
            statusText,
            amountDescription,
            spokenPayments,
            spokenApps,
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(
                    topStart = 0.dp,
                    topEnd = 28.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp,
                ),
            )
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        topTabs?.invoke()
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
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
                val toggleLabel = stringResource(
                    if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
                )
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            contentDescription = toggleLabel
                        },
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics { contentDescription = spokenSummary },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = totalText,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 44.sp,
                        lineHeight = 48.sp,
                        letterSpacing = (-1.5).sp,
                    ),
                    color = QrLibreColors.Text,
                    maxLines = 1,
                )
            }
            DetailsLink(onClick = onOpenDetails, expanded = detailsExpanded)
            onOpenReceipt?.let { openReceipt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    LemonActionButton(
                        iconRes = R.drawable.ic_qr,
                        label = stringResource(R.string.receipt_validation_title),
                        onClick = openReceipt,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DetailsLink(onClick: () -> Unit, expanded: Boolean = false) {
    // No ripple: tapping only toggles the inline details, a gray press
    // highlight over the card read as a glitch.
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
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
            modifier = Modifier
                .size(16.dp)
                .rotate(if (expanded) 90f else 0f),
        )
    }
}
