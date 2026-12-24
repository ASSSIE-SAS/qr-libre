package co.asssie.qrlibre.domain.gmf

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebitDedupeTest {
    private val base = RadarDebit("nequi", 100_000L, 1_000_000L, "notification")
    private val existing = listOf(base)

    @Test fun sameEntityAndAmountWithinWindowIsDuplicate() {
        assertTrue(isDuplicateDebit(existing, RadarDebit("nequi", 100_000L, 1_120_000L, "email")))
    }
    @Test fun windowBoundaryIsInclusiveAndOneMsAfterIsNot() {
        assertTrue(isDuplicateDebit(existing, base.copy(occurredAtMs = 1_120_000L)))
        assertFalse(isDuplicateDebit(existing, base.copy(occurredAtMs = 1_120_001L)))
    }
    @Test fun differentAmountOrEntityIsNotDuplicate() {
        assertFalse(isDuplicateDebit(existing, base.copy(amountMinor = 99_999L)))
        assertFalse(isDuplicateDebit(existing, base.copy(entityKey = "bancolombia")))
    }
}
