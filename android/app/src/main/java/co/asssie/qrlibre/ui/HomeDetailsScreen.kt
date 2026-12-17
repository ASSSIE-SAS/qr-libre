package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.domain.LocalDayRange

/**
 * Everything the home hero used to print under the figure: the day's count,
 * the week line, the announcement status and the "how the balance is
 * calculated" explanation, moved to its own screen so the hero stays a single
 * answer like the reference wallet.
 */
@Composable
internal fun HomeDetailsScreen(
    role: DeviceRole,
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
    emailOnly: Boolean,
    emailWatch: Boolean,
    dayRange: LocalDayRange?,
    weekRange: LocalDayRange?,
    latestEpochMs: Long?,
    onBack: () -> Unit,
) {
    val totalText = todayTotal?.let { heroAmountText(it, hideBalance) } ?: "—"
    val quantity = todayCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
    val paymentsText = when {
        hideBalance && quantity != null ->
            pluralStringResource(R.plurals.hero_today_payments_spoken_hidden, quantity)
        quantity == 0 -> stringResource(R.string.hero_today_zero)
        quantity != null -> pluralStringResource(R.plurals.hero_today_payments, quantity, todayCount)
        else -> stringResource(R.string.hero_today_pending)
    }
    val appsText = pluralStringResource(R.plurals.hero_apps_count, selectedApps, selectedApps)
    val statusText = when (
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
    val statusLine = if (emailOnly) {
        statusText
    } else {
        stringResource(R.string.hero_status_line, statusText, appsText)
    }
    val weekAmount = weekTotal?.let { heroAmountText(it, hideBalance) } ?: "—"
    val weekQuantity = weekCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
    val weekPaymentsText = if (weekQuantity != null) {
        pluralStringResource(R.plurals.hero_today_payments, weekQuantity, weekCount)
    } else {
        stringResource(R.string.hero_today_pending)
    }
    val weekText = stringResource(R.string.hero_week_summary, weekAmount, weekPaymentsText)
    val freshnessLabel = when (val fresh = freshness(latestEpochMs, System.currentTimeMillis())) {
        Freshness.None -> null
        Freshness.JustNow -> stringResource(R.string.history_freshness_now)
        is Freshness.Minutes -> pluralStringResource(
            R.plurals.history_freshness_minutes,
            fresh.value.toInt(),
            fresh.value,
        )
        is Freshness.Hours -> pluralStringResource(
            R.plurals.history_freshness_hours,
            fresh.value.toInt(),
            fresh.value,
        )
        is Freshness.Days -> pluralStringResource(
            R.plurals.history_freshness_days,
            fresh.value.toInt(),
            fresh.value,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.capture_detail_back))
        }

        Text(
            text = stringResource(R.string.home_details_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        FlatCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.history_label_today),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = totalText,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (showsTodayCount(quantity, hideBalance)) {
                    Text(
                        text = paymentsText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (showsWeekSummary(weekCount)) {
                    Text(
                        text = weekText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        TotalCalculationDetails(
            role = role,
            dayRange = dayRange,
            weekRange = weekRange,
            freshnessLabel = freshnessLabel,
            initiallyExpanded = true,
        )
    }
}
