package co.asssie.qrlibre.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Half-open window for one local calendar day: [startMs, endMs), where
 * [endMs] is the next local midnight. Resolving the boundaries through the
 * local date keeps the window correct across month/year rollover and in zones
 * with daylight saving time (a local day can be 23, 24 or 25 hours long).
 */
data class LocalDayRange(
    val startMs: Long,
    val endMs: Long,
)

/** Accepted cut-off hours; anything else falls back to midnight. */
const val MIN_DAY_START_HOUR = 0
const val MAX_DAY_START_HOUR = 23

internal fun normalizeDayStartHour(hour: Int): Int =
    if (hour in MIN_DAY_START_HOUR..MAX_DAY_START_HOUR) hour else 0

/**
 * Half-open business-day window that starts at [startHour]:00 and ends at
 * [endHour]:00 local time.
 *
 * The business date is anchored to [startHour]: before that hour the previous
 * calendar day's window is still current. An [endHour] earlier than the start
 * crosses midnight (20:00 to 04:00), and an end equal to the start keeps a full
 * 24-hour day. The default [startHour] of 0 preserves the calendar day.
 */
fun localDayRange(
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    startHour: Int = 0,
    endHour: Int = startHour,
): LocalDayRange {
    val start = normalizeDayStartHour(startHour)
    val end = normalizeDayStartHour(endHour)
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val todayBoundary = now.toLocalDate().atTime(start, 0).atZone(zone)
    val startBoundary = if (now.isBefore(todayBoundary)) {
        todayBoundary.toLocalDate().minusDays(1).atTime(start, 0).atZone(zone)
    } else {
        todayBoundary
    }
    val startDate = startBoundary.toLocalDate()
    val endDate = if (end > start) startDate else startDate.plusDays(1)
    val endBoundary = endDate.atTime(end, 0).atZone(zone)
    return LocalDayRange(
        startMs = startBoundary.toInstant().toEpochMilli(),
        endMs = endBoundary.toInstant().toEpochMilli(),
    )
}

/**
 * Milliseconds until the next local midnight. The result is always at least
 * one, so a caller can never arm a zero or negative delay and spin.
 */
fun millisUntilNextLocalMidnight(
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long = millisUntilNextLocalDayStart(nowMs, zone, startHour = 0)

/**
 * Milliseconds until the next [startHour]:00 rollover. The day rolls at its
 * start, not at [localDayRange]'s end, so a 20:00-04:00 window keeps showing
 * the same day until the next 20:00. Always at least one.
 */
fun millisUntilNextLocalDayStart(
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    startHour: Int = 0,
): Long {
    val hour = normalizeDayStartHour(startHour)
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val todayBoundary = now.toLocalDate().atTime(hour, 0).atZone(zone)
    val next = if (now.isBefore(todayBoundary)) {
        todayBoundary
    } else {
        now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(zone)
    }
    return (next.toInstant().toEpochMilli() - nowMs).coerceAtLeast(1L)
}

/**
 * Half-open business-week window from [firstDay] (Monday by default) at
 * [startHour]:00 to the same time next week. Before the cut-off on [firstDay]
 * the previous week is still open, matching [localDayRange].
 */
fun localWeekRange(
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    startHour: Int = 0,
    firstDay: DayOfWeek = DayOfWeek.MONDAY,
): LocalDayRange {
    val hour = normalizeDayStartHour(startHour)
    val day = localDayRange(nowMs, zone, hour, hour)
    val businessDate = Instant.ofEpochMilli(day.startMs).atZone(zone).toLocalDate()
    val weekStartDate = businessDate.with(TemporalAdjusters.previousOrSame(firstDay))
    val start = weekStartDate.atTime(hour, 0).atZone(zone)
    val end = weekStartDate.plusWeeks(1).atTime(hour, 0).atZone(zone)
    return LocalDayRange(
        startMs = start.toInstant().toEpochMilli(),
        endMs = end.toInstant().toEpochMilli(),
    )
}
