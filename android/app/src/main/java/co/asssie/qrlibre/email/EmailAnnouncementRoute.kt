package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.pairing.CaptureMessage
import co.asssie.qrlibre.speaker.shouldAnnounceAsFallback
import co.asssie.qrlibre.speaker.shouldAnnounceLocally

/**
 * Whether a validated credit is forwarded to the paired speaker or display.
 *
 * Only the capture phone forwards. A speaker phone that itself linked an email
 * has no destination to delegate to, so it keeps speaking on its own.
 */
internal fun shouldForwardCredit(role: DeviceRole): Boolean = role == DeviceRole.CAPTURE

/**
 * Whether this phone reads a validated credit out loud after the Bluetooth
 * attempt.
 *
 * A capture phone delegates to a paired speaker or display and only speaks
 * when nothing received the notice, following the same rule as captured
 * notifications. A speaker phone with its own linked email keeps its voice.
 */
internal fun shouldSpeakCreditHere(
    role: DeviceRole,
    peer: PairedPeer?,
    enabled: Boolean,
    displayBonded: Boolean,
    delivered: Boolean,
): Boolean =
    role == DeviceRole.SPEAKER ||
        shouldAnnounceLocally(role, peer, enabled, displayBonded) ||
        shouldAnnounceAsFallback(role, peer, enabled, displayBonded, delivered)

/**
 * The Bluetooth message for a verified email observation.
 *
 * The wire only carries the parsed amount and the bank label; [emailHistoryRow]
 * supplies the same package, app and mirrored text the history already uses.
 * The caller must only build this for observations that passed
 * [emailObservationHandling]. The observation sequence is unique per merchant
 * and identifies the frame.
 */
internal fun emailCaptureMessage(
    observation: EmailObservation,
    epochMs: Long,
    source: CaptureSource = CaptureSource.EMAIL,
): CaptureMessage {
    val row = emailHistoryRow(observation)
        ?: error("Only credit observations are announced")
    return CaptureMessage(
        id = observation.seq,
        app = row.app,
        title = row.title,
        body = row.body,
        epochMs = epochMs,
        verdict = null,
        amountMinor = observation.amountMinor,
        packageName = row.packageName,
        providerVerified = true,
        source = source,
    )
}
