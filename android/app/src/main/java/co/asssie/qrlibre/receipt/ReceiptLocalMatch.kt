package co.asssie.qrlibre.receipt

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import co.asssie.qrlibre.email.emailBankLabel
import co.asssie.qrlibre.email.isCreditObservation
import co.asssie.qrlibre.email.observationEpochMillis
import kotlin.math.abs

/** How far a stored payment may be from the receipt instant to be the same one. */
internal const val RECEIPT_MATCH_WINDOW_MS = 120_000L

internal enum class ReceiptChannel { NOTIFICATION, EMAIL, RECEIPT }

internal data class ReceiptLocalMatch(val channel: ReceiptChannel)

/**
 * Looks for the receipt payment in the local capture history and the cached
 * email observations before calling the backend to register it. A match
 * requires the same provider, a credit, the same amount and a time inside the
 * ±[windowMs] window around the receipt's own instant.
 */
internal fun findLocalReceiptDuplicate(
    amountMinor: Long,
    occurredAtMs: Long,
    captures: List<Capture>,
    observations: List<EmailObservation>,
    windowMs: Long = RECEIPT_MATCH_WINDOW_MS,
): ReceiptLocalMatch? {
    val captureMatch = captures.firstOrNull { capture ->
        withinWindow(capture.epochMs, occurredAtMs, windowMs) &&
            classifyNotice(capture.packageName, capture.title, capture.body) == NoticeKind.CREDIT &&
            parsePaymentNotice(capture.packageName, capture.title, capture.body)?.let { notice ->
                notice.provider.equals("Nequi", ignoreCase = true) &&
                    notice.amountMinor == amountMinor
            } == true
    }
    if (captureMatch != null) {
        val channel = when (captureMatch.source) {
            CaptureSource.EMAIL -> ReceiptChannel.EMAIL
            CaptureSource.RECEIPT -> ReceiptChannel.RECEIPT
            else -> ReceiptChannel.NOTIFICATION
        }
        return ReceiptLocalMatch(channel)
    }

    val observationMatch = observations.any { observation ->
        emailBankLabel(observation.provider) == "Nequi" &&
            isCreditObservation(observation) &&
            observation.amountMinor == amountMinor &&
            observationMatchesWindow(observation, occurredAtMs, windowMs)
    }
    return if (observationMatch) ReceiptLocalMatch(ReceiptChannel.EMAIL) else null
}

internal fun receiptChannelFromSource(source: String?): ReceiptChannel? = when (source) {
    "email" -> ReceiptChannel.EMAIL
    "receipt_validation" -> ReceiptChannel.RECEIPT
    "android_notification" -> ReceiptChannel.NOTIFICATION
    else -> null
}

internal fun receiptHistoryEpochMs(occurredAt: String?, fallbackMs: Long): Long =
    observationEpochMillis(occurredAt, fallbackMs)

private fun observationMatchesWindow(
    observation: EmailObservation,
    occurredAtMs: Long,
    windowMs: Long,
): Boolean {
    val raw = observation.occurredAt?.trim().orEmpty()
    if (raw.isEmpty()) return false
    val epochMs = observationEpochMillis(raw, Long.MIN_VALUE)
    if (epochMs == Long.MIN_VALUE) return false
    return withinWindow(epochMs, occurredAtMs, windowMs)
}

private fun withinWindow(candidateMs: Long, occurredAtMs: Long, windowMs: Long): Boolean {
    if (windowMs < 0L) return false
    val lower = if (occurredAtMs < Long.MIN_VALUE + windowMs) Long.MIN_VALUE else occurredAtMs - windowMs
    val upper = if (occurredAtMs > Long.MAX_VALUE - windowMs) Long.MAX_VALUE else occurredAtMs + windowMs
    return candidateMs in lower..upper
}
