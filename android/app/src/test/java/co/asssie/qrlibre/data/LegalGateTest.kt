package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.domain.LegalGate

class LegalGateTest {
    @Test fun the_legal_version_matches_the_receipt_validation_update() {
        assertEquals(3, LegalGate.LEGAL_VERSION)
    }

    @Test fun no_acceptance_blocks_data_features() {
        assertFalse(LegalGate.canUseDataFeatures(0))
        assertTrue(LegalGate.needsAcceptance(0))
    }

    @Test fun the_current_version_allows_data_features() {
        assertTrue(LegalGate.canUseDataFeatures(LegalGate.LEGAL_VERSION))
        assertFalse(LegalGate.needsAcceptance(LegalGate.LEGAL_VERSION))
    }

    @Test fun an_older_version_needs_acceptance_again() {
        assertTrue(LegalGate.needsAcceptance(LegalGate.LEGAL_VERSION - 1))
    }
}
