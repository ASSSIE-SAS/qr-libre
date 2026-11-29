package co.asssie.qrlibre.ui

/**
 * An Android share that targeted the QR tab.
 *
 * [id] changes on every share, even when the outcome repeats, so a second
 * invalid share still re-opens the QR tab and re-shows the message. The
 * payload itself is never carried here; the screen re-reads it from the store.
 */
internal data class BreBShare(
    val id: Long,
    val imported: Boolean,
)
