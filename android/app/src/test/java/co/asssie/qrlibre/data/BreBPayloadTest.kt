package co.asssie.qrlibre.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The import path may only persist a payload that looks like the Bre-B
 * EMVCo string the bank issues. Every case here uses a synthetic payload;
 * the owner's real code never appears in the test source.
 */
class BreBPayloadTest {

    /** A realistic-shaped EMVCo Bre-B payload: 0002 header, RBM issuer, CRC. */
    private val synthetic = "00020101021126370012CO.COM.RBM0112345678901234567890" +
        "5204599953039865802BR5910TIENDA DEMO6007BOGOTA63041A2B"

    @Test
    fun aSyntheticBreBPayloadIsAccepted() {
        assertTrue(isBreBPayload(synthetic))
    }

    @Test
    fun leadingAndTrailingWhitespaceIsIgnoredBecauseThePayloadIsTrimmed() {
        assertTrue(isBreBPayload("\n\t  $synthetic \r\n"))
    }

    @Test
    fun aPayloadShorterThanSixteenCharactersIsRejected() {
        assertFalse(isBreBPayload("0002CO.COM.RBM"))
    }

    @Test
    fun aPayloadWithoutTheCrcMarkerIsRejected() {
        assertFalse(isBreBPayload(synthetic.replace("6304", "9999")))
    }

    @Test
    fun aPayloadWithoutTheProviderMarkerIsRejected() {
        assertFalse(isBreBPayload(synthetic.replace("CO.COM.RBM", "CO.COM.OTRO")))
    }

    @Test
    fun aPayloadWithoutTheEmvcoHeaderIsRejected() {
        assertFalse(isBreBPayload(synthetic.replaceFirst("0002", "0001")))
    }

    @Test
    fun aPayloadAboveTheLengthCeilingIsRejected() {
        assertFalse(isBreBPayload(synthetic + "x".repeat(BREB_PAYLOAD_MAX_LENGTH)))
    }

    @Test
    fun arbitraryTextIsRejected() {
        assertFalse(isBreBPayload("https://example.test/pago"))
        assertFalse(isBreBPayload(""))
        assertFalse(isBreBPayload("   "))
    }
}
