package co.asssie.qrlibre.ui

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
}
