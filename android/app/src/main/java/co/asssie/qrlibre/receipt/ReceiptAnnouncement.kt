package co.asssie.qrlibre.receipt

import android.content.Context
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.email.emailCaptureMessage
import co.asssie.qrlibre.email.isCreditObservation
import co.asssie.qrlibre.email.observationEpochMillis
import co.asssie.qrlibre.email.shouldForwardCredit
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
internal suspend fun announceReceipt(context: Context, observation: EmailObservation) {
    if (!isCreditObservation(observation)) return
    val now = System.currentTimeMillis()
    AnnouncementGate.recordManualValidation(observation.amountMinor, now)
    val message = emailCaptureMessage(
        observation,
        epochMs = observationEpochMillis(observation.occurredAt, now),
        source = CaptureSource.RECEIPT,
    )
    val pairing = PairingStore(context)
    val role = pairing.role()
    val delivered = if (shouldForwardCredit(role)) {
        try {
            CaptureBroadcaster.get(context).onCaptured(message)
        } catch (_: Exception) {
            false
        }
    } else {
        false
    }
    // A manual scan is an explicit action from this screen. If a paired
    // accessory did not receive the frame, this phone speaks the validation
    // even when background local announcing is off.
    if (role != DeviceRole.SPEAKER && delivered) {
        return
    }
    ensureLocalSpeaker(context)
    LocalAnnouncer.publish(message.packageName, message)
}

/** Speaks the duplicate result of a manual scan on this phone. */
internal suspend fun announceReceiptDuplicate(context: Context) {
    ensureLocalSpeaker(context)
    LocalAnnouncer.publishSpeech(context.getString(co.asssie.qrlibre.R.string.receipt_validation_duplicate_speech))
}

private suspend fun ensureLocalSpeaker(context: Context) {
    if (!LocalAnnouncer.isAttached()) {
        val player = withContext(Dispatchers.Main.immediate) { AndroidCueSink(context) }
        if (!LocalAnnouncer.ensure(player)) {
            player.close()
        }
    }
}
