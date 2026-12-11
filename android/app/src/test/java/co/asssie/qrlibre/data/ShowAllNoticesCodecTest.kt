package co.asssie.qrlibre.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.preferences.decodeShowAllNotices
import co.asssie.qrlibre.data.preferences.encodeShowAllNotices

class ShowAllNoticesCodecTest {

    @Test
    fun enabledSurvivesTheRoundTrip() {
        assertTrue(decodeShowAllNotices(encodeShowAllNotices(true)))
    }

    @Test
    fun disabledSurvivesTheRoundTrip() {
        assertFalse(decodeShowAllNotices(encodeShowAllNotices(false)))
    }

    @Test
    fun aMissingSettingDefaultsToIncomingOnly() {
        assertFalse(decodeShowAllNotices(null))
    }

    @Test
    fun anUnreadableSettingFallsBackToIncomingOnly() {
        assertFalse(decodeShowAllNotices("maybe"))
        assertFalse(decodeShowAllNotices(""))
    }
}
