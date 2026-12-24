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

    @Test
    fun aRealOutageSlowsThePollDownButAHiccupDoesNot() {
        assertEquals(POLL_CHARGING_MS, retryIntervalMillis(POLL_CHARGING_MS, failures = 0))
        assertEquals(POLL_CHARGING_MS, retryIntervalMillis(POLL_CHARGING_MS, failures = 2))
        assertEquals(POLL_FAILING_MS, retryIntervalMillis(POLL_CHARGING_MS, failures = 3))
        assertEquals(POLL_FAILING_MS, retryIntervalMillis(POLL_BATTERY_MS, failures = 300))
    }

    @Test
    fun aRateLimitIsObeyedWithinReason() {
        assertEquals(90_000L, rateLimitWaitMillis(90))
        assertEquals(60_000L, rateLimitWaitMillis(null))
        assertEquals(1_000L, rateLimitWaitMillis(0))
        assertEquals(15 * 60_000L, rateLimitWaitMillis(86_400))
    }
}
