package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.creditNotices
import co.asssie.qrlibre.notifications.ListenerUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    listenerRequired: Boolean = true,
): HistoryPresentation {
    // The lite edition has no listener at all: its money arrives through the
    // email watch, so the capture empty state must not wait for a permission
    // it will never ask for.
    val captureActive = hero == HistoryHero.CAPTURE &&
        (!listenerRequired || status == ListenerUiState.ACTIVE)
    return HistoryPresentation(
        showCaptures = hasCaptures,
        showEmptyHistory = captureActive && !hasCaptures,
    )
}

/**
 * The minor-unit amounts of verified credits, in the same order as
 * [creditNotices]. An unverified capture (a sideloaded lookalike, an imported
 * row or anything without provider verification) never contributes to the
 * daily total, because the merchant uses that number to balance the cash box.
 */
fun verifiedCreditMinor(
    captures: List<Capture>,
    classify: (Capture) -> NoticeKind,
    amountOf: (Capture) -> Long?,
): List<Long> = captures
    .filter { it.verified && classify(it) == NoticeKind.CREDIT }
    .mapNotNull(amountOf)

/**
 * Which extra label a stored capture carries in the history list. A verified
 * notification is the normal case and carries none; everything else names
 * where it came from or that it was not verified, so the evidence list never
 * pretends an unverified row is money.
 */
enum class CaptureLabel { NONE, UNVERIFIED, EMAIL, IMPORTED, RECEIPT }

fun captureLabel(capture: Capture): CaptureLabel = when {
    capture.source == CaptureSource.IMPORTED -> CaptureLabel.IMPORTED
    !capture.verified -> CaptureLabel.UNVERIFIED
    capture.source == CaptureSource.EMAIL -> CaptureLabel.EMAIL
    capture.source == CaptureSource.RECEIPT -> CaptureLabel.RECEIPT
    else -> CaptureLabel.NONE
}


/**
 * The two root tabs that share the history screen. The bottom bar picks one;
 * [TODAY] is the soundbox answer: the hero alone, today's total and the state
 * of the listener. [ALL] is the stored evidence list of incoming payments,
 * newest first.
 */
enum class HistoryTab { TODAY, ALL }

/**
 * The rows the selected tab paints for [captures], keeping the stored order.
 *
 * Both tabs apply the credits-only rule through [classify], so an outgoing
 * transfer or a marketing push never reaches the payment list. The raw rows
 * stay stored for the learning corpus, the export and the detail view; neither
 * branch deletes rows, reorders or duplicates.
 */
fun visibleTabCaptures(
    captures: List<Capture>,
    tab: HistoryTab,
    classify: (Capture) -> NoticeKind,
): List<Capture> = when (tab) {
    HistoryTab.TODAY -> creditNotices(captures, classify)
    HistoryTab.ALL -> creditNotices(captures, classify)
}

/**
 * Whether [tab] paints one card per capture under the hero.
 *
 * "Hoy" answers one question — how much has arrived today — and the hero
 * already says it, so the per-payment cards belong to "Historial", the stored
 * evidence list. This is a presentation rule only: neither tab changes which
 * rows are stored.
 */
fun showsPaymentCards(tab: HistoryTab): Boolean = when (tab) {
    HistoryTab.TODAY -> false
    HistoryTab.ALL -> true
}

/** Where the active capture phone's notices will actually go right now. */
enum class HeroStatus {
    ANNOUNCING_LOCAL,
    SENDING_TO_SPEAKER,
    SHOWING_ON_DISPLAY,
    LISTENING,
    EMAIL_WATCH_ON,
    EMAIL_WATCH_OFF,
}

/**
 * The status line on Hoy. A stored speaker is only a destination while it is
 * connected: a paired but disconnected speaker is not receiving, so with the
 * local fallback enabled the phone announces here instead of claiming to send
 * notices to a phone that is not listening.
 */
fun heroStatus(
    emailOnly: Boolean,
    emailWatch: Boolean,
    announcingLocally: Boolean,
    peerPaired: Boolean,
    speakerConnected: Boolean,
    localFallbackEnabled: Boolean,
    displayBonded: Boolean = false,
    displayConnected: Boolean = false,
): HeroStatus = when {
    emailOnly && emailWatch -> HeroStatus.EMAIL_WATCH_ON
    emailOnly -> HeroStatus.EMAIL_WATCH_OFF
    // A display is a separate destination, never a speaker phone. Prefer its
    // own link when bonded, even if a stale speaker signal is still clearing.
    displayBonded && displayConnected -> HeroStatus.SHOWING_ON_DISPLAY
    displayBonded && localFallbackEnabled -> HeroStatus.ANNOUNCING_LOCAL
    displayBonded -> HeroStatus.LISTENING
    announcingLocally -> HeroStatus.ANNOUNCING_LOCAL
    peerPaired && speakerConnected -> HeroStatus.SENDING_TO_SPEAKER
    peerPaired && localFallbackEnabled -> HeroStatus.ANNOUNCING_LOCAL
    else -> HeroStatus.LISTENING
}

/** Search and app filter for the speaker's synced credit rows. */
fun filterSpeakerCredits(
    credits: List<SpeakerCredit>,
    filter: HistoryFilter,
): List<SpeakerCredit> {
    val query = filter.query.trim().lowercase(Locale.ROOT)
    return credits.filter { credit ->
        (filter.app == null || credit.app.equals(filter.app, ignoreCase = true)) &&
            speakerMatches(credit, query)
    }
}

private fun speakerMatches(credit: SpeakerCredit, query: String): Boolean {
    if (query.isEmpty()) return true
    if (credit.app.lowercase(Locale.ROOT).contains(query)) return true
    if (formatCop(credit.amountMinor).lowercase(Locale.ROOT).contains(query)) return true
    val date = SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.ROOT).format(Date(credit.epochMs))
    return date.contains(query)
}
