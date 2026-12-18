package co.asssie.qrlibre.email

import co.asssie.qrlibre.domain.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.persistence.LegacyEmailRow
import co.asssie.qrlibre.data.network.ObservationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A history row mirrored as verified from an observation the server never
 * verified must be found again, so it stops counting toward the total.
 */
class EmailHistoryCorrectionTest {

    private fun observation(
        seq: Long,
        status: ObservationStatus,
        provider: String = "Nequi",
        occurredAt: String? = "2026-11-25T11:15:00-05:00",
        direction: String = "credit",
    ) = EmailObservation(
        seq = seq,
        provider = provider,
        amountMinor = 1_250_000,
        currency = "COP",
        occurredAt = occurredAt,
        status = status,
        direction = direction,
    )

    @Test
    fun onlyObservationsThatAreNotVerifiedAreDemoted() {
        val demotions = emailHistoryDemotions(
            listOf(
                observation(1, ObservationStatus.VERIFIED),
                observation(2, ObservationStatus.UNVERIFIED),
                observation(3, ObservationStatus.STALE),
                observation(4, ObservationStatus.parse("a-future-status")),
            ),
        )

        assertEquals(listOf(2L, 3L, 4L), demotions.map { it.seq })
    }

    @Test
    fun debitObservationsAreNeverDemoted() {
        val demotions = emailHistoryDemotions(
            listOf(
                observation(1, ObservationStatus.VERIFIED, direction = "debit"),
                observation(2, ObservationStatus.UNVERIFIED, direction = "debit"),
                observation(3, ObservationStatus.STALE, direction = "debit"),
                observation(4, ObservationStatus.VERIFIED),
                observation(5, ObservationStatus.UNVERIFIED),
            ),
        )

        assertEquals(listOf(5L), demotions.map { it.seq })
    }

    @Test
    fun anOldRowIsMatchedByTheExactShapeAndTimeItWasWrittenWith() {
        val nequi = emailHistoryDemotions(listOf(observation(7, ObservationStatus.UNVERIFIED)))
            .single()
        assertEquals(
            listOf(
                LegacyEmailRow(
                    packageName = "com.nequi.MobileApp",
                    title = "Bre-B",
                    body = "Te enviaron $12.500.",
                    epochMs = 1_795_623_300_000,
                ),
            ),
            nequi.legacy,
        )

        val other = emailHistoryDemotions(
            listOf(observation(8, ObservationStatus.UNVERIFIED, provider = "Bancolombia")),
        ).single()
        assertEquals(EMAIL_MIRROR_PACKAGE, other.legacy.single().packageName)
        assertEquals("Bancolombia", other.legacy.single().title)
    }

    @Test
    fun anOldRowStampedWithTheClockCannotBeMatchedButTheSeqStillCan() {
        listOf(null, "", "no es una fecha").forEach { occurredAt ->
            val demotion = emailHistoryDemotions(
                listOf(observation(9, ObservationStatus.UNVERIFIED, occurredAt = occurredAt)),
            ).single()
            assertEquals(9L, demotion.seq)
            assertTrue(demotion.legacy.isEmpty())
        }
    }

    @Test
    fun theWrittenTimeReadsEveryShapeAnEarlierParserAccepted() {
        assertEquals(setOf(1_795_623_300_000), writtenEpochMillis("2026-11-25T16:15:00Z"))
        assertEquals(setOf(1_795_623_300_000), writtenEpochMillis("2026-11-25T11:15:00-05:00"))
        // Only the current parser reads the database's text form.
        assertEquals(setOf(1_795_623_300_000), writtenEpochMillis("2026-11-25 16:15:00+00"))
        assertTrue(writtenEpochMillis(null).isEmpty())
        assertTrue(writtenEpochMillis("no es una fecha").isEmpty())
    }
}
