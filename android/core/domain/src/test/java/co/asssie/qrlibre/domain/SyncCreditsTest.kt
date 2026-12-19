package co.asssie.qrlibre.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCreditsTest {

    private fun capture(
        id: Long,
        pkg: String,
        app: String,
        title: String,
        body: String,
        epochMs: Long,
        verified: Boolean = true,
        source: CaptureSource = CaptureSource.NOTIFICATION,
        observationSeq: Long? = null,
    ) = Capture(
        id = id,
        packageName = pkg,
        app = app,
        title = title,
        body = body,
        epochMs = epochMs,
        verdict = null,
        source = source,
        verified = verified,
        observationSeq = observationSeq,
    )

    private val now = 1_797_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun keepsOnlyVerifiedCreditsAndUsesCanonicalUidAndFrameId() {
        val rows = listOf(
            capture(1, NEQUI_PACKAGE, "Nequi", "Bre-B", "Te enviaron \$5.000.", now - 1_000),
            capture(2, NEQUI_PACKAGE, "Nequi", "Envío de plata exitoso", "Enviaste \$5.000.", now - 2_000),
            capture(3, NEQUI_PACKAGE, "Nequi", "Bre-B", "Te enviaron \$5.000.", now - 3_000, verified = false),
            capture(
                4,
                EMAIL_MIRROR_PACKAGE,
                "Bancolombia",
                "Bancolombia",
                "Te enviaron \$7.000.",
                now - 4_000,
                source = CaptureSource.EMAIL,
                observationSeq = 42L,
            ),
        )

        val credits = syncCredits(rows, nowMs = now)

        assertEquals(
            listOf(
                SyncCredit(42L, "e:42", "Bancolombia", EMAIL_MIRROR_PACKAGE, now - 4_000, 700_000L),
                SyncCredit(1L, "n:1", "Nequi", NEQUI_PACKAGE, now - 1_000, 500_000L),
            ),
            credits,
        )
    }

    @Test
    fun dedupesNotificationAndEmailPairAndDropsOldRows() {
        val rows = listOf(
            capture(10, NEQUI_PACKAGE, "Nequi", "Bre-B", "Te enviaron \$5.000.", now - 10 * day),
            capture(
                11,
                EMAIL_MIRROR_PACKAGE,
                "Bancolombia",
                "Bancolombia",
                "Te enviaron \$5.000.",
                now - 10 * day - 5_000,
                source = CaptureSource.EMAIL,
                observationSeq = 7L,
            ),
            capture(12, NEQUI_PACKAGE, "Nequi", "Bre-B", "Te enviaron \$9.000.", now - 40 * day),
        )

        val credits = syncCredits(rows, nowMs = now)

        assertEquals(1, credits.size)
        assertEquals("n:10", credits.single().uid)
        assertEquals(500_000L, credits.single().amountMinor)
    }

    @Test
    fun legacyEmailWithoutObservationSeqGetsMirrorUid() {
        val row = capture(
            5,
            EMAIL_MIRROR_PACKAGE,
            "Bancolombia",
            "Bancolombia",
            "Te enviaron \$8.000.",
            now - 1_000,
            source = CaptureSource.EMAIL,
            observationSeq = null,
        )

        val credit = syncCredits(listOf(row), nowMs = now).single()

        assertEquals("m:5:${now - 1_000}", credit.uid)
        assertEquals(5L, credit.frameId)
    }

    @Test
    fun aReceiptWithObservationSeqUsesTheEmailIdentity() {
        val receipt = capture(
            20,
            NEQUI_PACKAGE,
            "Nequi",
            "Bre-B",
            "Te enviaron \$5.000.",
            now - 1_000,
            source = CaptureSource.RECEIPT,
            observationSeq = 77L,
        )

        val credit = syncCredits(listOf(receipt), nowMs = now).single()

        assertEquals("e:77", credit.uid)
        assertEquals(77L, credit.frameId)
    }

    @Test
    fun aReceiptWithoutObservationSeqFallsBackToNotificationIdentity() {
        val receipt = capture(
            21,
            NEQUI_PACKAGE,
            "Nequi",
            "Bre-B",
            "Te enviaron \$5.000.",
            now - 1_000,
            source = CaptureSource.RECEIPT,
            observationSeq = null,
        )

        val credit = syncCredits(listOf(receipt), nowMs = now).single()

        assertEquals("n:21", credit.uid)
        assertEquals(21L, credit.frameId)
    }

    @Test
    fun keepsNewestCreditsInAscendingOrderWhenLimitCapsTheBatch() {
        val rows = (1..5).map { i ->
            capture(
                i.toLong(),
                NEQUI_PACKAGE,
                "Nequi",
                "Bre-B",
                "Te enviaron \$${i}.000.",
                now - (500 - i) * 60_000L,
            )
        }

        val credits = syncCredits(rows, nowMs = now, limit = 2)

        assertEquals(listOf(4L, 5L), credits.map { it.frameId })
        assertTrue(credits[0].epochMs < credits[1].epochMs)
    }
}
