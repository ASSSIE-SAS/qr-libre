package co.asssie.qrlibre.data.preferences
/**
 * The stored token for "announce on this phone".
 *
 * Kept as a pure codec so the preference can be unit-tested without Android.
 * Anything unreadable, including a missing value, falls back to enabled: a
 * capture phone with no peer announces out loud by default, which is the
 * behaviour a fresh install ships.
 */
internal const val ANNOUNCE_LOCAL_ON = "true"

internal const val ANNOUNCE_LOCAL_OFF = "false"

/** Reads the token; only an explicit "false" turns local announcing off. */
fun decodeAnnounceLocal(stored: String?): Boolean = stored != ANNOUNCE_LOCAL_OFF

/** Writes the token for [enabled]. */
fun encodeAnnounceLocal(enabled: Boolean): String =
    if (enabled) ANNOUNCE_LOCAL_ON else ANNOUNCE_LOCAL_OFF
