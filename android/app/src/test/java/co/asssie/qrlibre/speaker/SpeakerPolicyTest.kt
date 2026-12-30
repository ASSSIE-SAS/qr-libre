package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.TestStrings
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerPolicyTest {

    private val spanish = TestStrings.spanishNotification
    private val english = TestStrings.englishNotification
    private val chinese = TestStrings.chineseNotification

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
    fun aRebootOnlyRestoresAPairedSpeakerWithItsPermissions() {
        assertTrue(shouldRestoreSpeakerOnBoot(DeviceRole.SPEAKER, peer, bluetoothGranted = true))
        assertFalse(shouldRestoreSpeakerOnBoot(DeviceRole.SPEAKER, peer, bluetoothGranted = false))
        assertFalse(shouldRestoreSpeakerOnBoot(DeviceRole.SPEAKER, null, bluetoothGranted = true))
        assertFalse(shouldRestoreSpeakerOnBoot(DeviceRole.CAPTURE, peer, bluetoothGranted = true))
        assertFalse(shouldRestoreSpeakerOnBoot(DeviceRole.CAPTURE, null, bluetoothGranted = true))
    }

    @Test
    fun theNotificationTitleSaysThePhoneIsListeningInEveryShippedLanguage() {
        assertEquals("QR Libre está escuchando", spanish.title)
        assertEquals("QR Libre is listening", english.title)
        assertEquals("QR Libre 正在监听", chinese.title)
    }

    @Test
    fun theNotificationTextNamesThePeer() {
        assertEquals(
            "Conectado a Samsung del local",
            speakerNotificationText("Samsung del local", spanish),
        )
        assertEquals(
            "Connected to Samsung del local",
            speakerNotificationText("Samsung del local", english),
        )
        assertEquals(
            "已连接到 Samsung del local",
            speakerNotificationText("Samsung del local", chinese),
        )
    }

    @Test
    fun theNotificationTextTrimsThePeerName() {
        assertEquals("Conectado a Samsung", speakerNotificationText("  Samsung  ", spanish))
        assertEquals("Connected to Samsung", speakerNotificationText("  Samsung  ", english))
        assertEquals("已连接到 Samsung", speakerNotificationText("  Samsung  ", chinese))
    }

    @Test
    fun aMissingNameFallsBackToSearching() {
        listOf(spanish, english, chinese).forEach { strings ->
            assertEquals(strings.searching, speakerNotificationText(null, strings))
            assertEquals(strings.searching, speakerNotificationText("", strings))
            assertEquals(strings.searching, speakerNotificationText("   ", strings))
        }
    }

    @Test
    fun theNotificationNeverClaimsAPaymentWasConfirmed() {
        listOf(spanish, english, chinese).forEach { strings ->
            listOf(
                strings.title,
                speakerNotificationText("Samsung", strings),
                speakerNotificationText(null, strings),
            ).forEach { text ->
                val lower = text.lowercase()
                assertFalse("must not talk about a payment: $text", lower.contains("pago"))
                assertFalse("must not talk about a payment: $text", lower.contains("payment"))
                assertFalse("must not talk about a payment: $text", lower.contains("付款"))
                assertFalse("must not claim a confirmation: $text", lower.contains("confirm"))
                assertFalse("must not claim a confirmation: $text", lower.contains("确认"))
            }
        }
    }
}
