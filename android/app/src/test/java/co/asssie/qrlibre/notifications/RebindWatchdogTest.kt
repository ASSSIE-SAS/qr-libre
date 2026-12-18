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

    @Test
    fun theFullCaptureBuildRunsTheWatchdogWithoutTheVoiceService() {
        assertTrue(
            "capture mode must rebind even when local voice is off or a speaker is paired",
            shouldRunRebindWatchdog(
                lite = false,
                accessGranted = true,
                listenerConnected = false,
                role = DeviceRole.CAPTURE,
            ),
        )
    }

    @Test
    fun theLiteBuildNeverRunsTheWatchdog() {
        listOf(true, false).forEach { granted ->
            listOf(true, false).forEach { connected ->
                assertFalse(
                    "lite has no listener (granted=$granted, connected=$connected)",
                    shouldRunRebindWatchdog(
                        lite = true,
                        accessGranted = granted,
                        listenerConnected = connected,
                        role = DeviceRole.CAPTURE,
                    ),
                )
            }
        }
    }

    @Test
    fun theWatchdogStillObeysGrantConnectionAndRole() {
        assertFalse(shouldRunRebindWatchdog(false, false, false, DeviceRole.CAPTURE))
        assertFalse(shouldRunRebindWatchdog(false, true, true, DeviceRole.CAPTURE))
        assertFalse(shouldRunRebindWatchdog(false, true, false, DeviceRole.SPEAKER))
    }
}
