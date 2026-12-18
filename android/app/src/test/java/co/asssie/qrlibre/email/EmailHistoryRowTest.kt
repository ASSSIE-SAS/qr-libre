package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mirrored row must be a credit the "Hoy" hero can count and the history
 * can label. 0.8.10 changed the body wording here; this pins both sides.
 */
class EmailHistoryRowTest {

    private fun observation(
        provider: String,
        direction: String = "credit",
        status: ObservationStatus = ObservationStatus.VERIFIED,
    ) = EmailObservation(
        seq = 7,
        provider = provider,
        amountMinor = 60_000,
        currency = "COP",
        occurredAt = "2026-12-12T13:31:00-05:00",
        status = status,
        direction = direction,
    )

    @Test
    fun the_nequi_row_is_a_credit_with_its_amount() {
        val row = emailHistoryRow(observation("Nequi"))!!
        assertEquals(NoticeKind.CREDIT, classifyNotice(row.packageName, row.title, row.body))
        assertEquals(60_000L, parsePaymentNotice(row.packageName, row.title, row.body)?.amountMinor)
        assertTrue(emailObservationHandling(observation("Nequi")).recordAsVerified)
    }

    @Test
    fun another_banks_row_is_also_a_credit_with_its_amount() {
        val row = emailHistoryRow(observation("Bancolombia"))!!
        assertEquals(NoticeKind.CREDIT, classifyNotice(row.packageName, row.title, row.body))
        assertEquals(60_000L, parsePaymentNotice(row.packageName, row.title, row.body)?.amountMinor)
    }

    @Test
    fun aDebitObservationDoesNotProduceACreditRow() {
        assertNull(emailHistoryRow(observation("Bancolombia", direction = "debit")))
        assertNull(
            emailHistoryRow(
                observation(
                    "Bancolombia",
                    direction = "debit",
                    status = ObservationStatus.UNVERIFIED,
                ),
            ),
        )
    }

    @Test
    fun theHistoryMirrorKeepsOnlyCreditObservations() {
        val credit = observation("Nequi").copy(seq = 1)
        val verifiedDebit = observation("Nequi", direction = "debit").copy(seq = 2)
        val unverifiedDebit = observation(
            "Nequi",
            direction = "debit",
            status = ObservationStatus.UNVERIFIED,
        ).copy(seq = 3)

        val entries = emailHistoryEntries(listOf(credit, verifiedDebit, unverifiedDebit))

        assertEquals(listOf(1L), entries.map { it.observation.seq })
        assertEquals("Te enviaron \$600.", entries.single().row.body)
    }
}
