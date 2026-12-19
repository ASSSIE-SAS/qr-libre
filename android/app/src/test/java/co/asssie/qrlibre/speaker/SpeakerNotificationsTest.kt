package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.TestStrings
import co.asssie.qrlibre.data.preferences.DeviceRole
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeakerNotificationsTest {
    private val spanish = TestStrings.spanishNotification

    @Test
    fun theSpeakerNamesThePeerOnlyWhileConnected() {
        assertEquals(
            "Conectado a Samsung",
            SpeakerNotifications.text(
                DeviceRole.SPEAKER,
                "Samsung",
                speakerMode = true,
                connected = true,
                strings = spanish,
            ),
        )
        assertEquals(
            spanish.searching,
            SpeakerNotifications.text(
                DeviceRole.SPEAKER,
                "Samsung",
                speakerMode = true,
                connected = false,
                strings = spanish,
            ),
        )
        assertEquals(
            spanish.searching,
            SpeakerNotifications.text(
                DeviceRole.SPEAKER,
                "Samsung",
                speakerMode = false,
                connected = true,
                strings = spanish,
            ),
        )
    }

    @Test
    fun theCapturePhoneSaysWhereItsNoticesGo() {
        assertEquals(
            spanish.announcingLocal,
            SpeakerNotifications.text(
                DeviceRole.CAPTURE,
                null,
                speakerMode = false,
                connected = false,
                strings = spanish,
            ),
        )
        assertEquals(
            spanish.forwarding,
            SpeakerNotifications.text(
                DeviceRole.CAPTURE,
                "Samsung",
                speakerMode = false,
                connected = false,
                strings = spanish,
            ),
        )
    }
}
