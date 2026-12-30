package co.asssie.qrlibre.data.preferences

import android.content.Context
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.domain.normalizeDayStartHour

/**
 * The start and end hours of the day's totals, which follow the account when
 * there is one. They default to a full midnight-to-midnight day, the existing behaviour, so an upgrade changes
 * no figure until the owner chooses a schedule.
 */
class DayCutoffStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun startHour(): Int = decodeDayStartHour(prefs.getString(KEY_START_HOUR, null))

    /** The end hour, or the start hour when unset (a full 24-hour day). */
    fun endHour(): Int = decodeDayEndHour(
        prefs.getString(KEY_END_HOUR, null),
        fallbackStart = startHour(),
    )

    fun setStartHour(hour: Int) {
        prefs.edit()
            .putString(KEY_START_HOUR, encodeDayStartHour(hour))
            .apply()
        ConfigEvents.notifyChanged()
    }

    fun setEndHour(hour: Int) {
        prefs.edit()
            .putString(KEY_END_HOUR, encodeDayEndHour(hour))
            .apply()
        ConfigEvents.notifyChanged()
    }

    fun setSchedule(startHour: Int, endHour: Int) {
        prefs.edit()
            .putString(KEY_START_HOUR, encodeDayStartHour(startHour))
            .putString(KEY_END_HOUR, encodeDayEndHour(endHour))
            .apply()
        ConfigEvents.notifyChanged()
    }

    private companion object {
        const val PREFS_NAME = "day_cutoff"
        const val KEY_START_HOUR = "start_hour"
        const val KEY_END_HOUR = "end_hour"
    }
}

internal fun encodeDayStartHour(hour: Int): String =
    normalizeDayStartHour(hour).toString()

internal fun decodeDayStartHour(value: String?): Int =
    value?.toIntOrNull()?.let(::normalizeDayStartHour) ?: 0

internal fun encodeDayEndHour(hour: Int): String =
    normalizeDayStartHour(hour).toString()

internal fun decodeDayEndHour(value: String?, fallbackStart: Int): Int =
    value?.toIntOrNull()?.takeIf { it in 0..23 }
        ?: normalizeDayStartHour(fallbackStart)
