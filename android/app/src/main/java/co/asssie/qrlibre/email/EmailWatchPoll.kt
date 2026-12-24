package co.asssie.qrlibre.email

/** Poll cadence when the counter phone is plugged in: the fastest safe wait. */
internal const val POLL_CHARGING_MS = 5_000L

/** Poll cadence on battery, where every wake-up costs power. */
internal const val POLL_BATTERY_MS = 15_000L

/**
 * How long the watch waits between looks.
 *
 * A plugged phone at the counter can afford a short poll, which is what cuts
 * the delay between the email and the voice. On battery the watch backs off so
 * it does not drain a phone that is not charging.
 */
internal fun pollIntervalMillis(charging: Boolean): Long =
    if (charging) POLL_CHARGING_MS else POLL_BATTERY_MS

/** Failed looks in a row before the watch slows down. */
private const val FAST_RETRIES = 3

/** Cadence while the server does not answer. */
internal const val POLL_FAILING_MS = 30_000L

/** Wait after a rate limit that did not say how long. */
private const val RATE_LIMIT_DEFAULT_SECONDS = 60L

/** Longest wait a rate limit can impose, so a wrong header cannot mute a shop. */
private const val RATE_LIMIT_MAX_SECONDS = 15 * 60L

private const val MILLIS_PER_SECOND = 1_000L

/**
 * The wait after [failures] failed looks in a row: the normal [base] for a
 * short hiccup, and at least [POLL_FAILING_MS] once the outage is real.
 */
internal fun retryIntervalMillis(
    base: Long,
    failures: Int,
): Long = if (failures < FAST_RETRIES) base else maxOf(base, POLL_FAILING_MS)

/** How long to stay quiet after the server answered "too many requests". */
internal fun rateLimitWaitMillis(retryAfterSeconds: Long?): Long =
    (retryAfterSeconds ?: RATE_LIMIT_DEFAULT_SECONDS)
        .coerceIn(1L, RATE_LIMIT_MAX_SECONDS) * MILLIS_PER_SECOND
