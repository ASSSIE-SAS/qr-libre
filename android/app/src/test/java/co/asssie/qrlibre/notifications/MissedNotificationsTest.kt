package co.asssie.qrlibre.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** After a rebind only what was posted moments ago is handled. */
class MissedNotificationsTest {

    private val now = 1_797_000_000_000L

    @Test
    fun aRecentNotificationIsRecovered() {
        assertTrue(isRecoverablePost(now, now))
        assertTrue(isRecoverablePost(now - RECOVERY_WINDOW_MS, now))
        assertTrue(isRecoverablePost(now + 1_000L, now))
    }

    @Test
    fun anOldOrUndatedNotificationIsNot() {
        assertFalse(isRecoverablePost(now - RECOVERY_WINDOW_MS - 1, now))
        assertFalse(isRecoverablePost(now + 120_000L, now))
        assertFalse(isRecoverablePost(0L, now))
    }
}
