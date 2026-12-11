package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.DeviceRole
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryHeroTest {

    @Test
    fun captureRoleKeepsTheCaptureHero() {
        assertEquals(HistoryHero.CAPTURE, historyHeroFor(DeviceRole.CAPTURE))
    }

    @Test
    fun speakerRoleShowsTheSpeakerHero() {
        assertEquals(HistoryHero.SPEAKER, historyHeroFor(DeviceRole.SPEAKER))
    }
}
