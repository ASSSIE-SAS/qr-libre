@file:Suppress("MatchingDeclarationName") // Named after the update flow, not only its state type.

package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.update.InstallOutcome
import co.asssie.qrlibre.data.update.UpdateFailure
import java.util.concurrent.atomic.AtomicBoolean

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
        val requeryRequired: Boolean = false,
    ) : UpdateUiState
}

/** Maximum wait for the system installer to report an outcome. */
internal const val UPDATE_INSTALL_TIMEOUT_MS: Long = 2 * 60 * 1000L

internal enum class RequeryDecision { Updated, Dismiss }

/** Whether a fresh 409 response still offers a newer version than [current]. */
internal fun requeryDecision(
    latest: String,
    current: String,
): RequeryDecision =
    when {
        isNewerVersion(latest, current) -> RequeryDecision.Updated
        else -> RequeryDecision.Dismiss
    }

/** Whether Retry must re-query the version endpoint before downloading again. */
internal fun retryNeedsRequery(state: UpdateUiState): Boolean = state is UpdateUiState.Failed && state.requeryRequired

internal enum class InstallWaitDecision { Dismiss, Fail }

/** Maps the awaited install outcome (null on timeout) to the dialog step. */
internal fun installWaitDecision(outcome: InstallOutcome?): InstallWaitDecision =
    if (outcome == InstallOutcome.Success) InstallWaitDecision.Dismiss else InstallWaitDecision.Fail

/** Synchronous guard so a double tap starts only one download/install flow. */
internal class UpdateBusyGuard {
    private val busy = AtomicBoolean(false)

    fun tryStart(): Boolean = busy.compareAndSet(false, true)

    fun finish() {
        busy.set(false)
    }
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
