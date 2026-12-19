package co.asssie.qrlibre.speaker

import android.content.Context
import android.util.Log
import co.asssie.qrlibre.bluetooth.CaptureReceiver
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.CaptureFrame
import co.asssie.qrlibre.pairing.SpeakerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Applies the voice modes decided by [SpeakerSession] inside [SpeakerService].
 *
 * The Android side effects live here: the GATT receiver client, the local
 * [LocalAnnouncer] attachment, the speaker coroutines and the notification
 * refresh. [SpeakerService] stays the lifecycle host.
 */
internal class SpeakerModeRuntime(
    private val service: Context,
    private val store: PairingStore,
    private val receiver: CaptureReceiver,
    private val scope: CoroutineScope,
    private val voice: SpeakerVoice,
    private val canNotify: () -> Boolean,
) {
    private val session = SpeakerSession()

    var speakerMode = false
        private set

    private var localMode = false
    private var speakerJob: Job? = null

    /**
     * The player this service attached to [LocalAnnouncer], when it is the
     * owner of the local queue. The listener can own it instead after a reboot.
     */
    private var cuePlayer: AndroidCueSink? = null

    /** Whether the service still has voice work in the stored pairing. */
    fun voiceRuns(
        role: DeviceRole,
        peer: PairedPeer?,
        announceLocal: Boolean,
        displayBonded: Boolean,
    ): Boolean = session.voiceRuns(role, peer, announceLocal, displayBonded)

    /**
     * Brings the two modes in line with the store without restarting the
     * process. Only one can be on at a time because their role and peer
     * predicates cannot both hold.
     */
    fun applyModes() {
        val modes =
            session.modes(
                store.role(),
                store.peer(),
                store.announceLocal(),
                displayBonded = store.displayAddress() != null,
            )
        val wantSpeaker = modes.speaker
        val wantLocal = modes.local

        if (wantSpeaker != speakerMode) {
            speakerMode = wantSpeaker
            speakerJob?.cancel()
            speakerJob = null
            if (wantSpeaker) {
                startSpeakerMode()
            } else {
                receiver.stop()
                SpeakerServiceControl.updateState { it.copy(connection = SpeakerConnection.IDLE) }
            }
        }

        if (wantLocal != localMode) {
            localMode = wantLocal
            if (wantLocal) {
                startLocalMode()
            } else {
                // Leaving local mode, e.g. because a speaker just paired, must
                // not let a queued cue sound after the delegation.
                stopLocalCue()
            }
        }
    }

    /** Stops both modes and the service's own queue player. */
    fun stop() {
        speakerJob?.cancel()
        speakerJob = null
        stopLocalCue()
        // Only the speaker client stops. CaptureBroadcaster is process-wide
        // and stays up: a bonded display depends on the emitter while the
        // voice is off.
        if (speakerMode) receiver.stop()
        speakerMode = false
        localMode = false
    }

    private fun startSpeakerMode() {
        voice.ensureStarted(service.resources.configuration.locales[0])
        // The process may already hold a verified message when the service
        // starts. It was shown by the app, not received by this service, so it
        // is never spoken on start; only frames that arrive now are.
        session.seedLastFrame(receiver.state.value.lastMessage)
        speakerJob =
            scope.launch {
                launch {
                    receiver.state.collect { speakerState ->
                        SpeakerServiceControl.setState(speakerState)
                        updateNotification()
                    }
                }
                launch {
                    receiver.frames.collect { frame ->
                        if (!session.acceptFrame(frame)) return@collect
                        Log.d(SPEAKER_SERVICE_TAG, "verified notice ${frame.id} received")
                        announceFrame(frame)
                    }
                }
            }
    }

    private fun startLocalMode() {
        // The listener may already be speaking: right after a reboot Android 15
        // refuses this service's mediaPlayback foreground start, so the
        // listener owns the queue until the app is opened. Attaching reuses
        // that consumer; a new player is only kept when the queue was free.
        if (!LocalAnnouncer.isAttached()) {
            val player = AndroidCueSink(service)
            if (LocalAnnouncer.ensure(player)) {
                cuePlayer = player
            } else {
                player.close()
            }
        }
    }

    /**
     * Stops the local queue and closes this service's player.
     *
     * The listener may own the running consumer instead, so only the sink this
     * service attached is closed here; the listener closes its own.
     */
    private fun stopLocalCue() {
        if (cuePlayer == null) return
        LocalAnnouncer.detach()
        cuePlayer?.close()
        cuePlayer = null
    }

    /**
     * Announces one verified Bluetooth frame.
     *
     * The wire carries no notification text, so there is nothing to read even
     * if a sender tried. Only a frame whose capture phone parsed a positive
     * credit amount is spoken, using the payment-only template. The cue is not
     * played here: the capture phone owns that decision in local mode, and this
     * path is only reached when this phone is the speaker.
     */
    private fun announceFrame(frame: CaptureFrame) {
        val text = SpeakerSession.announcementText(frame, speechStringsOf(service)) ?: return
        voice.speak(frame.id, text)
    }

    /** Keeps the fixed notification in sync with the link, when it is shown. */
    private fun updateNotification() {
        if (!canNotify()) return
        SpeakerNotifications.update(
            service,
            store.role(),
            store.peer()?.name,
            speakerMode,
            receiver.state.value.connection == SpeakerConnection.CONNECTED,
        )
    }
}
