package co.asssie.qrlibre.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureFrameTest {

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

    private val known =
        "{\"id\":7,\"app\":\"Banco Demo\",\"pkg\":\"com.nequi.MobileApp\"," +
            "\"provider_verified\":true,\"epoch_ms\":1700000000000," +
            "\"verdict\":\"payment\",\"amount_minor\":5000000,\"counter\":42," +
            "\"backfill\":false,\"uid\":\"\"}"

    @Test
    fun encodeUsesCompactJsonWithTheStableKeyOrder() {
        assertEquals(known, encodeCaptureFrame(frame))
    }

    @Test
    fun theWireNeverCarriesTitleOrBody() {
        val encoded = encodeCaptureFrame(frame)

        assertFalse("the wire must not carry a title", encoded.contains("\"title\""))
        assertFalse("the wire must not carry a body", encoded.contains("\"body\""))
        assertFalse("the wire must not carry notification text", encoded.contains("Te llegó un pago"))
    }

    @Test
    fun encodeEscapesStringsLikeTheExportBuilder() {
        val escaped = frame.copy(app = "Banco \"Demo\" Café ☕", verdict = null, amountMinor = null)

        assertEquals(
            "{\"id\":7,\"app\":\"Banco \\\"Demo\\\" Café ☕\"," +
                "\"pkg\":\"com.nequi.MobileApp\",\"provider_verified\":true," +
                "\"epoch_ms\":1700000000000,\"verdict\":null,\"amount_minor\":null,\"counter\":42," +
                "\"backfill\":false,\"uid\":\"\"}",
            encodeCaptureFrame(escaped),
        )
    }

    @Test
    fun encodeWritesTheVerdictAsNullOrAQuotedWireToken() {
        assertTrue(encodeCaptureFrame(frame.copy(verdict = null)).contains("\"verdict\":null"))
        assertTrue(
            encodeCaptureFrame(frame.copy(verdict = "not_payment"))
                .contains("\"verdict\":\"not_payment\""),
        )
    }

    @Test
    fun encodeWritesTheAmountAsNullWhenItIsUnknown() {
        assertTrue(
            encodeCaptureFrame(frame.copy(amountMinor = null))
                .contains("\"amount_minor\":null"),
        )
    }

    @Test
    fun encodeKeepsTheWireKeyOrderStable() {
        val keys = Regex("\"(\\w+)\":")
            .findAll(encodeCaptureFrame(frame))
            .map { it.groupValues[1] }
            .toList()

        assertEquals(
            listOf(
                "id", "app", "pkg", "provider_verified", "epoch_ms",
                "verdict", "amount_minor", "counter", "backfill", "uid",
            ),
            keys,
        )
    }

    @Test
    fun decodeIgnoresUnknownPrimitiveKeysForForwardCompatibility() {
        val withExtra = known.replace(
            "\"counter\":42",
            "\"counter\":42,\"future_flag\":true,\"future_text\":\"x\"",
        )

        assertEquals(frame, decodeCaptureFrame(withExtra))
    }

    @Test
    fun decodeIgnoresExtraTitleAndBodyKeysFromAnOldShape() {
        // Extra title/body keys are not required and are not exposed in the
        // frame. The parsed model has no place to keep them.
        val oldShape = known.replace(
            "\"epoch_ms\":1700000000000",
            "\"title\":\"Te llegó un pago\",\"body\":\"Recibiste \$50.000\",\"epoch_ms\":1700000000000",
        )

        assertEquals(frame, decodeCaptureFrame(oldShape))
    }

    @Test
    fun decodeAcceptsOldFramesWithoutBackfillOrUid() {
        val old =
            "{\"id\":7,\"app\":\"Banco Demo\",\"pkg\":\"com.nequi.MobileApp\"," +
                "\"provider_verified\":true,\"epoch_ms\":1700000000000," +
                "\"verdict\":\"payment\",\"amount_minor\":5000000,\"counter\":42}"

        assertEquals(frame, decodeCaptureFrame(old))
    }

    @Test
    fun roundTripsBackfillAndUid() {
        val backfill = frame.copy(backfill = true, uid = "e:42")
        assertEquals(backfill, decodeCaptureFrame(encodeCaptureFrame(backfill)))
    }
}
