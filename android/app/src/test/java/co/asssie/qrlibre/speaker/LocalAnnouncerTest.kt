package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.pairing.CaptureMessage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalAnnouncerTest {

    /** Records what the queue asked the device to do, in order. */
    private class RecordingSink(
        private val quiet: Boolean = false,
        private val blockSpeech: CompletableDeferred<Unit>? = null,
    ) : CueSink {

        private val lock = Any()
        private val recorded = mutableListOf<String>()
        val started = CountDownLatch(1)
        var closed = false

        val events: List<String>
            get() = synchronized(lock) { recorded.toList() }

        override fun plan(notice: LocalNotice): CuePlan? {
            if (quiet) return null
            return CuePlan(text = notice.forcedText ?: "pay-${notice.message.id}", withCue = true)
        }

        override fun playCue() {
            synchronized(lock) { recorded += "tone" }
        }

        override fun releaseCue() {
            synchronized(lock) { recorded += "tone-off" }
        }

        override suspend fun speak(text: String) {
            synchronized(lock) { recorded += "speak:$text" }
            started.countDown()
            blockSpeech?.await()
            synchronized(lock) { recorded += "done:$text" }
        }

        override fun close() {
            closed = true
        }
    }

    private fun message(id: Long) = CaptureMessage(
        id = id,
        app = "Nequi",
        title = "Recibiste",
        body = "Te llegaron $20.000",
        epochMs = 1_700_000_000_000 + id,
        verdict = null,
    )

    @Before
    fun reset() {
        LocalAnnouncer.detach()?.close()
        LocalAnnouncer.forget()
    }

    @After
    fun cleanUp() {
        LocalAnnouncer.detach()?.close()
        LocalAnnouncer.forget()
    }

    private fun awaitCompleted(sink: RecordingSink, expected: Int) {
        val deadline = System.currentTimeMillis() + 10_000
        while (sink.events.count { it.startsWith("done:") } < expected) {
            assertTrue("queue did not finish $expected cues", System.currentTimeMillis() < deadline)
            Thread.sleep(5)
        }
    }

    @Test
    fun aForcedSentenceIsQueuedForAManualResult() {
        val sink = RecordingSink()
        assertTrue(LocalAnnouncer.ensure(sink))

        LocalAnnouncer.publishSpeech("Pago duplicado.")
        awaitCompleted(sink, 1)

        assertTrue("the result must be spoken", sink.events.contains("speak:Pago duplicado."))
    }

    @Test
    fun upToThreeWaitingPaymentsPlayEveryCueInOrder() {
        val blocked = CompletableDeferred<Unit>()
        val sink = RecordingSink(blockSpeech = blocked)
        assertTrue(LocalAnnouncer.ensure(sink))

        LocalAnnouncer.publish("com.nequi.MobileApp", message(1))
        assertTrue(sink.started.await(5, TimeUnit.SECONDS))
        (2L..4L).forEach { LocalAnnouncer.publish("com.nequi.MobileApp", message(it)) }
        blocked.complete(Unit)
        awaitCompleted(sink, 4)

        val expected = buildList {
            (1L..4L).forEach { id ->
                add("tone")
                add("tone-off")
                add("speak:pay-$id")
                add("done:pay-$id")
            }
        }
        assertEquals(expected, sink.events)
    }

    @Test
    fun moreThanThreeWaitingNoticesSpeakLastAndCount() {
        val blocked = CompletableDeferred<Unit>()
        val sink = RecordingSink(blockSpeech = blocked)
        assertTrue(LocalAnnouncer.ensure(sink))

        LocalAnnouncer.publish("com.nequi.MobileApp", message(1))
        assertTrue(sink.started.await(5, TimeUnit.SECONDS))
        (2L..5L).forEach { LocalAnnouncer.publish("com.nequi.MobileApp", message(it)) }
        blocked.complete(Unit)
        awaitCompleted(sink, 2)

        assertEquals(
            listOf(
                "tone",
                "tone-off",
                "speak:pay-1",
                "done:pay-1",
                "tone",
                "tone-off",
                "speak:pay-5, y 3 más",
                "done:pay-5, y 3 más",
            ),
            sink.events,
        )
    }

    @Test
    fun theNextToneWaitsForThePreviousSentenceToFinish() {
        val sink = RecordingSink()
        LocalAnnouncer.ensure(sink)

        (1L..3L).forEach { LocalAnnouncer.publish("com.nequi.MobileApp", message(it)) }
        awaitCompleted(sink, 3)

        // No tone may start while a sentence is still being spoken, and the
        // previous payment cannot release its tone over the next one.
        val events = sink.events
        events.forEachIndexed { index, event ->
            if (event == "tone" && index > 0) {
                assertFalse(
                    "the previous sentence was still playing when the next cue began",
                    events[index - 1].startsWith("speak:"),
                )
            }
        }
        assertEquals(3, events.count { it == "tone" })
        assertEquals(3, events.count { it.startsWith("done:") })
    }

    @Test
    fun aQuietNoticeNeverPlaysTheCue() {
        val sink = RecordingSink(quiet = true)
        LocalAnnouncer.ensure(sink)

        LocalAnnouncer.publish("com.nequi.MobileApp", message(1))
        Thread.sleep(200)

        assertTrue(sink.events.isEmpty())
    }

    @Test
    fun detachingCancelsTheCurrentCueAndDropsWhatIsQueued() {
        val blocked = CompletableDeferred<Unit>()
        val sink = RecordingSink(blockSpeech = blocked)
        assertTrue(LocalAnnouncer.ensure(sink))

        LocalAnnouncer.publish("com.nequi.MobileApp", message(1))
        LocalAnnouncer.publish("com.nequi.MobileApp", message(2))
        assertTrue(
            "the first cue never started",
            sink.started.await(5, TimeUnit.SECONDS),
        )

        // The first sentence is holding the queue when the mode changes.
        val detached = LocalAnnouncer.detach()

        assertEquals(sink, detached)
        assertFalse(
            "the second, never-spoken payment was replayed after the mode change",
            sink.events.any { it.contains("pay-2") },
        )
        // Nothing can resume the cancelled sentence.
        blocked.complete(Unit)
        Thread.sleep(300)
        val events = sink.events
        assertFalse(
            "the second, never-spoken payment was replayed after the mode change",
            events.any { it.contains("pay-2") },
        )
        assertEquals(1, events.count { it == "speak:pay-1" })
        assertFalse("the cancelled sentence finished", events.any { it.startsWith("done:") })
        assertTrue("the cue was never released", events.contains("tone-off"))
    }

    @Test
    fun aSecondEnsureReusesTheRunningConsumer() {
        val first = RecordingSink()
        val second = RecordingSink()

        assertTrue(LocalAnnouncer.ensure(first))
        assertFalse(LocalAnnouncer.ensure(second))

        LocalAnnouncer.publish("com.nequi.MobileApp", message(1))
        awaitCompleted(first, 1)

        assertEquals(4, first.events.size)
        assertTrue(second.events.isEmpty())
        assertFalse(second.closed)
    }

    @Test
    fun aCancelledSentenceDoesNotEscapeAsACrash() {
        val sink = object : CueSink {
            override fun plan(notice: LocalNotice) = CuePlan("pay", withCue = false)
            override fun playCue() = Unit
            override fun releaseCue() = Unit
            override suspend fun speak(text: String) = awaitCancellation()
        }
        assertTrue(LocalAnnouncer.ensure(sink))

        LocalAnnouncer.publish("com.nequi.MobileApp", message(1))
        // Give the consumer a moment to reach the never-ending sentence.
        Thread.sleep(200)

        LocalAnnouncer.detach()
        Thread.sleep(200)
    }

    @Test
    fun aSinkThatIsNotPlayingCannotSilenceTheOneThatIs() {
        val playing = RecordingSink()
        val other = RecordingSink()
        assertTrue(LocalAnnouncer.ensure(playing))

        assertEquals(null, LocalAnnouncer.detach(other))
        assertTrue(LocalAnnouncer.isAttached())

        assertEquals(playing, LocalAnnouncer.detach(playing))
        assertFalse(LocalAnnouncer.isAttached())
    }

    @Test
    fun aReplacedConsumerNeverTakesThePaymentOfTheNextOne() {
        repeat(300) { round ->
            LocalAnnouncer.ensure(RecordingSink())
            LocalAnnouncer.detach()

            val spoken = CountDownLatch(1)
            val next = object : CueSink {
                override fun plan(notice: LocalNotice) = CuePlan("pay", withCue = false)
                override fun playCue() = Unit
                override fun releaseCue() = Unit
                override suspend fun speak(text: String) = spoken.countDown()
            }
            assertTrue(LocalAnnouncer.ensure(next))
            LocalAnnouncer.publish("com.nequi.MobileApp", message(1))

            assertTrue("payment lost in round $round", spoken.await(5, TimeUnit.SECONDS))
            LocalAnnouncer.detach()
        }
    }
}
