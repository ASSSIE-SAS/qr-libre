package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.Capture
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The bell badge counts every stored row of the local day, so a debit or a
 * marketing push still proves that something was captured. The caller passes
 * the already-filtered day; the helper only decides the number.
 */
class NoticesBadgeTest {

    @Test
    fun anEmptyDayHidesTheBadge() {
        assertEquals(0, noticesBadgeCount(emptyList()))
    }

    @Test
    fun everyStoredRowOfTheDayCounts() {
        val rows = listOf(capture(1L), capture(2L), capture(3L), capture(4L))

        assertEquals(4, noticesBadgeCount(rows))
    }

    private fun capture(id: Long) = Capture(
        id = id,
        packageName = "com.example.app",
        app = "App",
        title = "Pago recibido",
        body = "Recibiste \$ 1.000",
        epochMs = 0L,
    )
}
