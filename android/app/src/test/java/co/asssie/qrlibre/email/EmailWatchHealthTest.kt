package co.asssie.qrlibre.email

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The owner is told about a real outage, once, and about its end, once. */
class EmailWatchHealthTest {

    private val start = 1_797_000_000_000L

    @Test
    fun anOutageIsReportedOnceAfterTheLimit() {
        val health = EmailWatchHealth(start)

        assertEquals(LinkChange.NONE, health.onFailure(start + 30_000L))
        assertEquals(LinkChange.NONE, health.onFailure(start + 60_000L))
        assertEquals(LinkChange.NONE, health.onFailure(start + OFFLINE_AFTER_MS - 1))
        assertNull(health.offlineSince)

        assertEquals(LinkChange.LOST, health.onFailure(start + OFFLINE_AFTER_MS))
        assertEquals(start, health.offlineSince)
        assertEquals(LinkChange.NONE, health.onFailure(start + OFFLINE_AFTER_MS + 30_000L))
        assertEquals(start, health.offlineSince)
    }

    @Test
    fun theRecoveryIsReportedOnce() {
        val health = EmailWatchHealth(start)
        repeat(OFFLINE_MIN_FAILURES) { health.onFailure(start + OFFLINE_AFTER_MS) }

        assertEquals(LinkChange.RECOVERED, health.onSuccess(start + 200_000L))
        assertEquals(0, health.failures)
        assertNull(health.offlineSince)
        assertEquals(LinkChange.NONE, health.onSuccess(start + 205_000L))
    }

    @Test
    fun oneFailedLookAfterALongSleepIsNotAnOutage() {
        val health = EmailWatchHealth(start)
        val awake = start + 3_600_000L

        assertEquals(LinkChange.NONE, health.onFailure(awake))
        assertEquals(LinkChange.NONE, health.onSuccess(awake + 5_000L))
    }

    @Test
    fun aClockMovedBackDoesNotHideTheOutage() {
        val health = EmailWatchHealth(start)
        val moved = start - 3_600_000L
        health.onFailure(moved)
        health.onFailure(moved + 60_000L)

        assertEquals(LinkChange.LOST, health.onFailure(moved + OFFLINE_AFTER_MS))
        assertEquals(moved, health.offlineSince)
    }
}
