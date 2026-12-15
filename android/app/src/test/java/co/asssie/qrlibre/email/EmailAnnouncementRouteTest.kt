package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import co.asssie.qrlibre.domain.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailAnnouncementRouteTest {

    private val peer = PairedPeer(
        name = "OPPO del mostrador",
        secretBase64Url = "c2VjcmV0LTE2LWJ5dGVz",
        serviceUuid = "0f5f2c3a-0000-4000-8000-000000000000",
    )

    @Test
    fun onlyACapturePhoneForwardsEmailToTheAccessory() {
        assertTrue(shouldForwardEmail(DeviceRole.CAPTURE))
        assertFalse(shouldForwardEmail(DeviceRole.SPEAKER))
    }

    @Test
    fun anUnpairedCaptureSpeaksEmailLocally() {
        assertTrue(
            shouldSpeakEmailHere(
                role = DeviceRole.CAPTURE,
                peer = null,
                enabled = true,
                displayBonded = false,
                delivered = false,
            ),
        )
    }

    @Test
    fun aPairedCaptureLeavesADeliveredEmailToTheSpeaker() {
        assertFalse(
            "a delivered email must sound only on the speaker",
            shouldSpeakEmailHere(
                role = DeviceRole.CAPTURE,
                peer = peer,
                enabled = true,
                displayBonded = false,
                delivered = true,
            ),
        )
    }

    @Test
    fun aPairedCaptureSpeaksTheEmailWhenTheSpeakerDidNotGetIt() {
        assertTrue(
            "a speaker that is off must not leave the email unheard",
            shouldSpeakEmailHere(
                role = DeviceRole.CAPTURE,
                peer = peer,
                enabled = true,
                displayBonded = false,
                delivered = false,
            ),
        )
    }

    @Test
    fun theOwnerCanTurnOffTheLocalEmailVoice() {
        assertFalse(
            shouldSpeakEmailHere(
                role = DeviceRole.CAPTURE,
                peer = peer,
                enabled = false,
                displayBonded = false,
                delivered = false,
            ),
        )
        assertFalse(
            shouldSpeakEmailHere(
                role = DeviceRole.CAPTURE,
                peer = null,
                enabled = false,
                displayBonded = false,
                delivered = false,
            ),
        )
    }

    @Test
    fun aBondedDisplayReceivesTheEmailAndThePhoneFallsBack() {
        assertFalse(
            shouldSpeakEmailHere(
                role = DeviceRole.CAPTURE,
                peer = null,
                enabled = true,
                displayBonded = true,
                delivered = true,
            ),
        )
        assertTrue(
            shouldSpeakEmailHere(
                role = DeviceRole.CAPTURE,
                peer = null,
                enabled = true,
                displayBonded = true,
                delivered = false,
            ),
        )
    }

    @Test
    fun aSpeakerPhoneWithItsOwnLinkedEmailStillSpeaksLocally() {
        assertTrue(
            shouldSpeakEmailHere(
                role = DeviceRole.SPEAKER,
                peer = peer,
                enabled = true,
                displayBonded = false,
                delivered = false,
            ),
        )
    }

    @Test
    fun anEmailObservationBecomesACreditFrameMessage() {
        val observation = EmailObservation(
            seq = 42,
            provider = "Bancolombia",
            amountMinor = 10_000,
            currency = "COP",
            occurredAt = "2026-12-15T10:51:00-05:00",
            status = ObservationStatus.VERIFIED,
        )

        val message = emailCaptureMessage(observation, epochMs = 123_456L)

        assertEquals(42L, message.id)
        assertEquals(10_000L, message.amountMinor)
        assertEquals(123_456L, message.epochMs)
        assertEquals(EMAIL_MIRROR_PACKAGE, message.packageName)
        assertEquals("Bancolombia", message.app)
        assertEquals("Bancolombia", message.title)
        assertTrue(message.providerVerified)
        assertEquals(null, message.verdict)
    }

    @Test
    fun aNequiEmailKeepsTheNequiMirrorShapeOnTheWire() {
        val observation = EmailObservation(
            seq = 7,
            provider = "Nequi",
            amountMinor = 60_000,
            currency = "COP",
            occurredAt = null,
            status = ObservationStatus.VERIFIED,
        )

        val message = emailCaptureMessage(observation, epochMs = 99L)

        assertEquals(NEQUI_PACKAGE, message.packageName)
        assertEquals("Nequi", message.app)
        assertEquals(60_000L, message.amountMinor)
        assertTrue(message.providerVerified)
    }
}
