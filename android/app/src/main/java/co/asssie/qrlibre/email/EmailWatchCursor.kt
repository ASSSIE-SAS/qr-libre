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

/**
 * The identity a watch cursor belongs to. The backend numbers each merchant's
 * observations from 1, so a cursor is only meaningful for the device token it
 * was read with; a new pairing (even with the same account) gets a new device
 * id and must never resume an old cursor.
 */
internal fun cursorOwner(deviceId: String, merchantId: String): String = "$merchantId/$deviceId"

/**
 * The stored watch cursor as seen by [owner]: kept when it was written for the
 * same pairing, zero when it belongs to another one. A cursor saved before
 * owners were recorded ([storedOwner] null) is adopted by the current pairing,
 * so an upgrade does not replay payments that were already announced.
 */
internal fun ownedCursor(storedOwner: String?, storedSeq: Long, owner: String): Long =
    if (storedOwner == null || storedOwner == owner) storedSeq.coerceAtLeast(0) else 0L

/** Where the watch resumes, and whether it must first drain old history silently. */
internal data class WatchResume(val cursor: Long, val priming: Boolean)

/**
 * Decides where the watch starts from its own cursor [watchSeq] (already
 * filtered by [ownedCursor]) and the manual sync cursor [syncSeq]. With neither
 * set the pairing is fresh: the first pages are backend history, so they are
 * drained without being spoken or written as today's credit.
 *
 * [primed] says this pairing already drained that history. It is remembered
 * apart from the cursor: a merchant with no payments yet has both cursors at
 * zero, and without it the push that brings the very first payment would start
 * the drain again and swallow that payment in silence.
 */
internal fun watchResume(
    watchSeq: Long,
    syncSeq: Long,
    primed: Boolean,
): WatchResume =
    WatchResume(
        cursor = watchSeq.takeIf { it > 0 } ?: syncSeq.coerceAtLeast(0),
        priming = !primed && watchSeq <= 0L && syncSeq <= 0L,
    )
