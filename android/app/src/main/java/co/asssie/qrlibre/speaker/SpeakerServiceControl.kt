package co.asssie.qrlibre.speaker

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import co.asssie.qrlibre.bluetooth.CaptureReceiver
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared UI state and the start/stop entry point of [SpeakerService].
 *
 * Keeping it outside the Android service lets the companion facades and the
 * service itself share one state without exposing mutable state.
 */
internal object SpeakerServiceControl {
    private val _state = MutableStateFlow(SpeakerUiState())

    /**
     * What the pairing screen paints: the connection the service owns and the
     * last verified message. It stays [SpeakerConnection.IDLE] while no
     * service runs.
     */
    val state: StateFlow<SpeakerUiState> = _state.asStateFlow()

    internal fun setState(next: SpeakerUiState) {
        _state.value = next
    }

    internal fun updateState(transform: (SpeakerUiState) -> SpeakerUiState) {
        _state.update(transform)
    }

    /**
     * Starts or stops the service to match the stored role and peer.
     *
     * Every mutation of the pairing (launch, pair, unpair, role change,
     * permission grant) calls this, so there is exactly one decision point and
     * no caller has to know whether the service is already running. Only call
     * it while the app is in the foreground: an implicit start from the
     * background is restricted on Android 12+.
     */
    @Suppress("TooGenericExceptionCaught")
    fun reconcile(context: Context) {
        val app = context.applicationContext
        val store = PairingStore(app)
        val intent = Intent(app, SpeakerService::class.java)
        val run =
            shouldRunVoiceService(
                store.role(),
                store.peer(),
                store.announceLocal(),
                store.displayAddress() != null,
            )
        if (run) {
            try {
                ContextCompat.startForegroundService(app, intent)
            } catch (error: Exception) {
                Log.d(SPEAKER_SERVICE_TAG, "start refused: ${error.javaClass.simpleName}")
            }
        } else {
            try {
                app.stopService(intent)
            } catch (_: Exception) {
                // Stopping a service that is not running is a no-op.
            }
        }
    }

    /** Drops the last shown message, e.g. after pairing with another phone. */
    fun forgetLastMessage(context: Context) {
        CaptureReceiver.get(context.applicationContext).forgetLastMessage()
        updateState { it.copy(lastMessage = null, droppedFrames = 0) }
    }
}
