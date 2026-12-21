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
import co.asssie.qrlibre.bluetooth.CaptureReceiver
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow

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
    private val voice by lazy { SpeakerVoice(this) }
    private var inForeground = false

    private val runtime by lazy {
        SpeakerModeRuntime(
            service = this,
            store = store,
            receiver = receiver,
            scope = scope,
            voice = voice,
            canNotify = { inForeground },
        )
    }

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
        runtime.applyModes()
        val displayBonded = store.displayAddress() != null
        if (!runtime.voiceRuns(
                store.role(),
                store.peer(),
                store.announceLocal(),
                displayBonded,
            )
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (runtime.speakerMode) receiver.start()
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
        runtime.stop()
        voice.shutdown()
        // The collector is gone, so the transition back to idle is published
        // here; the last verified message is kept for the screen.
        SpeakerServiceControl.updateState { it.copy(connection = SpeakerConnection.IDLE) }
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
        runtime.applyModes()
        val role = store.role()
        val peer = store.peer()
        val displayBonded = store.displayAddress() != null
        if (!runtime.voiceRuns(role, peer, store.announceLocal(), displayBonded)) {
            stopSelf()
            return
        }
        updateNotification()
    }

    /** Keeps the fixed notification in sync with the link, when it is shown. */
    private fun updateNotification() {
        if (!inForeground) return
        SpeakerNotifications.update(
            this,
            store.role(),
            store.peer()?.name,
            runtime.speakerMode,
            receiver.state.value.connection == SpeakerConnection.CONNECTED,
        )
    }

    private fun notificationText(strings: SpeakerNotificationStrings): String =
        SpeakerNotifications.text(
            store.role(),
            store.peer()?.name,
            runtime.speakerMode,
            receiver.state.value.connection == SpeakerConnection.CONNECTED,
            strings,
        )

    companion object {
        /**
         * What the pairing screen paints: the connection the service owns and
         * the last verified message. It stays [SpeakerConnection.IDLE] while no
         * service runs.
         */
        val state: StateFlow<SpeakerUiState> = SpeakerServiceControl.state

        /**
         * Starts or stops the service to match the stored role and peer.
         *
         * Every mutation of the pairing (launch, pair, unpair, role change,
         * permission grant) calls this, so there is exactly one decision point
         * and no caller has to know whether the service is already running.
         * Only call it while the app is in the foreground: an implicit start
         * from the background is restricted on Android 12+.
         */
        fun reconcile(context: Context) = SpeakerServiceControl.reconcile(context)

        /** Drops the last shown message, e.g. after pairing with another phone. */
        fun forgetLastMessage(context: Context) = SpeakerServiceControl.forgetLastMessage(context)
    }
}
