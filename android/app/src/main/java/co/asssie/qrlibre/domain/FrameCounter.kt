package co.asssie.qrlibre.domain
/**
 * The monotonic counter that makes a captured frame single-use.
 *
 * The capture phone increments [next] for every frame it sends. The speaker
 * persists the last value it accepted and only accepts a strictly greater one,
 * so a captured frame cannot be replayed later even though its ciphertext is
 * valid. The counter itself is inside the AES-GCM envelope, so it cannot be
 * altered without breaking authentication.
 */
object FrameCounter {

    /** The next value for [current], starting at 1 after a reset or overflow. */
    fun next(current: Long): Long =
        if (current <= 0 || current == Long.MAX_VALUE) 1 else current + 1

    /** Whether [incoming] is fresh relative to the last accepted value. */
    fun accepts(lastAccepted: Long, incoming: Long): Boolean =
        incoming > 0 && incoming > lastAccepted
}
