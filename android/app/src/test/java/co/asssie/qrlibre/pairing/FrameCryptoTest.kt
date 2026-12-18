package co.asssie.qrlibre.pairing

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameCryptoTest {

    private val secret = ByteArray(16) { it.toByte() }
    private val otherSecret = ByteArray(16) { (it + 1).toByte() }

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

    @Test
    fun hkdfMatchesRfc5869TestVectorOne() {
        val okm = hkdfSha256(
            ikm = ByteArray(22) { 0x0b },
            salt = hex("000102030405060708090a0b0c"),
            info = hex("f0f1f2f3f4f5f6f7f8f9"),
            length = 42,
        )

        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf" +
                "34007208d5b887185865",
            okm.toHex(),
        )
    }

    @Test
    fun derivedKeyIsDeterministicForTheSameSecret() {
        assertEquals(deriveFrameKey(secret).toHex(), deriveFrameKey(secret).toHex())
        assertNotEquals(deriveFrameKey(secret).toHex(), deriveFrameKey(otherSecret).toHex())
    }

    @Test
    fun sealAndOpenRoundTripTheMinimalFrame() {
        val sealed = sealFrame(frame, secret)

        assertTrue(sealed.startsWith("v2:"))
        assertEquals(frame, openFrame(sealed, secret))
    }

    @Test
    fun ciphertextDoesNotContainTheNotificationText() {
        val noText = frame.copy(app = "Banco Demo")
        val sealed = sealFrame(noText, secret)

        assertFalse("a notification body must never appear in the wire", sealed.contains("Recibiste"))
        assertFalse("a notification title must never appear in the wire", sealed.contains("Te llegó"))
    }

    @Test
    fun everyFrameUsesAFreshNonce() {
        assertNotEquals(sealFrame(frame, secret), sealFrame(frame, secret))
    }

    @Test
    fun aDifferentSecretCannotOpenTheFrame() {
        assertNull(openFrame(sealFrame(frame, secret), otherSecret))
    }

    @Test
    fun aTamperedCiphertextIsRejected() {
        val sealed = sealFrame(frame, secret)
        val bytes = Base64.getUrlDecoder().decode(sealed.removePrefix("v2:"))
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x01).toByte()
        val tampered = "v2:" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        assertNull(openFrame(tampered, secret))
    }

    @Test
    fun aTamperedNonceIsRejected() {
        val sealed = sealFrame(frame, secret)
        val bytes = Base64.getUrlDecoder().decode(sealed.removePrefix("v2:"))
        bytes[0] = (bytes[0].toInt() xor 0x01).toByte()
        val tampered = "v2:" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        assertNull(openFrame(tampered, secret))
    }

    @Test
    fun aTruncatedFrameIsRejected() {
        val sealed = sealFrame(frame, secret)

        assertNull(openFrame(sealed.dropLast(4), secret))
        assertNull(openFrame("v2:", secret))
    }

    @Test
    fun plaintextV1FramesAreRejected() {
        assertNull(openFrame("{\"id\":7}\nv1:abc", secret))
        assertNull(openFrame("{\"id\":7}", secret))
    }

    @Test
    fun anEmptySecretFailsClosed() {
        assertNull(openFrame(sealFrame(frame, secret), ByteArray(0)))

        val threw = try {
            sealFrame(frame, ByteArray(0))
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue("sealing without a pairing secret must throw", threw)
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    private fun hex(text: String): ByteArray =
        text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun syncRequestRoundTripsAndRejectsOtherSecretOrGarbage() {
        val request = sealSyncRequest(secret)
        assertTrue(request.startsWith("sync1:"))
        assertTrue(isSyncRequest(request, secret))
        assertFalse(isSyncRequest(request, otherSecret))
        assertFalse(isSyncRequest("sync1:garbage", secret))
        assertFalse(isSyncRequest("", secret))
    }
}
