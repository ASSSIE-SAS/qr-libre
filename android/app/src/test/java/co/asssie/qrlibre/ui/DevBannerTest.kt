package co.asssie.qrlibre.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevBannerTest {
    @Test
    fun the_banner_follows_the_build_flag() {
        assertTrue(devBannerVisible(true))
        assertFalse(devBannerVisible(false))
    }
}
