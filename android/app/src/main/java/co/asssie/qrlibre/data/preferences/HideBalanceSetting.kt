package co.asssie.qrlibre.data.preferences
/**
 * The stored token for "hide the balance on the Inicio hero".
 *
 * Kept as a pure codec so the preference can be unit-tested without Android.
 * Anything unreadable, including a missing value, falls back to visible: the
 * owner has to opt in to hiding the amount, and a corrupted token must never
 * leave the screen in a state the owner cannot explain.
 */
internal const val HIDE_BALANCE_ON = "true"

internal const val HIDE_BALANCE_OFF = "false"

/** Reads the token; only an explicit "true" hides the amount. */
fun decodeHideBalance(stored: String?): Boolean = stored == HIDE_BALANCE_ON

/** Writes the token for [hidden]. */
fun encodeHideBalance(hidden: Boolean): String =
    if (hidden) HIDE_BALANCE_ON else HIDE_BALANCE_OFF
