package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.network.AccountSession
import co.asssie.qrlibre.data.network.AccountVerifyResult
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.RequestCodeResult
import co.asssie.qrlibre.data.preferences.StoredAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRegistrationStateTest {
    private class FakeAccountClient : BackendClient("https://example.invalid") {
        var requestResult: RequestCodeResult = RequestCodeResult.Sent
        var verifyResult: AccountVerifyResult = AccountVerifyResult.InvalidCode
        var requestCount = 0
        var verifyCount = 0

        override fun requestAccountCode(email: String): RequestCodeResult {
            requestCount += 1
            return requestResult
        }

        override fun verifyAccountCode(
            email: String,
            code: String,
        ): AccountVerifyResult {
            verifyCount += 1
            return verifyResult
        }
    }

    private fun state(
        client: FakeAccountClient,
        persisted: MutableList<StoredAccount>,
        saveResult: Boolean = true,
    ): AccountRegistrationState =
        AccountRegistrationState(
            scope = CoroutineScope(Dispatchers.Unconfined),
            client = client,
            persistAccount = { account ->
                persisted += account
                saveResult
            },
            ioDispatcher = Dispatchers.Unconfined,
        )

    @Test
    fun sentCodeMapsAndSuccessfulVerifyPersistsSession() {
        val client = FakeAccountClient()
        val persisted = mutableListOf<StoredAccount>()
        val state = state(client, persisted)
        val session =
            AccountSession(
                accountId = "acc-1",
                email = "personal@example.com",
                token = "qru_secret",
                displayName = "Ana",
            )
        client.verifyResult = AccountVerifyResult.Success(session)
        var sentCallbacks = 0
        var registered = 0

        state.updateEmail(" Personal@Example.com ")
        state.sendCode(0) { sentCallbacks += 1 }
        assertTrue(state.codeSent)
        assertEquals(60, state.resendRemaining)
        assertEquals(AccountRegistrationFeedback.CodeSent, state.feedback)
        assertEquals(1, sentCallbacks)

        state.updateOtp("12a-34567")
        assertEquals("123456", state.otp)
        state.verifyCode { registered += 1 }

        assertEquals(1, client.verifyCount)
        assertEquals(1, registered)
        assertEquals(
            listOf(
                StoredAccount(
                    accountId = "acc-1",
                    email = "personal@example.com",
                    displayName = "Ana",
                    token = "qru_secret",
                ),
            ),
            persisted,
        )
    }

    @Test
    fun verifyWithoutDisplayNameFallsBackToEmailLocalPart() {
        val client = FakeAccountClient()
        val persisted = mutableListOf<StoredAccount>()
        val state = state(client, persisted)
        client.verifyResult =
            AccountVerifyResult.Success(
                AccountSession("acc-1", "personal@example.com", "qru_secret", null),
            )
        state.updateEmail("personal@example.com")
        state.updateOtp("123456")

        state.verifyCode {}

        assertEquals("personal", persisted.single().displayName)
    }

    @Test
    fun invalidCodeAndUnavailableMapErrorsWithoutPersisting() {
        val client = FakeAccountClient()
        val persisted = mutableListOf<StoredAccount>()
        val state = state(client, persisted)
        client.verifyResult = AccountVerifyResult.InvalidCode
        state.updateEmail("personal@example.com")
        state.updateOtp("123456")

        state.verifyCode {}

        assertEquals(AccountRegistrationError.CodeInvalid, state.error)
        assertTrue(persisted.isEmpty())

        client.verifyResult = AccountVerifyResult.Unavailable
        state.verifyCode {}
        assertEquals(AccountRegistrationError.Unavailable, state.error)
    }

    @Test
    fun disabledAndRateLimitedMapErrors() {
        val client = FakeAccountClient()
        val persisted = mutableListOf<StoredAccount>()
        val state = state(client, persisted)
        state.updateEmail("personal@example.com")

        client.requestResult = RequestCodeResult.Disabled
        state.sendCode(0) {}
        assertEquals(AccountRegistrationError.Disabled, state.error)
        assertFalse(state.codeSent)

        client.requestResult = RequestCodeResult.RateLimited(30)
        state.sendCode(0) {}
        assertEquals(AccountRegistrationError.RateLimited(30), state.error)
        assertEquals(0, persisted.size)
    }

    @Test
    fun sendLimitStopsBeforeRequestingACode() {
        val client = FakeAccountClient()
        val persisted = mutableListOf<StoredAccount>()
        val state = state(client, persisted)
        state.updateEmail("personal@example.com")

        state.sendCode(OTP_SEND_LIMIT) {}

        assertEquals(AccountRegistrationError.SendLimitReached, state.error)
        assertEquals(0, client.requestCount)
    }

    @Test
    fun failedSaveReportsSaveFailedWithoutCallingRegistered() {
        val client = FakeAccountClient()
        val persisted = mutableListOf<StoredAccount>()
        val state = state(client, persisted, saveResult = false)
        client.verifyResult =
            AccountVerifyResult.Success(
                AccountSession("acc-1", "personal@example.com", "qru_secret", "Ana"),
            )
        state.updateEmail("personal@example.com")
        state.updateOtp("123456")
        var registered = false

        state.verifyCode { registered = true }

        assertEquals(AccountRegistrationError.SaveFailed, state.error)
        assertFalse(registered)
        assertNull(state.feedback)
    }
}
