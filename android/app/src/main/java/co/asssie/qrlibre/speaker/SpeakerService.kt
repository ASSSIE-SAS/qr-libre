package co.asssie.qrlibre.speaker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.CaptureReceiver
import co.asssie.qrlibre.data.PairingStore
import co.asssie.qrlibre.pairing.CaptureMessage
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import co.asssie.qrlibre.pairing.spokenText
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Keeps the speaker link alive while the app is closed or the screen is off.
 *
 * The service is the single owner of the GATT connection and of the voice: it
 * starts [CaptureReceiver] and a [TextToSpeech] of its own, and the activity
 * only reads its [state]. That is why a locked phone still hears the capture
 * phone; the app used to stop the receiver in `MainActivity.onStop`.
 *
 * It is started and stopped only through [reconcile], never directly. A
 * [START_STICKY] restart re-reads the store, so a phone that was unpaired or
 * switched to the capture role while the process was dead does not come back
 * listening.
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

    override fun onCreate() {
        super.onCreate()
        createChannel()
        initTextToSpeech()
        // The process may already hold a verified message when the service
        // starts. It was shown by the app, not received by this service, so it
        // is never spoken on start; only frames that arrive now are.
        receiver.state.value.lastMessage?.let { spokenKey = keyOf(it) }
        scope.launch {
            receiver.state.collect { speakerState ->
                _state.value = speakerState
                updateNotification(speakerState.connection)
                val message = speakerState.lastMessage ?: return@collect
                val key = keyOf(message)
                if (key == spokenKey) return@collect
                spokenKey = key
                Log.d(TAG, "verified notice ${message.id} received")
                speak(message)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val peer = store.peer()
        if (!shouldRunSpeakerService(store.role(), peer)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val shown = if (receiver.state.value.connection == SpeakerConnection.CONNECTED) {
            peer?.name
        } else {
            null
        }
        try {
            startForeground(NOTIFICATION_ID, buildNotification(shown))
            inForeground = true
        } catch (error: Exception) {
            // Missing prerequisite permission or a refused foreground start:
            // leave the phone quiet rather than crash it.
            Log.d(TAG, "foreground start refused: ${error.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }

        receiver.start()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        receiver.stop()
        tts?.stop()
        tts?.shutdown()
        tts = null
        // The collector is gone, so the transition back to idle is published
        // here; the last verified message is kept for the screen.
        _state.update { it.copy(connection = SpeakerConnection.IDLE) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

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

    private fun buildNotification(peerName: String?): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(speakerNotificationTitle())
            .setContentText(speakerNotificationText(peerName))
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }

    /** Keeps the fixed notification in sync with the link, when it is shown. */
    private fun updateNotification(connection: SpeakerConnection) {
        if (!inForeground) return
        val shown = if (connection == SpeakerConnection.CONNECTED) store.peer()?.name else null
        val manager = getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.notify(NOTIFICATION_ID, buildNotification(shown))
        } catch (_: Exception) {
            // A refused notification update never stops the listening.
        }
    }

    private fun initTextToSpeech() {
        try {
            tts = TextToSpeech(applicationContext) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    Log.d(TAG, "voice unavailable")
                    return@TextToSpeech
                }
                val engine = tts ?: return@TextToSpeech
                val colombian = engine.setLanguage(Locale.forLanguageTag("es-CO"))
                if (colombian < TextToSpeech.LANG_AVAILABLE) {
                    engine.setLanguage(Locale.forLanguageTag("es"))
                }
                Log.d(TAG, "voice ready")
            }
        } catch (_: Exception) {
            tts = null
            Log.d(TAG, "voice unavailable")
        }
    }

    /**
     * Speaks one message that already passed `verifyFrame`; this path never
     * receives raw Bluetooth bytes. A missing engine stays silent, and the
     * message is still shown on the pairing screen.
     */
    private fun speak(message: CaptureMessage) {
        val engine = tts
        if (engine == null) {
            Log.d(TAG, "speak skipped: no engine")
            return
        }
        val result = try {
            engine.speak(
                spokenText(message),
                TextToSpeech.QUEUE_FLUSH,
                null,
                "$UTTERANCE_ID-${message.id}",
            )
        } catch (_: Exception) {
            TextToSpeech.ERROR
        }
        if (result == TextToSpeech.ERROR) {
            Log.d(TAG, "speak failed for notice ${message.id}")
        } else {
            // Status only: the notice text itself never reaches the log.
            Log.d(TAG, "speaking notice ${message.id}")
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
            if (shouldRunSpeakerService(store.role(), store.peer())) {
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
    }
}
