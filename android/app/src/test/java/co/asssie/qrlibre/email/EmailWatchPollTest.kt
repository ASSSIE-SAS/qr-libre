package co.asssie.qrlibre.email

import org.junit.Assert.assertEquals
import org.junit.Test

/** The watch polls quickly only while the counter phone is on power. */
class EmailWatchPollTest {

    @Test
    fun aPluggedPhonePollsEveryFiveSeconds() {
        assertEquals(POLL_CHARGING_MS, pollIntervalMillis(charging = true))
        assertEquals(5_000L, pollIntervalMillis(charging = true))
    }

    @Test
    fun aPhoneOnBatteryBacksOff() {
        assertEquals(POLL_BATTERY_MS, pollIntervalMillis(charging = false))
        assertEquals(15_000L, pollIntervalMillis(charging = false))
    }
}
