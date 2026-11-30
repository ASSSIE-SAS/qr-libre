package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.data.jsonString

/**
 * The single provisioning write the ESP32-C3 display accepts.
 *
 * Compact JSON with the keys in this fixed order: `v`, `secret`, `svc`,
 * `key`. `v` is the numeric protocol revision. [secretBase64Url] is the HMAC
 * key the display uses to verify capture frames, [captureServiceUuid] is the
 * service it subscribes to afterwards, and [key] is the owner's Bre-B key.
 *
 * An absent key is omitted, never written as `null`: a display with no key
 * keeps its idle screen. Strings use the same escaping as the capture frame
 * and the export document, so the three wire formats cannot drift. The
 * payload contains no raw line break.
 */
fun encodeDisplayPairing(
    secretBase64Url: String,
    captureServiceUuid: String,
    key: String?,
): String =
    "{" +
        "\"v\":1," +
        "\"secret\":${jsonString(secretBase64Url)}," +
        "\"svc\":${jsonString(captureServiceUuid)}" +
        (if (key == null) "" else ",\"key\":${jsonString(key)}") +
        "}"
