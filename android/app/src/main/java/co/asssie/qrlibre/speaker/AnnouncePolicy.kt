package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
/**
 * Whether this phone reads its own captures out loud.
 *
 * Only a capture phone with the setting on, no stored speaker and no bonded
 * display announces locally. A speaker peer or a display bond means the notice
 * already has another destination, so the same capture never produces two
 * sounds. The display input is the persisted bond, not the live connection:
 * a display that reboots or walks out of range does not make the phone talk
 * again, and unpairing it restores local announcing.
 */
fun shouldAnnounceLocally(
    role: DeviceRole,
    peer: PairedPeer?,
    enabled: Boolean,
    displayBonded: Boolean,
): Boolean =
    role == DeviceRole.CAPTURE && enabled && peer == null && !displayBonded

/**
 * The fixed-notification body for the service's current mode.
 *
 * [strings] carries the localized wording, so the body follows the per-app
 * language. A capture phone says where its notices go: out loud here when
 * unpaired, or to the speaker when a peer is stored. A speaker says what the
 * link is doing. The copy never mentions payments or confirmations.
 */
fun announceNotificationText(
    role: DeviceRole,
    peerName: String?,
    strings: SpeakerNotificationStrings,
): String {
    if (role == DeviceRole.SPEAKER) return speakerNotificationText(peerName, strings)
    val name = peerName?.trim()
    return if (name.isNullOrEmpty()) strings.announcingLocal else strings.forwarding
}

/**
 * Whether the foreground service has any voice work: a paired speaker
 * listens, and a capture phone with local announcing on speaks its own
 * captures. A bonded display silences the capture voice, so it leaves the
 * service with nothing to do.
 */
fun shouldRunVoiceService(
    role: DeviceRole,
    peer: PairedPeer?,
    announceLocal: Boolean,
    displayBonded: Boolean,
): Boolean =
    shouldRunSpeakerService(role, peer) ||
        shouldAnnounceLocally(role, peer, announceLocal, displayBonded)
