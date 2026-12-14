package co.asssie.qrlibre.speaker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** How one attempt to say a sentence ended. */
internal enum class SpeechOutcome {
    /** The engine took the sentence and did not report a failure. */
    SPOKEN,

    /** Nothing was heard: there is no engine, or it refused or failed. */
    FAILED,
}

/**
 * Says a sentence through [attempt] and, when nothing was heard, calls
 * [restart] and tries exactly once more. Returns whether it was said.
 */
internal suspend fun speakWithRecovery(
    attempt: suspend () -> SpeechOutcome,
    restart: suspend () -> Unit,
): Boolean {
    if (attempt() == SpeechOutcome.SPOKEN) return true
    restart()
    return attempt() == SpeechOutcome.SPOKEN
}

/**
 * The phone's voice for one long-lived owner.
 *
 * The listener and the email watch live for days, and the engine they bound to
 * does not: the system updates the speech app overnight, kills it, or starts it
 * late after a reboot, and a [TextToSpeech] that lost its engine refuses every
 * sentence from then on. So a sentence that was not heard gets a new engine and
 * one more try, and only if that fails too does a notification tell the owner.
 *
 * Create it on the main thread; [speak] can be called from any coroutine and
 * never overlaps two sentences.
 */
internal class SpokenVoice(context: Context) {

    private val appContext = context.applicationContext

    /** One engine start. [ready] completes once, with whether it can speak. */
    private class Session {
        val ready = CompletableDeferred<Boolean>()

        @Volatile
        var engine: TextToSpeech? = null

        @Volatile
        var status: Int? = null
    }

    private val speaking = Mutex()
    private val utterances = AtomicInteger(0)

    @Volatile
    private var closed = false

    @Volatile
    private var session = startSession()

    private fun startSession(): Session {
        val started = Session()
        val engine = try {
            TextToSpeech(appContext) { status ->
                started.status = status
                settle(started)
            }
        } catch (_: Exception) {
            null
        }
        started.engine = engine
        if (engine == null) {
            started.ready.complete(false)
        } else {
            // The engine may have reported before the field above was set.
            settle(started)
        }
        return started
    }

    /** Completes [started] once both the engine and its status are known. */
    private fun settle(started: Session) {
        val status = started.status ?: return
        if (status != TextToSpeech.SUCCESS) {
            Log.d(TAG, "voice unavailable")
            started.ready.complete(false)
            return
        }
        val engine = started.engine ?: return
        if (started.ready.isCompleted) return
        applyVoiceLanguage(engine, appContext.resources.configuration.locales[0])
        Log.d(TAG, "voice ready")
        started.ready.complete(true)
    }

    /** Says [text] and returns when it finished, or once it clearly cannot. */
    suspend fun speak(text: String) {
        speaking.withLock {
            val spoken = speakWithRecovery(
                attempt = { attempt(session, text) },
                restart = ::restart,
            )
            when {
                spoken -> clearVoiceOffNotice()
                !closed -> postVoiceOffNotice()
            }
        }
    }

    private suspend fun restart() {
        if (closed) return
        Log.d(TAG, "voice restarted")
        withContext(Dispatchers.Main.immediate) {
            shutDown(session)
            session = startSession()
        }
        // The owner may have closed the voice while the new engine started.
        if (closed) shutDown(session)
    }

    private suspend fun attempt(current: Session, text: String): SpeechOutcome {
        val available = withTimeoutOrNull(ENGINE_WAIT_MS) { current.ready.await() } ?: false
        val engine = current.engine
        if (!available || engine == null) return SpeechOutcome.FAILED
        // Without an answer in time the sentence probably did play, so it is
        // not repeated: an amount said twice sounds like two payments.
        return withTimeoutOrNull(SPEECH_TIMEOUT_MS) { awaitUtterance(engine, text) }
            ?: SpeechOutcome.SPOKEN
    }

    private suspend fun awaitUtterance(engine: TextToSpeech, text: String): SpeechOutcome {
        val id = "$UTTERANCE_ID-${utterances.incrementAndGet()}"
        return suspendCancellableCoroutine { continuation ->
            fun finish(outcome: SpeechOutcome) {
                if (continuation.isActive) continuation.resume(outcome)
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                @Volatile
                private var started = false

                override fun onStart(utteranceId: String?) {
                    if (utteranceId == id) started = true
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == id) finish(SpeechOutcome.SPOKEN)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id) finish(failure())
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == id) finish(failure())
                }

                /** A sentence that broke midway was heard, at least in part. */
                private fun failure(): SpeechOutcome =
                    if (started) SpeechOutcome.SPOKEN else SpeechOutcome.FAILED
            })
            continuation.invokeOnCancellation {
                try {
                    engine.stop()
                } catch (_: Exception) {
                    // A cancelled sentence on a dead engine is still cancelled.
                }
            }
            val result = try {
                engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
            } catch (_: Exception) {
                TextToSpeech.ERROR
            }
            if (result == TextToSpeech.ERROR) {
                Log.d(TAG, "speak refused")
                finish(SpeechOutcome.FAILED)
            }
        }
    }

    /** Stops the voice for good; safe to call twice. */
    fun close() {
        closed = true
        shutDown(session)
    }

    private fun shutDown(target: Session) {
        val engine = target.engine ?: return
        target.engine = null
        try {
            engine.stop()
        } catch (_: Exception) {
            // A dead engine must not crash the caller that is shutting down.
        }
        try {
            engine.shutdown()
        } catch (_: Exception) {
            // Same: shutting down twice or after a crash is harmless.
        }
    }

    /**
     * The visible fallback: the payment is stored, but nobody heard it. It has
     * one fixed id, so many payments never stack many notifications.
     */
    private fun postVoiceOffNotice() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                VOICE_OFF_CHANNEL_ID,
                appContext.getString(R.string.voice_off_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val open = PendingIntent.getActivity(
            appContext,
            0,
            Intent(appContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = appContext.getString(R.string.voice_off_text)
        val notice = NotificationCompat.Builder(appContext, VOICE_OFF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(appContext.getString(R.string.voice_off_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(VOICE_OFF_NOTIFICATION_ID, notice)
        } catch (_: Exception) {
            // A refused notification never stops the capture itself.
        }
    }

    /** The voice works again, so an old warning would be wrong. */
    private fun clearVoiceOffNotice() {
        try {
            appContext.getSystemService(NotificationManager::class.java)
                ?.cancel(VOICE_OFF_NOTIFICATION_ID)
        } catch (_: Exception) {
            // Nothing to clear.
        }
    }

    private companion object {
        const val TAG = "QrLibreVoice"
        const val VOICE_OFF_CHANNEL_ID = "speaker_voice_off"
        const val VOICE_OFF_NOTIFICATION_ID = 0x52
        const val UTTERANCE_ID = "qr-libre-voice"
        const val ENGINE_WAIT_MS = 5_000L
        const val SPEECH_TIMEOUT_MS = 20_000L
    }
}
