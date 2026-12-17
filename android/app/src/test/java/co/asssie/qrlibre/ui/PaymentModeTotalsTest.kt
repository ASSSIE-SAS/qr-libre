package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerTotalEntry
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.localDayRange
import co.asssie.qrlibre.domain.localWeekRange
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentModeTotalsTest {
    private val zone = ZoneId.of("America/Bogota")
    private fun at(time: String) = LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli()
    private val now = at("2026-12-16T20:00:00")
    private val day = localDayRange(now, zone, startHour = 6, endHour = 16)
    private val week = localWeekRange(now, zone, startHour = 6)

    private fun email(id: Long, time: String, amount: String) = Capture(
        id = id, packageName = "com.nequi.MobileApp", app = "Nequi", title = "Bre-B",
        body = "Te enviaron $$amount.", epochMs = at("2026-12-16T$time"),
        source = CaptureSource.EMAIL, verified = true,
    )
    private val rows = listOf(
        email(1, "09:00:00", "5.500"), email(2, "09:40:00", "1.600"),
        email(3, "19:21:00", "1.000"),
    )

    @Test
    fun screenshotPaymentsBelongToLocalDayAndFullWeekAfterReturningToCapture() {
        val original = rows.toList()
        assertEquals(TodayVerifiedTotals(0, 0), historyWindowTotals(DeviceRole.SPEAKER, rows, emptyList(), day))
        assertEquals(TodayVerifiedTotals(0, 0), historyWindowTotals(DeviceRole.SPEAKER, rows, emptyList(), week))
        assertEquals(TodayVerifiedTotals(710_000, 2), historyWindowTotals(DeviceRole.CAPTURE, rows, emptyList(), day))
        assertEquals(TodayVerifiedTotals(810_000, 3), historyWindowTotals(DeviceRole.CAPTURE, rows, emptyList(), week))
        assertEquals("switching presentation must not mutate local history", original, rows)
    }

    @Test
    fun speakerTotalsStaySeparateEvenWhenLocalEmailHasTheSameAmount() {
        val received = listOf(SpeakerTotalEntry(at("2026-12-16T09:40:00"), 160_000))
        assertEquals(TodayVerifiedTotals(160_000, 1), historyWindowTotals(DeviceRole.SPEAKER, rows, received, day))
        assertEquals(TodayVerifiedTotals(710_000, 2), historyWindowTotals(DeviceRole.CAPTURE, rows, received, day))
    }

    @Test
    fun localDayExcludesClosingTimeAndUnverifiedCredits() {
        val boundaries = listOf(
            email(4, "05:59:59.999", "100"), email(5, "06:00:00", "200"),
            email(6, "15:59:59.999", "300"), email(7, "16:00:00", "400"),
            email(8, "10:00:00", "500").copy(verified = false),
        )
        assertEquals(TodayVerifiedTotals(50_000, 2), historyWindowTotals(DeviceRole.CAPTURE, boundaries, emptyList(), day))
    }

    @Test
    fun onlyUnpairedSpeakerOffersSinglePhoneRecovery() {
        assertTrue(showsSinglePhoneRecovery(DeviceRole.SPEAKER, null))
        assertTrue(showsSinglePhoneRecovery(DeviceRole.SPEAKER, " "))
        assertTrue(showsSinglePhoneRecovery(DeviceRole.SPEAKER, ""))
        assertTrue(showsSinglePhoneRecovery(DeviceRole.SPEAKER, "\t\n"))
        assertFalse(showsSinglePhoneRecovery(DeviceRole.SPEAKER, "Counter"))
        assertFalse(showsSinglePhoneRecovery(DeviceRole.CAPTURE, null))
    }

    @Test
    fun displayedPeriodsDescribeTheExactQueriedBoundariesIncludingOvernightDates() {
        assertEquals("16/12, 06:00 → 16:00", formatTotalPeriod(day, zone))
        assertEquals("14/12 06:00 → 21/12 06:00", formatTotalPeriod(week, zone))
        val overnight = localDayRange(now, zone, 20, 4)
        assertEquals("16/12 20:00 → 17/12 04:00", formatTotalPeriod(overnight, zone))
    }

    @Test
    fun fullDayScheduleShowsAllDayInsteadOfMidnightToMidnight() {
        val full = localDayRange(now, zone, 0, 0)
        assertTrue(isFullLocalDay(full, zone))
        assertFalse(isFullLocalDay(day, zone))
        assertFalse(isFullLocalDay(localDayRange(now, zone, 20, 4), zone))
        assertEquals("16/12", formatLocalDate(full.startMs, zone))
        // Midnight-to-midnight windows drop the redundant 00:00 clocks.
        assertEquals("16/12 → 17/12", formatTotalPeriod(full, zone))
        assertEquals("14/12 → 21/12", formatTotalPeriod(localWeekRange(now, zone, 0), zone))
    }

    @Test
    fun periodsKeepMondayAndYearRolloverBoundaries() {
        val previous = localWeekRange(at("2026-12-21T05:59:59.999"), zone, startHour = 6)
        val next = localWeekRange(at("2026-12-21T06:00:00"), zone, startHour = 6)
        assertEquals("14/12 06:00 → 21/12 06:00", formatTotalPeriod(previous, zone))
        assertEquals("21/12 06:00 → 28/12 06:00", formatTotalPeriod(next, zone))
        assertEquals(previous.endMs, next.startMs)
        val overnight = localDayRange(at("2027-01-01T01:00:00"), zone, 20, 4)
        assertEquals("31/12/2026 20:00 → 01/01/2027 04:00", formatTotalPeriod(overnight, zone))
    }
}
