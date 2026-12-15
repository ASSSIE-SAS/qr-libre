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
 * Half-open business-day window that starts at [startHour]:00 local time.
 *
 * Before that hour the previous calendar day's business window is still open,
 * so a shop that works past midnight keeps one continuous day. The default
 * [startHour] of 0 preserves the calendar day.
 */
fun localDayRange(
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    startHour: Int = 0,
): LocalDayRange {
    val hour = normalizeDayStartHour(startHour)
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val todayBoundary = now.toLocalDate().atTime(hour, 0).atZone(zone)
    val start = if (now.isBefore(todayBoundary)) todayBoundary.minusDays(1) else todayBoundary
    val end = start.toLocalDate().plusDays(1).atTime(hour, 0).atZone(zone)
    return LocalDayRange(
        startMs = start.toInstant().toEpochMilli(),
        endMs = end.toInstant().toEpochMilli(),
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
 * Milliseconds until the next [startHour]:00 cut-off. Always at least one so a
 * timer never spins on the boundary.
 */
fun millisUntilNextLocalDayStart(
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    startHour: Int = 0,
): Long =
    (localDayRange(nowMs, zone, startHour).endMs - nowMs).coerceAtLeast(1L)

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
    val day = localDayRange(nowMs, zone, hour)
    val businessDate = Instant.ofEpochMilli(day.startMs).atZone(zone).toLocalDate()
    val weekStartDate = businessDate.with(TemporalAdjusters.previousOrSame(firstDay))
    val start = weekStartDate.atTime(hour, 0).atZone(zone)
    val endDate = weekStartDate.plusWeeks(1)
    val end = endDate.atTime(hour, 0).atZone(zone)
    return LocalDayRange(
        startMs = start.toInstant().toEpochMilli(),
        endMs = end.toInstant().toEpochMilli(),
    )
}
