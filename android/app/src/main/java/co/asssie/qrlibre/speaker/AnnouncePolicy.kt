package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.DeviceRole
import co.asssie.qrlibre.data.PairedPeer

/**
 * Whether this phone reads its own captures out loud.
 *
 * Only an unpaired capture phone with the setting on announces locally. A
 * paired capture delegates to the speaker, so the same notice never produces
 * two sounds, and a speaker never captures in the first place.
 */
fun shouldAnnounceLocally(role: DeviceRole, peer: PairedPeer?, enabled: Boolean): Boolean =
    role == DeviceRole.CAPTURE && enabled && peer == null

/**
 * The fixed-notification body for the service's current mode.
 *
 * The speaker keeps the copy it already shipped. A capture phone says where
 * its notices go: out loud here when unpaired, or to the speaker when a peer
 * is stored. The copy never mentions payments or confirmations.
 */
fun announceNotificationText(role: DeviceRole, peerName: String?): String {
    if (role == DeviceRole.SPEAKER) return speakerNotificationText(peerName)
    val name = peerName?.trim()
    return if (name.isNullOrEmpty()) {
        "Anunciando avisos en este teléfono"
    } else {
        "Enviando al teléfono que suena"
    }
}

/**
 * Whether the foreground service has anything to do: a paired speaker
 * listens, and an unpaired capture with local announcing on speaks its own
 * captures.
 */
fun shouldRunVoiceService(
    role: DeviceRole,
    peer: PairedPeer?,
    announceLocal: Boolean,
): Boolean =
    shouldRunSpeakerService(role, peer) ||
        shouldAnnounceLocally(role, peer, announceLocal)
