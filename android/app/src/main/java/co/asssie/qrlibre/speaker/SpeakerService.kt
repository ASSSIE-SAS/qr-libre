package co.asssie.qrlibre.speaker

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import co.asssie.qrlibre.bluetooth.CaptureReceiver
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.CaptureFrame
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Keeps the voice alive while the app is closed or the screen is off.
 *
 * The service is the single owner of the GATT connection and of the voice. It
 * runs in one of two mutually exclusive modes, decided from the store: a paired
 * speaker listens for the capture phone, and an unpaired capture phone with
 * local announcing on reads its own stored notices. In local mode it never
 * touches [CaptureReceiver], so no GATT client is created. The activity only
 * reads its [state].
 *
 * Its own voice is not the only one: right after a reboot Android 15 refuses
 * this service's `mediaPlayback` foreground start, so `QrLibreNotificationListener`
 * attaches its player to [LocalAnnouncer] and speaks until the app is opened.
 * [LocalAnnouncer] keeps exactly one consumer, so this service either owns the
 * queue or lets the listener keep it, and a notice never sounds twice.
 *
 * It is started and stopped only through [reconcile], never directly. A
 * [START_STICKY] restart re-reads the store, so a phone that was unpaired or
 * switched role while the process was dead does not come back in a stale mode.
 *
 * The emitter side, `CaptureBroadcaster`, is not owned by this service. The
 * broadcaster lives in the process and is reconciled by the notification
 * listener, so stopping the voice (for example, because a display is bonded)
 * leaves it advertising and serving the GATT characteristic the display
 * depends on.
 *
 * The fixed notification is deliberately quiet: low importance, ongoing and
 * silent. Denying POST_NOTIFICATIONS hides it but does not stop the service,
 * because the audio is the product and the notification is only the visible
 * handle on it.
 */
