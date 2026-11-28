package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.DeviceRole
import co.asssie.qrlibre.data.PairedPeer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerPolicyTest {

    private val peer = PairedPeer(
        name = "Samsung del local",
        secretBase64Url = "c2VjcmV0LTE2LWJ5dGVz",
        serviceUuid = "0f5f2c3a-0000-4000-8000-000000000000",
    )

    @Test
    fun onlyASpeakerWithAPeerRunsTheService() {
        assertTrue(
            "speaker + peer must keep the foreground service alive",
            shouldRunSpeakerService(DeviceRole.SPEAKER, peer),
        )
        assertFalse(
            "a speaker without a peer has nothing to listen to",
            shouldRunSpeakerService(DeviceRole.SPEAKER, null),
        )
        assertFalse(
            "the capture phone never runs the speaker service",
            shouldRunSpeakerService(DeviceRole.CAPTURE, peer),
        )
        assertFalse(
            shouldRunSpeakerService(DeviceRole.CAPTURE, null),
        )
    }

    @Test
    fun theNotificationTitleSaysThePhoneIsListening() {
        assertEquals("QR Libre está escuchando", speakerNotificationTitle())
    }

    @Test
    fun theNotificationTextNamesThePeer() {
        assertEquals(
            "Conectado a Samsung del local",
            speakerNotificationText("Samsung del local"),
        )
    }

    @Test
    fun theNotificationTextTrimsThePeerName() {
        assertEquals("Conectado a Samsung", speakerNotificationText("  Samsung  "))
    }

    @Test
    fun aMissingNameFallsBackToSearching() {
        assertEquals("Buscando el teléfono que captura…", speakerNotificationText(null))
        assertEquals("Buscando el teléfono que captura…", speakerNotificationText(""))
        assertEquals("Buscando el teléfono que captura…", speakerNotificationText("   "))
    }

    @Test
    fun theNotificationNeverClaimsAPaymentWasConfirmed() {
        val texts = listOf(
            speakerNotificationTitle(),
            speakerNotificationText("Samsung"),
            speakerNotificationText(null),
        )
        texts.forEach { text ->
            val lower = text.lowercase()
            assertFalse("must not talk about a payment: $text", lower.contains("pago"))
            assertFalse("must not claim a confirmation: $text", lower.contains("confirm"))
        }
    }
}
