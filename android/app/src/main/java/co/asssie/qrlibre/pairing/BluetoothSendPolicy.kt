package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
/**
 * Whether this phone should announce the capture service over Bluetooth.
 *
 * Only the capture phone advertises; the speaker is the client that scans and
 * connects. Advertising does not depend on the stored peer: the receiver must
 * be able to discover the service from the QR before a peer exists. The peer
 * parameter is kept so both gates read the same persisted state.
 */
fun shouldAdvertise(role: DeviceRole, peer: PairedPeer?): Boolean =
    role == DeviceRole.CAPTURE

/**
 * Whether a captured message may be sent right now.
 *
 * A stored peer is no longer a precondition: any central that subscribed to the
 * capture characteristic is a consumer, whether it is the speaker phone or a
 * display. The send only needs this phone to capture and at least one live
 * subscriber; no subscriber or another role fails closed. Local announcing has
 * its own rule and is not decided here.
 */
fun shouldSend(role: DeviceRole, subscribersConnected: Int): Boolean =
    role == DeviceRole.CAPTURE && subscribersConnected > 0

/**
 * Whether a stored notice should cross the Bluetooth link.
 *
 * Only a parsed credit with a positive amount is sent. Debits, marketing and
 * unknown notices stay on the capture phone: the speaker and the display have
 * nothing to do with them, and sending their metadata would only widen the
 * exposure for no product benefit.
 */
fun shouldBroadcast(amountMinor: Long?): Boolean =
    amountMinor != null && amountMinor > 0

/**
 * Whether a central may subscribe to capture frames.
 *
 * Once the owner has provisioned a display or paired a speaker, only those
 * addresses are accepted. Before any address is known, the first connection is
 * allowed: that is the QR pairing window. The display address comes from the
 * bonded provisioning write; the speaker address is recorded on its first
 * connection. A null or blank remote address fails closed.
 */
fun isAllowedSubscriber(
    remoteAddress: String?,
    displayAddress: String?,
    peerAddress: String?,
): Boolean {
    if (remoteAddress.isNullOrBlank()) return false
    if (!displayAddress.isNullOrBlank() && remoteAddress.equals(displayAddress, ignoreCase = true)) {
        return true
    }
    if (!peerAddress.isNullOrBlank() && remoteAddress.equals(peerAddress, ignoreCase = true)) {
        return true
    }
    return displayAddress.isNullOrBlank() && peerAddress.isNullOrBlank()
}

/**
 * How many centrals may stay attached at once.
 *
 * Android allows a GATT server to advertise while connections are active, so
 * the emitter only stops looking when this many devices are attached. Three
 * leaves room for the speaker, the display and one replacement while a device
 * reconnects.
 */
const val MAX_SUBSCRIBERS = 3

/**
 * Whether one more central still fits under [MAX_SUBSCRIBERS].
 *
 * A nonsensical negative count fails closed so a broken caller does not keep
 * advertising forever.
 */
fun hasAdvertisingCapacity(connectedDevices: Int): Boolean =
    connectedDevices in 0 until MAX_SUBSCRIBERS

/**
 * Whether the remote device that just connected is the stored display.
 *
 * The address is the only reliable identity: every board advertises the name
 * "QR Libre". A null display address never matches, so a phone without a
 * paired display still becomes the speaker peer as before.
 */
fun isStoredDisplay(remoteAddress: String?, displayAddress: String?): Boolean =
    !remoteAddress.isNullOrBlank() &&
        !displayAddress.isNullOrBlank() &&
        remoteAddress.equals(displayAddress, ignoreCase = true)
