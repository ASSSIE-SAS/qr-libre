package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The image decoder tries the sharpest version first, then falls back to
 * coarser samples. These cases pin the sample ladder for the screenshot that
 * originally failed (1080x2400) and for images too large to decode at full
 * resolution without risking an out-of-memory crash.
 */
class QrImageDecoderTest {

    @Test
    fun a1080x2400ScreenshotIsTriedAtFullResolutionFirst() {
        val ladder = sampleLadder(1080, 2400)

        assertEquals(1, ladder.first())
        assertTrue("a 1080x2400 image should also try a coarser sample: $ladder", ladder.size > 1)
        assertEquals(ladder.sorted(), ladder)
    }

    @Test
    fun aHugeCameraImageStartsInsideTheMemoryBound() {
        val ladder = sampleLadder(12000, 9000)
        val first = ladder.first()

        assertTrue("first sample was $first", first == 3 || first == 4)
        assertTrue("12000 / $first exceeds the bound", 12000 / first <= 4096)
        assertTrue("9000 / $first exceeds the bound", 9000 / first <= 4096)
        assertEquals(ladder.sorted(), ladder)
        assertTrue("the full-resolution pass must be skipped: $ladder", ladder.none { it == 1 })
    }

    @Test
    fun aSmallImageNeedsNoDownsampling() {
        assertEquals(listOf(1), sampleLadder(200, 200))
    }

    @Test
    fun anImageExactlyAtTheFullResolutionBoundStartsAtOne() {
        assertEquals(1, sampleLadder(4096, 3000).first())
    }

    @Test
    fun aDegenerateSizeStillProducesOnePass() {
        assertEquals(listOf(1), sampleLadder(0, 2400))
    }
}
