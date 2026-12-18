package co.asssie.qrlibre.data.network
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.attest.RequestSigner
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The only network host the app talks to. It is fixed at build time on purpose:
 * release builds always use https://api.asssie.co; debug builds may override it
 * with -Pqrlibre.apiBaseUrl for staging tests. It is never settable at runtime:
 * a user-supplied URL would turn a stolen device token into an exfiltration path.
 */
internal val BACKEND_BASE_URL = BuildConfig.API_BASE_URL
internal const val PAIRING_CODE_LENGTH = 10

internal data class PairedDevice(
    val deviceId: String,
    val merchantId: String,
    val token: String,
)

/** One observation read from the backend. No notification text is ever sent. */
internal data class EmailObservation(
    val seq: Long,
    val provider: String,
    val amountMinor: Long,
    val currency: String,
    val occurredAt: String?,
    val status: ObservationStatus,
    val direction: String = "credit",
    val accountLast4: String? = null,
    val counterparty: String? = null,
    val source: String? = null,
)

/** The payment fields returned when a Nequi receipt is verified. */
internal data class ReceiptPayment(
    val tranId: String,
    val amountMinor: Long,
    val currency: String,
    val occurredAt: String,
    val duplicateSource: String? = null,
)

internal sealed interface ReceiptVerifyResult {
    data class Valid(val payment: ReceiptPayment) : ReceiptVerifyResult
    data class Duplicate(val payment: ReceiptPayment) : ReceiptVerifyResult
    object Invalid : ReceiptVerifyResult
    object Unauthorized : ReceiptVerifyResult
    object UpgradeRequired : ReceiptVerifyResult
    object Unavailable : ReceiptVerifyResult
}

internal sealed interface ReceiptRegisterResult {
    data class Created(val observation: EmailObservation) : ReceiptRegisterResult
    data class Duplicate(val observation: EmailObservation) : ReceiptRegisterResult
    object Invalid : ReceiptRegisterResult
    object Unauthorized : ReceiptRegisterResult
    object UpgradeRequired : ReceiptRegisterResult
    object Unavailable : ReceiptRegisterResult
}

/** Result of asking the backend for an Android Key Attestation challenge. */
internal sealed interface AttestChallengeResult {
    data class Success(val challenge: String) : AttestChallengeResult
    object UpgradeRequired : AttestChallengeResult
    object Unavailable : AttestChallengeResult
}

/** Result of registering the device's attested key chain. */
internal sealed interface AttestRegisterResult {
    object Registered : AttestRegisterResult
    object InvalidChallenge : AttestRegisterResult
    object Unauthorized : AttestRegisterResult
    object Rejected : AttestRegisterResult
    object UpgradeRequired : AttestRegisterResult
    object Unavailable : AttestRegisterResult
}

/**
 * What the backend says about one observation. Only [VERIFIED] may be spoken
 * or counted as money; anything else waits for the owner to check it by hand.
 * [STALE] is an email that reached the backend long after the payment: it is
 * shown as late and is never treated as verified.
 */
internal enum class ObservationStatus(val wire: String) {
    VERIFIED("verified"),
    UNVERIFIED("unverified"),
    STALE("stale"),
    ;

    companion object {
        /** An unknown, blank or missing status is never trusted as verified. */
        fun parse(raw: String?): ObservationStatus = when (raw) {
            VERIFIED.wire -> VERIFIED
            STALE.wire -> STALE
            else -> UNVERIFIED
        }
    }
}

/** Optional message the version service asks every installed app to show. */
internal data class AppNotice(val id: String, val text: String)

/** What the backend says about the current release. */
internal data class AppVersionInfo(
    val minimum: String,
    val latest: String,
    val updateUrl: String,
    val message: String,
    val notice: AppNotice? = null,
)

