package co.asssie.qrlibre.data

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.domain.BREB_PAYLOAD_MAX_LENGTH
import co.asssie.qrlibre.domain.breBCrcValid
import co.asssie.qrlibre.domain.breBMerchant
import co.asssie.qrlibre.domain.isBreBPayload

/**
 * The import path may only persist a payload that looks like the Bre-B
 * EMVCo string the bank issues. Every case here uses a synthetic payload;
 * the owner's real code never appears in the test source.
 */
class BreBPayloadTest {

    /** A realistic-shaped EMVCo Bre-B payload: 0002 header, RBM issuer, CRC. */
    private val synthetic =
        "00020101021126360012CO.COM.RBM01123456789012345678905204599953039865802BR5911TIENDA DEMO6006BOGOTA6304AAD0"

    /** CRC-16/CCITT-FALSE over [text] encoded with [charset], as four uppercase hex digits. */
    private fun crc16(text: String, charset: Charset = Charsets.UTF_8): String {
        var crc = 0xFFFF
        for (byte in text.toByteArray(charset)) {
            crc = crc xor ((byte.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) {
                    (crc shl 1 xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc.toString(16).uppercase().padStart(4, '0')
    }

    private fun tlv(tag: String, value: String): String =
        tag + value.length.toString().padStart(2, '0') + value

    /** A synthetic payload with valid UTF-8 CRC and the tags a Bre-B QR carries. */
    private fun payload(
        merchantName: String = "TIENDA DEMO",
        city: String = "BOGOTA",
        key: String = "3229201506",
        accountTag: String = "26",
    ): String {
        val account = tlv("00", "CO.COM.RBM.LLA") + tlv("01", key)
        val body = tlv("00", "01") +
            tlv("01", "12") +
            tlv(accountTag, account) +
            tlv("53", "170") +
            tlv("58", "CO") +
            tlv("59", merchantName) +
            tlv("60", city) +
            "6304"
        return body + crc16(body)
    }

    @Test
    fun aSyntheticBreBPayloadIsAccepted() {
        assertTrue(isBreBPayload(synthetic))
    }

    @Test
    fun aPayloadWithAnAlteredCrcIsRejected() {
        assertFalse(isBreBPayload(synthetic.dropLast(4) + "0000"))
    }

    @Test
    fun theMerchantNameAndCityAreReadFromThePayload() {
        val merchant = breBMerchant(synthetic)
        assertEquals("TIENDA DEMO", merchant.name)
        assertEquals("BOGOTA", merchant.city)
    }

    @Test
    fun theCrcIsComputedOverUtf8SoAccentsAndEnyeAreAccepted() {
        val accented = payload(merchantName = "PANADERÍA DE NUÑEZ", city = "BOGOTÁ")

        assertTrue(isBreBPayload(accented))
        assertEquals("PANADERÍA DE NUÑEZ", breBMerchant(accented).name)
        assertEquals("BOGOTÁ", breBMerchant(accented).city)
    }

    @Test
    fun anAccentedPayloadWhoseCrcWasComputedOverAsciiIsRejected() {
        val body = payload(merchantName = "PANADERÍA DE NUÑEZ").dropLast(4)

        assertFalse(isBreBPayload(body + crc16(body, Charsets.US_ASCII)))
    }

    @Test
    fun theDestinationKeyIsReadFromTheMerchantAccountTemplate() {
        assertEquals("3229201506", breBMerchant(payload()).key)
    }

    @Test
    fun theDestinationKeyIsFoundInAnyMerchantAccountTagFrom26To51() {
        assertEquals("3229201506", breBMerchant(payload(accountTag = "27")).key)
        assertEquals("3229201506", breBMerchant(payload(accountTag = "51")).key)
    }

    @Test
    fun leadingAndTrailingWhitespaceIsIgnoredBecauseThePayloadIsTrimmed() {
        assertTrue(isBreBPayload("\n\t  $synthetic \r\n"))
    }

    @Test
    fun newlinesAroundThePayloadAreTrimmedBeforeParsingAndShowing() {
        val messy = "\r\n  " + payload() + " \n"

        assertTrue(isBreBPayload(messy))
        assertTrue(breBCrcValid(messy))
        assertEquals("TIENDA DEMO", breBMerchant(messy).name)
        assertEquals("3229201506", breBMerchant(messy).key)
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

    @Test
    fun a_pasted_key_is_not_read_as_a_merchant_code() {
        // A raw key has no EMVCo tags. Reading it as TLV used to invent
        // `59=0` and `60=0`, which the change dialog showed as "0, 0".
        val merchant = breBMerchant("00000000001234")
        assertNull(merchant.name)
        assertNull(merchant.city)
        assertEquals("00000000001234", merchant.key)
    }
}
