package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.data.NoticeKind
import co.asssie.qrlibre.data.SpeechStrings
import co.asssie.qrlibre.data.classifyNotice
import co.asssie.qrlibre.data.parsePaymentNotice
import co.asssie.qrlibre.data.sanitizeSpokenMoney
import co.asssie.qrlibre.data.spokenAmount
import java.util.Locale

/**
 * The longest body the speaker reads. Notifications can carry a whole receipt;
 * a shop only needs the beginning of it, and a shorter sentence finishes
 * sooner and overlaps less with the next notice.
 */
private const val MAX_SPOKEN_BODY = 160

/**
 * The sentence the speaker says for a verified [message].
 *
 * [strings] carries the localized wording: the shape is `<notice from app>.
 * <body>`, falling back to the title when the body is empty and to just the
 * app when both are blank. It never adds a confirmation: a notification is not
 * a verified payment, and the app cannot state otherwise. Whitespace is
 * collapsed so the engine does not pause on blank lines, and a long body is cut
 * at a word boundary with an ellipsis.
 *
 * Every money string is sanitised first: a raw `$` would be read as "dólares"
 * by engines without a Colombian voice, so the sentence says the localized
 * currency word instead.
 */
fun spokenText(message: CaptureMessage, strings: SpeechStrings): String {
    val app = sanitizeSpokenMoney(message.app.trim(), strings.currency)
    val intro = if (app.isEmpty()) {
        strings.notice
    } else {
        String.format(Locale.ROOT, strings.noticeFrom, app)
    }
    val text = speakable(message.body).ifEmpty { speakable(message.title) }
    val spoken = sanitizeSpokenMoney(text, strings.currency)
    return if (spoken.isEmpty()) intro else "$intro ${truncate(spoken)}"
}

/**
 * One local announcement: what to say for a stored capture, and whether it
 * earns the short cue before the voice.
 *
 * A null [text] means stay silent. A shop phone only sounds for a
 * [NoticeKind.CREDIT]; the cue belongs to that same decision, so a debit or an
 * unrecognised notice makes neither the tone nor the voice.
 */
data class LocalAnnouncement(val text: String?, val cue: Boolean)

/**
 * The announcement the local announce path makes for a capture stored on this
 * phone.
 *
 * The row is already stored and shown on screen; this function only decides
 * whether it is spoken. Only the exact Nequi Bre-B credit shape is announced,
 * as received and with only its amount, because reading the whole push repeats
 * what the owner already sees. A debit or an unrecognised notice is never read
 * aloud: no fallback sentence, no raw `$`, no cue. [strings] supplies the
 * localized payment sentence and the currency word.
 */
fun localAnnouncement(
    packageName: String,
    message: CaptureMessage,
    strings: SpeechStrings,
): LocalAnnouncement {
    if (classifyNotice(packageName, message.title, message.body) != NoticeKind.CREDIT) {
        return LocalAnnouncement(text = null, cue = false)
    }
    val notice = parsePaymentNotice(packageName, message.title, message.body)
        ?: return LocalAnnouncement(text = null, cue = false)
    return LocalAnnouncement(spokenAmount(notice, strings.paymentReceived), cue = true)
}

private fun speakable(raw: String): String =
    raw.replace(Regex("\\s+"), " ").trim()

private fun truncate(text: String): String {
    if (text.length <= MAX_SPOKEN_BODY) return text

    val cut = text.take(MAX_SPOKEN_BODY)
    val lastSpace = cut.lastIndexOf(' ')
    // Cutting at a space keeps the last word whole; a single huge token is cut
    // as is rather than dropped entirely.
    val body = if (lastSpace >= MAX_SPOKEN_BODY / 2) cut.take(lastSpace) else cut
    return body.trimEnd() + "…"
}