class SpeakerService : Service() {
    private val store by lazy { PairingStore(this) }
    private val receiver by lazy { CaptureReceiver.get(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val voice = SpeakerVoice(this)
    private val session = SpeakerSession()

    /** True once [startForeground] accepted the notification. */
    private var inForeground = false

    private var speakerMode = false
    private var localMode = false
    private var speakerJob: Job? = null

    /**
     * The player this service attached to [LocalAnnouncer], when it is the
     * owner of the local queue. The listener can own it instead after a reboot.
     */
    private var cuePlayer: AndroidCueSink? = null

    /** Re-applies the mode when the store changes outside an explicit call. */
    private val storeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onStoreChanged() }

    override fun onCreate() {
        super.onCreate()
        SpeakerNotifications.createChannel(this)
        store.observe(storeListener)
    }

    /**
     * A per-app language change hands the service a new configuration while it
     * keeps running. Re-apply the voice language and repaint the fixed
     * notification so both follow the language already shown on screen.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        voice.onLocaleChanged(resources.configuration.locales[0])
        updateNotification()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // Every startForegroundService() call must be answered with
        // startForeground() before this service can stop. A pairing change can
        // arrive between reconcile() and this callback (for example an old
        // speaker reconnecting while the role flips back to capture), so the
        // foreground notification is entered BEFORE applying modes or deciding
        // to stop. Stopping first makes Android kill the app with
        // ForegroundServiceDidNotStartInTimeException.
        val role = store.role()
        val peer = store.peer()
        val wantSpeaker = shouldRunSpeakerService(role, peer)
        if (!enterForeground(wantSpeaker)) {
            stopSelf()
            return START_NOT_STICKY
        }

        // A role change or a settings toggle can arrive while the service is
        // already running, so the mode is re-read before deciding to stay.
        applyModes()
        val displayBonded = store.displayAddress() != null
        if (!session.voiceRuns(
                store.role(),
                store.peer(),
                store.announceLocal(),
                displayBonded,
            )
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (speakerMode) receiver.start()
        updateNotification()
        return START_STICKY
    }

    private fun enterForeground(speaker: Boolean): Boolean {
        val strings = SpeakerNotifications.strings(this)
        val text = notificationText(strings)
        val type =
            if (speaker) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
        return try {
            ServiceCompat.startForeground(
                this,
                SpeakerNotifications.NOTIFICATION_ID,
                SpeakerNotifications.build(this, text, strings),
                type,
            )
            inForeground = true
            true
        } catch (error: Exception) {
            // Missing prerequisite permission or a refused foreground start:
            // leave the phone quiet rather than crash it.
            Log.d(SPEAKER_SERVICE_TAG, "foreground start refused: ${error.javaClass.simpleName}")
            false
        }
    }

    override fun onDestroy() {
        store.stopObserving(storeListener)
        scope.cancel()
        speakerJob = null
        stopLocalCue()
        // Only the speaker client stops. CaptureBroadcaster is process-wide
        // and stays up: a bonded display depends on the emitter while the
        // voice is off.
        if (speakerMode) receiver.stop()
        voice.shutdown()
        speakerMode = false
        localMode = false
        // The collector is gone, so the transition back to idle is published
        // here; the last verified message is kept for the screen.
        _state.update { it.copy(connection = SpeakerConnection.IDLE) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Handles a pairing change made without reconcile, most importantly the
     * first speaker that connects to the capture phone's GATT server. Once a
     * peer exists the capture phone delegates and must stop speaking its own
     * notices, so the stale local mode cannot double the voice.
     */
    private fun onStoreChanged() {
        // onCreate/onStartCommand will read the latest store state before the
        // service is foreground; stopping here would leave a
        // startForegroundService() request unanswered.
        if (!inForeground) return
        applyModes()
        val role = store.role()
        val peer = store.peer()
        val displayBonded = store.displayAddress() != null
        if (!session.voiceRuns(role, peer, store.announceLocal(), displayBonded)) {
            stopSelf()
            return
        }
        updateNotification()
    }

    /**
     * Brings the two modes in line with the store without restarting the
     * process. Only one can be on at a time because their role and peer
     * predicates cannot both hold.
     */
    private fun applyModes() {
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
                _state.update { it.copy(connection = SpeakerConnection.IDLE) }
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

    private fun startSpeakerMode() {
        voice.ensureStarted(resources.configuration.locales[0])
        // The process may already hold a verified message when the service
        // starts. It was shown by the app, not received by this service, so it
        // is never spoken on start; only frames that arrive now are.
        session.seedLastFrame(receiver.state.value.lastMessage)
        speakerJob =
            scope.launch {
                launch {
                    receiver.state.collect { speakerState ->
                        _state.value = speakerState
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
            val player = AndroidCueSink(this)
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

    /** Keeps the fixed notification in sync with the link, when it is shown. */
    private fun updateNotification() {
        if (!inForeground) return
        SpeakerNotifications.update(
            this,
            store.role(),
            store.peer()?.name,
            speakerMode,
            receiver.state.value.connection == SpeakerConnection.CONNECTED,
        )
    }

    private fun notificationText(strings: SpeakerNotificationStrings): String =
        SpeakerNotifications.text(
            store.role(),
            store.peer()?.name,
            speakerMode,
            receiver.state.value.connection == SpeakerConnection.CONNECTED,
            strings,
        )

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
        val text = SpeakerSession.announcementText(frame, speechStringsOf(this)) ?: return
        voice.speak(frame.id, text)
    }

    companion object {
        private val _state = MutableStateFlow(SpeakerUiState())

        /**
         * What the pairing screen paints: the connection the service owns and
         * the last verified message. It stays [SpeakerConnection.IDLE] while
         * no service runs.
         */
        val state: StateFlow<SpeakerUiState> = _state.asStateFlow()

        /**
         * Starts or stops the service to match the stored role and peer.
         *
         * Every mutation of the pairing (launch, pair, unpair, role change,
         * permission grant) calls this, so there is exactly one decision point
         * and no caller has to know whether the service is already running.
         * Only call it while the app is in the foreground: an implicit start
         * from the background is restricted on Android 12+.
         */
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
            _state.update { it.copy(lastMessage = null, droppedFrames = 0) }
        }
    }
}
