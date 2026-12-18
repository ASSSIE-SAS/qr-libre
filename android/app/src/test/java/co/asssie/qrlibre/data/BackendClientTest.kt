package co.asssie.qrlibre.data

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import co.asssie.qrlibre.attest.RequestSigner
import co.asssie.qrlibre.data.network.AppNotice
import co.asssie.qrlibre.data.network.AttestChallengeResult
import co.asssie.qrlibre.data.network.AttestRegisterResult
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.network.DevicesResult
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.LinkedDevice
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.network.PairResult
import co.asssie.qrlibre.data.network.ReceiptPayment
import co.asssie.qrlibre.data.network.ReceiptRegisterResult
import co.asssie.qrlibre.data.network.ReceiptVerifyResult
import co.asssie.qrlibre.data.network.RequestCodeResult
import co.asssie.qrlibre.data.network.RevokeResult
import co.asssie.qrlibre.data.network.SelfRevokeConfirmResult
import co.asssie.qrlibre.data.network.SelfRevokeStartResult
import co.asssie.qrlibre.data.network.normalizePairingCode
import co.asssie.qrlibre.data.network.parseRetryAfterSeconds
import co.asssie.qrlibre.data.network.receiptRequestBody

class BackendClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: BackendClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = BackendClient(server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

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
    fun observationsSendsTheBearerTokenAndParsesTheSeqCursor() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[{"seq":3,"provider":"Nequi","amount_minor":300000000,"currency":"COP","occurred_at":"2026-11-25T11:15:00-05:00","status":"unverified"}]""",
                ),
        )

        val result = client.observations("qrd_secret", 2, 100)

        assertTrue(result is ObservationsResult.Success)
        val observation = (result as ObservationsResult.Success).observations.single()
        assertEquals(3L, observation.seq)
        assertEquals("Nequi", observation.provider)
        assertEquals(300_000_000L, observation.amountMinor)
        assertEquals("2026-11-25T11:15:00-05:00", observation.occurredAt)
        assertEquals(ObservationStatus.UNVERIFIED, observation.status)

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/v1/observations?since=2&limit=100", request.path)
        assertEquals("Bearer qrd_secret", request.getHeader("Authorization"))
    }

    @Test
    fun observationsParseTheStatusAndNeverTrustAnUnknownOne() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[
                    {"seq":1,"provider":"Nequi","amount_minor":100,"currency":"COP","status":"verified"},
                    {"seq":2,"provider":"Nequi","amount_minor":100,"currency":"COP","status":"unverified"},
                    {"seq":3,"provider":"Nequi","amount_minor":100,"currency":"COP"},
                    {"seq":4,"provider":"Nequi","amount_minor":100,"currency":"COP","status":null},
                    {"seq":5,"provider":"Nequi","amount_minor":100,"currency":"COP","status":"VERIFIED"},
                    {"seq":6,"provider":"Nequi","amount_minor":100,"currency":"COP","status":"pending"},
                    {"seq":7,"provider":"Nequi","amount_minor":100,"currency":"COP","status":true}
                    ]""",
                ),
        )

        val result = client.observations("qrd_secret", 0)

        assertTrue(result is ObservationsResult.Success)
        assertEquals(
            listOf(
                ObservationStatus.VERIFIED,
                ObservationStatus.UNVERIFIED,
                ObservationStatus.UNVERIFIED,
                ObservationStatus.UNVERIFIED,
                ObservationStatus.UNVERIFIED,
                ObservationStatus.UNVERIFIED,
                ObservationStatus.UNVERIFIED,
            ),
            (result as ObservationsResult.Success).observations.map { it.status },
        )
    }

    @Test
    fun observationsParseDirectionAndAccountLast4() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[{"seq":1,"provider":"Bancolombia","amount_minor":100,"currency":"COP","direction":"debit","account_last4":"2331"}]""",
                ),
        )

        val result = client.observations("qrd_secret", 0)

        assertTrue(result is ObservationsResult.Success)
        val observation = (result as ObservationsResult.Success).observations.single()
        assertEquals("debit", observation.direction)
        assertEquals("2331", observation.accountLast4)
    }

    @Test
    fun observationsDefaultMissingDirectionToCreditAndAccountLast4ToNull() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[
                    {"seq":1,"provider":"Nequi","amount_minor":100,"currency":"COP"},
                    {"seq":2,"provider":"Nequi","amount_minor":100,"currency":"COP","direction":"","account_last4":null}
                    ]""",
                ),
        )

        val result = client.observations("qrd_secret", 0)

        assertTrue(result is ObservationsResult.Success)
        val observations = (result as ObservationsResult.Success).observations
        assertEquals(listOf("credit", "credit"), observations.map { it.direction })
        assertNull(observations[0].accountLast4)
        assertNull(observations[1].accountLast4)
    }

    @Test
    fun observationsMapsUnauthorizedAndServerErrors() {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(ObservationsResult.Unauthorized, client.observations("qrd_secret", 0))

        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(ObservationsResult.Unavailable, client.observations("qrd_secret", 0))
    }

    @Test
    fun observationsClampTheCursorAndRejectMalformedBodies() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        assertEquals(
            ObservationsResult.Success(emptyList()),
            client.observations("qrd_secret", -5, 999),
        )
        assertEquals(
            "/v1/observations?since=0&limit=500",
            server.takeRequest().path,
        )

        server.enqueue(MockResponse().setResponseCode(200).setBody("not json"))
        assertEquals(ObservationsResult.Unavailable, client.observations("qrd_secret", 0))
    }

    @Test
    fun aRedirectIsNotFollowed() {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", server.url("/other").toString()),
        )

        assertEquals(ObservationsResult.Unavailable, client.observations("qrd_secret", 0))
        assertEquals(1, server.requestCount)
        assertEquals("/v1/observations?since=0&limit=100", server.takeRequest().path)
    }

    @Test
    fun revokeSendsDeleteAndMapsTheResult() {
        val deviceId = "00000000-0000-0000-0000-000000000000"
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(RevokeResult.Revoked, client.revoke("qrd_secret", deviceId))

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/v1/devices/$deviceId", request.path)
        assertEquals("Bearer qrd_secret", request.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(RevokeResult.Unauthorized, client.revoke("qrd_secret", deviceId))
    }

    @Test
    fun revokeRejectsANonUuidDeviceWithoutTouchingTheNetwork() {
        assertEquals(RevokeResult.Unavailable, client.revoke("qrd_secret", "not-a-uuid"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun revokeOnAnOutdatedAppAsksForTheUpdateInsteadOfFailing() {
        val deviceId = "00000000-0000-0000-0000-000000000000"
        server.enqueue(MockResponse().setResponseCode(426))
        assertEquals(RevokeResult.UpgradeRequired, client.revoke("qrd_secret", deviceId))

        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(RevokeResult.Unavailable, client.revoke("qrd_secret", deviceId))
    }

    @Test
    fun aStaleObservationIsKeptAsStaleAndNeverAsVerified() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[{"seq":9,"provider":"Nequi","amount_minor":100,"currency":"COP","status":"stale"}]""",
                ),
        )

        val result = client.observations("qrd_secret", 0)

        assertTrue(result is ObservationsResult.Success)
        val status = (result as ObservationsResult.Success).observations.single().status
        assertEquals(ObservationStatus.STALE, status)
        assertEquals(ObservationStatus.STALE, ObservationStatus.parse(status.wire))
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

    @Test
    fun observationsTreatOtherErrorsAsTransient() {
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(ObservationsResult.Unavailable, client.observations("qrd_secret", 0))
    }

    @Test
    fun observationsReportARateLimitWithItsWait() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "60"))
        assertEquals(ObservationsResult.RateLimited(60), client.observations("qrd_secret", 0))

        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals(ObservationsResult.RateLimited(null), client.observations("qrd_secret", 0))
    }

    @Test
    fun anOversizedAnswerIsDroppedInsteadOfFillingTheMemory() {
        server.enqueue(MockResponse().setResponseCode(200).setBody(" ".repeat(1024 * 1024 + 1)))
        assertEquals(ObservationsResult.Unavailable, client.observations("qrd_secret", 0))
    }

    @Test
    fun retryAfterOnlyAcceptsASaneNumberOfSeconds() {
        assertEquals(60L, parseRetryAfterSeconds("60"))
        assertEquals(5L, parseRetryAfterSeconds(" 5 "))
        assertEquals(0L, parseRetryAfterSeconds("0"))
        assertNull(parseRetryAfterSeconds(null))
        assertNull(parseRetryAfterSeconds(""))
        assertNull(parseRetryAfterSeconds("-1"))
        assertNull(parseRetryAfterSeconds("Wed, 21 Oct 2026 07:28:00 GMT"))
        assertNull(parseRetryAfterSeconds("999999999"))
    }

    @Test
    fun recordConsentAndRevokeMerchantMapStatusCodes() {
        server.enqueue(MockResponse().setResponseCode(204))
        assertEquals(ConsentResult.Recorded, client.recordConsent("qrd_tok", 2))
        val consentReq = server.takeRequest()
        assertEquals("PUT", consentReq.method)
        assertEquals("/v1/me/consent", consentReq.path)
        assertEquals("Bearer qrd_tok", consentReq.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(ConsentResult.Unauthorized, client.recordConsent("qrd_tok", 2))
        server.takeRequest() // consume the PUT consent request

        server.enqueue(MockResponse().setResponseCode(202))
        assertEquals(SelfRevokeStartResult.CodeSent, client.requestMerchantRevoke("qrd_tok"))
        val revokeReq = server.takeRequest()
        assertEquals("POST", revokeReq.method)
        assertEquals("/v1/me/revoke", revokeReq.path)
        assertEquals("Bearer qrd_tok", revokeReq.getHeader("Authorization"))
    }

    @Test
    fun requestMerchantRevokeMapsEveryAnswer() {
        val cases = listOf(
            202 to SelfRevokeStartResult.CodeSent,
            204 to SelfRevokeStartResult.Revoked,
            401 to SelfRevokeStartResult.Unauthorized,
            409 to SelfRevokeStartResult.NoEmail,
            426 to SelfRevokeStartResult.UpgradeRequired,
            429 to SelfRevokeStartResult.Unavailable,
            503 to SelfRevokeStartResult.Unavailable,
        )
        cases.forEach { (status, expected) ->
            server.enqueue(MockResponse().setResponseCode(status))
            assertEquals("HTTP $status", expected, client.requestMerchantRevoke("qrd_tok"))
            server.takeRequest()
        }
    }

    @Test
    fun confirmMerchantRevokeSendsTheTrimmedCode() {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(
            SelfRevokeConfirmResult.Revoked,
            client.confirmMerchantRevoke("qrd_tok", " 123456 "),
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/me/revoke/confirm", request.path)
        assertEquals("Bearer qrd_tok", request.getHeader("Authorization"))
        assertTrue(request.body.readUtf8().contains("\"code\":\"123456\""))
    }

    @Test
    fun aWrongCodeIsNeverTakenAsARevocation() {
        val cases = listOf(
            404 to SelfRevokeConfirmResult.Revoked,
            401 to SelfRevokeConfirmResult.WrongCode,
            426 to SelfRevokeConfirmResult.UpgradeRequired,
            500 to SelfRevokeConfirmResult.Unavailable,
        )
        cases.forEach { (status, expected) ->
            server.enqueue(MockResponse().setResponseCode(status))
            assertEquals("HTTP $status", expected, client.confirmMerchantRevoke("qrd_tok", "123456"))
            server.takeRequest()
        }
    }

    @Test
    fun aMalformedRevokeCodeNeverTouchesTheNetwork() {
        listOf("", "12345", "1234567", "12a456").forEach { code ->
            assertEquals(SelfRevokeConfirmResult.WrongCode, client.confirmMerchantRevoke("qrd_tok", code))
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun listDevicesAndRevokeSiblingDeviceWorkAsExpected() {
        val devId = "11111111-1111-1111-1111-111111111111"
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"id":"$devId","label":"Moto G","created_at":"2026-12-10T10:00:00Z","last_seen_at":null}]""",
            ),
        )
        val listed = client.listDevices("qrd_tok")
        server.takeRequest() // consume the GET devices request
        assertEquals(
            DevicesResult.Success(
                listOf(LinkedDevice(devId, "Moto G", "2026-12-10T10:00:00Z", null)),
            ),
            listed,
        )

        server.enqueue(MockResponse().setResponseCode(204))
        assertEquals(RevokeResult.Revoked, client.revokeMyDevice("qrd_tok", devId))
        val delReq = server.takeRequest()
        assertEquals("DELETE", delReq.method)
        assertEquals("/v1/me/devices/$devId", delReq.path)

        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(DevicesResult.Unauthorized, client.listDevices("qrd_tok"))
    }

    @Test
    fun verifyReceiptSendsTheQrAndParsesAValidPayment() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"valid","tran_id":"M123","provider":"Nequi","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00"}""",
            ),
        )

        val result = client.verifyReceipt("qrd_tok", "  nequi-qr  ")

        assertEquals(
            ReceiptVerifyResult.Valid(
                ReceiptPayment(
                    tranId = "M123",
                    amountMinor = 15000L,
                    currency = "COP",
                    occurredAt = "2026-12-18T08:25:16-05:00",
                ),
            ),
            result,
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/observations/verify-receipt", request.path)
        assertEquals("Bearer qrd_tok", request.getHeader("Authorization"))
        assertEquals("""{"detail_signature":"nequi-qr"}""", request.body.readUtf8())
    }

    @Test
    fun verifyReceiptParsesADuplicateWithItsSource() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"duplicate","tran_id":"M123","provider":"Nequi","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00","duplicate_source":"email","duplicate_matched_by":"reference","duplicate_occurred_at":"2026-12-18T08:26:10-05:00"}""",
            ),
        )

        val result = client.verifyReceipt("qrd_tok", "nequi-qr")

        assertEquals(
            ReceiptVerifyResult.Duplicate(
                ReceiptPayment(
                    tranId = "M123",
                    amountMinor = 15000L,
                    currency = "COP",
                    occurredAt = "2026-12-18T08:25:16-05:00",
                    duplicateSource = "email",
                ),
            ),
            result,
        )
    }

    @Test
    fun verifyReceiptMapsInvalidMalformedAndErrorAnswers() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"invalid"}"""))
        assertEquals(ReceiptVerifyResult.Invalid, client.verifyReceipt("qrd_tok", "qr"))

        val malformed = listOf(
            "not json",
            """{"status":"other"}""",
            """{"status":"valid","tran_id":"","provider":"Nequi","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00"}""",
            """{"status":"valid","tran_id":"M1","provider":"Nequi","amount_minor":0,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00"}""",
            """{"status":"valid","tran_id":"M1","provider":"Nequi","amount_minor":15000,"currency":"USD","occurred_at":"2026-12-18T08:25:16-05:00"}""",
            """{"status":"valid","tran_id":"M1","provider":"Nequi","amount_minor":15000,"currency":"COP","occurred_at":""}""",
        )
        malformed.forEach { body ->
            server.enqueue(MockResponse().setResponseCode(200).setBody(body))
            assertEquals("body $body", ReceiptVerifyResult.Unavailable, client.verifyReceipt("qrd_tok", "qr"))
            server.takeRequest()
        }

        val cases = listOf(
            401 to ReceiptVerifyResult.Unauthorized,
            426 to ReceiptVerifyResult.UpgradeRequired,
            400 to ReceiptVerifyResult.Invalid,
            422 to ReceiptVerifyResult.Invalid,
            503 to ReceiptVerifyResult.Unavailable,
            500 to ReceiptVerifyResult.Unavailable,
        )
        cases.forEach { (status, expected) ->
            server.enqueue(MockResponse().setResponseCode(status))
            assertEquals("HTTP $status", expected, client.verifyReceipt("qrd_tok", "qr"))
            server.takeRequest()
        }
    }

    @Test
    fun verifyReceiptRejectsABlankOrInvalidQrWithoutTouchingTheNetwork() {
        assertEquals(ReceiptVerifyResult.Invalid, client.verifyReceipt("qrd_tok", "   "))
        assertEquals(ReceiptVerifyResult.Invalid, client.verifyReceipt("qrd_tok", "a\nb"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun receiptRequestBodyAcceptsSafeQrTextAndRejectsBadInput() {
        assertEquals("""{"detail_signature":"nequi-qr"}""", receiptRequestBody("  nequi-qr  "))
        assertNull(receiptRequestBody(""))
        assertNull(receiptRequestBody("   "))
        assertNull(receiptRequestBody("line\nbreak"))
        assertNull(receiptRequestBody("bell\u0007"))
        assertNull(receiptRequestBody("a".repeat(1025)))
        assertNull(receiptRequestBody("é".repeat(513)))
        val utf8Body = receiptRequestBody("é".repeat(512))!!
        assertEquals(1024, utf8Body.removePrefix("{\"detail_signature\":\"").removeSuffix("\"}").toByteArray().size)
    }

    @Test
    fun registerReceiptParsesACreatedObservationAndSendsTheContract() {
        val observationBody =
            """{"seq":7,"provider":"Nequi","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00","status":"verified","direction":"credit","source":"receipt_validation"}"""
        server.enqueue(MockResponse().setResponseCode(201).setBody(observationBody))

        val result = client.registerReceipt("qrd_tok", "nequi-qr")

        assertEquals(
            ReceiptRegisterResult.Created(
                EmailObservation(
                    seq = 7L,
                    provider = "Nequi",
                    amountMinor = 15000L,
                    currency = "COP",
                    occurredAt = "2026-12-18T08:25:16-05:00",
                    status = ObservationStatus.VERIFIED,
                    direction = "credit",
                    source = "receipt_validation",
                ),
            ),
            result,
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/observations/from-receipt", request.path)
        assertEquals("Bearer qrd_tok", request.getHeader("Authorization"))
        assertEquals("""{"detail_signature":"nequi-qr"}""", request.body.readUtf8())
    }

    @Test
    fun registerReceiptMapsDuplicateInvalidAndErrors() {
        val observationBody =
            """{"seq":8,"provider":"Nequi","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00","status":"verified","source":"email"}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(observationBody))
        val duplicate = client.registerReceipt("qrd_tok", "nequi-qr")
        assertEquals(
            ReceiptRegisterResult.Duplicate(
                EmailObservation(
                    seq = 8L,
                    provider = "Nequi",
                    amountMinor = 15000L,
                    currency = "COP",
                    occurredAt = "2026-12-18T08:25:16-05:00",
                    status = ObservationStatus.VERIFIED,
                    source = "email",
                ),
            ),
            duplicate,
        )
        server.takeRequest()

        val cases = listOf(
            422 to ReceiptRegisterResult.Invalid,
            400 to ReceiptRegisterResult.Invalid,
            401 to ReceiptRegisterResult.Unauthorized,
            426 to ReceiptRegisterResult.UpgradeRequired,
            503 to ReceiptRegisterResult.Unavailable,
        )
        cases.forEach { (status, expected) ->
            server.enqueue(MockResponse().setResponseCode(status))
            assertEquals("HTTP $status", expected, client.registerReceipt("qrd_tok", "qr"))
            server.takeRequest()
        }

        val malformed = listOf(
            "not json",
            """{"seq":0,"provider":"Nequi","amount_minor":15000,"currency":"COP"}""",
            """{"seq":1,"provider":"","amount_minor":15000,"currency":"COP"}""",
            """{"seq":1,"provider":"Nequi","amount_minor":0,"currency":"COP"}""",
            """{"seq":1,"provider":"Nequi","amount_minor":15000,"currency":"USD"}""",
        )
        malformed.forEach { body ->
            server.enqueue(MockResponse().setResponseCode(201).setBody(body))
            assertEquals("body $body", ReceiptRegisterResult.Unavailable, client.registerReceipt("qrd_tok", "qr"))
            server.takeRequest()
        }
    }

    @Test
    fun registerReceiptRejectsABlankQrWithoutTouchingTheNetwork() {
        assertEquals(ReceiptRegisterResult.Invalid, client.registerReceipt("qrd_tok", " "))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun observationsParseTheOptionalSource() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[
                {"seq":1,"provider":"Nequi","amount_minor":100,"currency":"COP","source":"receipt_validation"},
                {"seq":2,"provider":"Nequi","amount_minor":100,"currency":"COP","source":null},
                {"seq":3,"provider":"Nequi","amount_minor":100,"currency":"COP"}
                ]""",
            ),
        )

        val result = client.observations("qrd_tok", 0)

        assertTrue(result is ObservationsResult.Success)
        val observations = (result as ObservationsResult.Success).observations
        assertEquals("receipt_validation", observations[0].source)
        assertNull(observations[1].source)
        assertNull(observations[2].source)
    }

    @Test
    fun appVersionReadsTheOptionalNotice() {
        val body =
            """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":"","notice":{"id":"n1","text":"Estás usando una versión oficial de ASSSIE."}}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val info = client.appVersion()

        assertEquals(AppNotice("n1", "Estás usando una versión oficial de ASSSIE."), info?.notice)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/v1/app/version", request.path)
    }

    @Test
    fun appVersionWithoutNoticeKeepsTheContractBackwardsCompatible() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":""}""",
            ),
        )
        assertNull(client.appVersion()?.notice)
    }

    @Test
    fun anEmptyNoticeIsIgnored() {
        val bodies = listOf(
            """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":"","notice":{"id":"n1","text":"  "}}""",
            """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":"","notice":{"id":"","text":"Hola"}}""",
            """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":"","notice":null}""",
        )
        for (body in bodies) {
            server.enqueue(MockResponse().setResponseCode(200).setBody(body))
            assertNull(client.appVersion()?.notice)
        }
    }

    @Test
    fun attestChallengeIsPublicAndParsesTheNonce() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"challenge":"YJJg_Ml6lNgV5XgpuIrAiNPUg8xJ3SEH-K2M5gV88v4","expires_in_seconds":300}"""),
        )

        val result = client.attestChallenge()

        assertEquals(
            AttestChallengeResult.Success("YJJg_Ml6lNgV5XgpuIrAiNPUg8xJ3SEH-K2M5gV88v4"),
            result,
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/attest/challenge", request.path)
        assertNull(request.getHeader("Authorization"))
        assertNull(request.getHeader("X-Attest-Signature"))
    }

    @Test
    fun attestChallengeMapsUpgradeAndMalformedAnswers() {
        server.enqueue(MockResponse().setResponseCode(426))
        assertEquals(AttestChallengeResult.UpgradeRequired, client.attestChallenge())
        server.takeRequest()

        listOf(
            MockResponse().setResponseCode(503),
            MockResponse().setResponseCode(200).setBody("not json"),
            MockResponse().setResponseCode(200).setBody("""{"challenge":" "}"""),
        ).forEach { response ->
            server.enqueue(response)
            assertEquals(AttestChallengeResult.Unavailable, client.attestChallenge())
            server.takeRequest()
        }
    }

    @Test
    fun registerAttestationSendsTheChainAndMapsEveryAnswer() {
        server.enqueue(MockResponse().setResponseCode(204))

        val result = client.registerAttestation(
            "qrd_tok",
            "YJJg_Ml6lNgV5XgpuIrAiNPUg8xJ3SEH-K2M5gV88v4",
            listOf("bGVhZg==", "aW50ZXI="),
        )

        assertEquals(AttestRegisterResult.Registered, result)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/attest/register", request.path)
        assertEquals("Bearer qrd_tok", request.getHeader("Authorization"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"challenge\":\"YJJg_Ml6lNgV5XgpuIrAiNPUg8xJ3SEH-K2M5gV88v4\""))
        assertTrue(body.contains("\"bGVhZg==\""))
        assertTrue(body.contains("\"aW50ZXI=\""))

        listOf(
            400 to AttestRegisterResult.InvalidChallenge,
            401 to AttestRegisterResult.Unauthorized,
            403 to AttestRegisterResult.Rejected,
            426 to AttestRegisterResult.UpgradeRequired,
            503 to AttestRegisterResult.Unavailable,
        ).forEach { (code, expected) ->
            server.enqueue(MockResponse().setResponseCode(code))
            assertEquals(expected, client.registerAttestation("qrd_tok", "challenge", listOf("cert")))
            server.takeRequest()
        }
    }

    @Test
    fun registerAttestationRejectsInvalidInputWithoutNetwork() {
        assertEquals(
            AttestRegisterResult.Rejected,
            client.registerAttestation("qrd_tok", "", listOf("cert")),
        )
        assertEquals(
            AttestRegisterResult.Rejected,
            client.registerAttestation("qrd_tok", "challenge", emptyList()),
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun signedReceiptRequestsCarryAttestationHeadersOnlyWhenSignerExists() {
        val signingClient = BackendClient(
            server.url("/").toString().trimEnd('/'),
            signer = RequestSigner { method, path, body ->
                mapOf(
                    "X-Attest-Timestamp" to "1234567890",
                    "X-Attest-Signature" to "sig:$method:$path:${body.length}",
                )
            },
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"valid","tran_id":"M1","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00"}""",
            ),
        )
        val result = signingClient.verifyReceipt("qrd_tok", "qr-data")
        assertTrue(result is ReceiptVerifyResult.Valid)
        val request = server.takeRequest()
        assertEquals("1234567890", request.getHeader("X-Attest-Timestamp"))
        assertTrue(request.getHeader("X-Attest-Signature")!!.startsWith("sig:POST:/v1/observations/verify-receipt:"))

        // Non-sensitive calls never get the attestation headers.
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"challenge":"abc"}"""))
        signingClient.attestChallenge()
        val other = server.takeRequest()
        assertNull(other.getHeader("X-Attest-Timestamp"))
        assertNull(other.getHeader("X-Attest-Signature"))

        // Unsigned client still works while the backend is off/observe.
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"valid","tran_id":"M1","amount_minor":15000,"currency":"COP","occurred_at":"2026-12-18T08:25:16-05:00"}""",
            ),
        )
        client.verifyReceipt("qrd_tok", "qr-data")
        val plain = server.takeRequest()
        assertNull(plain.getHeader("X-Attest-Timestamp"))
    }

    private companion object {
        const val VERSION_BODY =
            """{"minimum_version":"9.0.0","latest_version":"9.0.0","update_url":"","message":"Actualizá"}"""
    }
}
