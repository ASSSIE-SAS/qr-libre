package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.speaker.AnnouncementGate.Source
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory stand-in for the shared record the two announcing services use. */
private class FakeMemory(var record: AnnouncementRecord? = null) : AnnouncementMemory {
    override fun read(): AnnouncementRecord? = record
    override fun write(record: AnnouncementRecord) {
        this.record = record
    }
}

class AnnouncementGateTest {

    private val now = 1_000_000L

    @Test
    fun theSamePaymentByNotificationAndEmailIsAnnouncedOnce() {
        val memory = FakeMemory()
        val gate = AnnouncementGate(memory, windowMs = 90_000L)

        assertTrue(gate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertFalse(gate.shouldAnnounce(2_000_00, Source.EMAIL, now + 8_000L))
    }

    @Test
    fun theEmailIsAnnouncedWhenNoNotificationWasHeard() {
        val memory = FakeMemory()
        val gate = AnnouncementGate(memory, windowMs = 90_000L)

        assertTrue(gate.shouldAnnounce(1_500_00, Source.EMAIL, now))
    }

    @Test
    fun aLaterPaymentOfTheSameAmountIsAnnouncedAgain() {
        val memory = FakeMemory()
        val gate = AnnouncementGate(memory, windowMs = 90_000L)

        assertTrue(gate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertTrue(gate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now + 90_001L))
    }

    @Test
    fun twoPaymentsOfTheSameAmountFromTheSameChannelAreNotSuppressed() {
        val memory = FakeMemory()
        val gate = AnnouncementGate(memory, windowMs = 90_000L)

        assertTrue(gate.shouldAnnounce(2_000_00, Source.EMAIL, now))
        assertTrue(gate.shouldAnnounce(2_000_00, Source.EMAIL, now + 3_000L))
    }

    @Test
    fun aDifferentAmountIsAnnouncedInEitherOrder() {
        val memory = FakeMemory()
        val gate = AnnouncementGate(memory, windowMs = 90_000L)

        assertTrue(gate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertTrue(gate.shouldAnnounce(3_500_00, Source.EMAIL, now + 5_000L))
    }

    @Test
    fun aClockThatMovesBackwardsDoesNotSuppressTheOtherChannelForever() {
        val memory = FakeMemory()
        val gate = AnnouncementGate(memory, windowMs = 90_000L)

        assertTrue(gate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertTrue(gate.shouldAnnounce(2_000_00, Source.EMAIL, now - 5_000L))
    }
}
