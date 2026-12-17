package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerTotalEntry
import co.asssie.qrlibre.data.preferences.speakerWindowTotals
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import java.time.Instant
import java.time.LocalTime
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

/**
 * How many mirror rows a loading skeleton paints. A skeleton holds the room
 * its loaded list will take, so six rows read as "the list is coming" while a
 * bare spinner reads as "the app is thinking".
 */
internal fun skeletonRowCount(@Suppress("UNUSED_PARAMETER") tab: HistoryTab): Int = 6

/**
 * A known-zero week stays quiet: "$ 0" plus the empty-day line already say
 * it, and a third "Esta semana: $ 0 · en 0 pagos" is noise. An unknown week
 * (still counting) and a non-zero week both earn their line.
 */
internal fun showsWeekSummary(weekCount: Long?): Boolean =
    weekCount == null || weekCount > 0

/**
 * The count line under the hero. With the balance hidden on a known-zero day
 * it disappears entirely: a masked total over "0 pagos" leaks exactly what
 * the owner chose to hide, and the zero phrase would contradict the mask.
 */
internal fun showsTodayCount(quantity: Int?, hideBalance: Boolean): Boolean =
    !(hideBalance && quantity == 0)

/**
 * During CONNECTING the stored totals still exist and the listener only gates
 * capturing NEW notices: the hero (and its eye) stays up with a connecting
 * status line, so the first tap after a cold open never lands on a blank
 * screen. Only a failed grace swaps the hero for the recovery card.
 */
internal fun showsHeroWhileConnecting(graceExpired: Boolean): Boolean = !graceExpired

/** Date-only label, used for windows where clocks would read as noise. */
internal fun formatLocalDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("d/MM", Locale.ROOT).withZone(zone)
        .format(Instant.ofEpochMilli(epochMs))

/** A 00:00→00:00 window is a full calendar day; show "all day", not clocks. */
internal fun isFullLocalDay(range: LocalDayRange, zone: ZoneId): Boolean {
    val start = Instant.ofEpochMilli(range.startMs).atZone(zone)
    val end = Instant.ofEpochMilli(range.endMs).atZone(zone)
    return start.toLocalTime() == LocalTime.MIDNIGHT &&
        end.toLocalTime() == LocalTime.MIDNIGHT &&
        end.toLocalDate() == start.toLocalDate().plusDays(1)
}

/** Shows both dates so an overnight shift cannot look like an inverted range. */
internal fun formatTotalPeriod(range: LocalDayRange, zone: ZoneId = ZoneId.systemDefault()): String {
    val start = Instant.ofEpochMilli(range.startMs).atZone(zone)
    val end = Instant.ofEpochMilli(range.endMs).atZone(zone)
    // Years appear only when a window crosses one; merchants read day/month.
    val dayPattern = if (start.year != end.year) "dd/MM/yyyy" else "d/MM"
    val day = DateTimeFormatter.ofPattern(dayPattern, Locale.ROOT)
    val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    return when {
        // Midnight-to-midnight windows drop the redundant 00:00 clocks.
        start.toLocalTime() == LocalTime.MIDNIGHT && end.toLocalTime() == LocalTime.MIDNIGHT ->
            "${day.format(start)} → ${day.format(end)}"
        start.toLocalDate() == end.toLocalDate() ->
            "${day.format(start)}, ${time.format(start)} → ${time.format(end)}"
        else ->
            "${day.format(start)} ${time.format(start)} → ${day.format(end)} ${time.format(end)}"
    }
}
