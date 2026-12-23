package co.asssie.qrlibre.domain

import co.asssie.qrlibre.data.network.appStateBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppHealthTest {
    private val healthy =
        AppHealthState(
            notificationAccess = true,
            postNotifications = true,
            batteryUnrestricted = true,
            speaker = SpeakerLink.CONNECTED,
        )

    @Test
    fun speaker_link_follows_the_peer_and_the_live_link() {
        assertEquals(SpeakerLink.UNPAIRED, SpeakerLink.of(hasPeer = false, linked = true))
        assertEquals(SpeakerLink.SEARCHING, SpeakerLink.of(hasPeer = true, linked = false))
        assertEquals(SpeakerLink.CONNECTED, SpeakerLink.of(hasPeer = true, linked = true))
    }

    @Test
    fun a_change_reports_at_once_and_the_same_state_once_a_day() {
        val day = APP_HEALTH_REPORT_INTERVAL_MS
        val key = healthy.key()
        assertTrue(shouldReportAppHealth(key, lastKey = null, lastSentAtMs = 0, nowMs = 1))
        assertFalse(shouldReportAppHealth(key, lastKey = key, lastSentAtMs = 0, nowMs = day - 1))
        assertTrue(shouldReportAppHealth(key, lastKey = key, lastSentAtMs = 0, nowMs = day))
        val changed = healthy.copy(batteryUnrestricted = false).key()
        assertTrue(shouldReportAppHealth(changed, lastKey = key, lastSentAtMs = 0, nowMs = 1))
    }

    @Test
    fun body_uses_the_backend_names_and_values() {
        val json = JSONObject(appStateBody(healthy.copy(speaker = SpeakerLink.SEARCHING)))
        assertTrue(json.getBoolean("notification_access"))
        assertTrue(json.getBoolean("post_notifications"))
        assertTrue(json.getBoolean("battery_unrestricted"))
        assertEquals("searching", json.getString("speaker"))
        assertEquals(4, json.length())
    }
}