/*
 * Two server answers are not network failures and must never be retried
 * silently:
 * - `UpgradeRequired` (HTTP 426): this build is below the minimum version the
 *   backend accepts. Every route except the version check answers it.
 * - `RateLimited` (HTTP 429): too many requests. `retryAfterSeconds`
 *   is the server's `Retry-After` when it sent a number of seconds.
 */

internal sealed interface PairResult {
    data class Success(val device: PairedDevice) : PairResult
    object InvalidCode : PairResult
    object UpgradeRequired : PairResult
    data class RateLimited(val retryAfterSeconds: Long?) : PairResult
    object Unavailable : PairResult
}

internal sealed interface RequestCodeResult {
    object Sent : RequestCodeResult
    object InvalidEmail : RequestCodeResult
    object Disabled : RequestCodeResult
    object UpgradeRequired : RequestCodeResult
    data class RateLimited(val retryAfterSeconds: Long?) : RequestCodeResult
    object Unavailable : RequestCodeResult
}

internal sealed interface ObservationsResult {
    data class Success(val observations: List<EmailObservation>) : ObservationsResult
    object Unauthorized : ObservationsResult
    object UpgradeRequired : ObservationsResult
    data class RateLimited(val retryAfterSeconds: Long?) : ObservationsResult
    object Unavailable : ObservationsResult
}

internal sealed interface RevokeResult {
    object Revoked : RevokeResult
    object Unauthorized : RevokeResult

    /** HTTP 426: this build is below the minimum version the server accepts. */
    object UpgradeRequired : RevokeResult
    object Unavailable : RevokeResult
}

/**
 * First step of withdrawing the merchant's authorization. The backend no
 * longer revokes on this call: it emails a six-digit code that
 * [BackendClient.confirmMerchantRevoke] must send back.
 */
internal sealed interface SelfRevokeStartResult {
    /** The code went to the merchant's registered email. */
    object CodeSent : SelfRevokeStartResult

    /** An older backend that still revoked on the first call. */
    object Revoked : SelfRevokeStartResult

    /** HTTP 409: the merchant has no email to confirm against. */
    object NoEmail : SelfRevokeStartResult
    object Unauthorized : SelfRevokeStartResult
    object UpgradeRequired : SelfRevokeStartResult
    object Unavailable : SelfRevokeStartResult
}

/** Second step: the emailed code either revokes the merchant or is refused. */
internal sealed interface SelfRevokeConfirmResult {
    object Revoked : SelfRevokeConfirmResult

    /** The code is malformed, wrong or expired: nothing was revoked. */
    object WrongCode : SelfRevokeConfirmResult
    object UpgradeRequired : SelfRevokeConfirmResult
    object Unavailable : SelfRevokeConfirmResult
}

internal data class LinkedDevice(
    val id: String,
    val label: String,
    val createdAt: String?,
    val lastSeenAt: String?,
)

internal sealed interface DevicesResult {
    data class Success(val devices: List<LinkedDevice>) : DevicesResult
    object Unauthorized : DevicesResult
    object UpgradeRequired : DevicesResult
    object Unavailable : DevicesResult
}

internal sealed interface ConsentResult {
    object Recorded : ConsentResult
    object Unauthorized : ConsentResult
    object Unavailable : ConsentResult
}

internal fun isValidEmail(value: String): Boolean {
    val normalized = value.trim()
    if (normalized.isEmpty() || normalized.length > 254) return false
    if (normalized.any(Char::isWhitespace)) return false
    val at = normalized.lastIndexOf('@')
    if (at <= 0 || at == normalized.lastIndex) return false
    val domain = normalized.substring(at + 1)
    return domain.contains('.') && !domain.startsWith('.') && !domain.endsWith('.')
}

internal fun normalizePairingCode(code: String): String = code
    .filter { it in '0'..'9' || it in 'A'..'Z' || it in 'a'..'z' }
    .uppercase()

/**
 * Minimal read-only HTTPS client. It never logs the token or the code, follows
 * no redirects, and sends the code in the body instead of the URL.
 */
