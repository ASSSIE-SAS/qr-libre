package co.asssie.qrlibre.data.preferences
/**
 * The stored token for "show every notice in the history".
 *
 * Kept as a pure codec so the preference can be unit-tested without Android.
 * Anything unreadable, including a missing value, falls back to off: the
 * history shows only incoming payments by default, while every row stays
 * stored. This is a display filter, never a deletion.
 */
internal const val SHOW_ALL_NOTICES_ON = "true"

internal const val SHOW_ALL_NOTICES_OFF = "false"

/** Reads the token; only an explicit "true" reveals every stored row. */
fun decodeShowAllNotices(stored: String?): Boolean = stored == SHOW_ALL_NOTICES_ON

/** Writes the token for [enabled]. */
fun encodeShowAllNotices(enabled: Boolean): String =
    if (enabled) SHOW_ALL_NOTICES_ON else SHOW_ALL_NOTICES_OFF
