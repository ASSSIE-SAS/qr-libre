package co.asssie.qrlibre.receipt

import android.content.Context
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.email.emailHistoryRow
import co.asssie.qrlibre.email.isCreditObservation
import co.asssie.qrlibre.email.observationEpochMillis

/**
 * Mirrors a newly registered Nequi receipt into the local history as a
 * verified capture row. The row keeps the same Bre-B shape as a Nequi
 * notification so it classifies as a credit and counts in Home and History.
 * Returns true only when a new row was inserted.
 */
internal fun recordReceiptInHistory(
    context: Context,
    observation: EmailObservation,
): Boolean {
    if (!isCreditObservation(observation)) return false
    val row = emailHistoryRow(observation) ?: return false
    val db = CapturesDb.get(context)
    if (db.hasObservation(observation.seq)) return false
    val epochMs = observationEpochMillis(observation.occurredAt, System.currentTimeMillis())
    val id = db.insertCapture(
        packageName = row.packageName,
        app = row.app,
        title = row.title,
        body = row.body,
        epochMs = epochMs,
        source = CaptureSource.RECEIPT,
        verified = true,
        observationSeq = observation.seq,
    )
    if (id <= 0L) return false
    CaptureEvents.notifyChanged()
    return true
}
