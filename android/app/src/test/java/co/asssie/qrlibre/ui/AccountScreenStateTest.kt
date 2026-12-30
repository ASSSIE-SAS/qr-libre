package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.account.AccountGateway
import co.asssie.qrlibre.data.network.AccountActionResult
import co.asssie.qrlibre.data.network.AccountDeletionResult
import co.asssie.qrlibre.data.network.AccountMerchant
import co.asssie.qrlibre.data.network.AccountProfile
import co.asssie.qrlibre.data.network.AccountProfileResult
import co.asssie.qrlibre.data.preferences.StoredAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountScreenStateTest {
    private val job = Job()
    private val scope = CoroutineScope(job + Dispatchers.Unconfined)
    private val local = FakeAccountLocalStore()
    private val gateway = FakeAccountGateway()
    private val state = AccountScreenState(scope, local, gateway)

    private fun settle() = runBlocking { job.children.toList().joinAll() }

    private fun loadedProfile(
        name: String,
        merchant: AccountMerchant? = null,
    ) = AccountProfile(
        accountId = "acc-1",
        email = "ana@example.com",
        displayName = name,
        merchant = merchant,
    )

    @Test
    fun loadingTheProfileDoesNotOverwriteTheNameBeingEdited() {
        state.openNameEditor()
        state.updateNameDraft("Luis")
        gateway.accountMeResult = AccountProfileResult.Success(loadedProfile("Pedro"))

        state.retryLoadProfile()
        settle()

        assertEquals("Luis", state.nameDraft)
        assertTrue(state.editingName)
        assertEquals("Ana", state.name)
        assertEquals("Pedro", local.savedProfileName)

        state.cancelNameEditing()
        assertEquals("Pedro", state.name)
        assertEquals("Pedro", state.nameDraft)
    }

    @Test
    fun aFailedNameSaveKeepsTheDraftAndTheDialogOpen() {
        state.openNameEditor()
        state.updateNameDraft("Luis")
        gateway.updateNameResult = AccountProfileResult.Unavailable

        state.saveName()
        settle()

        assertEquals("Luis", gateway.updatedName)
        assertEquals("Luis", state.nameDraft)
        assertTrue(state.editingName)
        assertEquals(AccountProfileResult.Unavailable, state.nameError)
        assertFalse(state.nameSaving)
        assertFalse(state.saved)
        assertEquals("Ana", state.savedName)
    }

    @Test
    fun aSuccessfulNameSaveClosesTheDialogAndMarksSaved() {
        state.openNameEditor()
        state.updateNameDraft("Luis")
        gateway.updateNameResult = AccountProfileResult.Success(loadedProfile("Luis"))

        state.saveName()
        settle()

        assertFalse(state.editingName)
        assertFalse(state.nameSaving)
        assertNull(state.nameError)
        assertTrue(state.saved)
        assertEquals("Luis", state.name)
        assertEquals("Luis", state.nameDraft)
    }

    @Test
    fun retryLoadsTheProfileAgainAfterAFailure() {
        gateway.accountMeResult = AccountProfileResult.Unavailable
        state.retryLoadProfile()
        settle()

        assertEquals(1, gateway.accountMeCalls)
        assertEquals(AccountProfileResult.Unavailable, state.profileError)
        assertFalse(state.profileLoading)

        val merchant = AccountMerchant("merchant-1", "avisos@negocio.example")
        gateway.accountMeResult = AccountProfileResult.Success(loadedProfile("Pedro", merchant))
        state.retryLoadProfile()
        settle()

        assertEquals(2, gateway.accountMeCalls)
        assertNull(state.profileError)
        assertFalse(state.profileLoading)
        assertEquals("Pedro", state.name)
        assertEquals("avisos@negocio.example", accountValidationEmail(state.profile))
    }

    @Test
    fun avatarOnlyChangesWhenSavingItWorked() {
        state.beginAvatarSave()
        assertTrue(state.avatarSaving)
        state.finishAvatarSave(false)
        assertFalse(state.avatarSaving)
        assertTrue(state.avatarError)
        assertEquals(0, state.avatarKey)
        assertEquals(0, local.configNotifications)

        state.beginAvatarSave()
        state.finishAvatarSave(true)
        assertFalse(state.avatarError)
        assertEquals(1, state.avatarKey)
        assertEquals(1, local.configNotifications)
    }

    private class FakeAccountLocalStore : AccountLocalStore {
        var session: StoredAccount? = StoredAccount("acc-1", "ana@example.com", "Ana", "qru_token")
        var storedName: String? = "Ana"
        var storedEmail: String? = "ana@example.com"
        var savedProfileName: String? = null
        var savedProfileEmail: String? = null
        var configNotifications = 0

        override fun session(): StoredAccount? = session

        override fun clearSession() {
            session = null
        }

        override fun updateSessionName(name: String) = Unit

        override fun profileName(): String? = storedName

        override fun profileEmail(): String? = storedEmail

        override fun saveProfileEmail(email: String) {
            storedEmail = email
            savedProfileEmail = email
        }

        override fun saveProfileName(name: String) {
            storedName = name
            savedProfileName = name
        }

        override fun clearProfileAccountCache() = Unit

        override fun clearProfile() = Unit

        override fun clearDevice() = Unit

        override fun clearSync() = Unit

        override fun stopEmailWatch() = Unit

        override fun resetEmailCursor() = Unit

        override fun notifyConfigChanged() {
            configNotifications += 1
        }
    }

    private class FakeAccountGateway : AccountGateway {
        var accountMeResult: AccountProfileResult = AccountProfileResult.Unavailable
        var updateNameResult: AccountProfileResult = AccountProfileResult.Unavailable
        var accountMeCalls = 0
        var updatedName: String? = null

        override fun accountMe(token: String): AccountProfileResult {
            accountMeCalls += 1
            return accountMeResult
        }

        override fun updateAccountName(
            token: String,
            displayName: String,
        ): AccountProfileResult {
            updatedName = displayName
            return updateNameResult
        }

        override fun unlinkMerchant(token: String): AccountActionResult = AccountActionResult.Unavailable

        override fun logoutAccount(token: String): Boolean = false

        override fun requestDeletion(token: String): AccountDeletionResult = AccountDeletionResult.Unavailable

        override fun confirmDeletion(
            token: String,
            code: String,
        ): AccountDeletionResult = AccountDeletionResult.Unavailable
    }
}
