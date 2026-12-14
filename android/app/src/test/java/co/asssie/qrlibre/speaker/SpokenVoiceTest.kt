package co.asssie.qrlibre.speaker

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A dead speech engine is replaced once; a spoken sentence is never repeated. */
class SpokenVoiceTest {

    private fun run(vararg outcomes: SpeechOutcome): Pair<Boolean, List<String>> {
        val steps = mutableListOf<String>()
        val pending = outcomes.toMutableList()
        val spoken = runBlocking {
            speakWithRecovery(
                attempt = {
                    steps += "speak"
                    pending.removeAt(0)
                },
                restart = { steps += "restart" },
            )
        }
        return spoken to steps
    }

    @Test
    fun aHealthyEngineSpeaksOnce() {
        val (spoken, steps) = run(SpeechOutcome.SPOKEN)

        assertTrue(spoken)
        assertEquals(listOf("speak"), steps)
    }

    @Test
    fun aDeadEngineIsReplacedAndTheSentenceIsSaid() {
        val (spoken, steps) = run(SpeechOutcome.FAILED, SpeechOutcome.SPOKEN)

        assertTrue(spoken)
        assertEquals(listOf("speak", "restart", "speak"), steps)
    }

    @Test
    fun aPhoneWithoutVoiceGivesUpAfterOneRestart() {
        val (spoken, steps) = run(SpeechOutcome.FAILED, SpeechOutcome.FAILED)

        assertFalse(spoken)
        assertEquals(listOf("speak", "restart", "speak"), steps)
    }
}
