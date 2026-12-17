package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The segmented control has two tabs over one stored list. Both keep the
 * soundbox rule: only incoming money, so an outgoing transfer or a marketing
 * push stays stored but is never listed. Neither tab may reorder, duplicate
 * or invent rows.
 */
class HistoryTabTest {

    private val classify: (Capture) -> NoticeKind = { capture ->
        classifyNotice(capture.packageName, capture.title, capture.body)
    }

    private fun credit(id: Long) = Capture(
        id = id,
        packageName = "com.nequi.MobileApp",
        app = "Nequi",
        title = "Bre-B",
        body = "Te enviaron \$1.000.",
        epochMs = 1_000L + id,
    )

    private fun debit(id: Long) = Capture(
        id = id,
        packageName = "com.nequi.MobileApp",
        app = "Nequi",
        title = "Bre-B",
        body = "Envío de plata exitoso por \$1.000.",
        epochMs = 1_000L + id,
    )

    private fun marketing(id: Long) = Capture(
        id = id,
        packageName = "com.example.tienda",
        app = "Tienda",
        title = "Promoción",
        body = "50% de descuento hoy.",
        epochMs = 1_000L + id,
    )

    private val rows = listOf(
        debit(1),
        credit(2),
        marketing(3),
        credit(4),
        debit(5),
    )

    @Test
    fun theTodayTabShowsOnlyCreditsInStoredOrder() {
        val visible = visibleTabCaptures(rows, HistoryTab.TODAY, classify)

        assertEquals(listOf(2L, 4L), visible.map { it.id })
    }

    @Test
    fun theAllTabShowsOnlyCreditsInStoredOrder() {
        val visible = visibleTabCaptures(rows, HistoryTab.ALL, classify)

        assertEquals(listOf(2L, 4L), visible.map { it.id })
    }

    @Test
    fun theTodayTabPaintsNoPaymentCards() {
        assertFalse(
            "Hoy shows only the day's total; the cards belong to Historial",
            showsPaymentCards(HistoryTab.TODAY),
        )
    }

    @Test
    fun theAllTabPaintsTheVisibleRowsAsCards() {
        assertTrue(
            "Historial still paints its incoming rows as cards",
            showsPaymentCards(HistoryTab.ALL),
        )
    }

    @Test
    fun anEmptyHistoryStaysEmptyOnBothTabs() {
        HistoryTab.entries.forEach { tab ->
            assertEquals(
                "tab $tab must not invent rows",
                emptyList<Capture>(),
                visibleTabCaptures(emptyList(), tab, classify),
            )
        }
    }
}
