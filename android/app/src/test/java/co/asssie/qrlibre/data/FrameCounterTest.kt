package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.domain.FrameCounter

class FrameCounterTest {

    @Test
    fun nextStartsAtOneAndNeverRepeatsAValue() {
        assertEquals(1L, FrameCounter.next(0))
        assertEquals(2L, FrameCounter.next(1))
        assertEquals(42L, FrameCounter.next(41))
    }

    @Test
    fun nextStartsOverAfterAnImpossibleOverflow() {
        assertEquals(1L, FrameCounter.next(Long.MAX_VALUE))
    }

    @Test
    fun acceptsOnlyAStrictlyGreaterPositiveValue() {
        assertFalse(FrameCounter.accepts(0, 0))
        assertFalse(FrameCounter.accepts(0, -1))
        assertTrue(FrameCounter.accepts(0, 1))
        assertTrue(FrameCounter.accepts(41, 42))
        assertFalse("a replayed counter is not fresh", FrameCounter.accepts(42, 42))
        assertFalse("an older counter is not fresh", FrameCounter.accepts(42, 41))
    }
}
