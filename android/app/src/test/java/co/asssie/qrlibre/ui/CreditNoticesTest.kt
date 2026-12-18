package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.creditNotices
import org.junit.Assert.assertEquals
import org.junit.Test

class CreditNoticesTest {

    private val classify: (Capture) -> NoticeKind = { capture ->
        classifyNotice(capture.packageName, capture.title, capture.body)
    }

    private fun credit(id: Long, epochMs: Long = 1_000L + id) = Capture(
        id = id,
        packageName = "com.nequi.MobileApp",
        app = "Nequi",
        title = "Bre-B",
        body = "Te enviaron \$1.000.",
        epochMs = epochMs,
    )

    private fun debit(id: Long, epochMs: Long = 1_000L + id) = Capture(
        id = id,
        packageName = "com.nequi.MobileApp",
        app = "Nequi",
        title = "Bre-B",
        body = "Envío de plata exitoso por \$1.000.",
        epochMs = epochMs,
    )

    private fun marketing(id: Long, epochMs: Long = 1_000L + id) = Capture(
        id = id,
        packageName = "com.example.tienda",
        app = "Tienda",
        title = "Promoción",
        body = "50% de descuento hoy.",
        epochMs = epochMs,
    )

    @Test
    fun onlyCreditsStayVisible() {
        val rows = listOf(credit(1), debit(2), marketing(3), credit(4))

        val visible = creditNotices(rows, classify = classify)

        assertEquals(listOf(1L, 4L), visible.map { it.id })
    }

    @Test
    fun theOrderIsNeverChanged() {
        val rows = listOf(debit(9), credit(7), marketing(8), credit(5))

        assertEquals(listOf(7L, 5L), creditNotices(rows, classify = classify).map { it.id })
    }

    @Test
    fun anEmptyHistoryStaysEmpty() {
        assertEquals(emptyList<Capture>(), creditNotices(emptyList(), classify = classify))
    }

    @Test
    fun onlyCreditsSurviveWhenNothingIsACredit() {
        val rows = listOf(debit(1), marketing(2))

        assertEquals(emptyList<Capture>(), creditNotices(rows, classify = classify))
    }
}
