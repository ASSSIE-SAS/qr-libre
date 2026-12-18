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
}
