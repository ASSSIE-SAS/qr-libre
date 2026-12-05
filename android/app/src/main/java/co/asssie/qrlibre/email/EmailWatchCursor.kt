package co.asssie.qrlibre.email

/**
 * The cursor to keep while the watch is priming after a fresh pairing.
 *
 * The first pages are backend history, not new money, so they only move the
 * cursor forward. Returns the newest sequence when it advances, or null when
 * the page adds nothing and priming can stop.
 */
internal fun primedCursor(cursor: Long, seqs: List<Long>): Long? =
    seqs.maxOrNull()?.takeIf { it > cursor }
