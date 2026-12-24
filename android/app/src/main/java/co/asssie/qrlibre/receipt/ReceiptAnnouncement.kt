package co.asssie.qrlibre.receipt

import android.content.Context
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.email.EMAIL_CURRENCY
import co.asssie.qrlibre.email.emailCaptureMessage
import co.asssie.qrlibre.email.isCreditObservation
import co.asssie.qrlibre.email.observationEpochMillis
import co.asssie.qrlibre.email.shouldForwardCredit
import co.asssie.qrlibre.ext.ValidatedReceipt
import co.asssie.qrlibre.speaker.AndroidCueSink
import co.asssie.qrlibre.speaker.AnnouncementGate
import co.asssie.qrlibre.speaker.LocalAnnouncer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Announces a newly validated receipt where the pairing says it belongs: the
 * paired speaker or display first, and this phone when it could not deliver.
 * A manual scan is an explicit action, so when no accessory received it this
 * phone speaks it even if background local announcing is off.
 */
internal suspend fun announceValidatedReceipt(
    context: Context,
    receipt: ValidatedReceipt,
) {
    val observation = receiptObservation(receipt)
    if (receipt.currency.trim() != EMAIL_CURRENCY || !isCreditObservation(observation)) return
    val now = System.currentTimeMillis()
    AnnouncementGate.recordManualValidation(receipt.amountMinor, now)
    val message =
        emailCaptureMessage(
            observation,
            epochMs = observationEpochMillis(receipt.occurredAt, now),
            source = CaptureSource.RECEIPT,
        )
    val pairing = PairingStore(context)
    val role = pairing.role()
    val delivered =
        if (shouldForwardCredit(role)) {
            try {
                CaptureBroadcaster.get(context).onCaptured(message)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    if (role != DeviceRole.SPEAKER && delivered) return
    ensureLocalSpeaker(context)
    LocalAnnouncer.publish(message.packageName, message)
}

/** Builds the observation shape the shared receipt announcement consumes. */
internal fun receiptObservation(receipt: ValidatedReceipt): EmailObservation =
    EmailObservation(
        seq = receipt.seq,
        provider = receipt.provider,
        amountMinor = receipt.amountMinor,
        currency = receipt.currency,
        occurredAt = receipt.occurredAt,
        status = ObservationStatus.VERIFIED,
        direction = "credit",
        source = "receipt_validation",
    )

/** Speaks the duplicate result of a manual scan on this phone. */
internal suspend fun announceDuplicateReceipt(context: Context) {
    ensureLocalSpeaker(context)
    LocalAnnouncer.publishSpeech(context.getString(R.string.receipt_validation_duplicate_speech))
}

private suspend fun ensureLocalSpeaker(context: Context) {
    if (!LocalAnnouncer.isAttached()) {
        val player = withContext(Dispatchers.Main.immediate) { AndroidCueSink(context) }
        if (!LocalAnnouncer.ensure(player)) {
            player.close()
        }
    }
}
