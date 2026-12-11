package co.asssie.qrlibre.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.preferences.decodeAnnounceLocal
import co.asssie.qrlibre.data.preferences.encodeAnnounceLocal

class LocalAnnounceCodecTest {

    @Test
    fun enabledSurvivesTheRoundTrip() {
        assertTrue(decodeAnnounceLocal(encodeAnnounceLocal(true)))
    }

    @Test
    fun disabledSurvivesTheRoundTrip() {
        assertFalse(decodeAnnounceLocal(encodeAnnounceLocal(false)))
    }

    @Test
    fun aMissingSettingDefaultsToEnabled() {
        assertTrue(decodeAnnounceLocal(null))
    }

    @Test
    fun anUnreadableSettingFallsBackToEnabled() {
        assertTrue(decodeAnnounceLocal("maybe"))
        assertTrue(decodeAnnounceLocal(""))
    }
}
