package co.asssie.qrlibre.pairing

import org.json.JSONObject

/**
 * The capture phone's presentation settings that the paired speaker mirrors:
 * theme and the day window used for totals. It never carries notification
 * content or payment data.
 */
data class CaptureConfig(
    val darkTheme: Boolean,
    val dayStartHour: Int,
    val dayEndHour: Int,
)

internal fun encodeCaptureConfig(config: CaptureConfig): String =
    "{\"dark_theme\":${config.darkTheme}," +
        "\"day_start_hour\":${config.dayStartHour}," +
        "\"day_end_hour\":${config.dayEndHour}}"

internal fun decodeCaptureConfig(raw: String): CaptureConfig? = try {
    val json = JSONObject(raw)
    if (!json.has("dark_theme") || !json.has("day_start_hour") || !json.has("day_end_hour")) {
        null
    } else {
        val start = json.optInt("day_start_hour", -1)
        val end = json.optInt("day_end_hour", -1)
        if (start !in 0..23 || end !in 0..23) {
            null
        } else {
            CaptureConfig(
                darkTheme = json.optBoolean("dark_theme", false),
                dayStartHour = start,
                dayEndHour = end,
            )
        }
    }
} catch (_: Exception) {
    null
}
