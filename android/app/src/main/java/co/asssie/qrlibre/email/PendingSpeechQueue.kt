package co.asssie.qrlibre.email

/** One sentence waiting for the voice, with the utterance id the engine reports. */
internal data class PendingUtterance(val id: String, val text: String)

/**
 * Holds what the email watch has to say until the text-to-speech engine is
 * ready, so a payment polled during a cold start is announced late instead of
 * never: the watch cursor has already moved past it.
 *
 * Everything runs under one lock, including the call into the engine, so a
 * sentence that arrives while the backlog is flushing cannot jump ahead of it.
 * The backlog is bounded; past [capacity] the oldest sentence is dropped, which
 * only happens if the engine never comes up.
 */
internal class PendingSpeechQueue(private val capacity: Int = DEFAULT_CAPACITY) {

    private val lock = Any()
    private val pending = ArrayDeque<PendingUtterance>()
    private var ready = false

    /** Speaks [utterance] now when the engine is ready, otherwise keeps it in order. */
    fun enqueueOrRun(utterance: PendingUtterance, speak: (PendingUtterance) -> Unit) {
        synchronized(lock) {
            if (ready) {
                speak(utterance)
            } else {
                if (pending.size >= capacity) pending.removeFirst()
                pending.addLast(utterance)
            }
        }
    }

    /** Marks the engine ready and speaks the backlog in arrival order. */
    fun markReady(speak: (PendingUtterance) -> Unit) {
        synchronized(lock) {
            ready = true
            while (pending.isNotEmpty()) speak(pending.removeFirst())
        }
    }

    /** Forgets the backlog and waits for the engine again, as on a fresh start. */
    fun reset() {
        synchronized(lock) {
            ready = false
            pending.clear()
        }
    }

    /** Sentences still waiting for the engine. */
    fun pendingCount(): Int = synchronized(lock) { pending.size }

    private companion object {
        const val DEFAULT_CAPACITY = 50
    }
}
