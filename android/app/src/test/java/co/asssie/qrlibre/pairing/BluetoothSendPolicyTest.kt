package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothSendPolicyTest {

    private val peer = PairedPeer(
        name = "Barra",
        secretBase64Url = "AAECAwQFBgcICQoLDA0ODw",
        serviceUuid = "6f1d3c2a-6d1b-4c54-9d1a-1f0e2c3b4a59",
    )

    @Test
    fun theCapturePhoneAdvertisesWithAndWithoutAPeer() {
        assertTrue(
            "a fresh emitter must be discoverable before a peer exists",
            shouldAdvertise(DeviceRole.CAPTURE, peer = null),
        )
        assertTrue(shouldAdvertise(DeviceRole.CAPTURE, peer))
    }

    @Test
    fun theSpeakerNeverAdvertises() {
        assertFalse(shouldAdvertise(DeviceRole.SPEAKER, peer = null))
        assertFalse(shouldAdvertise(DeviceRole.SPEAKER, peer))
    }

    @Test
    fun sendNeedsNoStoredPeerAndOnlyOneSubscriber() {
        // A display is just another subscriber; the stored speaker peer is not
        // a precondition any more.
        assertTrue(shouldSend(DeviceRole.CAPTURE, subscribersConnected = 1))
        assertTrue(shouldSend(DeviceRole.CAPTURE, subscribersConnected = 2))
    }

    @Test
    fun noConnectedSubscriberStopsSending() {
        assertFalse(shouldSend(DeviceRole.CAPTURE, subscribersConnected = 0))
        assertFalse(
            "a nonsensical count fails closed",
            shouldSend(DeviceRole.CAPTURE, subscribersConnected = -1),
        )
    }

    @Test
    fun onlyAParsedCreditCrossesTheLink() {
        assertTrue(shouldBroadcast(100_000L))
        assertFalse("a debit or unknown notice has no amount", shouldBroadcast(null))
        assertFalse(shouldBroadcast(0L))
        assertFalse(shouldBroadcast(-1L))
    }

    @Test
    fun theSpeakerNeverTransmitsCaptureFrames() {
        for (subscribers in listOf(0, 1, 2)) {
            assertFalse(
                "the speaker failed at $subscribers subscriber(s)",
                shouldSend(DeviceRole.SPEAKER, subscribersConnected = subscribers),
            )
        }
    }

    @Test
    fun everyCombinationFailsClosedExceptCaptureWithSubscribers() {
        for (role in DeviceRole.values()) {
            for (subscribers in listOf(-1, 0, 1, 3)) {
                val expected = role == DeviceRole.CAPTURE && subscribers > 0
                assertEquals(
                    "unexpected send decision for $role/$subscribers",
                    expected,
                    shouldSend(role, subscribersConnected = subscribers),
                )
            }
        }
    }

    @Test
    fun advertisingContinuesWhileSubscribersHaveRoom() {
        assertEquals("the counter keeps a speaker and a display attached", 3, MAX_SUBSCRIBERS)
        assertTrue(hasAdvertisingCapacity(connectedDevices = 0))
        assertTrue(hasAdvertisingCapacity(connectedDevices = 1))
        assertTrue(hasAdvertisingCapacity(connectedDevices = 2))
    }

    @Test
    fun theThirdConnectionFillsTheAdvertisingCapacity() {
        assertFalse(hasAdvertisingCapacity(connectedDevices = 3))
        assertFalse(hasAdvertisingCapacity(connectedDevices = 4))
    }

    @Test
    fun aNonsensicalConnectionCountFailsClosed() {
        assertFalse(hasAdvertisingCapacity(connectedDevices = -1))
    }

    @Test
    fun onlyTheStoredDisplayOrPeerMaySubscribeOnceKnown() {
        assertTrue(isAllowedSubscriber("AA:BB", "AA:BB", null))
        assertTrue(isAllowedSubscriber("CC:DD", "AA:BB", "CC:DD"))
        assertFalse(isAllowedSubscriber("EE:FF", "AA:BB", "CC:DD"))
        assertFalse(isAllowedSubscriber(null, "AA:BB", null))
        assertFalse(isAllowedSubscriber("", "AA:BB", null))
    }

    @Test
    fun theFirstConnectionIsAllowedBeforeAnyAddressIsKnown() {
        assertTrue(isAllowedSubscriber("AA:BB", null, null))
    }

    @Test
    fun theStoredDisplayIsRecognisedByItsAddress() {
        assertTrue(
            isStoredDisplay(
                remoteAddress = "AA:BB:CC:DD:EE:FF",
                displayAddress = "aa:bb:cc:dd:ee:ff",
            ),
        )
        assertFalse(
            isStoredDisplay(
                remoteAddress = "11:22:33:44:55:66",
                displayAddress = "AA:BB:CC:DD:EE:FF",
            ),
        )
    }

    @Test
    fun anUnknownAddressNeverMatchesTheDisplay() {
        assertFalse(
            "a phone without a stored display must still become the peer",
            isStoredDisplay(remoteAddress = "AA:BB:CC:DD:EE:FF", displayAddress = null),
        )
        assertFalse(isStoredDisplay(remoteAddress = null, displayAddress = "AA:BB:CC:DD:EE:FF"))
        assertFalse(isStoredDisplay(remoteAddress = "", displayAddress = ""))
    }
}
