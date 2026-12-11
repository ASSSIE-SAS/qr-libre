package co.asssie.qrlibre.ui

import androidx.biometric.BiometricPrompt
import co.asssie.qrlibre.domain.BreBMerchant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Only the first code a merchant ever stores is saved without the device
 * check; every later save, delete or delete-then-scan goes through it. These
 * cases pin the rule and the wording chosen for each authentication error.
 */
class BreBConfirmTest {

    @Test
    fun aFreshMerchantSavesTheFirstCodeWithoutConfirmation() {
        assertFalse(breBSaveNeedsConfirmation(current = null, changedAt = null))
    }

    @Test
    fun replacingAStoredCodeNeedsConfirmation() {
        assertTrue(breBSaveNeedsConfirmation(current = "0002", changedAt = 1L))
    }

    @Test
    fun afterADeleteTheNextScanNeedsConfirmationEvenWithNoStoredCode() {
        // clearBreBCode() keeps the change date, so delete + scan cannot skip it.
        assertTrue(breBSaveNeedsConfirmation(current = null, changedAt = 1L))
    }

    @Test
    fun anInstallThatStoredACodeBeforeTheChangeDateStillNeedsConfirmation() {
        assertTrue(breBSaveNeedsConfirmation(current = "0002", changedAt = null))
    }

    @Test
    fun aCancelledOrTimedOutPromptShowsNoMessage() {
        assertNull(breBAuthErrorFor(BiometricPrompt.ERROR_CANCELED))
        assertNull(breBAuthErrorFor(BiometricPrompt.ERROR_NEGATIVE_BUTTON))
        assertNull(breBAuthErrorFor(BiometricPrompt.ERROR_USER_CANCELED))
        assertNull(breBAuthErrorFor(BiometricPrompt.ERROR_TIMEOUT))
    }

    @Test
    fun aDeviceWithoutAScreenLockBlocksTheChange() {
        assertEquals(
            BreBAuthError.NO_SCREEN_LOCK,
            breBAuthErrorFor(BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL),
        )
    }

    @Test
    fun aLockoutSaysToWait() {
        assertEquals(BreBAuthError.LOCKED_OUT, breBAuthErrorFor(BiometricPrompt.ERROR_LOCKOUT))
        assertEquals(
            BreBAuthError.LOCKED_OUT,
            breBAuthErrorFor(BiometricPrompt.ERROR_LOCKOUT_PERMANENT),
        )
    }

    @Test
    fun hardwareAndEnrolmentFailuresAreReportedAsUnavailable() {
        val codes = listOf(
            BiometricPrompt.ERROR_HW_NOT_PRESENT,
            BiometricPrompt.ERROR_HW_UNAVAILABLE,
            BiometricPrompt.ERROR_NO_BIOMETRICS,
            BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
            BiometricPrompt.ERROR_NO_SPACE,
            BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED,
            BiometricPrompt.ERROR_VENDOR,
        )
        codes.forEach { code ->
            assertEquals("code $code", BreBAuthError.UNAVAILABLE, breBAuthErrorFor(code))
        }
    }

    @Test
    fun sameMerchantWithADifferentKeyFlagsAccountChange() {
        val current = BreBMerchant(name = "TIENDA DEMO", city = "BOGOTA", key = "3001234567")
        val next = BreBMerchant(name = "tienda demo", city = "BOGOTA", key = "3009998877")
        assertTrue(breBDestinationAccountChanged(current, next))
    }

    @Test
    fun sameMerchantAndSameKeyDoesNotFlagAccountChange() {
        val current = BreBMerchant(name = "TIENDA DEMO", city = "BOGOTA", key = "3001234567")
        val next = BreBMerchant(name = "TIENDA DEMO", city = "BOGOTA", key = "3001234567")
        assertFalse(breBDestinationAccountChanged(current, next))
    }

    @Test
    fun differentMerchantNameOrMissingKeysDoNotFlagAccountChange() {
        val a = BreBMerchant(name = "TIENDA UNO", city = "BOGOTA", key = "3001234567")
        val b = BreBMerchant(name = "TIENDA DOS", city = "BOGOTA", key = "3009998877")
        assertFalse(breBDestinationAccountChanged(a, b))

        val c = BreBMerchant(name = "TIENDA UNO", city = "BOGOTA", key = null)
        val d = BreBMerchant(name = "TIENDA UNO", city = "BOGOTA", key = null)
        assertFalse(breBDestinationAccountChanged(c, d))
    }
}
