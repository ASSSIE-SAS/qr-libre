package co.asssie.qrlibre.domain
/**
 * The localized wording the speaker needs to build a sentence.
 *
 * The service fills it from its own resources, so the same pure functions can
 * speak Spanish, English or Chinese without carrying any language of their own.
 * The templates keep their Android placeholders: [noticeFrom] takes the app
 * name and [paymentReceived] takes the amount in whole pesos.
 */
data class SpeechStrings(
    val noticeFrom: String,
    val notice: String,
    val paymentReceived: String,
    val paymentValidated: String,
    val currency: String,
)
