package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the single predicate behind both "Hoy" figures and the impostor warning.
 * The counter and the pesos must come from the same verified credit list, and a
 * notice that copies Nequi's wording from another package must be surfaced
 * without ever being summed.
 */
class HistoryTotalsTest {

    private val classify: (Capture) -> NoticeKind = { capture ->
        classifyNotice(capture.packageName, capture.title, capture.body)
    }

    private val amountOf: (Capture) -> Long? = { it.epochMs }

    private fun capture(
        epochMs: Long,
        verified: Boolean,
        packageName: String = NEQUI_PACKAGE,
        body: String = "Te enviaron \$1.000.",
        source: CaptureSource = CaptureSource.NOTIFICATION,
    ) = Capture(
        id = epochMs,
        packageName = packageName,
        app = "Nequi",
        title = "Nequi · Bre-B",
        body = body,
        epochMs = epochMs,
        source = source,
        verified = verified,
    )

    @Test
    fun theCounterAndTheTotalUseTheSameVerifiedCredits() {
        val rows = listOf(
            capture(epochMs = 100, verified = true),
            capture(epochMs = 200, verified = false),
            capture(
                epochMs = 300,
                verified = true,
                packageName = EMAIL_MIRROR_PACKAGE,
                source = CaptureSource.EMAIL,
            ),
            capture(
                epochMs = 400,
                verified = true,
                body = "Envío de plata exitoso por \$1.000.",
            ),
        )

        val totals = todayVerifiedTotals(rows, classify, amountOf)

        assertEquals("only the two verified credits count", 2, totals.count)
        assertEquals("the total is exactly those two amounts", 400L, totals.totalMinor)
    }

    @Test
    fun anUnverifiedCreditDoesNotMoveEitherFigure() {
        val rows = listOf(capture(epochMs = 200, verified = false))

        val totals = todayVerifiedTotals(rows, classify, amountOf)

        assertEquals(0, totals.count)
        assertEquals(0L, totals.totalMinor)
    }

    @Test
    fun aVerifiedCreditWithoutAParsedAmountStillCounts() {
        val totals = todayVerifiedTotals(
            listOf(capture(epochMs = 500, verified = true)),
            classify,
        ) { null }

        assertEquals("the verified row is counted", 1, totals.count)
        assertEquals("but it contributes no amount", 0L, totals.totalMinor)
    }

    @Test
    fun nequiWordingFromAnotherPackageIsFlagged() {
        val rows = listOf(
            capture(epochMs = 1, verified = false, packageName = "com.fake.nequi"),
        )

        assertTrue(hasNequiLookalike(rows))
    }

    @Test
    fun nequiWordingFromTheVerifiedPackageIsNotFlagged() {
        val rows = listOf(capture(epochMs = 1, verified = true))

        assertFalse(hasNequiLookalike(rows))
    }

    @Test
    fun aSideloadedPackageWithNequisNameIsFlagged() {
        val rows = listOf(
            capture(epochMs = 1, verified = false, packageName = NEQUI_PACKAGE),
        )

        assertTrue(hasNequiLookalike(rows))
    }

    @Test
    fun anUnverifiedImportedRowIsNotCalledAnImpostor() {
        val rows = listOf(
            capture(epochMs = 1, verified = false, source = CaptureSource.IMPORTED),
        )

        assertFalse(hasNequiLookalike(rows))
    }

    @Test
    fun theEmailMirrorIsNotFlagged() {
        val rows = listOf(
            capture(
                epochMs = 1,
                verified = true,
                packageName = EMAIL_MIRROR_PACKAGE,
                source = CaptureSource.EMAIL,
            ),
        )

        assertFalse(hasNequiLookalike(rows))
    }

    @Test
    fun unrelatedTextFromAnotherPackageIsNotFlagged() {
        val rows = listOf(
            capture(
                epochMs = 1,
                verified = false,
                packageName = "com.example.tienda",
                body = "50% de descuento hoy.",
            ),
        )

        assertFalse(hasNequiLookalike(rows))
    }

    @Test
    fun theWarningWordingIsExact() {
        assertEquals("Hay una app que se hace pasar por Nequi", NEQUI_LOOKALIKE_WARNING)
    }

    @Test
    fun matchingNotificationAndEmailWithinWindowCountOnce() {
        val rows = listOf(
            capture(epochMs = 100_000L, verified = true, body = "Te enviaron \$20.000."),
            capture(
                epochMs = 145_000L,
                verified = true,
                packageName = EMAIL_MIRROR_PACKAGE,
                body = "Te enviaron \$20.000.",
                source = CaptureSource.EMAIL,
            ),
        )

        val totals = todayVerifiedTotals(rows, classify) { 2_000_000L }

        assertEquals(1L, totals.count)
        assertEquals(2_000_000L, totals.totalMinor)
    }

    @Test
    fun emailArrivingFirstStillPairsWithNotification() {
        val rows = listOf(
            capture(
                epochMs = 100_000L,
                verified = true,
                packageName = EMAIL_MIRROR_PACKAGE,
                body = "Te enviaron \$20.000.",
                source = CaptureSource.EMAIL,
            ),
            capture(epochMs = 130_000L, verified = true, body = "Te enviaron \$20.000."),
        )

        val totals = todayVerifiedTotals(rows, classify) { 2_000_000L }

        assertEquals(1L, totals.count)
        assertEquals(2_000_000L, totals.totalMinor)
    }

    @Test
    fun matchingReceiptAndEmailWithinWindowCountOnce() {
        val rows = listOf(
            capture(
                epochMs = 100_000L,
                verified = true,
                body = "Te enviaron \$20.000.",
                source = CaptureSource.RECEIPT,
            ),
            capture(
                epochMs = 145_000L,
                verified = true,
                packageName = EMAIL_MIRROR_PACKAGE,
                body = "Te enviaron \$20.000.",
                source = CaptureSource.EMAIL,
            ),
        )

        val totals = todayVerifiedTotals(rows, classify) { 2_000_000L }

        assertEquals(1L, totals.count)
        assertEquals(2_000_000L, totals.totalMinor)
    }

    @Test
    fun twoDistinctSameAmountPaymentsCountSeparately() {
        val rows = listOf(
            capture(epochMs = 100_000L, verified = true, body = "Te enviaron \$20.000."),
            capture(epochMs = 150_000L, verified = true, body = "Te enviaron \$20.000."),
            capture(
                epochMs = 160_000L,
                verified = true,
                packageName = EMAIL_MIRROR_PACKAGE,
                body = "Te enviaron \$20.000.",
                source = CaptureSource.EMAIL,
            ),
            capture(
                epochMs = 500_000L,
                verified = true,
                packageName = EMAIL_MIRROR_PACKAGE,
                body = "Te enviaron \$20.000.",
                source = CaptureSource.EMAIL,
            ),
        )

        val totals = todayVerifiedTotals(rows, classify) { 2_000_000L }

        assertEquals(3L, totals.count)
        assertEquals(6_000_000L, totals.totalMinor)
    }
}
