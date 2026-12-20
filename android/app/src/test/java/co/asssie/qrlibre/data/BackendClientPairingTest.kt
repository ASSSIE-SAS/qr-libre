package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.network.PairResult
import co.asssie.qrlibre.data.network.RequestCodeResult
import co.asssie.qrlibre.data.network.normalizePairingCode
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendClientPairingTest : BackendClientTestBase() {
    @Test
    fun pairSendsTheNormalizedCodeAndParsesTheDevice() {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(
                    """{"device_id":"00000000-0000-0000-0000-000000000001","merchant_id":"merchant-1","token":"qrd_secret"}""",
                ),
        )

        val result = client.pair("abcde-fghjk", "Pixel 9")

        assertTrue(result is PairResult.Success)
        val device = (result as PairResult.Success).device
        assertEquals("00000000-0000-0000-0000-000000000001", device.deviceId)
        assertEquals("merchant-1", device.merchantId)
        assertEquals("qrd_secret", device.token)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/pair", request.path)
        assertNull(request.getHeader("Authorization"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"code\":\"ABCDEFGHJK\""))
        assertTrue(body.contains("\"device_label\":\"Pixel 9\""))
    }

    @Test
    fun pairMapsExpiredOrInvalidCodes() {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(PairResult.InvalidCode, client.pair("ABCDE-FGHJK", "phone"))

        server.enqueue(MockResponse().setResponseCode(422))
        assertEquals(PairResult.InvalidCode, client.pair("ABCDE-FGHJK", "phone"))
    }

    @Test
    fun pairRejectsAShortCodeWithoutTouchingTheNetwork() {
        assertEquals(PairResult.InvalidCode, client.pair("ABC", "phone"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun pairRejectsANonUuidDeviceIdAndMalformedBodies() {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"device_id":"device-1","merchant_id":"m","token":"t"}"""),
        )
        assertEquals(PairResult.Unavailable, client.pair("ABCDE-FGHJK", "phone"))

        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(PairResult.Unavailable, client.pair("ABCDE-FGHJK", "phone"))

        server.enqueue(MockResponse().setResponseCode(201).setBody("not json"))
        assertEquals(PairResult.Unavailable, client.pair("ABCDE-FGHJK", "phone"))
    }

    @Test
    fun normalizePairingCodeStripsSeparatorsAndFoldsCase() {
        assertEquals("ABCDEFGHJK", normalizePairingCode("abc de-fghjk"))
        assertEquals(10, normalizePairingCode("ABCDE-FGHJK").length)
    }

    @Test
    fun requestPairingCodeSendsTheNormalizedEmailAndMapsSent() {
        server.enqueue(MockResponse().setResponseCode(202))

        assertEquals(RequestCodeResult.Sent, client.requestPairingCode(" Dueno@Ejemplo.com "))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/pair/start", request.path)
        assertNull(request.getHeader("Authorization"))
        assertTrue(request.body.readUtf8().contains("\"email\":\"dueno@ejemplo.com\""))
    }

    @Test
    fun requestPairingCodeMapsDisabledAndServerErrors() {
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(RequestCodeResult.Disabled, client.requestPairingCode("dueno@ejemplo.com"))

        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(RequestCodeResult.Unavailable, client.requestPairingCode("dueno@ejemplo.com"))
    }

    @Test
    fun verifyPairingCodeSendsTheCodeAndParsesTheDevice() {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(
                    """{"device_id":"00000000-0000-0000-0000-000000000001","merchant_id":"merchant-1","token":"qrd_secret"}""",
                ),
        )

        val result = client.verifyPairingCode("dueno@ejemplo.com", "123456", "Pixel 9")

        assertTrue(result is PairResult.Success)
        val device = (result as PairResult.Success).device
        assertEquals("merchant-1", device.merchantId)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/pair/verify", request.path)
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"email\":\"dueno@ejemplo.com\""))
        assertTrue(body.contains("\"code\":\"123456\""))
        assertTrue(body.contains("\"device_label\":\"Pixel 9\""))
    }

    @Test
    fun verifyPairingCodeRejectsAShortCodeWithoutTouchingTheNetwork() {
        assertEquals(
            PairResult.InvalidCode,
            client.verifyPairingCode("dueno@ejemplo.com", "12345", "phone"),
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun verifyPairingCodeMapsUnauthorizedAndServerErrors() {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(
            PairResult.InvalidCode,
            client.verifyPairingCode("dueno@ejemplo.com", "123456", "phone"),
        )

        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(
            PairResult.Unavailable,
            client.verifyPairingCode("dueno@ejemplo.com", "123456", "phone"),
        )
    }

    @Test
    fun requestPairingCodeRejectsMalformedEmailsWithoutNetwork() {
        for (email in listOf("a@", "a b@c.com", "sin-arroba", "@ejemplo.com", "a@b")) {
            assertEquals(
                email,
                RequestCodeResult.InvalidEmail,
                client.requestPairingCode(email),
            )
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun verifyPairingCodeRejectsAMalformedEmailWithoutNetwork() {
        assertEquals(
            PairResult.InvalidCode,
            client.verifyPairingCode("a@b", "123456", "phone"),
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun anOutdatedAppIsToldToUpgradeOnEveryRoute() {
        server.enqueue(MockResponse().setResponseCode(426).setBody(VERSION_BODY))
        assertEquals(PairResult.UpgradeRequired, client.pair("ABCDE-FGHJK", "phone"))

        server.enqueue(MockResponse().setResponseCode(426).setBody(VERSION_BODY))
        assertEquals(
            RequestCodeResult.UpgradeRequired,
            client.requestPairingCode("dueno@ejemplo.com"),
        )

        server.enqueue(MockResponse().setResponseCode(426).setBody(VERSION_BODY))
        assertEquals(
            PairResult.UpgradeRequired,
            client.verifyPairingCode("dueno@ejemplo.com", "123456", "phone"),
        )

        server.enqueue(MockResponse().setResponseCode(426).setBody(VERSION_BODY))
        assertEquals(ObservationsResult.UpgradeRequired, client.observations("qrd_secret", 0))
    }

    @Test
    fun pairingRateLimitsCarryTheRetryAfterSeconds() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "60"))
        assertEquals(PairResult.RateLimited(60), client.pair("ABCDE-FGHJK", "phone"))

        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "30"))
        assertEquals(
            RequestCodeResult.RateLimited(30),
            client.requestPairingCode("dueno@ejemplo.com"),
        )

        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "45"))
        assertEquals(
            PairResult.RateLimited(45),
            client.verifyPairingCode("dueno@ejemplo.com", "123456", "phone"),
        )
    }

    @Test
    fun aRateLimitWithoutUsableRetryAfterHasNoWait() {
        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals(PairResult.RateLimited(null), client.pair("ABCDE-FGHJK", "phone"))

        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "Wed, 21 Oct 2026 07:28:00 GMT"),
        )
        assertEquals(
            RequestCodeResult.RateLimited(null),
            client.requestPairingCode("dueno@ejemplo.com"),
        )
    }
}
