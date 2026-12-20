package co.asssie.qrlibre.attest

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import co.asssie.qrlibre.data.network.AttestChallengeResult
import co.asssie.qrlibre.data.network.AttestRegisterResult
import co.asssie.qrlibre.data.network.BackendClient
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64 as JavaBase64

/** Signs one sensitive request with the device's attested key. */
internal fun interface RequestSigner {
    /** Returns the attestation headers, or null when no key is available. */
    fun sign(
        method: String,
        pathAndQuery: String,
        body: String,
    ): Map<String, String>?
}

/**
 * Exact string the backend signs: method, path+query, Unix timestamp (seconds)
 * and the SHA-256 hex digest of the request body, separated by `\n`.
 */
internal fun canonicalAttestationMessage(
    method: String,
    pathAndQuery: String,
    timestampSeconds: Long,
    body: String,
): String {
    val digest =
        MessageDigest
            .getInstance("SHA-256")
            .digest(body.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    return "${method.uppercase()}\n$pathAndQuery\n$timestampSeconds\n$digest"
}

/**
 * Replay-resistant canonical message: the timestamp line is followed by the
 * per-request nonce, which the backend records and refuses to see twice.
 */
internal fun canonicalAttestationMessageV2(
    method: String,
    pathAndQuery: String,
    timestampSeconds: Long,
    nonce: String,
    body: String,
): String {
    val digest =
        MessageDigest
            .getInstance("SHA-256")
            .digest(body.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    return "${method.uppercase()}\n$pathAndQuery\n$timestampSeconds\n$nonce\n$digest"
}

/** Fresh 128-bit nonce, base64url without padding for a compact header. */
internal fun newAttestNonce(random: SecureRandom = SecureRandom()): String {
    val bytes = ByteArray(16)
    random.nextBytes(bytes)
    return JavaBase64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

internal data class AttestRequest(
    val method: String,
    val pathAndQuery: String,
    val timestampSeconds: Long,
    val nonce: String,
    val body: String,
)

/**
 * Builds both the legacy signature and the nonce-bound v2 signature so the app
 * can talk to old and new backends during the rollout. [sign] returns raw
 * ECDSA bytes for one canonical message.
 */
internal fun attestHeaders(
    request: AttestRequest,
    sign: (String) -> ByteArray,
): Map<String, String> {
    val legacy =
        canonicalAttestationMessage(
            request.method,
            request.pathAndQuery,
            request.timestampSeconds,
            request.body,
        )
    val v2 =
        canonicalAttestationMessageV2(
            request.method,
            request.pathAndQuery,
            request.timestampSeconds,
            request.nonce,
            request.body,
        )
    val encoder = JavaBase64.getEncoder()
    return mapOf(
        "X-Attest-Timestamp" to request.timestampSeconds.toString(),
        "X-Attest-Signature" to encoder.encodeToString(sign(legacy)),
        "X-Attest-Nonce" to request.nonce,
        "X-Attest-Signature-V2" to encoder.encodeToString(sign(v2)),
    )
}

/**
 * Android Keystore key and attestation state for one paired device (#248).
 *
 * The key is generated with the backend challenge so its certificate chain
 * carries the app package and signing certificate digest. The backend stores
 * the public key and verifies ECDSA signatures on the sensitive routes.
 */
internal class DeviceAttestation(
    context: Context,
) : RequestSigner {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isRegistered(deviceId: String): Boolean = prefs.getString(KEY_DEVICE_ID, null) == deviceId && hasKey()

    fun markRegistered(deviceId: String) {
        prefs.edit().putString(KEY_DEVICE_ID, deviceId).apply()
    }

    /** Forgets the key and registration flag, e.g. when the phone is unlinked. */
    fun reset() {
        prefs.edit().clear().apply()
        deleteKey()
    }

    /**
     * Generates a fresh EC P-256 key with [challenge] as the attestation
     * challenge and returns the certificate chain DER base64 (leaf first).
     * Returns null when the device cannot generate or attest a key.
     */
    fun generateKeyChain(challenge: String): List<String>? =
        runCatching {
            val nonce =
                Base64.decode(
                    challenge,
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
                )
            if (nonce.isEmpty()) return@runCatching null
            deleteKey()
            val spec =
                KeyGenParameterSpec
                    .Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setAttestationChallenge(nonce)
                    .build()
            val generator =
                KeyPairGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_EC,
                    ANDROID_KEYSTORE,
                )
            generator.initialize(spec)
            generator.generateKeyPair()
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val chain = keyStore.getCertificateChain(KEY_ALIAS) ?: return@runCatching null
            if (chain.isEmpty()) return@runCatching null
            chain.map { Base64.encodeToString(it.encoded, Base64.NO_WRAP) }
        }.getOrNull()

    override fun sign(
        method: String,
        pathAndQuery: String,
        body: String,
    ): Map<String, String>? {
        if (!hasKey()) return null
        return runCatching {
            val timestamp = System.currentTimeMillis() / 1000
            val nonce = newAttestNonce()
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val entry =
                keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
                    ?: return@runCatching null
            val request = AttestRequest(method, pathAndQuery, timestamp, nonce, body)
            attestHeaders(request) { message ->
                val signer = Signature.getInstance("SHA256withECDSA")
                signer.initSign(entry.privateKey)
                signer.update(message.toByteArray(Charsets.UTF_8))
                signer.sign()
            }
        }.getOrNull()
    }

    private fun hasKey(): Boolean =
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            keyStore.containsAlias(KEY_ALIAS)
        }.getOrDefault(false)

    private fun deleteKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    internal companion object {
        private const val PREFS = "device_attestation"
        private const val KEY_DEVICE_ID = "attested_device_id"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "qr-libre-attestation"
    }
}

/**
 * Enrolls the device if it is not attested yet. Safe to call on every launch
 * and after pairing; network or backend failures leave the app working and
 * are retried later. Returns true only when the backend accepted the chain.
 */
internal fun ensureDeviceAttestation(
    context: Context,
    client: BackendClient,
    deviceId: String,
    token: String,
): Boolean {
    val attestation = DeviceAttestation(context)
    if (attestation.isRegistered(deviceId)) return true
    repeat(2) {
        val challenge =
            when (val result = client.attestChallenge()) {
                is AttestChallengeResult.Success -> result.challenge
                else -> return false
            }
        val certificates = attestation.generateKeyChain(challenge) ?: return false
        when (client.registerAttestation(token, challenge, certificates)) {
            AttestRegisterResult.Registered -> {
                attestation.markRegistered(deviceId)
                return true
            }
            // An expired or already used challenge gets one fresh attempt.
            AttestRegisterResult.InvalidChallenge -> Unit
            else -> return false
        }
    }
    return false
}
