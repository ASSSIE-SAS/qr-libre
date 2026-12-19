package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.TestStrings
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import co.asssie.qrlibre.pairing.CaptureFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerSessionTest {
    private val spanish = TestStrings.spanishSpeech
    private val peer =
        PairedPeer(
            name = "Samsung del local",
            secretBase64Url = "c2VjcmV0LTE2LWJ5dGVz",
            serviceUuid = "0f5f2c3a-0000-4000-8000-000000000000",
        )

    private fun frame(
        id: Long = 1L,
        epochMs: Long = 1_000L,
        counter: Long = 0L,
        amountMinor: Long? = 5_000_000L,
    ): CaptureFrame =
        CaptureFrame(
            id = id,
            app = "Nequi",
            pkg = "com.nequi.MobileApp",
            providerVerified = true,
            epochMs = epochMs,
            verdict = "CREDIT",
            amountMinor = amountMinor,
            counter = counter,
        )

    @Test
    fun modesFollowTheStoredRolePeerAndLocalSetting() {
        val session = SpeakerSession()
        assertEquals(
            SpeakerModes(speaker = true, local = false),
            session.modes(DeviceRole.SPEAKER, peer, announceLocal = true, displayBonded = false),
        )
        assertEquals(
            SpeakerModes(speaker = false, local = true),
            session.modes(DeviceRole.CAPTURE, null, announceLocal = true, displayBonded = false),
        )
        assertEquals(
            SpeakerModes(speaker = false, local = false),
            session.modes(DeviceRole.CAPTURE, null, announceLocal = true, displayBonded = true),
        )
        assertEquals(
            SpeakerModes(speaker = false, local = false),
            session.modes(DeviceRole.CAPTURE, peer, announceLocal = true, displayBonded = false),
        )
    }

    @Test
    fun theServiceRunsWhileEitherModeHasWork() {
        val session = SpeakerSession()
        assertTrue(session.voiceRuns(DeviceRole.SPEAKER, peer, announceLocal = false, displayBonded = false))
        assertTrue(session.voiceRuns(DeviceRole.CAPTURE, null, announceLocal = true, displayBonded = false))
        assertFalse(session.voiceRuns(DeviceRole.CAPTURE, null, announceLocal = false, displayBonded = false))
        assertFalse(session.voiceRuns(DeviceRole.CAPTURE, peer, announceLocal = true, displayBonded = false))
        assertFalse(session.voiceRuns(DeviceRole.CAPTURE, null, announceLocal = true, displayBonded = true))
    }

    @Test
    fun theSameFrameIsAcceptedOnlyOnce() {
        val session = SpeakerSession()
        val first = frame()
        assertTrue(session.acceptFrame(first))
        assertFalse(session.acceptFrame(first))
        assertTrue(session.acceptFrame(frame(counter = 1L)))
        assertTrue(session.acceptFrame(frame(id = 2L)))
        assertTrue(session.acceptFrame(frame(epochMs = 2_000L)))
    }

    @Test
    fun aFrameAlreadyShownBeforeStartIsNotRepeated() {
        val session = SpeakerSession()
        val last = frame()
        session.seedLastFrame(last)
        assertFalse(session.acceptFrame(last))
        assertTrue(session.acceptFrame(frame(counter = 1L)))
    }

    @Test
    fun frameAnnouncementOnlySpeaksPositiveCredits() {
        assertEquals("Aviso de pago, 50000 pesos", SpeakerSession.announcementText(frame(), spanish))
        assertNull(SpeakerSession.announcementText(frame(amountMinor = null), spanish))
        assertNull(SpeakerSession.announcementText(frame(amountMinor = 0L), spanish))
        assertNull(SpeakerSession.announcementText(frame(amountMinor = -1L), spanish))
    }
}
