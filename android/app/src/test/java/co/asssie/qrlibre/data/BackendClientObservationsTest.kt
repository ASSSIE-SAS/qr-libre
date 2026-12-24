package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.MAX_RESPONSE_BYTES
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.network.RevokeResult
import co.asssie.qrlibre.data.network.parseRetryAfterSeconds
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendClientObservationsTest : BackendClientTestBase() {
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
    fun anOversizedAnswerFailsInsteadOfFillingTheMemory() {
        val rows = "[" + " ".repeat(MAX_RESPONSE_BYTES - 2) + "]"
        server.enqueue(MockResponse().setResponseCode(200).setBody(rows))
        assertEquals(ObservationsResult.Success(emptyList()), client.observations("qrd_secret", 0))

        server.enqueue(MockResponse().setResponseCode(200).setBody("$rows "))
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
    fun observationsTreatOtherErrorsAsTransient() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "60"))
        assertEquals(ObservationsResult.Unavailable, client.observations("qrd_secret", 0))

        server.enqueue(MockResponse().setResponseCode(503))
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
}
