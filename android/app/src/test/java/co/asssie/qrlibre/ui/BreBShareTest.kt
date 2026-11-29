package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A share with an image that cannot be decoded must not fall back to the
 * caption text: the owner needs to know the picture itself was unreadable.
 * A text-only share keeps the general "not a Bre-B QR" message.
 */
class BreBShareTest {

    /** Synthetic shape only; the owner's real payload never appears here. */
    private val synthetic = "00020101021126370012CO.COM.RBM0112345678901234567890" +
        "5204599953039865802BR5910TIENDA DEMO6007BOGOTA63041A2B"

    @Test
    fun aDecodedBreBPayloadIsImported() {
        assertEquals(
            BreBShareOutcome.IMPORTED,
            breBShareOutcome(synthetic, hadImage = true),
        )
        assertEquals(
            BreBShareOutcome.IMPORTED,
            breBShareOutcome(synthetic, hadImage = false),
        )
    }

    @Test
    fun anUndecodableImageReportsTheImageItself() {
        assertEquals(
            BreBShareOutcome.IMAGE_UNREADABLE,
            breBShareOutcome(decoded = null, hadImage = true),
        )
    }

    @Test
    fun anImageThatDecodesToSomethingElseIsNotBreB() {
        assertEquals(
            BreBShareOutcome.NOT_BREB,
            breBShareOutcome("https://example.test/pago", hadImage = true),
        )
    }

    @Test
    fun aTextOnlyShareKeepsTheGeneralMessage() {
        assertEquals(
            BreBShareOutcome.NOT_BREB,
            breBShareOutcome("hola", hadImage = false),
        )
        assertEquals(
            BreBShareOutcome.NOT_BREB,
            breBShareOutcome(decoded = null, hadImage = false),
        )
    }
}
