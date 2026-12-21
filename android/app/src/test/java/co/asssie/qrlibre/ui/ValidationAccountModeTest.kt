package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.PairResult
import co.asssie.qrlibre.data.network.PairedDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationAccountModeTest {
    @Test
    fun validationModeFollowsAccountSession() {
        assertEquals(ValidationMode.LEGACY, validationMode(hasAccount = false))
        assertEquals(ValidationMode.ACCOUNT, validationMode(hasAccount = true))
    }

    @Test
    fun accountModeDoesNotRememberLegacyValidationEmail() {
        val account = validationMode(hasAccount = true) == ValidationMode.ACCOUNT
        val legacy = validationMode(hasAccount = false) == ValidationMode.ACCOUNT
        assertFalse(shouldRememberLegacyValidationEmail(hasAccount = account))
        assertTrue(shouldRememberLegacyValidationEmail(hasAccount = legacy))
    }

    @Test
    fun merchantConflictMapsToDedicatedMessageWithoutSuccess() {
        assertEquals(R.string.validation_merchant_conflict, validationPairErrorRes(PairResult.Conflict))
        assertNull(
            validationPairErrorRes(
                PairResult.Success(
                    PairedDevice("device-1", "merchant-1", "qrd_tok"),
                ),
            ),
        )
        assertNull(validationPairErrorRes(PairResult.RateLimited(30)))
    }
}
