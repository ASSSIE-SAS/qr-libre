package co.asssie.qrlibre.data

import co.asssie.qrlibre.email.emailBankLabel
import co.asssie.qrlibre.email.emailHistoryRow
import co.asssie.qrlibre.email.observationEpochMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.domain.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice

/**
 * The row the email watch mirrors into the local history must keep a shape the
 * app already classifies and reads, or Home and History would show a credit the
 * rest of the app cannot recognise. Nequi keeps its exact push shape; every
 * other bank goes through the synthetic mirror package.
 */
class EmailWatchHistoryTest {

    private fun observation(provider: String, amountMinor: Long) = EmailObservation(
        seq = 1,
        provider = provider,
        amountMinor = amountMinor,
        currency = "COP",
        occurredAt = null,
        status = ObservationStatus.UNVERIFIED,
    )

    @Test
    fun mirroredNequiRowStaysAnIncomingNequiCredit() {
        val row = emailHistoryRow(observation("Nequi", 777_700))!!
        assertEquals("com.nequi.MobileApp", row.packageName)
        assertEquals("Bre-B", row.title)
        assertEquals("Te enviaron $7.777.", row.body)

        assertEquals(NoticeKind.CREDIT, classifyNotice(row.packageName, row.title, row.body))
        val notice = parsePaymentNotice(row.packageName, row.title, row.body)
        assertEquals(777_700L, notice?.amountMinor)
        assertEquals("Nequi", notice?.provider)
    }

    @Test
    fun mirroredBancolombiaRowIsAnIncomingCreditOfThatBank() {
        val row = emailHistoryRow(observation("Bancolombia", 1_250_000))!!
        assertEquals(EMAIL_MIRROR_PACKAGE, row.packageName)
        assertEquals("Bancolombia", row.app)
        assertEquals("Te enviaron $12.500.", row.body)

        assertEquals(NoticeKind.CREDIT, classifyNotice(row.packageName, row.title, row.body))
        val notice = parsePaymentNotice(row.packageName, row.title, row.body)
        assertEquals(1_250_000L, notice?.amountMinor)
        assertEquals("Bancolombia", notice?.provider)
    }

    @Test
    fun aMirroredRowNeverTurnsOutgoingWordingIntoACredit() {
        val body = "Te enviaron $12.500. Pagaste con Bre-B."
        assertEquals(NoticeKind.DEBIT, classifyNotice(EMAIL_MIRROR_PACKAGE, "Bancolombia", body))
        assertNull(parsePaymentNotice(EMAIL_MIRROR_PACKAGE, "Bancolombia", body))
    }

    @Test
    fun observationTimeReadsTheBankIsoAndTheServerText() {
        val iso = observationEpochMillis("2026-12-10T06:51:00-05:00", 0)
        val serverText = observationEpochMillis("2026-12-10 11:51:00+00", 0)
        assertEquals(iso, serverText)
        assertEquals(1_796_903_460_000, iso)
    }

    @Test
    fun observationTimeFallsBackOnlyWhenTheValueIsUnusable() {
        assertEquals(7L, observationEpochMillis(null, 7))
        assertEquals(7L, observationEpochMillis("  ", 7))
        assertEquals(7L, observationEpochMillis("no es una fecha", 7))
    }

    @Test
    fun anUnknownPackageStillIsNotACredit() {
        assertEquals(NoticeKind.UNKNOWN, classifyNotice("com.otro.banco", "Bre-B", "Te enviaron $9.000."))
    }

    @Test
    fun knownBanksKeepTheirOwnSpelling() {
        assertEquals("Nequi", emailBankLabel(" NEQUI "))
        assertEquals("Bancolombia", emailBankLabel("bancolombia"))
    }

    @Test
    fun anUnknownBankNameIsCleanedAndCut() {
        assertEquals("Banco Ejemplo", emailBankLabel("Banco Ejemplo"))
        assertEquals("Banco scriptalert1script", emailBankLabel("Banco <script>alert(1)</script>"))
        assertEquals(32, emailBankLabel("B".repeat(200)).length)
        assertEquals("Banco", emailBankLabel("  <>  "))
    }

    @Test
    fun anUnknownBankRowShowsTheCleanedName() {
        val row = emailHistoryRow(observation("Banco\n<b>X</b>", 100_000))!!
        assertEquals("BancobXb", row.title)
    }
}
