package co.asssie.qrlibre.notifications

import co.asssie.qrlibre.data.preferences.DeviceRole
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RebindWatchdogTest {

    @Test
    fun rebindsOnlyWhenAGrantedCaptureListenerIsDisconnected() {
        assertTrue(
            "granted + disconnected + capture is the stuck case",
            shouldWatchdogRebind(
                accessGranted = true,
                listenerConnected = false,
                role = DeviceRole.CAPTURE,
            ),
        )
    }

    @Test
    fun aMissingGrantNeverRebinds() {
        assertFalse(
            shouldWatchdogRebind(
                accessGranted = false,
                listenerConnected = false,
                role = DeviceRole.CAPTURE,
            ),
        )
        assertFalse(
            shouldWatchdogRebind(
                accessGranted = false,
                listenerConnected = true,
                role = DeviceRole.CAPTURE,
            ),
        )
    }

    @Test
    fun aConnectedListenerIsLeftAlone() {
        assertFalse(
            shouldWatchdogRebind(
                accessGranted = true,
                listenerConnected = true,
                role = DeviceRole.CAPTURE,
            ),
        )
    }

    @Test
    fun theSpeakerNeverWatchesTheListener() {
        listOf(true, false).forEach { granted ->
            listOf(true, false).forEach { connected ->
                assertFalse(
                    "speaker must not rebind (granted=$granted, connected=$connected)",
                    shouldWatchdogRebind(
                        accessGranted = granted,
                        listenerConnected = connected,
                        role = DeviceRole.SPEAKER,
                    ),
                )
            }
        }
    }

    @Test
    fun everyOtherCombinationIsFalse() {
        var trueCount = 0
        DeviceRole.entries.forEach { role ->
            listOf(true, false).forEach { granted ->
                listOf(true, false).forEach { connected ->
                    if (shouldWatchdogRebind(granted, connected, role)) trueCount++
                }
            }
        }
        assertTrue("exactly one combination may rebind", trueCount == 1)
    }
}
