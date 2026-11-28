package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.DeviceRole
import co.asssie.qrlibre.data.PairedPeer

/**
 * Whether the speaker foreground service has anything to do.
 *
 * Only a phone that plays the speaker role and already has a peer can listen:
 * an unpaired speaker has no secret and no service UUID to scan for, and the
 * capture phone drives the pair from the other side. The service stops itself
 * when this turns false, so unpairing or switching role cannot leave a stale
 * link running.
 */
fun shouldRunSpeakerService(role: DeviceRole, peer: PairedPeer?): Boolean =
    role == DeviceRole.SPEAKER && peer != null

/** The fixed-notification title while the speaker service is up. */
fun speakerNotificationTitle(): String = "QR Libre está escuchando"

/**
 * The fixed-notification body.
 *
 * It names the capture phone when it is known and otherwise says the search is
 * running. The copy never mentions payments or confirmations: a link to the
 * capture phone says nothing about money, and a notification is not a receipt.
 */
fun speakerNotificationText(peerName: String?): String {
    val name = peerName?.trim()?.takeIf { it.isNotEmpty() }
        ?: return "Buscando el teléfono que captura…"
    return "Conectado a $name"
}
