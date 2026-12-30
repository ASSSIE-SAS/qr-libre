package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import java.util.Locale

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

/**
 * Whether a reboot must bring the speaker service back.
 *
 * Without the Bluetooth permissions Android refuses a `connectedDevice`
 * foreground service, so there is nothing to start until the owner grants them.
 */
internal fun shouldRestoreSpeakerOnBoot(
    role: DeviceRole,
    peer: PairedPeer?,
    bluetoothGranted: Boolean,
): Boolean = bluetoothGranted && shouldRunSpeakerService(role, peer)

/**
 * The fixed-notification body.
 *
 * It names the capture phone when it is known and otherwise says the search is
 * running. [strings] is built from the app's resources, so the copy speaks the
 * same language as the screen. The copy never mentions payments or
 * confirmations: a link to the capture phone says nothing about money, and a
 * notification is not a receipt.
 */
fun speakerNotificationText(
    peerName: String?,
    strings: SpeakerNotificationStrings,
): String {
    val name = peerName?.trim()?.takeIf { it.isNotEmpty() }
        ?: return strings.searching
    return String.format(Locale.ROOT, strings.connected, name)
}
