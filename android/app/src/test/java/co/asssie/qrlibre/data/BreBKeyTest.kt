package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.domain.breBKey

class BreBKeyTest {

    // A synthetic payload with the same structure as a real Bre-B QR: the
    // merchant-account template carries the GUI `CO.COM.RBM.LLA` in tag 00 and
    // the key in tag 01. Never a real owner payload.
    private val gui = "CO.COM.RBM.LLA"
    private val key = "3229201506"

    private fun tlv(tag: String, value: String): String =
        tag + value.length.toString().padStart(2, '0') + value

    private fun accountTemplate(
        tag: String = "26",
        templateGui: String = gui,
        templateKey: String = key,
    ): String = tlv(tag, tlv("00", templateGui) + tlv("01", templateKey))

    private fun payload(vararg templates: String): String =
        tlv("00", "01") +
            tlv("01", "12") +
            templates.joinToString("") +
            tlv("53", "170") +
            tlv("58", "CO") +
            tlv("59", "TIENDA DE PRUEBA") +
            tlv("60", "BOGOTA") +
            tlv("63", "1234")

    @Test
    fun extractsTheKeyFromTheMerchantAccountTemplate() {
        val synthetic = payload(accountTemplate())

        assertEquals(key, breBKey(synthetic))
    }

    @Test
    fun trimsTheEdgesBeforeReadingTheKey() {
        assertEquals(key, breBKey("\r\n  ${payload(accountTemplate())} \n"))
    }

    @Test
    fun acceptsAnyMerchantAccountTemplateTagFrom26To51() {
        assertEquals(key, breBKey(payload(accountTemplate(tag = "27"))))
        assertEquals(key, breBKey(payload(accountTemplate(tag = "51"))))
    }

    @Test
    fun skipsATemplateWhoseGuiIsNotBreBAndFindsALaterOne() {
        val other = accountTemplate(templateGui = "CO.COM.OTRO.XX", templateKey = "999999")

        assertEquals(key, breBKey(payload(other, accountTemplate())))
    }

    @Test
    fun rejectsAPayloadWithoutTheMerchantAccountTemplate() {
        assertNull(breBKey(payload()))
        assertNull(breBKey(""))
    }

    @Test
    fun rejectsATemplateWhoseGuiDiffers() {
        assertNull(breBKey(payload(accountTemplate(templateGui = "CO.COM.OTRO.XX"))))
    }

    @Test
    fun rejectsAMalformedTopLevelLength() {
        // The template claims more characters than the payload holds.
        val truncated = tlv("00", "01") + "26" + "99" + tlv("00", gui) + tlv("01", key)

        assertNull(breBKey(truncated))
    }

    @Test
    fun rejectsAMalformedInnerLength() {
        val template = tlv("26", tlv("00", gui) + "01" + "99" + key)
        val payload = tlv("00", "01") + template + tlv("63", "1234")

        assertNull(breBKey(payload))
    }

    @Test
    fun rejectsANonNumericTagOrLength() {
        assertNull(breBKey("XX02" + "01" + "26" + "04" + "0014" + gui))
        assertNull(breBKey(tlv("00", "01") + "26XX" + tlv("00", gui)))
    }

    @Test
    fun rejectsATruncatedPayload() {
        val full = payload(accountTemplate())
        for (cut in listOf(full.length - 1, full.length - 5, full.length / 2)) {
            assertNull("expected null at length $cut", breBKey(full.take(cut)))
        }
    }

    @Test
    fun rejectsATemplateWithoutTheKeyTag() {
        val template = tlv("26", tlv("00", gui))

        assertNull(breBKey(tlv("00", "01") + template))
    }

    @Test
    fun rejectsKeysOutsideSixToTwentyDigits() {
        for (bad in listOf("", "12345", "123456789012345678901", "32292O1506", "3229-201506")) {
            assertNull("expected null for <$bad>", breBKey(payload(accountTemplate(templateKey = bad))))
        }
    }

    @Test
    fun acceptsTheShortestAndLongestKeyAndRemovesSpaces() {
        assertEquals("123456", breBKey(payload(accountTemplate(templateKey = "123456"))))
        assertEquals(
            "12345678901234567890",
            breBKey(payload(accountTemplate(templateKey = "12345678901234567890"))),
        )
        assertEquals(
            "3229201506",
            breBKey(payload(accountTemplate(templateKey = " 322 920 1506 "))),
        )
    }
}
