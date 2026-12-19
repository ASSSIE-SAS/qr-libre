package co.asssie.qrlibre.data.preferences

import java.util.Base64
import java.util.UUID

/** What this phone does in a capture/speaker pair. */
enum class DeviceRole {
    CAPTURE,
    SPEAKER,
}

/**
 * The other phone in the pair, as carried by the pairing QR.
 *
 * [secretBase64Url] is the HMAC key, base64url without padding. It is kept
 * encoded everywhere outside the crypto code and must never be logged.
 */
data class PairedPeer(
    val name: String,
    val secretBase64Url: String,
    val serviceUuid: String,
    /** Public BLE address recorded on the first connection, when available. */
    val address: String? = null,
)

internal fun encodeSecret(secret: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(secret)

internal fun decodeSecret(text: String): ByteArray? =
    try {
        Base64.getUrlDecoder().decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }

internal fun decodesToSecret(text: String): Boolean = decodeSecret(text)?.size == 16

internal fun isUuid(text: String): Boolean =
    try {
        UUID.fromString(text)
        true
    } catch (_: IllegalArgumentException) {
        false
    }
