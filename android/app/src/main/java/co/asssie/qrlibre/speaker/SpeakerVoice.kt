package co.asssie.qrlibre.speaker

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

/** Log tag shared by the speaker service and its voice adapter. */
internal const val SPEAKER_SERVICE_TAG = "QrLibreSpeakerService"

/**
 * The text-to-speech engine owned by the speaker mode of [SpeakerService].
 *
 * Local announcing uses [AndroidCueSink] instead, which queues through
 * [LocalAnnouncer]. This adapter keeps the speaker path's own engine and the
 * status-only logging out of the Android host.
 */
internal class SpeakerVoice(
    context: Context,
) {
    private val appContext = context.applicationContext
    private var engine: TextToSpeech? = null

    /** Starts the engine once; a failed start leaves it null so it can retry. */
    fun ensureStarted(locale: Locale) {
        if (engine != null) return
        try {
            engine =
                TextToSpeech(appContext) { status ->
                    if (status != TextToSpeech.SUCCESS) {
                        Log.d(SPEAKER_SERVICE_TAG, "voice unavailable")
                        return@TextToSpeech
                    }
                    val current = engine ?: return@TextToSpeech
                    applyVoiceLanguage(current, locale)
                    Log.d(SPEAKER_SERVICE_TAG, "voice ready")
                }
        } catch (_: Exception) {
            engine = null
            Log.d(SPEAKER_SERVICE_TAG, "voice unavailable")
        }
    }

    /** Follows a per-app language change while the engine is running. */
    fun onLocaleChanged(locale: Locale) {
        engine?.let { applyVoiceLanguage(it, locale) }
    }

    /**
     * Speaks [text] for the notice identified by [id].
     *
     * A missing engine stays silent, and the message is still shown. The status
     * log is emitted once per accepted utterance, never the text itself.
     */
    fun speak(
        id: Long,
        text: String,
    ) {
        val current = engine
        if (current == null) {
            Log.d(SPEAKER_SERVICE_TAG, "speak skipped: no engine")
            return
        }
        val result =
            try {
                current.speak(
                    text,
                    TextToSpeech.QUEUE_ADD,
                    null,
                    "$UTTERANCE_ID-$id",
                )
            } catch (_: Exception) {
                TextToSpeech.ERROR
            }
        if (result == TextToSpeech.ERROR) {
            Log.d(SPEAKER_SERVICE_TAG, "speak failed for notice $id")
        } else {
            // Status only: the notice text itself never reaches the log.
            Log.d(SPEAKER_SERVICE_TAG, "speaking notice $id")
        }
    }

    fun shutdown() {
        try {
            engine?.stop()
        } catch (_: Exception) {
            // A dead engine must not crash the service that is shutting down.
        }
        try {
            engine?.shutdown()
        } catch (_: Exception) {
            // Same: shutting down twice or after a crash is harmless.
        }
        engine = null
    }

    private companion object {
        const val UTTERANCE_ID = "qr-libre-notice"
    }
}
