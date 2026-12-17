package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.domain.gmf.AccountUsage
import co.asssie.qrlibre.domain.gmf.RadarDebit
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortafolioPresentationTest {
    private fun usage(key: String, remaining: Long?, configured: Boolean = true) =
        AccountUsage(key, 0L, remaining, remaining, 0L, configured)

    @Test fun cupoStatusCoversAllStates() {
        assertEquals(CupoStatus.REMAINING, cupoStatus(usage("a", 100L)))
        assertEquals(CupoStatus.EXHAUSTED, cupoStatus(usage("a", 0L)))
        assertEquals(CupoStatus.NO_EXEMPTION, cupoStatus(usage("a", null)))
        assertEquals(CupoStatus.NOT_CONFIGURED, cupoStatus(usage("a", null, configured = false)))
    }

    @Test fun limitingUsagePicksSmallestPositiveRemaining() {
        val picked = limitingUsage(listOf(usage("a", 500L), usage("b", 200L), usage("c", 0L), usage("d", null)))
        assertEquals("b", picked?.entityKey)
        assertNull(limitingUsage(listOf(usage("c", 0L), usage("d", null))))
    }

    @Test fun markedQuestionIsOnlyForOtherBanks() {
        assertFalse(showsMarkedQuestion("nequi"))
        assertFalse(showsMarkedQuestion("daviplata"))
        assertTrue(showsMarkedQuestion("bancolombia"))
    }

    @Test fun movementStampReadsInBogotaTime() {
        assertEquals("15/12 12:00", formatMovementStamp(1_797_354_000_000L, ZoneId.of("America/Bogota")))
    }

    @Test fun emailCoverageNoteShowsWithoutValidatedEmailInFullEdition() {
        assertTrue(showsEmailCoverageNote(lite = false, emailEnabled = false, hasToken = false))
        assertTrue(showsEmailCoverageNote(lite = false, emailEnabled = true, hasToken = false))
        assertFalse(showsEmailCoverageNote(lite = false, emailEnabled = true, hasToken = true))
        assertFalse(showsEmailCoverageNote(lite = true, emailEnabled = false, hasToken = false))
        assertFalse(showsEmailCoverageNote(lite = true, emailEnabled = true, hasToken = true))
    }

    @Test fun spentForUsesUsageOrSumsMovements() {
        val configured = AccountUsage("a", 500L, null, null, 10L, true)
        val movements = listOf(
            RadarDebit("a", 120L, 1L),
            RadarDebit("a", 280L, 2L),
        )
        assertEquals(500L, spentFor(configured, movements))
        assertEquals(400L, spentFor(null, movements))
        assertEquals(0L, spentFor(null, emptyList()))
    }

    @Test fun monthCreditsByAccountSumsVerifiedCreditsPerBank() {
        val rows = listOf(
            Capture(
                id = 1,
                packageName = NEQUI_PACKAGE,
                app = "Nequi",
                title = "Bre-B",
                body = "Te enviaron \$1.000.",
                epochMs = 1_000L,
                verified = true,
            ),
            Capture(
                id = 2,
                packageName = EMAIL_MIRROR_PACKAGE,
                app = "Bancolombia",
                title = "Bancolombia",
                body = "Te enviaron \$500.",
                epochMs = 2_000L,
                source = CaptureSource.EMAIL,
                verified = true,
            ),
            Capture(
                id = 3,
                packageName = EMAIL_MIRROR_PACKAGE,
                app = "Bancolombia",
                title = "Bancolombia",
                body = "Te enviaron \$700.",
                epochMs = 3_000L,
                source = CaptureSource.EMAIL,
                verified = false,
            ),
        )

        val byAccount = monthCreditsByAccount(rows)

        assertEquals(100_000L, byAccount.getValue("nequi").totalMinor)
        assertEquals(1L, byAccount.getValue("nequi").count)
        assertEquals(50_000L, byAccount.getValue("bancolombia").totalMinor)
        assertEquals(1L, byAccount.getValue("bancolombia").count)
    }
}
