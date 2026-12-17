package co.asssie.qrlibre.pairing

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The wire format of the capture -> speaker/display link.
 *
 * `v1:` frames were plaintext JSON plus an HMAC. They exposed the whole
 * notification (including title and body) to any BLE central that subscribed,
 * and a captured frame could be replayed. `v2:` replaces them with an
 * AES-128-GCM envelope:
 *
 * `v2:` + base64url(nonce[12] || ciphertext || tag[16])
 *
 * The key is derived from the 16-byte pairing secret with HKDF-SHA256. The
 * nonce is fresh for every frame. GCM authenticates the ciphertext, so a
 * modified byte, a wrong key or a truncated tag all fail closed. The receiver
 * additionally persists the last accepted counter and rejects anything that is
 * not strictly greater, which blocks replayed frames even when the attacker
 * captured a valid one.
 */
internal const val FRAME_PREFIX = "v2:"

/** Prefix of a sealed config update pushed to the paired speaker. */
internal const val CONFIG_PREFIX = "cfg1:"

/** Prefix of the speaker's sealed request for the capture phone's history. */
internal const val SYNC_PREFIX = "sync1:"

private const val NONCE_BYTES = 12
private const val TAG_BITS = 128
private const val KEY_BYTES = 16
private const val HKDF_SALT = "qrlibre-frame-v2"
private const val HKDF_INFO = "aes-128-gcm"
private const val ALGORITHM = "AES/GCM/NoPadding"

private val NONCE = SecureRandom()

/** Seals [frame] for the paired device. Throws only on an unusable secret/key. */
fun sealFrame(frame: CaptureFrame, secret: ByteArray): String =
    sealText(encodeCaptureFrame(frame), secret, FRAME_PREFIX)

/**
 * Opens a `v2:` frame, or returns null for anything that is not a valid,
 * authenticated frame for [secret]. Never throws.
 */
fun openFrame(frame: String, secret: ByteArray): CaptureFrame? =
    openText(frame, secret, FRAME_PREFIX)?.let(::decodeCaptureFrame)

/** Seals the parent phone's theme/day schedule for its paired speaker. */
fun sealConfig(config: CaptureConfig, secret: ByteArray): String =
    sealText(encodeCaptureConfig(config), secret, CONFIG_PREFIX)

/** Seals the speaker's request to receive the capture phone's recent credits. */
fun sealSyncRequest(secret: ByteArray): String =
    sealText("{\"sync\":1}", secret, SYNC_PREFIX)

/** True only for an authentic sync request sealed with the pairing secret. */
fun isSyncRequest(raw: String, secret: ByteArray): Boolean =
    openText(raw, secret, SYNC_PREFIX) != null

/** Opens a sealed config update, or null when it is not authentic or valid. */
fun openConfig(raw: String, secret: ByteArray): CaptureConfig? =
    openText(raw, secret, CONFIG_PREFIX)?.let(::decodeCaptureConfig)

private fun sealText(text: String, secret: ByteArray, prefix: String): String {
    require(secret.isNotEmpty()) { "empty pairing secret" }
    val nonce = ByteArray(NONCE_BYTES).also(NONCE::nextBytes)
    val cipher = Cipher.getInstance(ALGORITHM)
    cipher.init(
        Cipher.ENCRYPT_MODE,
        SecretKeySpec(deriveFrameKey(secret), "AES"),
        GCMParameterSpec(TAG_BITS, nonce),
    )
    val sealed = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    return prefix + frameBase64Url(nonce + sealed)
}

private fun openText(raw: String, secret: ByteArray, prefix: String): String? {
    if (secret.isEmpty() || !raw.startsWith(prefix)) return null
    val bytes = decodeBase64Url(raw.removePrefix(prefix)) ?: return null
    if (bytes.size <= NONCE_BYTES + TAG_BITS / 8) return null

    val nonce = bytes.copyOfRange(0, NONCE_BYTES)
    val ciphertext = bytes.copyOfRange(NONCE_BYTES, bytes.size)
    return try {
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(deriveFrameKey(secret), "AES"),
            GCMParameterSpec(TAG_BITS, nonce),
        )
        val plaintext = cipher.doFinal(ciphertext)
        String(plaintext, Charsets.UTF_8)
    } catch (_: Exception) {
        // Wrong key, modified ciphertext, bad tag: all null.
        null
    }
}

/** Derives the frame key from the pairing secret. Deterministic for a secret. */
internal fun deriveFrameKey(secret: ByteArray): ByteArray =
    hkdfSha256(
        ikm = secret,
        salt = HKDF_SALT.toByteArray(Charsets.UTF_8),
        info = HKDF_INFO.toByteArray(Charsets.UTF_8),
        length = KEY_BYTES,
    )

/**
 * RFC 5869 HKDF with SHA-256. Kept small and pure so it is covered by a known
 * answer test and does not depend on an Android-only provider.
 */
internal fun hkdfSha256(
    ikm: ByteArray,
    salt: ByteArray,
    info: ByteArray,
    length: Int,
): ByteArray {
    require(length > 0) { "length must be positive" }

    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
    val prk = mac.doFinal(ikm)

    mac.init(SecretKeySpec(prk, "HmacSHA256"))
    val output = ByteArray(length)
    var previous = ByteArray(0)
    var offset = 0
    var block = 1
    while (offset < length) {
        mac.reset()
        mac.update(previous)
        mac.update(info)
        mac.update(block.toByte())
        previous = mac.doFinal()
        val take = minOf(previous.size, length - offset)
        System.arraycopy(previous, 0, output, offset, take)
        offset += take
        block++
    }
    return output
}

private fun frameBase64Url(bytes: ByteArray): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

private fun decodeBase64Url(text: String): ByteArray? =
    try {
        Base64.getUrlDecoder().decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }
