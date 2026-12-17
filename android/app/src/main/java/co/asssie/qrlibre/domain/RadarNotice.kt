package co.asssie.qrlibre.domain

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
