package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.AccountActionResult
import co.asssie.qrlibre.data.network.AccountMerchant
import co.asssie.qrlibre.data.network.AccountProfile
import co.asssie.qrlibre.data.network.AccountProfileResult
import co.asssie.qrlibre.data.network.AccountSession
import co.asssie.qrlibre.data.network.AccountVerifyResult
import co.asssie.qrlibre.data.network.PairResult
import co.asssie.qrlibre.data.network.RequestCodeResult
import okhttp3.mockwebserver.MockResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendClientAccountAuthTest : BackendClientTestBase() {
    @Test
    fun requestAccountCode_postsAccountStartAndMaps202ToSent() {
        server.enqueue(MockResponse().setResponseCode(202))

        assertEquals(RequestCodeResult.Sent, client.requestAccountCode(" Personal@Example.com "))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/account/start", request.path)
        assertNull(request.getHeader("Authorization"))
        assertJson(request.body.readUtf8(), mapOf("email" to "personal@example.com"))
    }

    @Test
    fun requestAccountCodeMapsRateLimitAndRejectsMalformedEmail() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "45"))
        assertEquals(
            RequestCodeResult.RateLimited(45),
            client.requestAccountCode("personal@example.com"),
        )
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(RequestCodeResult.Disabled, client.requestAccountCode("personal@example.com"))
        server.takeRequest()

        assertEquals(RequestCodeResult.InvalidEmail, client.requestAccountCode("a@b"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun verifyAccountCode_parsesSession201() {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """{"account_id":"11111111-1111-1111-1111-111111111111",""" +
                    """"email":"personal@example.com","token":"qru_secret",""" +
                    """"display_name":"Ana"}""",
            ),
        )

        val result = client.verifyAccountCode(" Personal@Example.com ", " 123456 ")

        assertEquals(
            AccountVerifyResult.Success(
                AccountSession(
                    accountId = "11111111-1111-1111-1111-111111111111",
                    email = "personal@example.com",
                    token = "qru_secret",
                    displayName = "Ana",
                ),
            ),
            result,
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/account/verify", request.path)
        assertNull(request.getHeader("Authorization"))
        assertJson(
            request.body.readUtf8(),
            mapOf("email" to "personal@example.com", "code" to "123456"),
        )
    }

    @Test
    fun verifyAccountCodeMapsInvalidCodeAndRateLimit() {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(
            AccountVerifyResult.InvalidCode,
            client.verifyAccountCode("personal@example.com", "123456"),
        )
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "30"))
        assertEquals(
            AccountVerifyResult.RateLimited(30),
            client.verifyAccountCode("personal@example.com", "123456"),
        )
        server.takeRequest()

        assertEquals(
            AccountVerifyResult.InvalidCode,
            client.verifyAccountCode("personal@example.com", "12345"),
        )
        assertEquals(2, server.requestCount)
    }

    @Test
    fun accountMe_parsesMerchantAndMaps401() {
        val body =
            """{"account_id":"11111111-1111-1111-1111-111111111111",""" +
                """"email":"personal@example.com","display_name":"Ana",""" +
                """"merchant":{"id":"merchant-1","email":"avisos@example.com",""" +
                """"linked_at":"2026-12-21T10:00:00Z"}}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val result = client.accountMe("qru_tok")

        assertEquals(
            AccountProfileResult.Success(
                AccountProfile(
                    accountId = "11111111-1111-1111-1111-111111111111",
                    email = "personal@example.com",
                    displayName = "Ana",
                    merchant = AccountMerchant("merchant-1", "avisos@example.com"),
                ),
            ),
            result,
        )
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/v1/account/me", request.path)
        assertEquals("Bearer qru_tok", request.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(AccountProfileResult.Unauthorized, client.accountMe("qru_tok"))
        server.takeRequest()

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"account_id":"11111111-1111-1111-1111-111111111111",""" +
                    """"email":"personal@example.com","display_name":null,"merchant":null}""",
            ),
        )
        val noMerchant = client.accountMe("qru_tok") as AccountProfileResult.Success
        assertNull(noMerchant.profile.displayName)
        assertNull(noMerchant.profile.merchant)
    }

    @Test
    fun updateAccountName_putsNameAndReadsProfile() {
        val body =
            """{"account_id":"11111111-1111-1111-1111-111111111111",""" +
                """"email":"personal@example.com","display_name":"Ana Gomez",""" +
                """"merchant":null}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val result = client.updateAccountName("qru_tok", "Ana Gomez")

        assertEquals(
            AccountProfileResult.Success(
                AccountProfile(
                    accountId = "11111111-1111-1111-1111-111111111111",
                    email = "personal@example.com",
                    displayName = "Ana Gomez",
                    merchant = null,
                ),
            ),
            result,
        )
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/v1/account/me", request.path)
        assertEquals("Bearer qru_tok", request.getHeader("Authorization"))
        assertJson(request.body.readUtf8(), mapOf("display_name" to "Ana Gomez"))
    }

    @Test
    fun logoutAccount_postsBearerAndMaps204() {
        server.enqueue(MockResponse().setResponseCode(204))
        assertTrue(client.logoutAccount("qru_tok"))
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/account/logout", request.path)
        assertEquals("Bearer qru_tok", request.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(500))
        assertFalse(client.logoutAccount("qru_tok"))
        server.takeRequest()
    }

    @Test
    fun unlinkMerchant_deletesWithBearerAndMapsAnswers() {
        server.enqueue(MockResponse().setResponseCode(204))
        assertEquals(AccountActionResult.Done, client.unlinkMerchant("qru_tok"))
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/v1/account/merchant", request.path)
        assertEquals("Bearer qru_tok", request.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(AccountActionResult.Unauthorized, client.unlinkMerchant("qru_tok"))
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(AccountActionResult.Unavailable, client.unlinkMerchant("qru_tok"))
        server.takeRequest()
    }

    @Test
    fun requestMerchantCode_postsBearerAndMaps409ToConflict() {
        server.enqueue(MockResponse().setResponseCode(202))
        assertEquals(
            RequestCodeResult.Sent,
            client.requestMerchantCode("qru_tok", " Avisos@Example.com "),
        )
        val sent = server.takeRequest()
        assertEquals("POST", sent.method)
        assertEquals("/v1/account/merchants/start", sent.path)
        assertEquals("Bearer qru_tok", sent.getHeader("Authorization"))
        assertJson(sent.body.readUtf8(), mapOf("email" to "avisos@example.com"))

        server.enqueue(MockResponse().setResponseCode(409))
        assertEquals(
            RequestCodeResult.Conflict,
            client.requestMerchantCode("qru_tok", "avisos@example.com"),
        )
        val conflict = server.takeRequest()
        assertEquals("/v1/account/merchants/start", conflict.path)
    }

    @Test
    fun verifyMerchantCode_usesAccountBearerAndParsesDevice201() {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """{"device_id":"00000000-0000-0000-0000-000000000001",""" +
                    """"merchant_id":"merchant-1","token":"qrd_secret"}""",
            ),
        )

        val result =
            client.verifyMerchantCode("qru_tok", " Avisos@Example.com ", "123456", "Pixel 9")

        assertTrue(result is PairResult.Success)
        val device = (result as PairResult.Success).device
        assertEquals("00000000-0000-0000-0000-000000000001", device.deviceId)
        assertEquals("merchant-1", device.merchantId)
        assertEquals("qrd_secret", device.token)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/account/merchants/verify", request.path)
        assertEquals("Bearer qru_tok", request.getHeader("Authorization"))
        assertJson(
            request.body.readUtf8(),
            mapOf(
                "email" to "avisos@example.com",
                "code" to "123456",
                "device_label" to "Pixel 9",
            ),
        )

        server.enqueue(MockResponse().setResponseCode(409))
        assertEquals(
            PairResult.Conflict,
            client.verifyMerchantCode("qru_tok", "avisos@example.com", "123456", "Pixel 9"),
        )
        server.takeRequest()
    }

    private fun assertJson(
        body: String,
        expected: Map<String, String>,
    ) {
        val json = JSONObject(body)
        assertEquals(expected.keys, json.keySet())
        expected.forEach { (key, value) ->
            assertEquals(key, value, json.getString(key))
        }
    }
}
