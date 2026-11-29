package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.pairing.CaptureMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class LocalAnnouncerTest {

    private val message = CaptureMessage(
        id = 7,
        app = "Nequi",
        title = "Recibiste",
        body = "Te llegaron $20.000",
        epochMs = 1_700_000_000_000,
        verdict = null,
    )

    @Before
    fun reset() = LocalAnnouncer.forget()

    @After
    fun cleanUp() = LocalAnnouncer.forget()

    @Test
    fun publishingKeepsTheLastCapturedNotice() {
        LocalAnnouncer.publish(message)
        assertEquals(message, LocalAnnouncer.lastMessage.value)
    }

    @Test
    fun forgettingDropsTheLastNotice() {
        LocalAnnouncer.publish(message)
        LocalAnnouncer.forget()
        assertNull(LocalAnnouncer.lastMessage.value)
    }
}
