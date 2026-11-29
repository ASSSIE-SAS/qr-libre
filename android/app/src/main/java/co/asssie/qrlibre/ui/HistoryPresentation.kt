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
 * The capture-only states are gated on [HistoryHero.CAPTURE]: the speaker role
 * offers neither "Elegir apps" nor the voice test, whatever its listener says.
 */
data class HistoryPresentation(
    val showCaptures: Boolean,
    val showEmptyHistory: Boolean,
    val showVoiceTest: Boolean,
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
        showVoiceTest = captureActive,
    )
}

/**
 * The rows the Historial list paints for [captures], before any count is made.
 *
 * A payment soundbox shows only money that arrives, so by default an outgoing
 * transfer or a marketing push stays stored but is not listed. [showAll] is the
 * owner's explicit choice to review everything that was captured. The filter
 * never deletes, reorders or duplicates: it only drops rows whose [classify]
 * is not [NoticeKind.CREDIT], and the caller owns the classification rule.
 */
fun visibleNotices(
    captures: List<Capture>,
    showAll: Boolean,
    classify: (Capture) -> NoticeKind,
): List<Capture> =
    if (showAll) captures else captures.filter { classify(it) == NoticeKind.CREDIT }
