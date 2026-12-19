package co.asssie.qrlibre.speaker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.SpeechStrings
import co.asssie.qrlibre.pairing.localAnnouncement
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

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
internal fun applyVoiceLanguage(
    engine: TextToSpeech,
    appLocale: Locale,
) {
    val candidates =
        when (appLocale.language) {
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
internal class AndroidCueSink(
    context: Context,
) : CueSink {
    private val appContext = context.applicationContext
    private val speech = speechStringsOf(appContext)

    /** Completes once the engine reports a usable voice, one way or the other. */
    private val ready = CompletableDeferred<Boolean>()
    private val utterances = AtomicInteger(0)

    private var tts: TextToSpeech? = null
    private var tone: ToneGenerator? = null
    private var voiceNoticePosted = false

    init {
        tts =
            try {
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
        val forced = notice.forcedText
        if (forced != null) return CuePlan(text = forced, withCue = false)
        val announcement = localAnnouncement(notice.packageName, notice.message, speech)
        return announcement.text?.let { CuePlan(text = it, withCue = announcement.cue) }
    }

    override fun summarizeBacklog(
        lastText: String,
        skippedCount: Int,
    ): String = appContext.getString(R.string.speech_and_more, lastText, skippedCount)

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

    private suspend fun awaitUtterance(
        engine: TextToSpeech,
        text: String,
    ): Boolean {
        val id = "$UTTERANCE_ID-${utterances.incrementAndGet()}"
        val finished =
            withTimeoutOrNull(SPEECH_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    engine.setOnUtteranceProgressListener(
                        object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit

                            override fun onDone(utteranceId: String?) {
                                if (utteranceId == id) resumeOnce()
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                if (utteranceId == id) resumeOnce()
                            }

                            override fun onError(
                                utteranceId: String?,
                                errorCode: Int,
                            ) {
                                if (utteranceId == id) resumeOnce()
                            }

                            private fun resumeOnce() {
                                if (continuation.isActive) continuation.resume(Unit)
                            }
                        },
                    )
                    continuation.invokeOnCancellation {
                        try {
                            engine.stop()
                        } catch (_: Exception) {
                            // A cancelled cue on a dead engine is still cancelled.
                        }
                    }
                    val result =
                        try {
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
        val open =
            PendingIntent.getActivity(
                appContext,
                0,
                Intent(appContext, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notice =
            NotificationCompat
                .Builder(appContext, VOICE_OFF_CHANNEL_ID)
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
        when (
            appContext.resources.configuration.locales[0]
                .language
        ) {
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
    private fun defaultVibrator(): Vibrator? = appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator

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
