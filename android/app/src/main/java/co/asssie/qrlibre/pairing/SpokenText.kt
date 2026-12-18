package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.PaymentNotice
import co.asssie.qrlibre.domain.SpeechStrings
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import co.asssie.qrlibre.domain.spokenAmount
/**
 * One announcement: what to say, and whether it earns the short cue before the
 * voice.
 *
 * A null [text] means stay silent. The cue belongs to the same decision, so a
 * notice that is not announced makes neither the tone nor the voice.
 */
data class LocalAnnouncement(
    val text: String?,
    val cue: Boolean,
    val amountMinor: Long? = null,
)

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
    val template = if (message.source == CaptureSource.RECEIPT) {
        strings.paymentValidated
    } else {
        strings.paymentReceived
    }
    return LocalAnnouncement(
        spokenAmount(notice, template),
        cue = true,
        amountMinor = notice.amountMinor,
    )
}

/**
 * The announcement the speaker phone makes for a frame received over
 * Bluetooth.
 *
 * The wire carries no notification text, and this path deliberately does not
 * invent one. A frame is spoken only when the capture phone parsed a positive
 * credit amount; a debit, marketing notice or unknown notice arrives with a
 * null amount and stays silent. The sentence is the same payment-only template
 * the local path uses, so the speaker cannot read a body or a title that the
 * wire never carried.
 */
fun speakerAnnouncement(
    frame: CaptureFrame,
    strings: SpeechStrings,
): LocalAnnouncement {
    val amountMinor = frame.amountMinor ?: return LocalAnnouncement(text = null, cue = false)
    if (amountMinor <= 0) return LocalAnnouncement(text = null, cue = false)
    val notice = PaymentNotice(
        provider = frame.app,
        amountMinor = amountMinor,
        rawAmount = "",
    )
    return LocalAnnouncement(
        spokenAmount(notice, strings.paymentReceived),
        cue = false,
        amountMinor = amountMinor,
    )
}
