package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.domain.LocalDayRange
import java.time.ZoneId

/**
 * The balance in one scannable panel, shown inline below the hero when the
 * owner taps "Ver más detalles": the day's payment count, the week total and
 * its count, the announcement state, and the calculation windows. Each group
 * owns one row or section, separated by hairlines instead of loose gray text.
 */
@Composable
internal fun HomeDetailsCard(
    role: DeviceRole,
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
) {
    val quantity = todayCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
    val todayCountText = when {
        quantity == null -> stringResource(R.string.hero_today_pending)
        // A hidden zero day never prints a count that would confirm the mask.
        !showsTodayCount(quantity, hideBalance) -> heroAmountText(0L, true)
        hideBalance -> pluralStringResource(
            R.plurals.home_details_payments_hidden,
            quantity,
        )
        quantity == 0 -> stringResource(R.string.hero_today_zero)
        else -> pluralStringResource(
            R.plurals.home_details_payments_count,
            quantity,
            quantity,
        )
    }
    val appsText = pluralStringResource(R.plurals.hero_apps_count, selectedApps, selectedApps)
    val status = heroStatus(
        emailOnly = emailOnly,
        emailWatch = emailWatch,
        announcingLocally = announcingLocally,
        peerPaired = !peerName.isNullOrBlank(),
        speakerConnected = speakerLinked,
        displayBonded = displayBonded,
        displayConnected = displayLinked,
        localFallbackEnabled = localFallbackEnabled,
    )
    val statusText = when (status) {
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
    val statusDot = if (status == HeroStatus.EMAIL_WATCH_OFF) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val weekAmount = weekTotal?.let { heroAmountText(it, hideBalance) } ?: "—"
    val weekQuantity = weekCount?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt()
    val weekCountText = when {
        weekQuantity == null -> stringResource(R.string.hero_today_pending)
        hideBalance -> pluralStringResource(
            R.plurals.home_details_payments_hidden,
            weekQuantity,
        )
        else -> pluralStringResource(
            R.plurals.home_details_payments_count,
            weekQuantity,
            weekCount,
        )
    }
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
    val dayValue = dayRange?.let {
        if (isFullLocalDay(it, ZoneId.systemDefault())) {
            stringResource(R.string.home_details_day_full, formatLocalDate(it.startMs))
        } else {
            formatTotalPeriod(it)
        }
    }
    val weekValue = weekRange?.let { formatTotalPeriod(it) }
    val sourceText = stringResource(
        if (role == DeviceRole.SPEAKER) R.string.hero_total_source_speaker
        else R.string.hero_total_source_local,
    )

    FlatCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Two headline facts of the detail: the day's count (the hero
            // already carries the amount) and the week's total and count.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.history_label_today),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = todayCountText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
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
                    Text(
                        text = stringResource(R.string.home_details_this_week),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = weekAmount,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    if (showsWeekSummary(weekCount)) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = weekCountText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(statusDot, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp),
            ) {
                Text(
                    text = stringResource(R.string.hero_calculation_details),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                freshnessLabel?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = sourceText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (dayValue != null || weekValue != null) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (dayValue != null) {
                            DetailRow(
                                label = stringResource(R.string.home_details_day_label),
                                value = dayValue,
                            )
                        }
                        if (weekValue != null) {
                            DetailRow(
                                label = stringResource(R.string.home_details_week_label),
                                value = weekValue,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.hero_week_scope),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(68.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
