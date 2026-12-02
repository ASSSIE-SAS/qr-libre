package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.data.jsonString

/**
 * The single provisioning write the ESP32-C3 display accepts.
 *
 * Compact JSON with the keys in this fixed order: `v`, `secret`, `svc`,
 * `key`. `v` is the numeric protocol revision. [secretBase64Url] is the
 * pairing secret from which the display derives the AES-128-GCM frame key with
 * HKDF-SHA256, [captureServiceUuid] is the service it subscribes to afterwards,
 * and [key] is the owner's Bre-B key. [qr] is the full Bre-B payload the 2,8"
 * display renders; it is optional and additive in revision 2. Revision 2 means
 * the capture frames are AES-GCM and carry no notification text; revision 1
 * (HMAC, plaintext) is no longer produced or accepted.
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
    qr: String? = null,
): String =
    "{" +
        "\"v\":2," +
        "\"secret\":${jsonString(secretBase64Url)}," +
        "\"svc\":${jsonString(captureServiceUuid)}" +
        (if (key == null) "" else ",\"key\":${jsonString(key)}") +
        (if (qr == null) "" else ",\"qr\":${jsonString(qr)}") +
        "}"
