package co.asssie.qrlibre.domain

import co.asssie.qrlibre.speaker.AnnouncementGate
import kotlin.math.abs

/** The rows whose classification is an incoming payment. */
fun creditNotices(
    captures: List<Capture>,
    classify: (Capture) -> NoticeKind,
): List<Capture> = captures.filter { classify(it) == NoticeKind.CREDIT }

/**
 * Pairs matching verified notification and email credits 1-to-1 within
 * [windowMs] so a payment observed on both channels is counted once in "Hoy"
 * while keeping two distinct same-amount payments counted separately.
 */
fun dedupeCrossChannelCredits(
    credits: List<Capture>,
    amountOf: (Capture) -> Long?,
    windowMs: Long = AnnouncementGate.WINDOW_MS,
): List<Capture> {
    val unmatchedEmails = mutableListOf<Int>()
    val dropEmailIndices = mutableSetOf<Int>()
    credits.forEachIndexed { index, capture ->
        if (capture.source == CaptureSource.EMAIL) {
            unmatchedEmails += index
        }
    }
    credits.forEach { capture ->
        if (capture.source != CaptureSource.NOTIFICATION &&
            capture.source != CaptureSource.RECEIPT
        ) {
            return@forEach
        }
        val amount = amountOf(capture)?.takeIf { it > 0L } ?: return@forEach
        var bestIdx: Int? = null
        var bestDiff = Long.MAX_VALUE
        for (emailIndex in unmatchedEmails) {
            if (emailIndex in dropEmailIndices) continue
            val email = credits[emailIndex]
            if (amountOf(email) != amount) continue
            val diff = abs(capture.epochMs - email.epochMs)
            if (diff <= windowMs && diff < bestDiff) {
                bestDiff = diff
                bestIdx = emailIndex
            }
        }
        if (bestIdx != null) {
            dropEmailIndices += bestIdx
        }
    }
    return credits.filterIndexed { index, _ -> index !in dropEmailIndices }
}

/** How far back the capture phone backfills verified credits for its speaker. */
const val SYNC_WINDOW_MS = 30L * 24L * 60L * 60L * 1000L

/** Most recent credits sent in one backfill. */
const val SYNC_LIMIT = 200

/**
 * One verified credit ready to cross the Bluetooth link, with the identity the
 * speaker uses to deduplicate live frames against repeated backfills.
 */
data class SyncCredit(
    val frameId: Long,
    val uid: String,
    val app: String,
    val pkg: String,
    val epochMs: Long,
    val amountMinor: Long,
)

/** Stable identity shared by a live frame and its backfill copy. */
internal fun syncUid(capture: Capture): String = when {
    (capture.source == CaptureSource.EMAIL || capture.source == CaptureSource.RECEIPT) &&
        capture.observationSeq != null -> "e:${capture.observationSeq}"
    capture.source == CaptureSource.EMAIL -> "m:${capture.id}:${capture.epochMs}"
    else -> "n:${capture.id}"
}

/** The `id` the frame carries, matching what the live path sent. */
internal fun syncFrameId(capture: Capture): Long =
    if (
        (capture.source == CaptureSource.EMAIL || capture.source == CaptureSource.RECEIPT) &&
        capture.observationSeq != null
    ) {
        capture.observationSeq
    } else {
        capture.id
    }

/**
 * The verified credits from the last [windowMs] worth sending on connect,
 * deduplicated across notification/email and ordered oldest to newest. The cap
 * keeps the most recent [limit].
 */
fun syncCredits(
    captures: List<Capture>,
    nowMs: Long,
    windowMs: Long = SYNC_WINDOW_MS,
    limit: Int = SYNC_LIMIT,
): List<SyncCredit> {
    val sinceMs = nowMs - windowMs
    val inWindow = captures.filter { it.epochMs in sinceMs..nowMs }
    val amountOf: (Capture) -> Long? = { capture ->
        parsePaymentNotice(capture.packageName, capture.title, capture.body)?.amountMinor
    }
    val credits = creditNotices(inWindow) { capture ->
        classifyNotice(capture.packageName, capture.title, capture.body)
    }.filter { it.verified }
    val unique = dedupeCrossChannelCredits(credits, amountOf)
    return unique.mapNotNull { capture ->
        val amount = amountOf(capture)?.takeIf { it > 0L } ?: return@mapNotNull null
        SyncCredit(
            frameId = syncFrameId(capture),
            uid = syncUid(capture),
            app = capture.app,
            pkg = capture.packageName,
            epochMs = capture.epochMs,
            amountMinor = amount,
        )
    }.sortedBy { it.epochMs }.takeLast(limit)
}
