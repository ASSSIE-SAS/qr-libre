package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.pairing.CaptureMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * A capture this phone stored and will announce itself.
 *
 * [packageName] travels with the message because the payment rule needs the
 * exact source, and the Bluetooth [CaptureMessage] carries only the app label.
 */
data class LocalNotice(
    val packageName: String,
    val message: CaptureMessage,
    /** A fixed sentence for a foreground result; captured notices leave it null. */
    val forcedText: String? = null,
)

/**
 * One announcement decided and ready to play: [text] is the sentence and
 * [withCue] says whether it opens with the tone and the vibration.
 */
data class CuePlan(val text: String, val withCue: Boolean)

/**
 * The device side of the local announcement: it decides the sentence, plays
 * the cue and speaks it.
 *
 * The interface exists so the ordered queue below can be exercised without an
 * Android audio stack. [speak] must suspend until the utterance is done, so
 * the queue never overlaps two sentences; a failure never throws.
 */
interface CueSink {

    /** The cue for [notice], or null when it must stay quiet. */
    fun plan(notice: LocalNotice): CuePlan?

    /** Starts the tone and the vibration together; each may fail on its own. */
    fun playCue()

    /** Stops whatever is left of the cue; safe to call twice. */
    fun releaseCue()

    /** Speaks [text] and returns once the engine reports it is done. */
    suspend fun speak(text: String)

    /** Formats a summary announcement when more than 3 notices wait in queue. */
    fun summarizeBacklog(lastText: String, skippedCount: Int): String =
        "$lastText, y $skippedCount más"

    /** Releases the audio resources; the sink is unusable afterwards. */
    fun close() {}
}

/**
 * The hand-off from the notification listener to whoever can speak.
 *
 * A single ordered [Channel] replaces the old last-value state: every stored
 * capture is queued once, in the order it arrived, and exactly one consumer
 * plays them one after another. That consumer is the notification listener
 * right after a reboot (Android 15 refuses a `mediaPlayback` foreground start
 * there) or [SpeakerService] when it is already running; [ensure] makes the
 * second caller reuse the live consumer instead of creating a rival one.
 *
 * The queue is process-wide because the capture phone never has more than one
 * destination for its own voice. [detach] drops whatever is still queued, so a
 * notice waiting behind a delegation change is never replayed later.
 */
object LocalAnnouncer {

    private val lock = Any()

    /**
     * The queue of the current consumer, or of the next one while nobody is
     * attached. [detach] replaces it: a consumer that was just cancelled can
     * still take one element, and on a shared queue that would be a payment
     * published for its successor.
     */
    private var notices = Channel<LocalNotice>(Channel.UNLIMITED)

    /**
     * The queue owns its thread: the caller may be the main thread (the
     * service) and the work here is decoding, parsing and speaking, none of
     * which belongs there. One coroutine, one thread, no interleaving.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val consumerScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    /** The single consumer coroutine; also the cue job cancelled by [detach]. */
    private var cueJob: Job? = null

    /** Who is playing the queue right now, or null when nobody is. */
    private var sink: CueSink? = null

    /** Queues [message]; called only after the row exists in the table. */
    fun publish(packageName: String, message: CaptureMessage) {
        synchronized(lock) {
            notices.trySend(LocalNotice(packageName, message))
        }
    }

    /** Queues a fixed sentence for a foreground result, such as a duplicate scan. */
    fun publishSpeech(text: String) {
        notices.trySend(
            LocalNotice(
                packageName = "",
                message = CaptureMessage(
                    id = 0,
                    app = "",
                    title = "",
                    body = "",
                    epochMs = 0,
                    verdict = null,
                ),
                forcedText = text,
            ),
        )
    }

    /**
     * Starts the consumer for [player] unless one is already running.
     *
     * Returns true when [player] is the sink that owns the queue after the
     * call: either it was just attached or it already was. A false return means
     * another sink (the listener, or the service) is speaking and [player] must
     * be closed by its creator.
     */
    fun ensure(player: CueSink): Boolean {
        synchronized(lock) {
            if (cueJob?.isActive == true) return sink === player
            sink = player
            val queue = notices
            cueJob = consumerScope.launch { consume(player, queue) }
            return true
        }
    }

    /** True while a sink is playing the queue; saves building a second one. */
    fun isAttached(): Boolean = synchronized(lock) { cueJob?.isActive == true }

    /**
     * Stops the consumer and drops pending notices.
     *
     * The running cue is cancelled and its tone and vibration are released, so
     * a mode change or a delegation leaves no sound behind. Returns the sink
     * that was detached (if any) so its owner can close it.
     *
     * With [owner], nothing happens unless that sink is the one playing: a
     * listener or a service that shuts down must not silence the other one.
     */
    fun detach(owner: CueSink? = null): CueSink? {
        val active: CueSink?
        synchronized(lock) {
            if (owner != null && sink !== owner) return null
            cueJob?.cancel()
            cueJob = null
            active = sink
            sink = null
            notices = Channel(Channel.UNLIMITED)
        }
        active?.releaseCue()
        return active
    }

    /** Drops every queued notice, so a later start does not replay them. */
    fun forget() {
        synchronized(lock) {
            while (notices.tryReceive().isSuccess) {
                // Draining only: the queue keeps accepting new notices.
            }
        }
    }

    /**
     * One sequential consumer: drains any burst that accumulated behind the
     * previous utterance. Up to 3 queued notices play in full order; when
     * more than 3 wait together, only the latest plays with "y N más".
     */
    private suspend fun consume(player: CueSink, queue: Channel<LocalNotice>) {
        for (first in queue) {
            val batch = mutableListOf(first)
            while (true) {
                val extra = queue.tryReceive().getOrNull() ?: break
                batch += extra
            }
            val plans = batch.mapNotNull { notice ->
                try {
                    player.plan(notice)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // A refused plan stays silent; the next notice still plays.
                    null
                }
            }
            if (plans.isEmpty()) continue
            val toPlay = if (plans.size > BACKLOG_SUMMARY_THRESHOLD) {
                val last = plans.last()
                listOf(last.copy(text = player.summarizeBacklog(last.text, plans.size - 1)))
            } else {
                plans
            }
            for (cue in toPlay) {
                // Detached while it was deciding: nothing may sound any more.
                currentCoroutineContext().ensureActive()
                if (cue.withCue) {
                    player.playCue()
                    try {
                        // The voice follows the tone instead of overlapping it.
                        delay(LocalCue.SPEECH_DELAY_MS)
                    } finally {
                        // Released even when the cue is cancelled mid-beat, and
                        // always before the next cue can start its own tone.
                        player.releaseCue()
                    }
                }

                try {
                    player.speak(cue.text)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // A failed sentence never stops the queue.
                }
            }
        }
    }

    private const val BACKLOG_SUMMARY_THRESHOLD = 3
}
