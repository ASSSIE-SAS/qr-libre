package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.image.QR_DECODE_MAX_EDGE
import co.asssie.qrlibre.data.image.QR_DECODE_MIN_EDGE
import co.asssie.qrlibre.data.image.isReadableImageScheme
import co.asssie.qrlibre.data.image.sampleLadder

/**
 * The image decoder must never allocate a full-size bitmap for a big photo or
 * screenshot. These cases pin the sample ladder: the first pass stays inside
 * the memory bound and no pass is larger than the bound allows.
 */
class QrImageDecoderTest {

    @Test
    fun aLargeScreenshotStartsInsideTheMemoryBound() {
        val ladder = sampleLadder(1080, 2400)

        val firstEdge = 2400 / ladder.first()
        assertTrue(
            "first pass decodes a $firstEdge px edge, above $QR_DECODE_MAX_EDGE",
            firstEdge <= QR_DECODE_MAX_EDGE,
        )
        assertTrue("a 1080x2400 image must be subsampled: $ladder", ladder.first() > 1)
        assertEquals(ladder.sorted(), ladder)
    }

    @Test
    fun aHugeCameraImageNeverStartsAtFullResolution() {
        val ladder = sampleLadder(12000, 9000)
        val first = ladder.first()

        assertTrue("the full-resolution pass must be skipped: $ladder", ladder.none { it == 1 })
        assertTrue("12000 / $first exceeds the bound", 12000 / first <= QR_DECODE_MAX_EDGE)
        assertTrue("9000 / $first exceeds the bound", 9000 / first <= QR_DECODE_MAX_EDGE)
        assertEquals(ladder.sorted(), ladder)
    }

    @Test
    fun theFirstPassNeverExceedsTheBoundForAnySize() {
        for (edge in listOf(1, 799, 800, 1600, 1601, 2400, 4096, 8000, 12000)) {
            val first = sampleLadder(edge, edge / 2 + 1).first()
            assertTrue(
                "size $edge decoded at ${edge / first}",
                edge / first <= QR_DECODE_MAX_EDGE,
            )
        }
    }

    @Test
    fun theLadderStopsOnceItIsBelowTheMinimumEdge() {
        val ladder = sampleLadder(12000, 9000)

        assertTrue(
            "the last pass should be at most $QR_DECODE_MIN_EDGE: $ladder",
            12000 / ladder.last() <= QR_DECODE_MIN_EDGE,
        )
    }

    @Test
    fun aSmallImageNeedsNoDownsampling() {
        assertEquals(listOf(1), sampleLadder(200, 200))
    }

    @Test
    fun anImageExactlyAtTheBoundStartsAtOne() {
        assertEquals(1, sampleLadder(QR_DECODE_MAX_EDGE, QR_DECODE_MAX_EDGE).first())
    }

    @Test
    fun onePixelOverTheBoundIsSubsampled() {
        assertEquals(2, sampleLadder(QR_DECODE_MAX_EDGE + 1, 100).first())
    }

    @Test
    fun aDegenerateSizeStillProducesOnePass() {
        assertEquals(listOf(1), sampleLadder(0, 2400))
        assertEquals(listOf(1), sampleLadder(2400, -1))
    }

    @Test
    fun onlyContentUrisAreOpened() {
        assertTrue(isReadableImageScheme("content"))
        assertTrue(isReadableImageScheme("CONTENT"))
        assertFalse(isReadableImageScheme("file"))
        assertFalse(isReadableImageScheme("android.resource"))
        assertFalse(isReadableImageScheme(null))
    }
}
