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
