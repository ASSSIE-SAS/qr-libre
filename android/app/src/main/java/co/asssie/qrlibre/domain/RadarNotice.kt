package co.asssie.qrlibre.domain

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus

/**
 * A verified outgoing debit read from a notification, ready to be stored as a
 * radar movement.
 */
internal data class RadarRecord(
    val entityKey: String,
    val displayName: String,
    val amountMinor: Long,
    val occurredAtMs: Long,
    val source: String,
)

/**
 * Turns a notification into a radar record when it comes from a verified
 * provider and is a recognised outgoing debit; returns null otherwise.
 */
internal fun radarRecordForNotification(
    packageName: String,
    title: String,
    body: String,
    occurredAtMs: Long,
    providerVerified: Boolean,
): RadarRecord? {
    if (!providerVerified) return null
    val debit = parseDebitNotice(packageName, title, body) ?: return null
    return RadarRecord(
        entityKey = debit.entityKey,
        displayName = entityDisplayName(debit.entityKey),
        amountMinor = debit.amountMinor,
        occurredAtMs = occurredAtMs,
        source = "notification",
    )
}

/**
 * Turns a verified outgoing debit email observation into a radar record, or
 * returns null for credits, unverified or stale observations, and unknown banks.
 */
internal fun radarRecordForObservation(
    observation: EmailObservation,
    occurredAtMs: Long,
): RadarRecord? {
    if (observation.status != ObservationStatus.VERIFIED) return null
    if (observation.direction != "debit") return null
    val entityKey = entityKeyForBank(observation.provider) ?: return null
    return RadarRecord(
        entityKey = entityKey,
        displayName = entityDisplayName(entityKey),
        amountMinor = observation.amountMinor,
        occurredAtMs = occurredAtMs,
        source = "email",
    )
}
