package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.AppNotice
import co.asssie.qrlibre.data.network.AttestChallengeResult
import co.asssie.qrlibre.data.network.AttestRegisterResult
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.network.DevicesResult
import co.asssie.qrlibre.data.network.LinkedDevice
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.network.RevokeResult
import co.asssie.qrlibre.data.network.SelfRevokeConfirmResult
import co.asssie.qrlibre.data.network.SelfRevokeStartResult
import co.asssie.qrlibre.data.network.UpdateEdition
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendClientAccountTest : BackendClientTestBase() {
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
        val cases =
            listOf(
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
        val cases =
            listOf(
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

        val info = client.appVersion(UpdateEdition.FULL)

        assertEquals(AppNotice("n1", "Estás usando una versión oficial de ASSSIE."), info?.notice)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/v1/app/version?edition=full", request.path)
    }

    @Test
    fun appVersionWithoutNoticeKeepsTheContractBackwardsCompatible() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":""}""",
            ),
        )
        assertNull(client.appVersion(UpdateEdition.FULL)?.notice)
    }

    @Test
    fun anEmptyNoticeIsIgnored() {
        val bodies =
            listOf(
                """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":"","notice":{"id":"n1","text":"  "}}""",
                """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":"","notice":{"id":"","text":"Hola"}}""",
                """{"minimum_version":"0.8.0","latest_version":"0.8.15","update_url":"","message":"","notice":null}""",
            )
        for (body in bodies) {
            server.enqueue(MockResponse().setResponseCode(200).setBody(body))
            assertNull(client.appVersion(UpdateEdition.FULL)?.notice)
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

        val result =
            client.registerAttestation(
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

    private companion object {
        const val VERSION_BODY =
            """{"minimum_version":"9.0.0","latest_version":"9.0.0","update_url":"","message":"Actualizá"}"""
    }
}
