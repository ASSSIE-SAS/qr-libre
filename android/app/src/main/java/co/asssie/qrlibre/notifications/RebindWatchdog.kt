package co.asssie.qrlibre.notifications

import co.asssie.qrlibre.data.preferences.DeviceRole
/**
 * How often the local-mode watchdog asks the system to rebind the listener.
 *
 * A fixed cadence, not a retry loop: MIUI sometimes ignores a single
 * `requestRebind`, and a fast retry would only make the system busier.
 */
const val REBIND_WATCHDOG_INTERVAL_MS = 15_000L

/**
 * Whether the watchdog should ask the system to rebind the listener.
 *
 * Only a capture phone needs the listener, and only while the setting says the
 * access is granted but the system has not delivered a binding. A speaker
 * phone never captures, so it must not fight the system at all.
 */
fun shouldWatchdogRebind(
    accessGranted: Boolean,
    listenerConnected: Boolean,
    role: DeviceRole,
): Boolean = accessGranted && !listenerConnected && role == DeviceRole.CAPTURE

/**
 * Whether the process-wide watchdog should ask for a rebind right now.
 *
 * The lite edition never declares a listener, so it never asks the system for
 * one. A full capture phone keeps the watchdog alive even when local voice is
 * off or a speaker/display is paired and [SpeakerService] is not running.
 */
fun shouldRunRebindWatchdog(
    lite: Boolean,
    accessGranted: Boolean,
    listenerConnected: Boolean,
    role: DeviceRole,
): Boolean = !lite && shouldWatchdogRebind(accessGranted, listenerConnected, role)
