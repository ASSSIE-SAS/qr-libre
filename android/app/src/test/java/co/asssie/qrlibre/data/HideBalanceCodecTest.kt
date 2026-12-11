package co.asssie.qrlibre.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.preferences.decodeHideBalance
import co.asssie.qrlibre.data.preferences.encodeHideBalance

class HideBalanceCodecTest {

    @Test
    fun hiddenSurvivesTheRoundTrip() {
        assertTrue(decodeHideBalance(encodeHideBalance(true)))
    }

    @Test
    fun visibleSurvivesTheRoundTrip() {
        assertFalse(decodeHideBalance(encodeHideBalance(false)))
    }

    @Test
    fun aMissingSettingStartsVisible() {
        assertFalse(decodeHideBalance(null))
    }

    @Test
    fun anUnreadableSettingFallsBackToVisible() {
        assertFalse(decodeHideBalance("maybe"))
        assertFalse(decodeHideBalance(""))
    }
}
