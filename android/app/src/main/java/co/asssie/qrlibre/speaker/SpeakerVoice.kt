package co.asssie.qrlibre.speaker

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.SpeechStrings
import java.util.Locale

/** Log tag of the shared voice helpers, outside any single instance. */
internal const val VOICE_TAG = "QrLibreVoice"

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
