package co.asssie.qrlibre.speaker

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCueTest {

    @Test
    fun theVibrationIsOneShortDoubleBeat() {
        assertArrayEquals(longArrayOf(0, 120, 80, 120), LocalCue.VIBRATION_MS.copyOf())
    }

    @Test
    fun theCueStartsWithoutAWaitAndFitsInHalfASecond() {
        assertEquals("the pattern opens with no silent prelude", 0L, LocalCue.VIBRATION_MS.first())

        val duration = LocalCue.VIBRATION_MS.sum()
        assertTrue("a cue that lasts $duration ms is not short", duration in 1..500)
    }

    @Test
    fun theVoiceWaitsForTheToneToFinish() {
        assertEquals(300, LocalCue.TONE_MS)
        assertEquals(400L, LocalCue.SPEECH_DELAY_MS)
        assertTrue(
            "the voice must not cut the tone",
            LocalCue.TONE_MS < LocalCue.SPEECH_DELAY_MS,
        )
    }

    @Test
    fun theToneVolumeStaysInsideThePlatformRange() {
        assertTrue(LocalCue.VOLUME in 0..100)
    }
}
