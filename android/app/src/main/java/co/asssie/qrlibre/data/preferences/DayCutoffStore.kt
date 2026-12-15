package co.asssie.qrlibre.data.preferences

import android.content.Context
import co.asssie.qrlibre.domain.normalizeDayStartHour

/**
 * The hour at which the day's totals roll over. Local-only and defaulting to
 * midnight, the existing behaviour, so an upgrade changes no figure until the
 * owner chooses a different cut-off.
 */
class DayCutoffStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun startHour(): Int = decodeDayStartHour(prefs.getString(KEY_START_HOUR, null))

    fun setStartHour(hour: Int) {
        prefs.edit()
            .putString(KEY_START_HOUR, encodeDayStartHour(hour))
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "day_cutoff"
        const val KEY_START_HOUR = "start_hour"
    }
}

internal fun encodeDayStartHour(hour: Int): String =
    normalizeDayStartHour(hour).toString()

internal fun decodeDayStartHour(value: String?): Int =
    value?.toIntOrNull()?.let(::normalizeDayStartHour) ?: 0
