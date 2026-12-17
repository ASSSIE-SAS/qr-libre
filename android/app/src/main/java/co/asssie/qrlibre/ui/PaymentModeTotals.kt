package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerTotalEntry
import co.asssie.qrlibre.data.preferences.speakerWindowTotals
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Selects one ledger, never a sum of local observations and remote frames. */
internal fun historyWindowTotals(
    role: DeviceRole,
    captures: List<Capture>,
    speakerEntries: List<SpeakerTotalEntry>,
    range: LocalDayRange,
): TodayVerifiedTotals = if (role == DeviceRole.SPEAKER) {
    val totals = speakerWindowTotals(speakerEntries, range)
    TodayVerifiedTotals(totals.totalMinor, totals.count)
} else {
    val inside = captures.filter { it.epochMs >= range.startMs && it.epochMs < range.endMs }
    todayVerifiedTotals(inside, { classifyNotice(it.packageName, it.title, it.body) }) {
        parsePaymentNotice(it.packageName, it.title, it.body)?.amountMinor
    }
}

/** Recovery is offered, never applied automatically to an existing role. */
internal fun showsSinglePhoneRecovery(role: DeviceRole, peerName: String?): Boolean =
    role == DeviceRole.SPEAKER && peerName.isNullOrBlank()

/** Shows both dates so an overnight shift cannot look like an inverted range. */
internal fun formatTotalPeriod(range: LocalDayRange, zone: ZoneId = ZoneId.systemDefault()): String {
    val format = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT).withZone(zone)
    return "${format.format(Instant.ofEpochMilli(range.startMs))} → ${format.format(Instant.ofEpochMilli(range.endMs))}"
}