internal class BackendClient(
    private val baseUrl: String = BACKEND_BASE_URL,
    private val signer: RequestSigner? = null,
) {
    fun pair(code: String, deviceLabel: String): PairResult {
        val normalized = normalizePairingCode(code)
        if (normalized.length != PAIRING_CODE_LENGTH) return PairResult.InvalidCode
        val body = JSONObject()
            .put("code", normalized)
            .put("device_label", deviceLabel.take(80))
            .toString()
        val response = request("POST", "/v1/pair", body = body)
        return pairResponse(response)
    }

    fun requestPairingCode(email: String): RequestCodeResult {
        val normalized = email.trim().lowercase()
        if (!isValidEmail(normalized)) {
            return RequestCodeResult.InvalidEmail
        }
        val body = JSONObject().put("email", normalized).toString()
        val response = request("POST", "/v1/pair/start", body = body)
        return when (response.code) {
            202 -> RequestCodeResult.Sent
            503 -> RequestCodeResult.Disabled
            HTTP_UPGRADE_REQUIRED -> RequestCodeResult.UpgradeRequired
            HTTP_TOO_MANY_REQUESTS -> RequestCodeResult.RateLimited(response.retryAfterSeconds())
            else -> RequestCodeResult.Unavailable
        }
    }

    fun verifyPairingCode(email: String, code: String, deviceLabel: String): PairResult {
        val normalizedEmail = email.trim().lowercase()
        val normalizedCode = code.trim()
        if (!isValidEmail(normalizedEmail) ||
            normalizedCode.length != 6 ||
            !normalizedCode.all { it in '0'..'9' }
        ) {
            return PairResult.InvalidCode
        }
        val body = JSONObject()
            .put("email", normalizedEmail)
            .put("code", normalizedCode)
            .put("device_label", deviceLabel.take(80))
            .toString()
        val response = request("POST", "/v1/pair/verify", body = body)
        return pairResponse(response)
    }

    private fun pairResponse(response: Response): PairResult = when (response.code) {
        201 -> parseDevice(response.body)
        400, 401, 422 -> PairResult.InvalidCode
        HTTP_UPGRADE_REQUIRED -> PairResult.UpgradeRequired
        HTTP_TOO_MANY_REQUESTS -> PairResult.RateLimited(response.retryAfterSeconds())
        else -> PairResult.Unavailable
    }

    private fun parseDevice(body: String): PairResult = try {
        val json = JSONObject(body)
        val deviceId = json.string("device_id")
        val merchantId = json.string("merchant_id")
        val token = json.string("token")
        if (!DEVICE_ID.matches(deviceId) || merchantId.isEmpty() || token.isEmpty()) {
            PairResult.Unavailable
        } else {
            PairResult.Success(PairedDevice(deviceId, merchantId, token))
        }
    } catch (_: JSONException) {
        PairResult.Unavailable
    }

    fun observations(token: String, since: Long, limit: Int = 100): ObservationsResult {
        val path = "/v1/observations?since=${since.coerceAtLeast(0)}&limit=${limit.coerceIn(1, 500)}"
        val response = request("GET", path, token = token)
        if (response.code == 401) return ObservationsResult.Unauthorized
        if (response.code == HTTP_UPGRADE_REQUIRED) return ObservationsResult.UpgradeRequired
        if (response.code == HTTP_TOO_MANY_REQUESTS) {
            return ObservationsResult.RateLimited(response.retryAfterSeconds())
        }
        if (response.code != 200) return ObservationsResult.Unavailable
        return try {
            val array = JSONArray(response.body)
            val observations = buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    val observation = parseObservation(item) ?: continue
                    add(observation)
                }
            }
            ObservationsResult.Success(observations)
        } catch (_: JSONException) {
            ObservationsResult.Unavailable
        }
    }

    fun attestChallenge(): AttestChallengeResult {
        val response = request("POST", "/v1/attest/challenge")
        return when (response.code) {
            200 -> try {
                val challenge = JSONObject(response.body).string("challenge")
                if (challenge.isBlank() || challenge.length > 200) {
                    AttestChallengeResult.Unavailable
                } else {
                    AttestChallengeResult.Success(challenge)
                }
            } catch (_: JSONException) {
                AttestChallengeResult.Unavailable
            }
            HTTP_UPGRADE_REQUIRED -> AttestChallengeResult.UpgradeRequired
            else -> AttestChallengeResult.Unavailable
        }
    }

    fun registerAttestation(
        token: String,
        challenge: String,
        certificates: List<String>,
    ): AttestRegisterResult {
        if (challenge.isBlank() || certificates.isEmpty() || certificates.size > 8) {
            return AttestRegisterResult.Rejected
        }
        val array = JSONArray()
        certificates.forEach { array.put(it) }
        val body = JSONObject()
            .put("challenge", challenge)
            .put("certificates", array)
            .toString()
        val response = request("POST", "/v1/attest/register", token = token, body = body)
        return when (response.code) {
            204 -> AttestRegisterResult.Registered
            400 -> AttestRegisterResult.InvalidChallenge
            401 -> AttestRegisterResult.Unauthorized
            403 -> AttestRegisterResult.Rejected
            HTTP_UPGRADE_REQUIRED -> AttestRegisterResult.UpgradeRequired
            else -> AttestRegisterResult.Unavailable
        }
    }

    fun verifyReceipt(token: String, signature: String): ReceiptVerifyResult {
        val body = receiptRequestBody(signature) ?: return ReceiptVerifyResult.Invalid
        val response = request(
            "POST",
            "/v1/observations/verify-receipt",
            token = token,
            body = body,
            signed = true,
        )
        return when (response.code) {
            200 -> parseVerifyReceipt(response.body)
            401 -> ReceiptVerifyResult.Unauthorized
            HTTP_UPGRADE_REQUIRED -> ReceiptVerifyResult.UpgradeRequired
            400, 422 -> ReceiptVerifyResult.Invalid
            else -> ReceiptVerifyResult.Unavailable
        }
    }

    fun registerReceipt(token: String, signature: String): ReceiptRegisterResult {
        val body = receiptRequestBody(signature) ?: return ReceiptRegisterResult.Invalid
        val response = request(
            "POST",
            "/v1/observations/from-receipt",
            token = token,
            body = body,
            signed = true,
        )
        return when (response.code) {
            201 -> parseRegisteredReceipt(response.body, duplicate = false)
            200 -> parseRegisteredReceipt(response.body, duplicate = true)
            400, 422 -> ReceiptRegisterResult.Invalid
            401 -> ReceiptRegisterResult.Unauthorized
            HTTP_UPGRADE_REQUIRED -> ReceiptRegisterResult.UpgradeRequired
            else -> ReceiptRegisterResult.Unavailable
        }
    }

    private fun parseVerifyReceipt(body: String): ReceiptVerifyResult = try {
        val json = JSONObject(body)
        when (json.string("status")) {
            "valid" -> parseReceiptPayment(json)?.let(ReceiptVerifyResult::Valid)
                ?: ReceiptVerifyResult.Unavailable
            "duplicate" -> parseReceiptPayment(json, includeDuplicateSource = true)
                ?.let(ReceiptVerifyResult::Duplicate)
                ?: ReceiptVerifyResult.Unavailable
            "invalid" -> ReceiptVerifyResult.Invalid
            else -> ReceiptVerifyResult.Unavailable
        }
    } catch (_: JSONException) {
        ReceiptVerifyResult.Unavailable
    }

    private fun parseReceiptPayment(
        json: JSONObject,
        includeDuplicateSource: Boolean = false,
    ): ReceiptPayment? {
        val tranId = json.string("tran_id")
        val amountMinor = json.optLong("amount_minor", 0L)
        val currency = json.string("currency")
        val occurredAt = json.string("occurred_at")
        if (
            tranId.isEmpty() ||
            amountMinor <= 0L ||
            currency != RECEIPT_CURRENCY ||
            occurredAt.isEmpty()
        ) {
            return null
        }
        val duplicateSource = if (includeDuplicateSource && !json.isNull("duplicate_source")) {
            json.optString("duplicate_source").takeIf { it.isNotBlank() }
        } else {
            null
        }
        return ReceiptPayment(
            tranId = tranId,
            amountMinor = amountMinor,
            currency = currency,
            occurredAt = occurredAt,
            duplicateSource = duplicateSource,
        )
    }

    private fun parseRegisteredReceipt(
        body: String,
        duplicate: Boolean,
    ): ReceiptRegisterResult = try {
        val observation = parseObservation(JSONObject(body), requireReceiptFields = true)
            ?: return ReceiptRegisterResult.Unavailable
        if (duplicate) {
            ReceiptRegisterResult.Duplicate(observation)
        } else {
            ReceiptRegisterResult.Created(observation)
        }
    } catch (_: JSONException) {
        ReceiptRegisterResult.Unavailable
    }

    private fun parseObservation(
        item: JSONObject,
        requireReceiptFields: Boolean = false,
    ): EmailObservation? {
        val seq = item.optLong("seq", 0)
        val provider = item.optString("provider")
        if (seq <= 0 || provider.isBlank()) return null
        val amountMinor = item.optLong("amount_minor", 0)
        val currency = item.optString("currency")
        if (requireReceiptFields && (amountMinor <= 0L || currency != RECEIPT_CURRENCY)) {
            return null
        }
        return EmailObservation(
            seq = seq,
            provider = provider,
            amountMinor = amountMinor,
            currency = currency,
            occurredAt = if (item.isNull("occurred_at")) {
                null
            } else {
                item.optString("occurred_at").takeIf { it.isNotBlank() }
            },
            status = ObservationStatus.parse(
                if (item.isNull("status")) null else item.optString("status"),
            ),
            direction = if (item.isNull("direction")) {
                "credit"
            } else {
                item.optString("direction").ifBlank { "credit" }
            },
            accountLast4 = if (item.isNull("account_last4")) {
                null
            } else {
                item.optString("account_last4").takeIf { it.isNotBlank() }
            },
            counterparty = if (item.isNull("counterparty")) {
                null
            } else {
                item.optString("counterparty")
                    .trim()
                    .takeIf { it.isNotBlank() }
                    ?.take(80)
            },
            source = if (item.isNull("source")) {
                null
            } else {
                item.optString("source").takeIf { it.isNotBlank() }
            },
        )
    }

    /// The public release policy: minimum, latest, update URL and message.
    /// A failed request returns null so an offline app simply keeps working.
    fun appVersion(): AppVersionInfo? {
        val response = request("GET", "/v1/app/version")
        if (response.code != 200) return null
        return try {
            val item = JSONObject(response.body)
            val noticeJson = item.optJSONObject("notice")
            val notice = noticeJson?.let { raw ->
                val id = raw.optString("id").trim()
                val text = raw.optString("text").trim()
                if (id.isNotEmpty() && text.isNotEmpty()) AppNotice(id, text) else null
            }
            AppVersionInfo(
                minimum = item.string("minimum_version"),
                latest = item.string("latest_version"),
                updateUrl = item.string("update_url"),
                message = item.string("message"),
                notice = notice,
            )
        } catch (_: JSONException) {
            null
        }
    }

    /// The merchant's own forwarding address, shown in the app. It is a
    /// credential, so it is only requested with a paired token.
    fun ingestAddress(token: String): String? {
        val response = request("GET", "/v1/me/ingest", token = token)
        if (response.code != 200) return null
        return try {
            JSONObject(response.body).optString("address").takeIf { it.isNotBlank() }
        } catch (_: JSONException) {
            null
        }
    }

    fun revoke(token: String, deviceId: String): RevokeResult {
        if (!DEVICE_ID.matches(deviceId)) return RevokeResult.Unavailable
        val response = request("DELETE", "/v1/devices/$deviceId", token = token)
        return when (response.code) {
            204 -> RevokeResult.Revoked
            401 -> RevokeResult.Unauthorized
            426 -> RevokeResult.UpgradeRequired
            else -> RevokeResult.Unavailable
        }
    }

    /** Records the accepted legal version on the backend (Ley 1581). */
    fun recordConsent(token: String, version: Int): ConsentResult {
        if (version <= 0) return ConsentResult.Unavailable
        val body = JSONObject().put("version", version).toString()
        val response = request("PUT", "/v1/me/consent", token = token, body = body)
        return when (response.code) {
            204 -> ConsentResult.Recorded
            401 -> ConsentResult.Unauthorized
            else -> ConsentResult.Unavailable
        }
    }

    /**
     * Asks the backend to revoke the merchant. The backend only emails a
     * six-digit code to the merchant's registered address, so a lost or stolen
     * phone cannot wipe the account; [confirmMerchantRevoke] finishes it.
     */
    fun requestMerchantRevoke(token: String): SelfRevokeStartResult {
        val response = request("POST", "/v1/me/revoke", token = token)
        return when (response.code) {
            202 -> SelfRevokeStartResult.CodeSent
            204 -> SelfRevokeStartResult.Revoked
            401 -> SelfRevokeStartResult.Unauthorized
            409 -> SelfRevokeStartResult.NoEmail
            HTTP_UPGRADE_REQUIRED -> SelfRevokeStartResult.UpgradeRequired
            else -> SelfRevokeStartResult.Unavailable
        }
    }

    /**
     * Sends back the emailed [code]. A 401 here means a wrong or expired code,
     * never that the phone was unlinked, so the caller must keep local data.
     * A 404 means the merchant was already revoked: the outcome is the same.
     */
    fun confirmMerchantRevoke(token: String, code: String): SelfRevokeConfirmResult {
        val normalized = code.trim()
        if (normalized.length != 6 || !normalized.all { it in '0'..'9' }) {
            return SelfRevokeConfirmResult.WrongCode
        }
        val body = JSONObject().put("code", normalized).toString()
        val response = request("POST", "/v1/me/revoke/confirm", token = token, body = body)
        return when (response.code) {
            204, 404 -> SelfRevokeConfirmResult.Revoked
            401 -> SelfRevokeConfirmResult.WrongCode
            HTTP_UPGRADE_REQUIRED -> SelfRevokeConfirmResult.UpgradeRequired
            else -> SelfRevokeConfirmResult.Unavailable
        }
    }

    /** Lists the merchant's active linked devices. */
    fun listDevices(token: String): DevicesResult {
        val response = request("GET", "/v1/me/devices", token = token)
        if (response.code == 401) return DevicesResult.Unauthorized
        if (response.code == HTTP_UPGRADE_REQUIRED) return DevicesResult.UpgradeRequired
        if (response.code != 200) return DevicesResult.Unavailable
        return try {
            val array = JSONArray(response.body)
            val devices = buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    val id = item.string("id")
                    if (!DEVICE_ID.matches(id)) continue
                    add(
                        LinkedDevice(
                            id = id,
                            label = item.string("label"),
                            createdAt = item.string("created_at").takeIf { it.isNotBlank() },
                            lastSeenAt = item.string("last_seen_at").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
            DevicesResult.Success(devices)
        } catch (_: JSONException) {
            DevicesResult.Unavailable
        }
    }

    /** Revokes a sibling device belonging to the merchant. */
    fun revokeMyDevice(token: String, deviceId: String): RevokeResult {
        if (!DEVICE_ID.matches(deviceId)) return RevokeResult.Unavailable
        val response = request("DELETE", "/v1/me/devices/$deviceId", token = token)
        return when (response.code) {
            204 -> RevokeResult.Revoked
            401 -> RevokeResult.Unauthorized
            else -> RevokeResult.Unavailable
        }
    }

    /**
     * Registers this device's FCM token (#65). The backend answers 204; a token
     * FCM no longer knows is dropped there when a push fails.
     */
    fun registerPush(token: String, pushToken: String): Boolean {
        val body = pushTokenBody(pushToken) ?: return false
        return request("PUT", "/v1/me/push", token = token, body = body).code == 204
    }

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        body: String? = null,
        signed: Boolean = false,
    ): Response {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            // The backend can force an update by rejecting old versions.
            connection.setRequestProperty("X-App-Version", BuildConfig.VERSION_NAME)
            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            }
            if (signed) {
                signer?.sign(method, path, body.orEmpty())?.forEach { (name, value) ->
                    connection.setRequestProperty(name, value)
                }
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=utf-8",
                )
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readLimited(MAX_RESPONSE_BYTES) }.orEmpty()
            Response(code, text, connection.getHeaderField("Retry-After"))
        } catch (_: IOException) {
            Response(-1, "")
        } catch (_: IllegalArgumentException) {
            Response(-1, "")
        } finally {
            connection?.disconnect()
        }
    }

    private data class Response(val code: Int, val body: String, val retryAfter: String? = null)

    private fun Response.retryAfterSeconds(): Long? = parseRetryAfterSeconds(retryAfter)

    /** Reads the whole body, or fails like a broken connection past [limit]. */
    private fun InputStream.readLimited(limit: Int): String {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = read(buffer)
            if (read < 0) return String(body.toByteArray(), Charsets.UTF_8)
            if (body.size() + read > limit) throw IOException("response too large")
            body.write(buffer, 0, read)
        }
    }

    private fun JSONObject.string(name: String): String =
        if (isNull(name)) "" else optString(name)

    private companion object {
        val DEVICE_ID = Regex("""[0-9a-fA-F-]{36}""")
        const val HTTP_UPGRADE_REQUIRED = 426
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val RECEIPT_CURRENCY = "COP"

        /** Far above a full page of observations, far below the heap. */
        const val MAX_RESPONSE_BYTES = 1024 * 1024
    }
}

