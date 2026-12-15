package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.preferences.decodeDayEndHour
import co.asssie.qrlibre.data.preferences.decodeDayStartHour
import co.asssie.qrlibre.data.preferences.encodeDayEndHour
import co.asssie.qrlibre.data.preferences.encodeDayStartHour
import co.asssie.qrlibre.domain.localDayRange
import co.asssie.qrlibre.domain.localWeekRange
import co.asssie.qrlibre.domain.millisUntilNextLocalDayStart
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayCutoffTest {

    private val bogota = ZoneId.of("America/Bogota")

    private fun at(local: String, zone: ZoneId = bogota): Long =
        LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private fun hours(count: Long): Long = Duration.ofHours(count).toMillis()

    @Test
    fun dayStartsAtConfiguredHourAndRollsOverAtIt() {
        val midday = at("2026-11-28T12:00:00")

        val range = localDayRange(midday, bogota, startHour = 20)

        assertEquals(at("2026-11-27T20:00:00"), range.startMs)
        assertEquals(at("2026-11-28T20:00:00"), range.endMs)

        val evening = localDayRange(at("2026-11-28T21:00:00"), bogota, startHour = 20)
        assertEquals(at("2026-11-28T20:00:00"), evening.startMs)
        assertEquals(at("2026-11-29T20:00:00"), evening.endMs)

        val boundary = localDayRange(at("2026-11-28T20:00:00"), bogota, startHour = 20)
        assertEquals("the exact cutoff belongs to the new day", evening.startMs, boundary.startMs)
    }

    @Test
    fun midnightRemainsTheDefault() {
        val midday = at("2026-11-28T12:00:00")

        assertEquals(
            localDayRange(midday, bogota),
            localDayRange(midday, bogota, startHour = 0),
        )
    }

    @Test
    fun anInvalidCutoffFallsBackToMidnight() {
        val midday = at("2026-11-28T12:00:00")

        assertEquals(
            localDayRange(midday, bogota, startHour = 0),
            localDayRange(midday, bogota, startHour = 24),
        )
        assertEquals(
            localDayRange(midday, bogota, startHour = 0),
            localDayRange(midday, bogota, startHour = -3),
        )
    }

    @Test
    fun delayToTheNextCutoffIsPositiveAndMatchesTheRange() {
        val beforeCutoff = at("2026-11-28T19:59:59.999")
        val afterCutoff = at("2026-11-28T23:00:00")

        assertEquals(
            1L,
            millisUntilNextLocalDayStart(beforeCutoff, bogota, startHour = 20),
        )
        assertEquals(
            hours(21),
            millisUntilNextLocalDayStart(afterCutoff, bogota, startHour = 20),
        )
        assertTrue(millisUntilNextLocalDayStart(afterCutoff, bogota, startHour = 20) > 0)
    }

    @Test
    fun weekRunsFromMondayAtTheConfiguredCutoff() {
        val wednesday = at("2026-12-16T10:00:00")

        val range = localWeekRange(wednesday, bogota, startHour = 20)

        assertEquals(at("2026-12-14T20:00:00"), range.startMs)
        assertEquals(at("2026-12-21T20:00:00"), range.endMs)

        val earlyMonday = localWeekRange(at("2026-12-14T03:00:00"), bogota, startHour = 20)
        assertEquals(at("2026-12-07T20:00:00"), earlyMonday.startMs)
        assertEquals(at("2026-12-14T20:00:00"), earlyMonday.endMs)

        val sundayNight = localWeekRange(at("2026-12-20T23:00:00"), bogota, startHour = 20)
        assertEquals(range.startMs, sundayNight.startMs)
    }

    @Test
    fun weekDefaultsToMondayMidnight() {
        val wednesday = at("2026-12-16T10:00:00")

        val range = localWeekRange(wednesday, bogota)

        assertEquals(at("2026-12-14T00:00:00"), range.startMs)
        assertEquals(at("2026-12-21T00:00:00"), range.endMs)
    }

    @Test
    fun anOvernightScheduleEndsAfterMidnight() {
        val evening = localDayRange(
            at("2026-12-15T21:00:00"),
            bogota,
            startHour = 20,
            endHour = 4,
        )

        assertEquals(at("2026-12-15T20:00:00"), evening.startMs)
        assertEquals(at("2026-12-16T04:00:00"), evening.endMs)

        assertEquals(
            evening,
            localDayRange(at("2026-12-16T02:00:00"), bogota, startHour = 20, endHour = 4),
        )
        assertEquals(
            "between end and next start the last business day is still current",
            evening,
            localDayRange(at("2026-12-16T10:00:00"), bogota, startHour = 20, endHour = 4),
        )
        val next = localDayRange(at("2026-12-16T20:00:00"), bogota, startHour = 20, endHour = 4)
        assertEquals(at("2026-12-16T20:00:00"), next.startMs)
        assertEquals(at("2026-12-17T04:00:00"), next.endMs)
    }

    @Test
    fun aDaytimeScheduleEndsOnTheSameCalendarDay() {
        val morning = localDayRange(at("2026-12-16T09:00:00"), bogota, startHour = 8, endHour = 18)
        assertEquals(at("2026-12-16T08:00:00"), morning.startMs)
        assertEquals(at("2026-12-16T18:00:00"), morning.endMs)

        assertEquals(
            "after closing, today's range is still shown until the next start",
            morning,
            localDayRange(at("2026-12-16T19:00:00"), bogota, startHour = 8, endHour = 18),
        )
        val early = localDayRange(at("2026-12-16T07:00:00"), bogota, startHour = 8, endHour = 18)
        assertEquals(at("2026-12-15T08:00:00"), early.startMs)
        assertEquals(at("2026-12-15T18:00:00"), early.endMs)
    }

    @Test
    fun endEqualToStartKeepsAFullDay() {
        val midday = at("2026-11-28T12:00:00")

        assertEquals(
            localDayRange(midday, bogota, startHour = 20),
            localDayRange(midday, bogota, startHour = 20, endHour = 20),
        )
    }

    @Test
    fun theDayRollsAtTheNextStartNotAtTheEnd() {
        assertEquals(
            hours(17),
            millisUntilNextLocalDayStart(at("2026-12-16T03:00:00"), bogota, startHour = 20),
        )
    }

    @Test
    fun cutoffCodecRoundTripsAndRejectsOutOfRangeValues() {
        assertEquals(20, decodeDayStartHour(encodeDayStartHour(20)))
        assertEquals(0, decodeDayStartHour(encodeDayStartHour(0)))
        assertEquals("0", encodeDayStartHour(25))
        assertEquals(0, decodeDayStartHour(null))
        assertEquals(0, decodeDayStartHour("nope"))
        assertEquals(0, decodeDayStartHour("24"))
    }

    @Test
    fun endHourCodecFallsBackToTheStartHour() {
        assertEquals(4, decodeDayEndHour(encodeDayEndHour(4), fallbackStart = 20))
        assertEquals(20, decodeDayEndHour(null, fallbackStart = 20))
        assertEquals(20, decodeDayEndHour("nope", fallbackStart = 20))
        assertEquals(20, decodeDayEndHour("24", fallbackStart = 20))
        assertEquals("0", encodeDayEndHour(25))
    }
}
