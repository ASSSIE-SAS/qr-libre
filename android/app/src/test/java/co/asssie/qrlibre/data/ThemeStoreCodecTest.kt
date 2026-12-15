package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.preferences.decodeDarkTheme
import co.asssie.qrlibre.data.preferences.encodeDarkTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStoreCodecTest {

    @Test
    fun darkSurvivesTheRoundTrip() {
        assertTrue(decodeDarkTheme(encodeDarkTheme(true)))
    }

    @Test
    fun lightSurvivesTheRoundTrip() {
        assertFalse(decodeDarkTheme(encodeDarkTheme(false)))
    }

    @Test
    fun aMissingSettingStartsLight() {
        assertFalse(decodeDarkTheme(null))
    }

    @Test
    fun anUnreadableSettingFallsBackToLight() {
        assertFalse(decodeDarkTheme("sepia"))
        assertFalse(decodeDarkTheme(""))
    }
}
