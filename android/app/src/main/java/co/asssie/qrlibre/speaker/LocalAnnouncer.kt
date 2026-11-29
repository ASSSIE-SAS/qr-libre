package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.pairing.CaptureMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The hand-off from the notification listener to the foreground service for
 * notices this phone captures and announces itself.
 *
 * It carries only a row that was already stored, so the listener publishes it
 * after the insert and never on a deduplicated callback. When the service runs
 * in speaker mode it ignores this flow; the two modes are mutually exclusive,
 * which keeps one notice from making two sounds.
 */
object LocalAnnouncer {

    private val _lastMessage = MutableStateFlow<CaptureMessage?>(null)

    /** The last stored capture, or null when nothing has been published. */
    val lastMessage: StateFlow<CaptureMessage?> = _lastMessage.asStateFlow()

    /** Publishes [message]; called only after the row exists in the table. */
    fun publish(message: CaptureMessage) {
        _lastMessage.value = message
    }

    /** Drops the last notice, so a later service start does not replay it. */
    fun forget() {
        _lastMessage.value = null
    }
}
