package co.asssie.qrlibre

import co.asssie.qrlibre.domain.SpeechStrings
import co.asssie.qrlibre.speaker.SpeakerNotificationStrings

/**
 * The wording of the three shipped languages, kept in one place so the pure
 * functions can be exercised without an Android resource lookup.
 *
 * [co.asssie.qrlibre.res.ResourceStringsTest] checks these values against
 * `res/values*` so the fixtures cannot drift from what the app really ships.
 */
object TestStrings {

    val spanishSpeech = SpeechStrings(
        noticeFrom = "Aviso de %1\$s.",
        notice = "Aviso.",
        paymentReceived = "Aviso de pago, %1\$d pesos",
        paymentValidated = "Aviso por validación, %1\$d pesos",
        currency = "pesos",
    )

    val englishSpeech = SpeechStrings(
        noticeFrom = "Notice from %1\$s.",
        notice = "Notice.",
        paymentReceived = "Payment notice, %1\$d pesos",
        paymentValidated = "Validation notice, %1\$d pesos",
        currency = "pesos",
    )

    val chineseSpeech = SpeechStrings(
        noticeFrom = "来自 %1\$s 的通知。",
        notice = "通知。",
        paymentReceived = "付款通知，%1\$d 比索",
        paymentValidated = "验证通知，%1\$d 比索",
        currency = "比索",
    )

    val spanishNotification = SpeakerNotificationStrings(
        title = "QR Libre está escuchando",
        connected = "Conectado a %1\$s",
        searching = "Buscando el teléfono que captura…",
        announcingLocal = "Anunciando avisos en este teléfono",
        forwarding = "Enviando al teléfono que suena",
    )

    val englishNotification = SpeakerNotificationStrings(
        title = "QR Libre is listening",
        connected = "Connected to %1\$s",
        searching = "Looking for the capture phone…",
        announcingLocal = "Announcing notices on this phone",
        forwarding = "Sending to the phone that announces",
    )

    val chineseNotification = SpeakerNotificationStrings(
        title = "QR Libre 正在监听",
        connected = "已连接到 %1\$s",
        searching = "正在查找负责捕获的手机…",
        announcingLocal = "正在这部手机播报通知",
        forwarding = "正在发送到负责播报的手机",
    )
}
