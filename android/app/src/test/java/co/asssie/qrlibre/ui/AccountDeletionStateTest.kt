package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.AccountDeletionResult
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

class AccountDeletionStateTest {
    private val job = Job()
    private var requestResult = AccountDeletionResult.CodeSent
    private var confirmResult = AccountDeletionResult.Deleted
    private var confirmedCode: String? = null
    private var deleted = 0
    private var unauthorized = 0

    private val state =
        AccountDeletionState(
            scope = CoroutineScope(job + Dispatchers.Unconfined),
            calls =
                AccountDeletionCalls(
                    requestCode = { requestResult },
                    confirm = { code ->
                        confirmedCode = code
                        confirmResult
                    },
                ),
            onDeleted = { deleted += 1 },
            onUnauthorized = { unauthorized += 1 },
        )

    private fun settle() = runBlocking { job.children.toList().joinAll() }

    private fun reachCodeStep() {
        state.open()
        state.requestCode()
        settle()
        assertEquals(AccountDeletionStep.EnterCode, state.step)
    }

    @Test
    fun theHappyPathClearsLocalDataOnlyAfterTheServerConfirms() {
        reachCodeStep()
        assertEquals(0, deleted)
        assertFalse(state.canConfirm)

        state.updateCode("12 34x56 789")
        assertEquals("123456", state.code)
        assertTrue(state.canConfirm)
        state.confirm()
        settle()

        assertEquals("123456", confirmedCode)
        assertEquals(1, deleted)
        assertEquals(AccountDeletionStep.Hidden, state.step)
    }

    @Test
    fun aWrongCodeKeepsEverythingAndAllowsARetry() {
        confirmResult = AccountDeletionResult.WrongCode
        reachCodeStep()
        state.updateCode("000000")
        state.confirm()
        settle()

        assertEquals(0, deleted)
        assertEquals(AccountDeletionStep.EnterCode, state.step)
        assertEquals(R.string.account_register_invalid_code, state.error)
        state.updateCode("111111")
        assertNull(state.error)
        assertTrue(state.canConfirm)
    }

    @Test
    fun aFailedRequestStaysOnTheExplanation() {
        requestResult = AccountDeletionResult.Unavailable
        state.open()
        state.requestCode()
        settle()

        assertEquals(AccountDeletionStep.Explain, state.step)
        assertEquals(R.string.account_register_unavailable, state.error)
        assertEquals(0, deleted)
    }

    @Test
    fun anEndedSessionClosesTheFlowWithoutDeleting() {
        confirmResult = AccountDeletionResult.Unauthorized
        reachCodeStep()
        state.updateCode("123456")
        state.confirm()
        settle()

        assertEquals(AccountDeletionStep.Hidden, state.step)
        assertEquals(1, unauthorized)
        assertEquals(0, deleted)
    }
}
