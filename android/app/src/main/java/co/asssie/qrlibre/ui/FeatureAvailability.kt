package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.DeviceRole

/**
 * Whether the email validation can be opened. It is the only source of the
 * Lite edition, so the build flag never hides it there. A phone that is already
 * linked keeps the screen in every build: it is the only place to unlink it.
 */
internal fun emailAvailable(lite: Boolean, enabled: Boolean, linked: Boolean): Boolean =
    lite || enabled || linked

/**
 * Whether the app may name or offer the external display. It is an optional
 * accessory: a build that does not sell it never mentions it, and a phone that
 * already bonded one keeps its screen in every build, so it can be forgotten.
 */
internal fun displayAvailable(lite: Boolean, enabled: Boolean, bonded: Boolean): Boolean =
    !lite && (enabled || bonded)

/**
 * Whether the two-phone pairing can be opened. A phone that already has a peer
 * or the speaker role keeps the screen in every build, so it can always unpair
 * or go back to capturing.
 */
internal fun speakerAvailable(enabled: Boolean, role: DeviceRole, hasPeer: Boolean): Boolean =
    enabled || hasPeer || role == DeviceRole.SPEAKER
