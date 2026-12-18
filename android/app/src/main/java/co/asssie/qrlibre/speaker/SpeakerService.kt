package co.asssie.qrlibre.speaker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.CaptureReceiver
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.domain.SpeechStrings
import co.asssie.qrlibre.notifications.ListenerConnection
import co.asssie.qrlibre.notifications.NotificationAccess
import co.asssie.qrlibre.notifications.REBIND_WATCHDOG_INTERVAL_MS
import co.asssie.qrlibre.notifications.shouldWatchdogRebind
import co.asssie.qrlibre.pairing.CaptureFrame
import co.asssie.qrlibre.pairing.CaptureMessage
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import co.asssie.qrlibre.pairing.localAnnouncement
import co.asssie.qrlibre.pairing.speakerAnnouncement
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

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

    private var tts: TextToSpeech? = null

    /** The last message announced, so a replayed state does not speak twice. */
    private var spokenKey: String? = null

    /** True once [startForeground] accepted the notification. */
    private var inForeground = false

    private var speakerMode = false
    private var localMode = false
    private var speakerJob: Job? = null

    /** Asks the system to bind the listener while local mode needs it. */
    private var watchdogJob: Job? = null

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
        createChannel()
        store.observe(storeListener)
    }

    /**
     * A per-app language change hands the service a new configuration while it
     * keeps running. Re-apply the voice language and repaint the fixed
     * notification so both follow the language already shown on screen.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        tts?.let { applyVoiceLanguage(it, resources.configuration.locales[0]) }
        updateNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
        if (!shouldRunVoiceService(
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
        val strings = notificationStrings()
        val text = notificationText(strings)
        val type = if (speaker) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(text, strings), type)
            inForeground = true
            true
        } catch (error: Exception) {
            // Missing prerequisite permission or a refused foreground start:
            // leave the phone quiet rather than crash it.
            Log.d(TAG, "foreground start refused: ${error.javaClass.simpleName}")
            false
        }
    }

    override fun onDestroy() {
        store.stopObserving(storeListener)
        scope.cancel()
        speakerJob = null
        watchdogJob = null
        stopLocalCue()
        // Only the speaker client stops. CaptureBroadcaster is process-wide
        // and stays up: a bonded display depends on the emitter while the
        // voice is off.
        if (speakerMode) receiver.stop()
        tts?.stop()
        tts?.shutdown()
        tts = null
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
        if (!shouldRunVoiceService(role, peer, store.announceLocal(), displayBonded)) {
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
        val role = store.role()
        val peer = store.peer()
        val wantSpeaker = shouldRunSpeakerService(role, peer)
        val wantLocal = shouldAnnounceLocally(
            role,
            peer,
            store.announceLocal(),
            displayBonded = store.displayAddress() != null,
        )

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
                stopRebindWatchdog()
            }
        }
    }

    private fun startSpeakerMode() {
        if (tts == null) initTextToSpeech()
        // The process may already hold a verified message when the service
        // starts. It was shown by the app, not received by this service, so it
        // is never spoken on start; only frames that arrive now are.
        spokenKey = null
        receiver.state.value.lastMessage?.let { spokenKey = keyOf(it) }
        speakerJob = scope.launch {
            launch {
                receiver.state.collect { speakerState ->
                    _state.value = speakerState
                    updateNotification()
                }
            }
            launch {
                receiver.frames.collect { message ->
                    val key = keyOf(message)
                    if (key == spokenKey) return@collect
                    spokenKey = key
                    Log.d(TAG, "verified notice ${message.id} received")
                    announceFrame(message)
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
        startRebindWatchdog()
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
     * Asks for one rebind now, then keeps asking every
     * [REBIND_WATCHDOG_INTERVAL_MS] while the local mode needs the listener.
     *
     * MIUI can leave the listener unbound even though the access setting is on,
     * and the single `requestRebind` from the activity is not always enough.
     * The loop belongs to this service and to the shared scope, so it stops
     * with the service; the policy keeps it silent on a speaker phone and once
     * the system delivered the binding. Only the fact is ever logged.
     */
    private fun startRebindWatchdog() {
        if (watchdogJob != null) return
        requestListenerRebind()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(REBIND_WATCHDOG_INTERVAL_MS)
                val needsRebind = shouldWatchdogRebind(
                    accessGranted = NotificationAccess.isGranted(this@SpeakerService),
                    listenerConnected = ListenerConnection.connected.value,
                    role = store.role(),
                )
                if (needsRebind) requestListenerRebind()
            }
        }
    }

    private fun stopRebindWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private fun requestListenerRebind() {
        // Requested only when the setting grants access; a refusal by the
        // system is still a request, and the next tick tries again later.
        if (NotificationAccess.requestRebind(this)) {
            Log.d(TAG, "listener rebind requested")
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.speaker_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.speaker_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(
        text: String,
        strings: SpeakerNotificationStrings,
    ): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(strings.title)
            .setContentText(text)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }

    /** Keeps the fixed notification in sync with the link, when it is shown. */
    private fun updateNotification() {
        if (!inForeground) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val strings = notificationStrings()
        try {
            manager.notify(NOTIFICATION_ID, buildNotification(notificationText(strings), strings))
        } catch (_: Exception) {
            // A refused notification update never stops the listening.
        }
    }

    /**
     * The fixed-notification body for the mode this service currently owns.
     *
     * The speaker only names the capture phone once GATT is connected; while
     * scanning it keeps saying it is searching. A capture phone never touches
     * the receiver, so local mode cannot create a GATT client just to paint.
     */
    private fun notificationText(strings: SpeakerNotificationStrings): String {
        val role = store.role()
        val peer = store.peer()
        val name = if (role == DeviceRole.SPEAKER) {
            val connected = speakerMode &&
                receiver.state.value.connection == SpeakerConnection.CONNECTED
            if (connected) peer?.name else null
        } else {
            peer?.name
        }
        return announceNotificationText(role, name, strings)
    }

    /** The notification copy in the app's current language. */
    private fun notificationStrings(): SpeakerNotificationStrings =
        SpeakerNotificationStrings(
            title = getString(R.string.speaker_notification_title),
            connected = getString(R.string.speaker_notification_connected),
            searching = getString(R.string.speaker_notification_searching),
            announcingLocal = getString(R.string.announce_notification_local),
            forwarding = getString(R.string.announce_notification_forward),
        )

    /** The spoken copy in the app's current language. */
    private fun speechStrings(): SpeechStrings = speechStringsOf(this)

    private fun initTextToSpeech() {
        try {
            tts = TextToSpeech(applicationContext) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    Log.d(TAG, "voice unavailable")
                    return@TextToSpeech
                }
                val engine = tts ?: return@TextToSpeech
                applyVoiceLanguage(engine, resources.configuration.locales[0])
                Log.d(TAG, "voice ready")
            }
        } catch (_: Exception) {
            tts = null
            Log.d(TAG, "voice unavailable")
        }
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
        val announcement = speakerAnnouncement(frame, speechStrings())
        val text = announcement.text ?: return
        speak(frame.id, text)
    }

    /**
     * Speaks [text] for the notice identified by [id] through the existing
     * engine.
     *
     * A missing engine stays silent, and the message is still shown. The status
     * log is emitted once per accepted utterance, never the text itself.
     */
    private fun speak(id: Long, text: String) {
        val engine = tts
        if (engine == null) {
            Log.d(TAG, "speak skipped: no engine")
            return
        }
        val result = try {
            engine.speak(
                text,
                TextToSpeech.QUEUE_ADD,
                null,
                "$UTTERANCE_ID-$id",
            )
        } catch (_: Exception) {
            TextToSpeech.ERROR
        }
        if (result == TextToSpeech.ERROR) {
            Log.d(TAG, "speak failed for notice $id")
        } else {
            // Status only: the notice text itself never reaches the log.
            Log.d(TAG, "speaking notice $id")
        }
    }

    companion object {
        private const val TAG = "QrLibreSpeakerService"
        private const val CHANNEL_ID = "speaker_foreground"
        private const val NOTIFICATION_ID = 0x51
        private const val UTTERANCE_ID = "qr-libre-notice"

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
            val run = shouldRunVoiceService(
                store.role(),
                store.peer(),
                store.announceLocal(),
                store.displayAddress() != null,
            )
            if (run) {
                try {
                    ContextCompat.startForegroundService(app, intent)
                } catch (error: Exception) {
                    Log.d(TAG, "start refused: ${error.javaClass.simpleName}")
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

        private fun keyOf(message: CaptureMessage): String = "${message.id}:${message.epochMs}"

        private fun keyOf(frame: CaptureFrame): String =
            "${frame.id}:${frame.epochMs}:${frame.counter}"
    }
}

/** Log tag of the shared voice helpers, outside any single instance. */
private const val VOICE_TAG = "QrLibreVoice"

/** The spoken copy in the app's current language. */
internal fun speechStringsOf(context: Context): SpeechStrings =
    SpeechStrings(
        noticeFrom = context.getString(R.string.speech_notice_from),
        notice = context.getString(R.string.speech_notice),
        paymentReceived = context.getString(R.string.speech_payment_received),
        paymentValidated = context.getString(R.string.receipt_validation_speech),
        currency = context.getString(R.string.speech_currency),
    )

/**
 * Points the engine at the language the app is running in, so English or
 * Chinese notices are not read with a Spanish voice. Colombian Spanish keeps
 * its regional voice when one is installed; the generic locales are the
 * fallbacks.
 */
internal fun applyVoiceLanguage(engine: TextToSpeech, appLocale: Locale) {
    val candidates = when (appLocale.language) {
        "es" -> listOf(Locale.forLanguageTag("es-CO"), Locale.forLanguageTag("es"))
        "zh" -> listOf(Locale.SIMPLIFIED_CHINESE, Locale.forLanguageTag("zh"))
        "en" -> listOf(appLocale, Locale.US)
        else -> listOf(appLocale)
    }
    val available = candidates.any { engine.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
    if (!available) Log.d(VOICE_TAG, "voice language unavailable")
}

/**
 * Plays the cue and the spoken sentence for a stored capture.
 *
 * It is deliberately not part of [SpeakerService]: after a reboot Android 15
 * refuses a `mediaPlayback` foreground start, so the notification listener has
 * to announce on its own. Both callers attach the same kind of sink to
 * [LocalAnnouncer], which keeps exactly one sequential consumer and never lets
 * two sentences overlap.
 *
 * When the engine cannot run at all, a visible notification says the voice is
 * off instead of failing silently.
 */
internal class AndroidCueSink(context: Context) : CueSink {

    private val appContext = context.applicationContext
    private val speech = speechStringsOf(appContext)

    /** Completes once the engine reports a usable voice, one way or the other. */
    private val ready = CompletableDeferred<Boolean>()
    private val utterances = AtomicInteger(0)

    private var tts: TextToSpeech? = null
    private var tone: ToneGenerator? = null
    private var voiceNoticePosted = false

    init {
        tts = try {
            TextToSpeech(appContext) { status -> onEngineReady(status) }
        } catch (_: Exception) {
            null
        }
        if (tts == null) {
            Log.d(TAG, "voice unavailable")
            ready.complete(false)
        }
    }

    private fun onEngineReady(status: Int) {
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            Log.d(TAG, "voice unavailable")
            ready.complete(false)
            return
        }
        applyVoiceLanguage(engine, appContext.resources.configuration.locales[0])
        Log.d(TAG, "voice ready")
        ready.complete(true)
    }

    /**
     * Only the exact Nequi Bre-B credit shape earns the cue and the voice; a
     * debit or an unrecognised notice is dropped without a sound even though it
     * is already stored and shown. The listener already applied the
     * cross-channel gate before publishing.
     */
    override fun plan(notice: LocalNotice): CuePlan? {
        notice.forcedText?.let { return CuePlan(text = it, withCue = false) }
        val announcement = localAnnouncement(notice.packageName, notice.message, speech)
        val text = announcement.text ?: return null
        return CuePlan(text = text, withCue = announcement.cue)
    }

    override fun summarizeBacklog(lastText: String, skippedCount: Int): String =
        appContext.getString(R.string.speech_and_more, lastText, skippedCount)

    /**
     * Starts the vibration and the tone together; each may fail on its own.
     */
    override fun playCue() {
        vibrate()
        tone = startTone()
    }

    /** Stops whatever is left of the cue; safe to call when nothing played. */
    override fun releaseCue() {
        releaseTone()
        cancelVibration()
    }

    /**
     * Speaks [text] and waits for the engine to report it is done, so the queue
     * starts the next notice only after this sentence finished.
     *
     * A cold engine is awaited instead of dropping the first notice. Only when
     * the voice really cannot start is the visible fallback shown.
     */
    override suspend fun speak(text: String) {
        val available = withTimeoutOrNull(ENGINE_WAIT_MS) { ready.await() } ?: false
        val engine = tts
        if (!available || engine == null) {
            Log.d(TAG, "speak skipped: no engine")
            postVoiceOffNotice()
            return
        }
        if (!awaitUtterance(engine, text)) Log.d(TAG, "speak timed out")
    }

    override fun close() {
        releaseCue()
        try {
            tts?.stop()
        } catch (_: Exception) {
            // A dead engine must not crash the caller that is shutting down.
        }
        try {
            tts?.shutdown()
        } catch (_: Exception) {
            // Same: shutting down twice or after a crash is harmless.
        }
        tts = null
    }

    private suspend fun awaitUtterance(engine: TextToSpeech, text: String): Boolean {
        val id = "$UTTERANCE_ID-${utterances.incrementAndGet()}"
        val finished = withTimeoutOrNull(SPEECH_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == id) resumeOnce()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == id) resumeOnce()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId == id) resumeOnce()
                    }

                    private fun resumeOnce() {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                })
                continuation.invokeOnCancellation {
                    try {
                        engine.stop()
                    } catch (_: Exception) {
                        // A cancelled cue on a dead engine is still cancelled.
                    }
                }
                val result = try {
                    engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
                } catch (_: Exception) {
                    TextToSpeech.ERROR
                }
                if (result == TextToSpeech.ERROR && continuation.isActive) {
                    Log.d(TAG, "speak failed")
                    continuation.resume(Unit)
                }
            }
        }
        return finished != null
    }

    /**
     * The visible fallback: the system let the listener run but not speak.
     *
     * Posted once per sink, so a phone without a voice engine does not stack a
     * notification on every payment.
     */
    private fun postVoiceOffNotice() {
        if (voiceNoticePosted) return
        voiceNoticePosted = true
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                VOICE_OFF_CHANNEL_ID,
                appContext.getString(R.string.speaker_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = appContext.getString(R.string.speaker_channel_description)
            },
        )
        val open = PendingIntent.getActivity(
            appContext,
            0,
            Intent(appContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notice = NotificationCompat.Builder(appContext, VOICE_OFF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(appContext.getString(R.string.app_name))
            .setContentText(voiceOffText())
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(VOICE_OFF_NOTIFICATION_ID, notice)
        } catch (_: Exception) {
            // A refused notification never stops the capture itself.
        }
    }

    /**
     * The fallback copy in the shipped languages.
     *
     * NOTE: these three lines belong in `res/values/strings.xml` and its `-en`
     * and `-zh` siblings as `voice_off_notice`; the resource files are outside
     * this change's allowed surface, so they stay here until that is approved.
     */
    private fun voiceOffText(): String =
        when (appContext.resources.configuration.locales[0].language) {
            "en" -> "QR Libre voice is off. Open the app to turn it on."
            "zh" -> "QR Libre 的语音已关闭。打开应用即可开启。"
            else -> "La voz de QR Libre está apagada. Ábrela para activarla."
        }

    private fun vibrate() {
        try {
            val device = vibrator()
            if (device == null || !device.hasVibrator()) {
                Log.d(TAG, "cue vibration unavailable")
                return
            }
            device.vibrate(VibrationEffect.createWaveform(LocalCue.VIBRATION_MS, -1))
            Log.d(TAG, "cue vibration requested")
        } catch (_: Exception) {
            // No vibrator service, a refused call or a dead actuator: the tone
            // and the voice are still worth having.
            Log.d(TAG, "cue vibration failed")
        }
    }

    private fun cancelVibration() {
        try {
            vibrator()?.cancel()
        } catch (_: Exception) {
            // Cancelling a vibration that never started is not an error.
        }
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            defaultVibrator()
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Vibrator::class.java)
        }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun defaultVibrator(): Vibrator? =
        appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator

    /** A null result means "no tone", never a crash; the voice still follows. */
    private fun startTone(): ToneGenerator? =
        try {
            val generator = ToneGenerator(AudioManager.STREAM_MUSIC, LocalCue.VOLUME)
            if (generator.startTone(ToneGenerator.TONE_PROP_ACK, LocalCue.TONE_MS)) {
                Log.d(TAG, "cue tone started")
                generator
            } else {
                generator.release()
                Log.d(TAG, "cue tone failed")
                null
            }
        } catch (_: Exception) {
            // Tone resources are missing on some builds or the track is refused.
            Log.d(TAG, "cue tone failed")
            null
        }

    private fun releaseTone() {
        val generator = tone ?: return
        tone = null
        try {
            generator.stopTone()
            generator.release()
        } catch (_: Exception) {
            // Releasing a generator that is already gone must not crash.
        }
    }

    private companion object {
        const val TAG = "QrLibreCueSink"
        const val VOICE_OFF_CHANNEL_ID = "speaker_voice_off"
        const val VOICE_OFF_NOTIFICATION_ID = 0x52
        const val UTTERANCE_ID = "qr-libre-local"
        const val ENGINE_WAIT_MS = 5_000L
        const val SPEECH_TIMEOUT_MS = 20_000L
    }
}

