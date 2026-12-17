package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.data.preferences.cryptoUid
import co.asssie.qrlibre.data.preferences.decodeSpeakerCredits
import co.asssie.qrlibre.data.preferences.encodeSpeakerCredits
import co.asssie.qrlibre.pairing.CaptureFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerCreditStoreTest {

    @Test
    fun codecRoundTripsEscapedAppAndUid() {
        val entries = listOf(
            SpeakerCredit("n:1", "Banco; Demo: Café ☕", "com.x", 1_000L, 500_000L),
            SpeakerCredit("e:42", "Bancolombia", "co.asssie.qrlibre.email", 2_000L, 700_000L),
        )

        assertEquals(entries, decodeSpeakerCredits(encodeSpeakerCredits(entries)))
        assertTrue(decodeSpeakerCredits(null).isEmpty())
        assertTrue(decodeSpeakerCredits("").isEmpty())
        assertTrue(decodeSpeakerCredits("bad;:::").isEmpty())
    }

    @Test
    fun rejectsMalformedEntriesButKeepsValidOnes() {
        val valid = SpeakerCredit("n:1", "Nequi", "com.nequi", 1_000L, 500_000L)
        val encoded = "bad;:::;" + encodeSpeakerCredits(listOf(valid)) + ";n:2:a:b:0:10"

        assertEquals(listOf(valid), decodeSpeakerCredits(encoded))
    }

    @Test
    fun cryptoUidFallsBackForOldSendersAndUsesTheFrameUidWhenPresent() {
        val frame = CaptureFrame(7, "Nequi", "com.nequi", true, 1_000L, "payment", 500_000L, 42)

        assertEquals("x:7:1000:500000", cryptoUid(frame))
        assertEquals("n:1", cryptoUid(frame.copy(uid = "n:1")))
        assertFalse(cryptoUid(frame).isBlank())
    }
}
