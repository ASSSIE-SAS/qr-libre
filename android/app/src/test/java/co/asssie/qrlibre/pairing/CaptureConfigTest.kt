package co.asssie.qrlibre.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureConfigTest {

    private val secret = ByteArray(16) { (it + 1).toByte() }
    private val config = CaptureConfig(
        darkTheme = true,
        dayStartHour = 20,
        dayEndHour = 4,
    )

    @Test
    fun theConfigSurvivesTheJsonRoundTrip() {
        val encoded = encodeCaptureConfig(config)

        assertEquals(config, decodeCaptureConfig(encoded))
        assertEquals(
            "{\"dark_theme\":true,\"day_start_hour\":20,\"day_end_hour\":4}",
            encoded,
        )
    }

    @Test
    fun malformedOrIncompleteConfigIsRejected() {
        assertNull(decodeCaptureConfig("no es json"))
        assertNull(decodeCaptureConfig("{}"))
        assertNull(decodeCaptureConfig("{\"dark_theme\":true,\"day_start_hour\":20}"))
        assertNull(
            decodeCaptureConfig(
                "{\"dark_theme\":true,\"day_start_hour\":24,\"day_end_hour\":4}",
            ),
        )
        assertNull(
            decodeCaptureConfig(
                "{\"dark_theme\":true,\"day_start_hour\":20,\"day_end_hour\":-1}",
            ),
        )
    }

    @Test
    fun theConfigIsSealedForThePairedPhone() {
        val sealed = sealConfig(config, secret)

        assertTrue(sealed.startsWith(CONFIG_PREFIX))
        assertEquals(config, openConfig(sealed, secret))
        assertFalse(sealed.contains("day_start_hour"))
    }

    @Test
    fun anotherSecretOrATamperedConfigIsRejected() {
        val sealed = sealConfig(config, secret)
        val wrong = ByteArray(16) { (it + 9).toByte() }

        assertNull(openConfig(sealed, wrong))
        assertNull(openConfig(sealed.dropLast(2) + "AA", secret))
    }

    @Test
    fun aFrameAndAConfigDoNotOpenAsEachOther() {
        val frame = CaptureFrame(
            id = 1,
            app = "Nequi",
            pkg = "com.nequi.MobileApp",
            providerVerified = true,
            epochMs = 1_700_000_000_000,
            verdict = null,
            amountMinor = 10_000,
            counter = 1,
        )
        val sealedFrame = sealFrame(frame, secret)
        val sealedConfig = sealConfig(config, secret)

        assertNotNull(openFrame(sealedFrame, secret))
        assertNull(openConfig(sealedFrame, secret))
        assertNotNull(openConfig(sealedConfig, secret))
        assertNull(openFrame(sealedConfig, secret))
    }
}
