package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.AccountDeletionResult
import co.asssie.qrlibre.data.network.confirmAccountDeletion
import co.asssie.qrlibre.data.network.requestAccountDeletion
import okhttp3.mockwebserver.MockResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountDeletionApiTest : BackendClientTestBase() {
    @Test
    fun requestPostsWithTheAccountTokenAndMapsEveryAnswer() {
        val expected =
            mapOf(
                202 to AccountDeletionResult.CodeSent,
                401 to AccountDeletionResult.Unauthorized,
                426 to AccountDeletionResult.UpgradeRequired,
                429 to AccountDeletionResult.RateLimited,
                // An older backend without the route must never look deleted.
                404 to AccountDeletionResult.Unavailable,
                503 to AccountDeletionResult.Unavailable,
            )
        expected.forEach { (status, result) ->
            server.enqueue(MockResponse().setResponseCode(status))
            assertEquals(result, client.requestAccountDeletion("qru_secret"))
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/v1/account/delete", request.path)
            assertEquals("Bearer qru_secret", request.getHeader("Authorization"))
        }
    }

    @Test
    fun confirmSendsTheCodeInTheBody() {
        server.enqueue(MockResponse().setResponseCode(204))
        assertEquals(AccountDeletionResult.Deleted, client.confirmAccountDeletion("qru_secret", " 123456 "))
        val request = server.takeRequest()
        assertEquals("/v1/account/delete/confirm", request.path)
        assertEquals("123456", JSONObject(request.body.readUtf8()).getString("code"))

        server.enqueue(MockResponse().setResponseCode(422))
        assertEquals(AccountDeletionResult.WrongCode, client.confirmAccountDeletion("qru_secret", "000000"))
    }

    @Test
    fun malformedCodesAndMissingSessionsNeverReachTheServer() {
        assertEquals(AccountDeletionResult.WrongCode, client.confirmAccountDeletion("qru_secret", "12345"))
        assertEquals(AccountDeletionResult.WrongCode, client.confirmAccountDeletion("qru_secret", "12345a"))
        assertEquals(AccountDeletionResult.Unauthorized, client.confirmAccountDeletion("", "123456"))
        assertEquals(AccountDeletionResult.Unauthorized, client.requestAccountDeletion(" "))
        assertEquals(0, server.requestCount)
    }
}
