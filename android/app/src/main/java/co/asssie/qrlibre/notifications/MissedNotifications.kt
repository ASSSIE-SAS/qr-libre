package co.asssie.qrlibre.notifications

/** How far back a rebind looks for notifications it never received. */
internal const val RECOVERY_WINDOW_MS = 10 * 60_000L

/**
 * Whether a notification still on the shade may be handled after a rebind. A
 * post time slightly ahead of the clock is accepted; one without a time is not.
 */
internal fun isRecoverablePost(postTimeMillis: Long, nowMillis: Long): Boolean =
    postTimeMillis > 0 && nowMillis - postTimeMillis in -60_000L..RECOVERY_WINDOW_MS
