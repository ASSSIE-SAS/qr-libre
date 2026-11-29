package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.Capture
import co.asssie.qrlibre.data.DeviceRole
import co.asssie.qrlibre.data.NoticeKind
import co.asssie.qrlibre.notifications.ListenerUiState

/**
 * Which hero the Historial screen paints for this phone's role.
 *
 * The speaker never captures, so the notification-listener state and the
 * capture counts are meaningless there and must not paint a capture hero.
 */
enum class HistoryHero { CAPTURE, SPEAKER }

fun historyHeroFor(role: DeviceRole): HistoryHero = when (role) {
    DeviceRole.CAPTURE -> HistoryHero.CAPTURE
    DeviceRole.SPEAKER -> HistoryHero.SPEAKER
}

/**
 * Visibility decisions the Historial screen consumes for a loaded capture
 * list. Kept pure so the first-run gating is covered without Compose UI tests.
 *
 * The capture-only empty state is gated on [HistoryHero.CAPTURE]: the speaker
 * role offers no "Elegir apps" billboard, whatever its listener says.
 */
data class HistoryPresentation(
    val showCaptures: Boolean,
    val showEmptyHistory: Boolean,
)

fun resolveHistoryPresentation(
    status: ListenerUiState,
    hasCaptures: Boolean,
    hero: HistoryHero = HistoryHero.CAPTURE,
): HistoryPresentation {
    val captureActive = hero == HistoryHero.CAPTURE && status == ListenerUiState.ACTIVE
    return HistoryPresentation(
        showCaptures = hasCaptures,
        showEmptyHistory = captureActive && !hasCaptures,
    )
}

/**
 * The rows the Historial main list paints for [captures], before any count is
 * made.
 *
 * A payment soundbox shows only money that arrives, so an outgoing transfer or
 * a marketing push stays stored but is not listed. The raw rows remain
 * reachable from the captured-notices panel. The filter never deletes,
 * reorders or duplicates: it only drops rows whose [classify] is not
 * [NoticeKind.CREDIT], and the caller owns the classification rule.
 */
fun creditNotices(
    captures: List<Capture>,
    classify: (Capture) -> NoticeKind,
): List<Capture> = captures.filter { classify(it) == NoticeKind.CREDIT }

/**
 * The number painted in the bell badge for the rows of the local day.
 *
 * [captures] is the raw day, already read by the caller: every stored row
 * counts, credit or not, because the raw-notices panel shows them all and the
 * badge must never promise fewer rows than the panel lists. The badge is hidden
 * at zero.
 */
fun noticesBadgeCount(captures: List<Capture>): Int = captures.size
