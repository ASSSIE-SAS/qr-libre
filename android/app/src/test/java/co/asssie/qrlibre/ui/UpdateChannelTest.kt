package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.network.AppVersionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChannelTest {
    private val info = AppVersionInfo(minimum = "0.8.0", latest = "0.9.0", updateUrl = "", message = "")

    @Test
    fun directBuildsAnnounceEveryNewerRelease() {
        assertTrue(announcesUpdate(info, "0.8.20", playStore = false))
        assertFalse(announcesUpdate(info, "0.9.0", playStore = false))
    }

    @Test
    fun playBuildsOnlySpeakUpBelowTheMinimum() {
        assertFalse(announcesUpdate(info, "0.8.20-lite", playStore = true))
        assertTrue(announcesUpdate(info, "0.7.9", playStore = true))
    }

    @Test
    fun theListingBelongsToTheRunningEdition() {
        assertEquals(
            "https://play.google.com/store/apps/details?id=co.asssie.qrlibre.lite",
            playListingUrl("co.asssie.qrlibre.lite"),
        )
    }
}
