package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.speaker.AnnouncementGate.Source
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AnnouncementGateTest {

    private val now = 10_000L

    @Before
    fun clear() {
        AnnouncementGate.reset()
    }

    @Test
    fun theSamePaymentByNotificationAndEmailIsAnnouncedOnce() {
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertFalse(AnnouncementGate.shouldAnnounce(2_000_00, Source.EMAIL, now + 8_000L))
    }

    @Test
    fun twoNotificationsAndOneEmailAnnounceTwice() {
        assertTrue(AnnouncementGate.shouldAnnounce(5_000_00, Source.NOTIFICATION, now))
        assertTrue(AnnouncementGate.shouldAnnounce(7_000_00, Source.NOTIFICATION, now + 1_000L))
        // The email matches only the 5 000 notification; the 7 000 still speaks.
        assertFalse(AnnouncementGate.shouldAnnounce(5_000_00, Source.EMAIL, now + 30_000L))
    }

    @Test
    fun twoEmailsAndOneNotificationAnnounceTwice() {
        assertTrue(AnnouncementGate.shouldAnnounce(3_000_00, Source.EMAIL, now))
        assertTrue(AnnouncementGate.shouldAnnounce(4_000_00, Source.EMAIL, now + 1_000L))
        assertFalse(AnnouncementGate.shouldAnnounce(3_000_00, Source.NOTIFICATION, now + 20_000L))
    }

    @Test
    fun theSameAmountOnTheSameChannelIsNotSuppressed() {
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.EMAIL, now))
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.EMAIL, now + 3_000L))
    }

    @Test
    fun anAmountPastTheWindowIsAnnouncedAgain() {
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertTrue(
            AnnouncementGate.shouldAnnounce(
                2_000_00,
                Source.NOTIFICATION,
                now + AnnouncementGate.WINDOW_MS + 1,
            ),
        )
    }

    @Test
    fun aReceiptPairsWithTheNotificationAndEmailChannels() {
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertFalse(AnnouncementGate.shouldAnnounce(2_000_00, Source.RECEIPT, now + 5_000L))
        assertTrue(AnnouncementGate.shouldAnnounce(4_000_00, Source.RECEIPT, now + 1_000L))
        assertFalse(AnnouncementGate.shouldAnnounce(4_000_00, Source.EMAIL, now + 2_000L))
    }

    @Test
    fun aManualReceiptValidationReplacesAnEarlierUnspokenEntry() {
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))

        AnnouncementGate.recordManualValidation(2_000_00, now + 5_000L)

        assertFalse(AnnouncementGate.shouldAnnounce(2_000_00, Source.EMAIL, now + 10_000L))
        AnnouncementGate.recordManualValidation(2_500_00, now + 11_000L)
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now + 12_000L))
    }

    @Test
    fun aDifferentAmountIsAnnouncedInEitherOrder() {
        assertTrue(AnnouncementGate.shouldAnnounce(2_000_00, Source.NOTIFICATION, now))
        assertTrue(AnnouncementGate.shouldAnnounce(3_500_00, Source.EMAIL, now + 5_000L))
    }
}
