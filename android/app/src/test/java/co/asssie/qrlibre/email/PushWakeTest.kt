package co.asssie.qrlibre.email

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An empty push has one job: wake a running watch to poll now. These tests
 * pin when the wake is worth starting a foreground service at all — the push
 * path that once started the service while the watch was off and crashed the
 * app when the service's early exit left the startForeground() contract
 * unfulfilled.
 */
class PushWakeTest {

    @Test
    fun aPushWakesTheWatchOnlyWhenThereIsSomethingToPoll() {
        // The watch on and a device linked: the push means "poll now".
        assertTrue(shouldWakeWatchOnPush(watchEnabled = true, hasDevice = true))
        // The watch off: nothing to poll, and starting the service would only
        // take its early exit — the exact path that crashed 0.8.13.
        assertFalse(shouldWakeWatchOnPush(watchEnabled = false, hasDevice = true))
        // No device linked: the poll has no token to authenticate with.
        assertFalse(shouldWakeWatchOnPush(watchEnabled = true, hasDevice = false))
        assertFalse(shouldWakeWatchOnPush(watchEnabled = false, hasDevice = false))
    }
}
