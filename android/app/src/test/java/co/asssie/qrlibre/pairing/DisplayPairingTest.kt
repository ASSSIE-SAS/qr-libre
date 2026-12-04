package co.asssie.qrlibre.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayPairingTest {

    private val secret = "AAECAwQFBgcICQoLDA0ODw"
    private val service = "1b4e28ba-2fa1-11d2-883f-0016d3cca427"
    private val key = "3229201506"

    @Test
    fun encodeWritesTheProvisioningObjectWithTheExactKeyOrder() {
        assertEquals(
            "{\"v\":2,\"secret\":\"$secret\"," +
                "\"svc\":\"$service\",\"key\":\"$key\"}",
            encodeDisplayPairing(secret, service, key),
        )
    }

    @Test
    fun encodeOmitsTheKeyEntirelyWhenThereIsNone() {
        val payload = encodeDisplayPairing(secret, service, null)

        assertEquals("{\"v\":2,\"secret\":\"$secret\",\"svc\":\"$service\"}", payload)
        assertFalse("an absent key is omitted, not written as null", payload.contains("key"))
        assertFalse(payload.contains("null"))
    }

    @Test
    fun encodeEscapesStringsLikeTheOtherBuilders() {
        assertEquals(
            "{\"v\":2,\"secret\":\"a\\\"b\\\\c\"," +
                "\"svc\":\"svc\\n1\",\"key\":\"llave\\t\\\"2\\\"\"}",
            encodeDisplayPairing("a\"b\\c", "svc\n1", "llave\t\"2\""),
        )
    }

    @Test
    fun encodeIncludesTheFullQrWhenPresent() {
        val qr = "00020101021226670016COM.NEQUI.WWW.WWW0118..."
        assertEquals(
            "{\"v\":2,\"secret\":\"$secret\",\"svc\":\"$service\"," +
                "\"key\":\"$key\",\"qr\":\"$qr\"}",
            encodeDisplayPairing(secret, service, key, qr),
        )
    }

    @Test
    fun encodeKeepsTheWireKeyOrderStableWithAndWithoutAKey() {
        assertEquals(
            listOf("v", "secret", "svc", "key"),
            keysOf(encodeDisplayPairing(secret, service, key)),
        )
        assertEquals(
            listOf("v", "secret", "svc"),
            keysOf(encodeDisplayPairing(secret, service, null)),
        )
        assertEquals(
            listOf("v", "secret", "svc", "key", "qr"),
            keysOf(encodeDisplayPairing(secret, service, key, "qr")),
        )
    }

    @Test
    fun encodeWritesTheVersionAsANumber() {
        assertEquals(
            "{\"v\":2,\"secret\":\"$secret\",\"svc\":\"$service\"}",
            encodeDisplayPairing(secret, service, null),
        )
    }

    private fun keysOf(json: String): List<String> =
        Regex("\"(\\w+)\":").findAll(json).map { it.groupValues[1] }.toList()

    @Test
    fun provisioningFitsTheDisplay512ByteWrite() {
        assertTrue(displayProvisioningFits("a".repeat(MAX_DISPLAY_PROVISIONING_BYTES)))
        assertFalse(displayProvisioningFits("a".repeat(MAX_DISPLAY_PROVISIONING_BYTES + 1)))
        // UTF-8: ñ is two bytes, so 256 fit and 257 do not.
        assertTrue(displayProvisioningFits("ñ".repeat(256)))
        assertFalse(displayProvisioningFits("ñ".repeat(257)))
    }

}
