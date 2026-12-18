package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandLinksTest {

    @Test
    fun theTikTokLinkIsTheFixedHttpsChannel() {
        assertEquals("https://www.tiktok.com/@devconhijos", TIKTOK_URL)
        assertEquals("@devconhijos", TIKTOK_HANDLE)
        assertTrue(TIKTOK_URL.startsWith("https://"))
    }
}