/**
 * Body of the receipt endpoints: the scanned QR string. Null when it is blank,
 * longer than 1024 UTF-8 bytes or carries control characters, so malformed
 * input never reaches the network.
 */
internal fun receiptRequestBody(signature: String): String? {
    val trimmed = signature.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.any(Char::isISOControl)) return null
    if (trimmed.toByteArray(Charsets.UTF_8).size > RECEIPT_SIGNATURE_MAX_BYTES) return null
    return JSONObject().put("detail_signature", trimmed).toString()
}

private const val RECEIPT_SIGNATURE_MAX_BYTES = 1024

/**
 * Body of `PUT /v1/me/push` (#65): the FCM token of this device. Null for an
 * empty or oversized token, which the backend rejects anyway.
 */
internal fun pushTokenBody(token: String): String? {
    val trimmed = token.trim()
    if (trimmed.length !in 16..4096) return null
    if (!trimmed.all { it.isLetterOrDigit() || it in "-_.:" }) return null
    return JSONObject().put("token", trimmed).toString()
}

/**
 * The delay-seconds form of `Retry-After`. The HTTP-date form, a negative or
 * an absurd value yields null, and the caller shows a message without a number.
 */
internal fun parseRetryAfterSeconds(value: String?): Long? =
    value?.trim()?.toLongOrNull()?.takeIf { it in 0..MAX_RETRY_AFTER_SECONDS }

private const val MAX_RETRY_AFTER_SECONDS = 24L * 60 * 60
