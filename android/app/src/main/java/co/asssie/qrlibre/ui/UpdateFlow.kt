@file:Suppress("MatchingDeclarationName") // Named after the update flow, not only its state type.

package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.update.UpdateFailure

/** States of the in-app update dialog, independent of Android APIs. */
internal sealed interface UpdateUiState {
    data object Ready : UpdateUiState

    data class Downloading(
        val percent: Int,
    ) : UpdateUiState

    data object Verifying : UpdateUiState

    data object AwaitingUser : UpdateUiState

    data object NeedsPermission : UpdateUiState

    data class Failed(
        val failure: UpdateFailure,
    ) : UpdateUiState
}

/**
 * Whether the dialog may be closed without updating. A forced update never
 * closes, and an update in progress must run to a terminal state first.
 */
internal fun canDismissUpdate(
    state: UpdateUiState,
    forced: Boolean,
): Boolean =
    !forced &&
        when (state) {
            UpdateUiState.Ready,
            UpdateUiState.NeedsPermission,
            is UpdateUiState.Failed,
            -> true
            is UpdateUiState.Downloading,
            UpdateUiState.Verifying,
            UpdateUiState.AwaitingUser,
            -> false
        }

/** Whether a download, verification or install confirmation is underway. */
internal fun isBusy(state: UpdateUiState): Boolean =
    when (state) {
        is UpdateUiState.Downloading,
        UpdateUiState.Verifying,
        UpdateUiState.AwaitingUser,
        -> true
        UpdateUiState.Ready,
        UpdateUiState.NeedsPermission,
        is UpdateUiState.Failed,
        -> false
    }
