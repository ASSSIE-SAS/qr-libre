package co.asssie.qrlibre.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.domain.Capture

/** Rows and flags derived from the loaded history for the current filters. */
internal data class HistoryDerived(
    val lookalike: Boolean,
    val filtered: List<Capture>?,
    val speakerFiltered: List<SpeakerCredit>?,
    val apps: List<String>,
    val hasItems: Boolean,
    val historyLoading: Boolean,
    val todayCredits: List<Capture>?,
)

/** Derives the visible rows and flags without changing what is stored. */
@Composable
internal fun rememberHistoryDerived(
    list: List<Capture>?,
    speakerCredits: List<SpeakerCredit>?,
    speakerMode: Boolean,
    query: String,
    appFilter: String,
): HistoryDerived {
    // A notice that copies Nequi's wording but comes from another package is
    // an impostor; the credit rule already keeps it out of the day's total.
    val lookalike =
        remember(list) {
            if (speakerMode) false else list?.let(::hasNequiLookalike) == true
        }
    val historyCredits =
        remember(list) {
            list?.let { rows -> visibleTabCaptures(rows, HistoryTab.ALL, ::classifyCapture) }
        }
    val filtered =
        remember(historyCredits, query, appFilter) {
            historyCredits?.let { rows ->
                filterCaptures(rows, HistoryFilter(query, appFilter.ifBlank { null }))
            }
        }
    val speakerFiltered =
        remember(speakerCredits, query, appFilter) {
            speakerCredits?.let { rows ->
                filterSpeakerCredits(rows, HistoryFilter(query, appFilter.ifBlank { null }))
            }
        }
    val apps =
        remember(historyCredits, speakerCredits, speakerMode) {
            if (speakerMode) {
                speakerCredits
                    ?.map { credit -> credit.app }
                    ?.distinct()
                    ?.sorted()
                    .orEmpty()
            } else {
                historyCredits
                    ?.map { capture -> capture.app }
                    ?.distinct()
                    ?.sorted()
                    .orEmpty()
            }
        }
    val hasItems = if (speakerMode) !speakerCredits.isNullOrEmpty() else !list.isNullOrEmpty()
    val historyLoading = if (speakerMode) speakerCredits == null else list == null
    // The stored rows stay untouched; the selected tab only decides what this
    // screen paints. Export, the detail view and the clear action still use
    // the full stored table. Only the credit count matters on "Hoy": it tells
    // the hero whether the day has anything to total and the quiet line
    // whether the day is empty.
    val todayCredits =
        remember(list) {
            list?.let { rows -> visibleTabCaptures(rows, HistoryTab.TODAY, ::classifyCapture) }
        }
    return HistoryDerived(
        lookalike = lookalike,
        filtered = filtered,
        speakerFiltered = speakerFiltered,
        apps = apps,
        hasItems = hasItems,
        historyLoading = historyLoading,
        todayCredits = todayCredits,
    )
}
