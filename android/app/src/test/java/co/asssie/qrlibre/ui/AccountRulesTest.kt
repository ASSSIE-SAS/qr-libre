package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.network.AccountActionResult
import co.asssie.qrlibre.data.network.AccountMerchant
import co.asssie.qrlibre.data.network.AccountProfile
import co.asssie.qrlibre.data.network.AccountProfileResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRulesTest {
    @Test
    fun accountFieldsStayLockedWithoutAccount() {
        assertFalse(accountCanEdit(hasAccount = false))
        assertTrue(accountCanEdit(hasAccount = true))
    }

    @Test
    fun validationEmailDoesNotOverwriteAccountEmail() {
        assertFalse(shouldRememberLegacyValidationEmail(hasAccount = true))
        assertTrue(shouldRememberLegacyValidationEmail(hasAccount = false))
    }

    @Test
    fun blankCachedHeaderNameFallsBackToDefault() {
        assertNull(accountHeaderName("  "))
        assertNull(accountHeaderName(null))
        assertEquals("Ana", accountHeaderName(" Ana "))
    }

    @Test
    fun registrationCodeInputKeepsSixDigits() {
        assertEquals("123456", sanitizeRegistrationCode("12a-3456789"))
        assertEquals("", sanitizeRegistrationCode("abc"))
    }

    @Test
    fun validationEmailComesFromLinkedMerchant() {
        val linked =
            AccountProfile(
                accountId = "acc-1",
                email = "personal@example.com",
                displayName = "Ana",
                merchant = AccountMerchant("merchant-1", "avisos@example.com"),
            )
        assertEquals("avisos@example.com", accountValidationEmail(linked))
        assertNull(accountValidationEmail(linked.copy(merchant = null)))
        assertNull(accountValidationEmail(null))
    }

    @Test
    fun unlinkActionOnlyShownWithLinkedMerchant() {
        val linked =
            AccountProfile(
                accountId = "acc-1",
                email = "personal@example.com",
                displayName = "Ana",
                merchant = AccountMerchant("merchant-1", "avisos@example.com"),
            )
        assertTrue(accountHasLinkedMerchant(linked))
        assertFalse(accountHasLinkedMerchant(linked.copy(merchant = null)))
        assertFalse(accountHasLinkedMerchant(null))
    }

    @Test
    fun unlinkResultClearsDeviceOnlyOnDoneAndLocksOnlyOnUnauthorized() {
        assertTrue(accountUnlinkClearsDevice(AccountActionResult.Done))
        assertFalse(accountUnlinkClearsDevice(AccountActionResult.Unauthorized))
        assertFalse(accountUnlinkClearsDevice(AccountActionResult.Unavailable))
        assertTrue(accountUnlinkLocksSession(AccountActionResult.Unauthorized))
        assertFalse(accountUnlinkLocksSession(AccountActionResult.Done))
        assertFalse(accountUnlinkLocksSession(AccountActionResult.Unavailable))
    }

    @Test
    fun saveIsOnlyDirtyWhenTheNameChanges() {
        assertFalse(accountNameDirty("Ana", "Ana"))
        assertFalse(accountNameDirty(" Ana ", "Ana"))
        assertFalse(accountNameDirty("   ", "Ana"))
        assertTrue(accountNameDirty("Ana María", "Ana"))
    }

    @Test
    fun unauthorizedProfileLocksAccount() {
        assertTrue(accountLockedAfter(AccountProfileResult.Unauthorized))
        assertFalse(
            accountLockedAfter(
                AccountProfileResult.Success(
                    AccountProfile("acc-1", "personal@example.com", "Ana", null),
                ),
            ),
        )
    }
}
