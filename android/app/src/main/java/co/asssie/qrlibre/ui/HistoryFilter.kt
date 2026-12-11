package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Search and app filter for the stored history. Pure so it is unit-tested. */
data class HistoryFilter(val query: String = "", val app: String? = null)

fun filterCaptures(captures: List<Capture>, filter: HistoryFilter): List<Capture> {
    val query = filter.query.trim().lowercase(Locale.ROOT)
    return captures.filter { capture ->
        (filter.app == null || capture.app == filter.app) && matches(capture, query)
    }
}

private fun matches(capture: Capture, query: String): Boolean {
    if (query.isEmpty()) return true
    if (capture.app.lowercase(Locale.ROOT).contains(query)) return true
    if (capture.title.lowercase(Locale.ROOT).contains(query)) return true
    if (capture.body.lowercase(Locale.ROOT).contains(query)) return true
    val date = SimpleDateFormat(DATE_PATTERN, Locale.ROOT).format(Date(capture.epochMs))
    return date.contains(query)
}

/** How old the newest notice is, ready for a localized label. */
sealed interface Freshness {
    data object None : Freshness
    data object JustNow : Freshness
    data class Minutes(val value: Long) : Freshness
    data class Hours(val value: Long) : Freshness
    data class Days(val value: Long) : Freshness
}

fun freshness(latestEpochMs: Long?, nowMs: Long): Freshness {
    if (latestEpochMs == null) return Freshness.None
    val elapsed = (nowMs - latestEpochMs).coerceAtLeast(0)
    val minutes = elapsed / 60_000
    val hours = elapsed / 3_600_000
    val days = elapsed / 86_400_000
    return when {
        minutes < 1 -> Freshness.JustNow
        hours < 1 -> Freshness.Minutes(minutes)
        days < 1 -> Freshness.Hours(hours)
        else -> Freshness.Days(days)
    }
}

private const val DATE_PATTERN = "dd/MM/yyyy"
