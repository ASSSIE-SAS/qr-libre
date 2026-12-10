package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.pairing.CaptureMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A capture this phone stored and will announce itself.
 *
 * [packageName] travels with the message because the payment rule needs the
 * exact source, and the Bluetooth [CaptureMessage] carries only the app label.
 */
data class LocalNotice(val packageName: String, val message: CaptureMessage)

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

    private val notices = Channel<LocalNotice>(Channel.UNLIMITED)
    private val lock = Any()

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
        notices.trySend(LocalNotice(packageName, message))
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
            cueJob = consumerScope.launch { consume(player) }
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
     */
    fun detach(): CueSink? {
        val active: CueSink?
        synchronized(lock) {
            cueJob?.cancel()
            cueJob = null
            active = sink
            sink = null
        }
        forget()
        active?.releaseCue()
        return active
    }

    /** Drops every queued notice, so a later start does not replay them. */
    fun forget() {
        while (notices.tryReceive().isSuccess) {
            // Draining only: the queue keeps accepting new notices.
        }
    }

    /**
     * The one sequential consumer: tone, a beat, then the sentence, and the
     * next notice only after the engine finished this one.
     */
    private suspend fun consume(player: CueSink) {
        for (notice in notices) {
            val cue = try {
                player.plan(notice)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // A refused plan stays silent; the next notice still plays.
                null
            } ?: continue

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
