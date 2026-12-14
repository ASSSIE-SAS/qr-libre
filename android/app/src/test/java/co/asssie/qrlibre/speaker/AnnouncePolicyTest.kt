package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.TestStrings
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncePolicyTest {

    private val spanish = TestStrings.spanishNotification
    private val english = TestStrings.englishNotification
    private val chinese = TestStrings.chineseNotification

    private val peer = PairedPeer(
        name = "Samsung del local",
        secretBase64Url = "c2VjcmV0LTE2LWJ5dGVz",
        serviceUuid = "0f5f2c3a-0000-4000-8000-000000000000",
    )

    @Test
    fun anUnpairedCaptureAnnouncesLocallyWhenEnabled() {
        assertTrue(
            shouldAnnounceLocally(
                DeviceRole.CAPTURE,
                null,
                enabled = true,
                displayBonded = false,
            ),
        )
    }

    @Test
    fun aPairedCaptureDelegatesToTheSpeaker() {
        assertFalse(
            "a paired phone must never sound twice for one notice",
            shouldAnnounceLocally(
                DeviceRole.CAPTURE,
                peer,
                enabled = true,
                displayBonded = false,
            ),
        )
    }

    @Test
    fun aBondedDisplaySilencesAnOtherwiseLocalCapture() {
        assertFalse(
            "the display is the only place that should show the notice",
            shouldAnnounceLocally(
                DeviceRole.CAPTURE,
                peer = null,
                enabled = true,
                displayBonded = true,
            ),
        )
    }

    @Test
    fun unpairingTheDisplayRestoresLocalAnnouncing() {
        assertFalse(
            shouldAnnounceLocally(
                DeviceRole.CAPTURE,
                peer = null,
                enabled = true,
                displayBonded = true,
            ),
        )
        assertTrue(
            shouldAnnounceLocally(
                DeviceRole.CAPTURE,
                peer = null,
                enabled = true,
                displayBonded = false,
            ),
        )
    }

    @Test
    fun aDisplayBondNeverMakesASpeakerAnnounceItsOwnCaptures() {
        assertFalse(
            shouldAnnounceLocally(
                DeviceRole.SPEAKER,
                peer = null,
                enabled = true,
                displayBonded = true,
            ),
        )
    }

    @Test
    fun theSettingOffSilencesLocalAnnouncing() {
        assertFalse(
            shouldAnnounceLocally(
                DeviceRole.CAPTURE,
                null,
                enabled = false,
                displayBonded = false,
            ),
        )
    }

    @Test
    fun theSpeakerNeverAnnouncesItsOwnCaptures() {
        assertFalse(
            shouldAnnounceLocally(
                DeviceRole.SPEAKER,
                null,
                enabled = true,
                displayBonded = false,
            ),
        )
        assertFalse(
            shouldAnnounceLocally(
                DeviceRole.SPEAKER,
                peer,
                enabled = true,
                displayBonded = false,
            ),
        )
    }

    @Test
    fun aPairedCaptureSpeaksANoticeItsSpeakerDidNotGet() {
        assertTrue(
            "a speaker that is off must not leave the payment unheard",
            fallback(delivered = false),
        )
        assertFalse(
            "a delivered notice must sound only on the speaker",
            fallback(delivered = true),
        )
    }

    @Test
    fun aPhoneWithADisplaySpeaksOnlyWhatTheDisplayDidNotGet() {
        assertTrue(
            "a display that is off must not leave the payment unheard",
            fallback(peer = null, displayBonded = true, delivered = false),
        )
        assertFalse(
            "a connected display is the only place that should sound",
            fallback(peer = null, displayBonded = true, delivered = true),
        )
    }

    @Test
    fun theFallbackKeepsTheOwnersChoice() {
        assertFalse(fallback(enabled = false))
        assertFalse(fallback(peer = null, enabled = false, displayBonded = true))
    }

    @Test
    fun theFallbackIsOnlyForACapturePhoneWithAnAccessory() {
        assertFalse("a phone on its own already announces", fallback(peer = null))
        assertFalse(fallback(role = DeviceRole.SPEAKER))
    }

    @Test
    fun localAnnouncingAndTheFallbackNeverBothHold() {
        for (role in DeviceRole.values()) {
            for (stored in listOf(null, peer)) {
                for (bonded in listOf(false, true)) {
                    assertFalse(
                        "one notice would be queued twice",
                        shouldAnnounceLocally(role, stored, true, bonded) &&
                            fallback(role, stored, displayBonded = bonded),
                    )
                }
            }
        }
    }

    private fun fallback(
        role: DeviceRole = DeviceRole.CAPTURE,
        peer: PairedPeer? = this.peer,
        enabled: Boolean = true,
        displayBonded: Boolean = false,
        delivered: Boolean = false,
    ): Boolean = shouldAnnounceAsFallback(role, peer, enabled, displayBonded, delivered)

    @Test
    fun anUnpairedCaptureNotificationSaysItAnnouncesHere() {
        listOf(spanish, english, chinese).forEach { strings ->
            assertEquals(
                strings.announcingLocal,
                announceNotificationText(DeviceRole.CAPTURE, null, strings),
            )
            assertEquals(
                strings.announcingLocal,
                announceNotificationText(DeviceRole.CAPTURE, "   ", strings),
            )
        }
    }

    @Test
    fun aPairedCaptureNotificationSaysItSendsToTheSpeaker() {
        assertEquals(
            "Enviando al teléfono que suena",
            announceNotificationText(DeviceRole.CAPTURE, "Samsung del local", spanish),
        )
        assertEquals(
            "Sending to the phone that announces",
            announceNotificationText(DeviceRole.CAPTURE, "Samsung del local", english),
        )
        assertEquals(
            "正在发送到负责播报的手机",
            announceNotificationText(DeviceRole.CAPTURE, "Samsung del local", chinese),
        )
    }

    @Test
    fun theSpeakerKeepsItsCurrentNotificationText() {
        assertEquals(
            "Conectado a Samsung del local",
            announceNotificationText(DeviceRole.SPEAKER, "Samsung del local", spanish),
        )
        assertEquals(
            "Buscando el teléfono que captura…",
            announceNotificationText(DeviceRole.SPEAKER, null, spanish),
        )
        assertEquals(
            "Connected to Samsung del local",
            announceNotificationText(DeviceRole.SPEAKER, "Samsung del local", english),
        )
        assertEquals(
            "Looking for the capture phone…",
            announceNotificationText(DeviceRole.SPEAKER, null, english),
        )
        assertEquals(
            "已连接到 Samsung del local",
            announceNotificationText(DeviceRole.SPEAKER, "Samsung del local", chinese),
        )
        assertEquals(
            "正在查找负责捕获的手机…",
            announceNotificationText(DeviceRole.SPEAKER, null, chinese),
        )
    }

    @Test
    fun theServiceRunsForAPairedSpeakerOrALocalAnnouncer() {
        assertTrue(
            shouldRunVoiceService(
                DeviceRole.SPEAKER,
                peer,
                announceLocal = false,
                displayBonded = false,
            ),
        )
        assertTrue(
            shouldRunVoiceService(
                DeviceRole.CAPTURE,
                null,
                announceLocal = true,
                displayBonded = false,
            ),
        )
        assertFalse(
            shouldRunVoiceService(
                DeviceRole.CAPTURE,
                peer,
                announceLocal = true,
                displayBonded = false,
            ),
        )
        assertFalse(
            shouldRunVoiceService(
                DeviceRole.CAPTURE,
                null,
                announceLocal = false,
                displayBonded = false,
            ),
        )
    }

    @Test
    fun aBondedDisplayLeavesTheCaptureVoiceNothingToRun() {
        assertFalse(
            shouldRunVoiceService(
                DeviceRole.CAPTURE,
                null,
                announceLocal = true,
                displayBonded = true,
            ),
        )
    }

    @Test
    fun aDisplayBondDoesNotStopTheSpeakerVoice() {
        assertTrue(
            shouldRunVoiceService(
                DeviceRole.SPEAKER,
                peer,
                announceLocal = true,
                displayBonded = true,
            ),
        )
    }

    @Test
    fun theLocalNotificationNeverClaimsAPaymentWasConfirmed() {
        listOf(spanish, english, chinese).forEach { strings ->
            listOf(
                announceNotificationText(DeviceRole.CAPTURE, null, strings),
                announceNotificationText(DeviceRole.CAPTURE, "Samsung", strings),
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
