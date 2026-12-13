package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mirrored row must be a credit the "Hoy" hero can count and the history
 * can label. 0.8.10 changed the body wording here; this pins both sides.
 */
class EmailHistoryRowTest {

    private fun observation(provider: String) = EmailObservation(
        seq = 7,
        provider = provider,
        amountMinor = 60_000,
        currency = "COP",
        occurredAt = "2026-12-12T13:31:00-05:00",
        status = ObservationStatus.VERIFIED,
    )

    @Test
    fun the_nequi_row_is_a_credit_with_its_amount() {
        val row = emailHistoryRow(observation("Nequi"))
        assertEquals(NoticeKind.CREDIT, classifyNotice(row.packageName, row.title, row.body))
        assertEquals(60_000L, parsePaymentNotice(row.packageName, row.title, row.body)?.amountMinor)
        assertTrue(emailObservationHandling(observation("Nequi")).recordAsVerified)
    }

    @Test
    fun another_banks_row_is_also_a_credit_with_its_amount() {
        val row = emailHistoryRow(observation("Bancolombia"))
        assertEquals(NoticeKind.CREDIT, classifyNotice(row.packageName, row.title, row.body))
        assertEquals(60_000L, parsePaymentNotice(row.packageName, row.title, row.body)?.amountMinor)
    }
}
