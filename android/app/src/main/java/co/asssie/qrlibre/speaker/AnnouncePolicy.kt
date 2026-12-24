package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
/**
 * Whether this phone reads its own captures out loud.
 *
 * Only a capture phone with the setting on and no stored speaker announces
 * locally. A speaker peer means the notice already has another destination, so
 * the same capture never produces two sounds. [shouldAnnounceAsFallback]
 * covers the notice that destination did not get.
 */
fun shouldAnnounceLocally(
    role: DeviceRole,
    peer: PairedPeer?,
    enabled: Boolean,
): Boolean =
    role == DeviceRole.CAPTURE && enabled && peer == null

/**
 * Whether a capture phone that delegates to a speaker reads one notice itself
 * because nobody else got it.
 *
 * The speaker is optional: a stored one was paired once, but it may be
 * off, out of range or refused. [delivered] is the live answer for this
 * notice, so a payment never goes unheard just because a pairing exists, and a
 * delivered one still sounds in a single place. The owner's setting wins.
 */
fun shouldAnnounceAsFallback(
    role: DeviceRole,
    peer: PairedPeer?,
    enabled: Boolean,
    delivered: Boolean,
): Boolean =
    role == DeviceRole.CAPTURE && enabled && peer != null && !delivered

/**
 * Whether a captured notification has any consumer on this phone.
 *
 * A speaker phone neither speaks its own captures nor forwards them, so its
 * notification path must not consume the cross-channel gate and silence the
 * email announcement for the same payment.
 */
fun notificationAnnouncementEligible(
    captureRole: Boolean,
    announceHere: Boolean,
    announceIfUndelivered: Boolean,
): Boolean = captureRole || announceHere || announceIfUndelivered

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
 * captures.
 */
fun shouldRunVoiceService(
    role: DeviceRole,
    peer: PairedPeer?,
    announceLocal: Boolean,
): Boolean =
    shouldRunSpeakerService(role, peer) ||
        shouldAnnounceLocally(role, peer, announceLocal)
