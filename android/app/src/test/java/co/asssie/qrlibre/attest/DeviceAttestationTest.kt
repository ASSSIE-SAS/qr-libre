package co.asssie.qrlibre.attest

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceAttestationTest {
    @Test
    fun canonicalMessageMatchesTheBackendContract() {
        assertEquals(
            "POST\n/v1/observations/verify-receipt\n1234567890\n" +
                "44136fa355b3678a1146ad16f7e8649e94fb4fc21fe77e8310c060f61caaff8a",
            canonicalAttestationMessage(
                method = "post",
                pathAndQuery = "/v1/observations/verify-receipt",
                timestampSeconds = 1_234_567_890,
                body = "{}",
            ),
        )
    }

    @Test
    fun bodyHashChangesWithTheBody() {
        val first = canonicalAttestationMessage("POST", "/v1/crashes", 1, "{}")
        val second = canonicalAttestationMessage("POST", "/v1/crashes", 1, "{\"a\":1}")
        assertEquals(4, first.lines().size)
        assertEquals("POST", first.lines()[0])
        assertEquals("/v1/crashes", first.lines()[1])
        assertEquals("1", first.lines()[2])
        assertEquals(64, first.lines()[3].length)
        assertEquals(true, first != second)
    }

    @Test
    fun v2MessageAddsTheNonceBeforeTheBodyHash() {
        val v1 = canonicalAttestationMessage("POST", "/v1/crashes", 10, "{}")
        val v2 = canonicalAttestationMessageV2("POST", "/v1/crashes", 10, "abc123", "{}")
        assertEquals(5, v2.lines().size)
        assertEquals(v1.lines()[0], v2.lines()[0])
        assertEquals(v1.lines()[1], v2.lines()[1])
        assertEquals("10", v2.lines()[2])
        assertEquals("abc123", v2.lines()[3])
        assertEquals(v1.lines()[3], v2.lines()[4])
    }

    @Test
    fun noncesAreRandomUrlSafe128BitTokens() {
        val first = newAttestNonce()
        val second = newAttestNonce()
        assertEquals(22, first.length)
        assertEquals(
            16,
            java.util.Base64
                .getUrlDecoder()
                .decode(first)
                .size,
        )
        assertEquals(true, first != second)
        assertEquals(true, first.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test
    fun headersCarryLegacyAndNonceBoundSignatures() {
        val signed = mutableListOf<String>()
        val headers =
            attestHeaders(
                AttestRequest("POST", "/v1/crashes", 1234, "nonce-1", "{}"),
            ) { message ->
                signed += message
                message.toByteArray()
            }
        assertEquals(listOf("/v1/crashes"), signed.map { it.lines()[1] }.distinct())
        assertEquals(true, signed[0].lines().size == 4)
        assertEquals(true, signed[1].lines().size == 5)
        assertEquals("nonce-1", headers["X-Attest-Nonce"])
        assertEquals("1234", headers["X-Attest-Timestamp"])
        assertEquals(true, headers.containsKey("X-Attest-Signature"))
        assertEquals(true, headers.containsKey("X-Attest-Signature-V2"))
    }
}
