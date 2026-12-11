package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFilterTest {
    private val now = 1_800_000_000_000L
    private val captures = listOf(
        Capture(
            1,
            "com.nequi.MobileApp",
            "Nequi",
            "Nequi · Bre-B",
            "Te enviaron $1.000.",
            now - 60_000,
            null,
        ),
        Capture(
            2,
            "com.bancolombia.app",
            "Bancolombia",
            "Bancolombia",
            "Recibiste un pago por $2.500",
            now - 3 * 86_400_000,
            null,
        ),
    )

    @Test
    fun filter_by_app_text_and_date() {
        assertEquals(1, filterCaptures(captures, HistoryFilter(app = "Nequi")).size)
        assertEquals(1, filterCaptures(captures, HistoryFilter(query = "1.000")).size)
        assertEquals(1, filterCaptures(captures, HistoryFilter(query = "bancolombia")).size)
        val date = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(Date(captures[0].epochMs))
        assertEquals(1, filterCaptures(captures, HistoryFilter(query = date)).size)
        assertTrue(filterCaptures(captures, HistoryFilter(query = "nada")).isEmpty())
    }

    @Test
    fun freshness_buckets() {
        assertEquals(Freshness.None, freshness(null, now))
        assertEquals(Freshness.JustNow, freshness(now - 30_000, now))
        assertEquals(Freshness.Minutes(5), freshness(now - 5 * 60_000, now))
        assertEquals(Freshness.Hours(2), freshness(now - 2 * 3_600_000, now))
        assertEquals(Freshness.Days(3), freshness(now - 3 * 86_400_000, now))
    }
}
