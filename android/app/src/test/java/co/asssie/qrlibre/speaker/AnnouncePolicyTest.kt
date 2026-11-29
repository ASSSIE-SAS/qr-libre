package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.DeviceRole
import co.asssie.qrlibre.data.PairedPeer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncePolicyTest {

    private val peer = PairedPeer(
        name = "Samsung del local",
        secretBase64Url = "c2VjcmV0LTE2LWJ5dGVz",
        serviceUuid = "0f5f2c3a-0000-4000-8000-000000000000",
    )

    @Test
    fun anUnpairedCaptureAnnouncesLocallyWhenEnabled() {
        assertTrue(shouldAnnounceLocally(DeviceRole.CAPTURE, null, enabled = true))
    }

    @Test
    fun aPairedCaptureDelegatesToTheSpeaker() {
        assertFalse(
            "a paired phone must never sound twice for one notice",
            shouldAnnounceLocally(DeviceRole.CAPTURE, peer, enabled = true),
        )
    }

    @Test
    fun theSettingOffSilencesLocalAnnouncing() {
        assertFalse(shouldAnnounceLocally(DeviceRole.CAPTURE, null, enabled = false))
    }

    @Test
    fun theSpeakerNeverAnnouncesItsOwnCaptures() {
        assertFalse(shouldAnnounceLocally(DeviceRole.SPEAKER, null, enabled = true))
        assertFalse(shouldAnnounceLocally(DeviceRole.SPEAKER, peer, enabled = true))
    }

    @Test
    fun anUnpairedCaptureNotificationSaysItAnnouncesHere() {
        assertEquals(
            "Anunciando avisos en este teléfono",
            announceNotificationText(DeviceRole.CAPTURE, null),
        )
        assertEquals(
            "Anunciando avisos en este teléfono",
            announceNotificationText(DeviceRole.CAPTURE, "   "),
        )
    }

    @Test
    fun aPairedCaptureNotificationSaysItSendsToTheSpeaker() {
        assertEquals(
            "Enviando al teléfono que suena",
            announceNotificationText(DeviceRole.CAPTURE, "Samsung del local"),
        )
    }

    @Test
    fun theSpeakerKeepsItsCurrentNotificationText() {
        assertEquals(
            "Conectado a Samsung del local",
            announceNotificationText(DeviceRole.SPEAKER, "Samsung del local"),
        )
        assertEquals(
            "Buscando el teléfono que captura…",
            announceNotificationText(DeviceRole.SPEAKER, null),
        )
    }

    @Test
    fun theServiceRunsForAPairedSpeakerOrALocalAnnouncer() {
        assertTrue(shouldRunVoiceService(DeviceRole.SPEAKER, peer, announceLocal = false))
        assertTrue(shouldRunVoiceService(DeviceRole.CAPTURE, null, announceLocal = true))
        assertFalse(shouldRunVoiceService(DeviceRole.CAPTURE, peer, announceLocal = true))
        assertFalse(shouldRunVoiceService(DeviceRole.CAPTURE, null, announceLocal = false))
    }

    @Test
    fun theLocalNotificationNeverClaimsAPaymentWasConfirmed() {
        listOf(
            announceNotificationText(DeviceRole.CAPTURE, null),
            announceNotificationText(DeviceRole.CAPTURE, "Samsung"),
        ).forEach { text ->
            val lower = text.lowercase()
            assertFalse("must not talk about a payment: $text", lower.contains("pago"))
            assertFalse("must not claim a confirmation: $text", lower.contains("confirm"))
        }
    }
}
