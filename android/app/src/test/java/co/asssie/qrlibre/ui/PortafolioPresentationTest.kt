package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.gmf.AccountUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
