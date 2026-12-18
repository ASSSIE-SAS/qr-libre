package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.NoticeKind
import org.junit.Assert.assertEquals
import org.junit.Test

class VerifiedCreditTest {

    private fun capture(
        epochMs: Long,
        verified: Boolean,
        source: CaptureSource = CaptureSource.NOTIFICATION,
        kind: NoticeKind = NoticeKind.CREDIT,
    ): Capture = Capture(
        id = epochMs,
        packageName = "com.nequi.MobileApp",
        app = "Nequi",
        title = "Bre-B",
        body = "Te enviaron \$1000.",
        epochMs = epochMs,
        source = source,
        verified = verified,
    ).also { classifyCache[it.id] = kind }

    private val classifyCache = mutableMapOf<Long, NoticeKind>()

    private val classify: (Capture) -> NoticeKind = { classifyCache.getValue(it.id) }

    private val amountOf: (Capture) -> Long? = { it.epochMs }

    @Test
    fun onlyVerifiedCreditsContributeToTheTotal() {
        val captures = listOf(
            capture(100, verified = true),
            capture(200, verified = false),
            capture(300, verified = false, source = CaptureSource.IMPORTED),
            capture(400, verified = true, source = CaptureSource.EMAIL),
        )

        assertEquals(listOf(100L, 400L), verifiedCreditMinor(captures, classify, amountOf))
    }

    @Test
    fun aCreditFromAnUnverifiedProviderIsExcluded() {
        val captures = listOf(
            capture(100, verified = true),
            capture(200, verified = false, source = CaptureSource.NOTIFICATION),
        )

        assertEquals(listOf(100L), verifiedCreditMinor(captures, classify, amountOf))
    }

    @Test
    fun aDebitNeverContributesEvenWhenVerified() {
        val captures = listOf(
            capture(100, verified = true, kind = NoticeKind.DEBIT),
            capture(200, verified = true),
        )

        assertEquals(listOf(200L), verifiedCreditMinor(captures, classify, amountOf))
    }

    @Test
    fun labelsDistinguishTheSource() {
        assertEquals(CaptureLabel.UNVERIFIED, captureLabel(capture(1, verified = false)))
        assertEquals(CaptureLabel.IMPORTED, captureLabel(capture(2, false, CaptureSource.IMPORTED)))
        assertEquals(CaptureLabel.EMAIL, captureLabel(capture(3, true, CaptureSource.EMAIL)))
        assertEquals(CaptureLabel.NONE, captureLabel(capture(4, verified = true)))
    }

    @Test
    fun anUnverifiedEmailRowIsLabelledUnverifiedAndNotCounted() {
        val email = capture(500, verified = false, source = CaptureSource.EMAIL)

        assertEquals(CaptureLabel.UNVERIFIED, captureLabel(email))
        assertEquals(emptyList<Long>(), verifiedCreditMinor(listOf(email), classify, amountOf))
    }

    @Test
    fun aVerifiedReceiptIsLabelledReceiptAndContributesToTheTotal() {
        val receipt = capture(600, verified = true, source = CaptureSource.RECEIPT)

        assertEquals(CaptureLabel.RECEIPT, captureLabel(receipt))
        assertEquals(R.string.history_label_receipt, captureLabelText(CaptureLabel.RECEIPT))
        assertEquals(listOf(600L), verifiedCreditMinor(listOf(receipt), classify, amountOf))
    }

    @Test
    fun receiptSourceWireValueRoundTrips() {
        assertEquals("receipt", CaptureSource.RECEIPT.wire)
        assertEquals(CaptureSource.RECEIPT, CaptureSource.fromWire("receipt"))
    }
}
