package co.asssie.qrlibre.receipt

import android.content.Context
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.email.emailCaptureMessage
import co.asssie.qrlibre.email.isCreditObservation
import co.asssie.qrlibre.email.observationEpochMillis
import co.asssie.qrlibre.email.shouldForwardCredit
import co.asssie.qrlibre.email.shouldSpeakCreditHere
import co.asssie.qrlibre.speaker.AndroidCueSink
import co.asssie.qrlibre.speaker.AnnouncementGate
import co.asssie.qrlibre.speaker.LocalAnnouncer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Announces a newly validated receipt where the pairing says it belongs: the
 * paired speaker or display first, and this phone only when it could not
 * deliver. It follows the same gate, announcement setting and fallback as
 * email and notification payments.
 */
internal suspend fun announceReceipt(context: Context, observation: EmailObservation) {
    if (!isCreditObservation(observation)) return
    val now = System.currentTimeMillis()
    if (!AnnouncementGate.shouldAnnounce(
            observation.amountMinor,
            AnnouncementGate.Source.RECEIPT,
            now,
        )
    ) {
        return
    }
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
    if (!shouldSpeakCreditHere(
            role = role,
            peer = pairing.peer(),
            enabled = pairing.announceLocal(),
            displayBonded = pairing.displayAddress() != null,
            delivered = delivered,
        )
    ) {
        return
    }
    if (!LocalAnnouncer.isAttached()) {
        val player = withContext(Dispatchers.Main.immediate) { AndroidCueSink(context) }
        if (!LocalAnnouncer.ensure(player)) {
            player.close()
        }
    }
    LocalAnnouncer.publish(message.packageName, message)
}
