package co.asssie.qrlibre.email

import co.asssie.qrlibre.domain.LegalGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A payment polled while the voice is still starting is announced late, never
 * dropped, and the watch only runs with the current legal version accepted.
 */
class EmailWatchQueueAndGateTest {

    private fun utterance(seq: Int) = PendingUtterance("email-$seq", "pago $seq")

    @Test
    fun sentencesWaitUntilTheEngineIsReady() {
        val queue = PendingSpeechQueue()
        val spoken = mutableListOf<String>()

        queue.enqueueOrRun(utterance(1)) { spoken += it.id }
        queue.enqueueOrRun(utterance(2)) { spoken += it.id }

        assertTrue(spoken.isEmpty())
        assertEquals(2, queue.pendingCount())
    }

    @Test
    fun theBacklogIsSpokenInArrivalOrderOnceReady() {
        val queue = PendingSpeechQueue()
        val spoken = mutableListOf<String>()
        queue.enqueueOrRun(utterance(1)) { spoken += it.id }
        queue.enqueueOrRun(utterance(2)) { spoken += it.id }

        queue.markReady { spoken += it.id }

        assertEquals(listOf("email-1", "email-2"), spoken)
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun afterReadyASentenceIsSpokenRightAway() {
        val queue = PendingSpeechQueue()
        val spoken = mutableListOf<String>()
        queue.markReady { spoken += it.id }

        queue.enqueueOrRun(utterance(3)) { spoken += it.id }

        assertEquals(listOf("email-3"), spoken)
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun resetForgetsTheBacklogAndWaitsAgain() {
        val queue = PendingSpeechQueue()
        val spoken = mutableListOf<String>()
        queue.enqueueOrRun(utterance(1)) { spoken += it.id }
        queue.reset()

        queue.markReady { spoken += it.id }
        assertTrue(spoken.isEmpty())

        queue.reset()
        queue.enqueueOrRun(utterance(2)) { spoken += it.id }
        assertTrue(spoken.isEmpty())
        assertEquals(1, queue.pendingCount())
    }

    @Test
    fun aFullBacklogDropsTheOldestSentence() {
        val queue = PendingSpeechQueue(capacity = 2)
        val spoken = mutableListOf<String>()
        queue.enqueueOrRun(utterance(1)) { spoken += it.id }
        queue.enqueueOrRun(utterance(2)) { spoken += it.id }
        queue.enqueueOrRun(utterance(3)) { spoken += it.id }

        queue.markReady { spoken += it.id }

        assertEquals(listOf("email-2", "email-3"), spoken)
    }

    @Test
    fun theWatchStartsOnlyWithTheCurrentLegalVersion() {
        assertFalse(canStartEmailWatch(0))
        assertFalse(canStartEmailWatch(LegalGate.LEGAL_VERSION - 1))
        assertTrue(canStartEmailWatch(LegalGate.LEGAL_VERSION))
    }

    @Test
    fun launchAsksForAcceptanceOnlyForAPairedWatchWithAnOldVersion() {
        val old = LegalGate.LEGAL_VERSION - 1
        val current = LegalGate.LEGAL_VERSION

        assertTrue(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = true, acceptedLegalVersion = 0))
        assertTrue(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = true, acceptedLegalVersion = old))
        assertFalse(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = true, acceptedLegalVersion = current))
        assertFalse(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = false, acceptedLegalVersion = old))
        assertFalse(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = false, hasToken = true, acceptedLegalVersion = old))
    }
}
