package co.asssie.qrlibre.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapturePayloadParserTest {

    private val frame = CaptureFrame(
        id = 7,
        app = "Banco Demo",
        pkg = "com.nequi.MobileApp",
        providerVerified = true,
        epochMs = 1_700_000_000_000,
        verdict = "payment",
        amountMinor = 5_000_000,
        counter = 42,
    )

    private val encoded = encodeCaptureFrame(frame)

    @Test
    fun roundTripsThePayloadTheEncoderProduces() {
        assertEquals(frame, decodeCaptureFrame(encoded))
    }

    @Test
    fun roundTripsEscapedStringsAndANullVerdict() {
        val escaped = frame.copy(
            app = "Banco \"Demo\" Café ☕",
            verdict = null,
            amountMinor = null,
        )

        assertEquals(escaped, decodeCaptureFrame(encodeCaptureFrame(escaped)))
    }

    @Test
    fun parsesTheKnownMinimalPayloadFromTheWireContract() {
        val known =
            "{\"id\":7,\"app\":\"Banco Demo\",\"pkg\":\"com.nequi.MobileApp\"," +
                "\"provider_verified\":true,\"epoch_ms\":1700000000000," +
                "\"verdict\":\"payment\",\"amount_minor\":5000000,\"counter\":42}"

        assertEquals(frame, decodeCaptureFrame(known))
    }

    @Test
    fun acceptsAnOlderFrameWithoutPkgOrProviderVerified() {
        val older = encoded
            .replace("\"pkg\":\"com.nequi.MobileApp\",", "")
            .replace("\"provider_verified\":true,", "")

        val decoded = decodeCaptureFrame(older)
        assertEquals("", decoded?.pkg)
        assertEquals(false, decoded?.providerVerified)
        assertEquals(frame.copy(pkg = "", providerVerified = false), decoded)
    }

    @Test
    fun parsesANullAmountAsAnUnrecognisedNotice() {
        val noAmount = encoded.replace("\"amount_minor\":5000000", "\"amount_minor\":null")

        assertEquals(frame.copy(amountMinor = null), decodeCaptureFrame(noAmount))
    }

    @Test
    fun rejectsAFrameWithoutACounter() {
        assertNull(decodeCaptureFrame(encoded.replace(",\"counter\":42", "")))
    }

    @Test
    fun rejectsANonPositiveCounter() {
        assertNull(decodeCaptureFrame(encoded.replace("\"counter\":42", "\"counter\":0")))
        assertNull(decodeCaptureFrame(encoded.replace("\"counter\":42", "\"counter\":-1")))
    }

    @Test
    fun rejectsMalformedPayloads() {
        val malformed = listOf(
            "",
            " ",
            "null",
            "{}",
            "[]",
            "not json",
            encoded.dropLast(1),
            encoded + "x",
            encoded.replace("\"app\":", "\"appX\":"),
            encoded.replace("\"id\":7", "\"id\":\"7\""),
            encoded.replace("\"epoch_ms\":1700000000000", "\"epoch_ms\":\"1700000000000\""),
            encoded.replace("\"epoch_ms\":1700000000000", "\"epoch_ms\":1700000000000.5"),
            encoded.replace("\"verdict\":\"payment\"", "\"verdict\":7"),
            encoded.replace("\"verdict\":\"payment\"", "\"verdict\":\"unknown\""),
            encoded.replace("\"amount_minor\":5000000", "\"amount_minor\":\"5000000\""),
            encoded.replace("\"amount_minor\":5000000", "\"amount_minor\":5000000.5"),
            encoded.replace("\"amount_minor\":5000000", "\"amount_minor\":true"),
            encoded.replace("\"counter\":42", "\"counter\":\"42\""),
            encoded.replace("\"counter\":42", "\"counter\":42.5"),
            encoded.replace("\"app\":\"Banco Demo\"", "\"app\":\"Banco \\q Demo\""),
            encoded.replace("\"app\":\"Banco Demo\"", "\"app\":\"Banco\u0001Demo\""),
        )

        for (payload in malformed) {
            assertNull("expected null for <$payload>", decodeCaptureFrame(payload))
        }
    }

    @Test
    fun neverThrowsOnGarbage() {
        val samples = listOf(
            "{\"id\":-}",
            "{\"id\":9223372036854775808}",
            "{\"app\":\"\\uD800\"}",
            "{\"a\":{\"b\":1}}",
            "{\"id\":1,\"app\":\"a\",\"epoch_ms\":1,\"verdict\":null,",
            "{",
            "}",
        )

        for (payload in samples) {
            assertNull(decodeCaptureFrame(payload))
        }
    }

    @Test
    fun roundTripsBackfillAndUid() {
        val backfill = frame.copy(backfill = true, uid = "e:42")
        assertEquals(backfill, decodeCaptureFrame(encodeCaptureFrame(backfill)))
    }
}
