package co.asssie.qrlibre.notifications

import co.asssie.qrlibre.notifications.ListenerUiState.CONNECTING

/**
 * How long the Historial screen waits for the system to bind the listener
 * before taking the user to the screen where the access is enabled.
 *
 * The permission is already granted in this state, but a force-stop or a
 * reboot can leave the binding pending indefinitely. Twenty seconds is long
 * enough for a normal bind and short enough that the user is not left waiting.
 */
const val ACCESS_REDIRECT_AFTER_MS = 20_000L

/**
 * Whether the shell should open the notification-access screen by itself.
 *
 * Only a listener that is granted but still unbound ([ListenerUiState.CONNECTING])
 * qualifies: an unbound service is something the user must fix in the system
 * screen, and waiting longer does not help. The grace period keeps a normal
 * bind from stealing focus. [alreadyOpened] makes the redirect single-shot, so
 * a screen that stays [ListenerUiState.CONNECTING] never loops the user back
 * into settings.
 */
fun shouldOpenAccessSettings(
    state: ListenerUiState,
    elapsedMs: Long,
    alreadyOpened: Boolean,
): Boolean = state == CONNECTING && elapsedMs >= ACCESS_REDIRECT_AFTER_MS && !alreadyOpened
