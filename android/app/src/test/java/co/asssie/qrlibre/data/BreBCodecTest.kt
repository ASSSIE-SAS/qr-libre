package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import co.asssie.qrlibre.domain.BREB_CODE_MAX_LENGTH
import co.asssie.qrlibre.domain.decodeBreBCode
import co.asssie.qrlibre.domain.encodeBreBCode
import co.asssie.qrlibre.domain.normalizeBreBCode

/**
 * The Bre-B payload belongs to the bank, not to this app. The codec may trim
 * the edges and apply the length bounds, but it must never parse, rewrite or
 * re-encode the string the bank issued.
 */
class BreBCodecTest {

    @Test
    fun blankPayloadsAreRejected() {
        assertNull(normalizeBreBCode(null))
        assertNull(normalizeBreBCode(""))
        assertNull(normalizeBreBCode("   \n\t "))
    }

    @Test
    fun payloadsShorterThanEightCharactersAreRejected() {
        assertNull("seven characters is below the floor", normalizeBreBCode("1234567"))
    }

    @Test
    fun eightCharactersIsTheShortestAcceptedPayload() {
        assertEquals("12345678", normalizeBreBCode("12345678"))
    }

    @Test
    fun theCeilingIsFourThousandNinetySixCharacters() {
        val longest = "a".repeat(BREB_CODE_MAX_LENGTH)
        assertEquals(longest, normalizeBreBCode(longest))
        assertNull(normalizeBreBCode("a".repeat(BREB_CODE_MAX_LENGTH + 1)))
    }

    @Test
    fun surroundingWhitespaceIsTrimmed() {
        assertEquals(
            "https://example.test/pago",
            normalizeBreBCode("\n  https://example.test/pago \t"),
        )
    }

    @Test
    fun thePayloadIsStoredVerbatimApartFromTheEdges() {
        // A realistic-shaped EMV payload with inner spaces, newlines and pipes.
        val payload = "00020126|BR.GOV.BCB.BRCODE|AB CD\nEF 12"
        assertEquals(payload, normalizeBreBCode("  $payload  "))
    }

    @Test
    fun theCodecRoundTripsAValidPayload() {
        val payload = "https://example.test/pago"
        assertEquals(payload, decodeBreBCode(encodeBreBCode(payload)))
    }

    @Test
    fun theCodecRefusesUnusableValuesOnBothSides() {
        assertNull(encodeBreBCode("short"))
        assertNull(decodeBreBCode("short"))
        assertNull(encodeBreBCode(null))
        assertNull(decodeBreBCode(null))
        assertNull(decodeBreBCode("   "))
    }
}
