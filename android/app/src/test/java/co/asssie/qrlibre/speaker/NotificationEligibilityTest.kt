package co.asssie.qrlibre.speaker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationEligibilityTest {
    @Test
    fun onlyACapturePhoneMayConsumeTheNotificationGate() {
        assertTrue(
            notificationAnnouncementEligible(
                captureRole = true,
                announceHere = true,
                announceIfUndelivered = false,
            ),
        )
        assertFalse(
            "a speaker phone has no local or forwarded notification to announce",
            notificationAnnouncementEligible(
                captureRole = false,
                announceHere = false,
                announceIfUndelivered = false,
            ),
        )
    }
}
