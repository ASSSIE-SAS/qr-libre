package co.asssie.qrlibre.data.network
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.attest.RequestSigner
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal read-only HTTPS client. It never logs the token or the code, follows
 * no redirects, and sends the code in the body instead of the URL.
 */
@Suppress("TooManyFunctions")
internal open class BackendClient(
    private val baseUrl: String = BACKEND_BASE_URL,
    private val signer: RequestSigner? = null,
) {
    fun pair(
        code: String,
        deviceLabel: String,
    ): PairResult {
        val normalized = normalizePairingCode(code)
        if (normalized.length != PAIRING_CODE_LENGTH) return PairResult.InvalidCode
        val body =
            JSONObject()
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

    fun verifyPairingCode(
        email: String,
        code: String,
        deviceLabel: String,
    ): PairResult {
        val normalizedEmail = email.trim().lowercase()
        val normalizedCode = code.trim()
        if (!isValidEmail(normalizedEmail) ||
            normalizedCode.length != 6 ||
            !normalizedCode.all { it in '0'..'9' }
        ) {
            return PairResult.InvalidCode
        }
        val body =
            JSONObject()
                .put("email", normalizedEmail)
                .put("code", normalizedCode)
                .put("device_label", deviceLabel.take(80))
                .toString()
        val response = request("POST", "/v1/pair/verify", body = body)
        return pairResponse(response)
    }

    /** Starts passwordless account registration or login with a personal email. */
    open fun requestAccountCode(email: String): RequestCodeResult {
        val normalized = email.trim().lowercase()
        if (!isValidEmail(normalized)) return RequestCodeResult.InvalidEmail
        val body = JSONObject().put("email", normalized).toString()
        val response = request("POST", "/v1/account/start", body = body)
        return requestCodeResult(response)
    }

    /** Exchanges the six-digit account code for a `qru_` session token. */
    open fun verifyAccountCode(
        email: String,
        code: String,
    ): AccountVerifyResult {
        val normalizedEmail = email.trim().lowercase()
        val normalizedCode = code.trim()
        if (!isValidEmail(normalizedEmail) || !isSixDigitCode(normalizedCode)) {
            return AccountVerifyResult.InvalidCode
        }
        val body =
            JSONObject()
                .put("email", normalizedEmail)
                .put("code", normalizedCode)
                .toString()
        val response = request("POST", "/v1/account/verify", body = body)
        return when (response.code) {
            201 -> parseAccountSession(response.body)
            400, 401, 422 -> AccountVerifyResult.InvalidCode
            HTTP_UPGRADE_REQUIRED -> AccountVerifyResult.UpgradeRequired
            HTTP_TOO_MANY_REQUESTS -> AccountVerifyResult.RateLimited(response.retryAfterSeconds())
            else -> AccountVerifyResult.Unavailable
        }
    }

    /** Reads the account profile and its linked validation merchant, if any. */
    fun accountMe(token: String): AccountProfileResult {
        val response = request("GET", "/v1/account/me", token = token)
        return accountProfileResponse(response)
    }

    /** Updates the account display name on the server. */
    fun updateAccountName(
        token: String,
        displayName: String,
    ): AccountProfileResult {
        val body = JSONObject().put("display_name", displayName.trim().take(80)).toString()
        val response = request("PUT", "/v1/account/me", token = token, body = body)
        return accountProfileResponse(response)
    }

    /** Revokes the current account session token on the server. */
    fun logoutAccount(token: String): Boolean {
        if (token.isBlank()) return false
        val response = request("POST", "/v1/account/logout", token = token)
        return response.code == 204 || response.code == 401
    }

    /** Unlinks the business merchant from the account. */
    fun unlinkMerchant(accountToken: String): AccountActionResult {
        if (accountToken.isBlank()) return AccountActionResult.Unavailable
        val response = request("DELETE", "/v1/account/merchant", token = accountToken)
        return when (response.code) {
            204 -> AccountActionResult.Done
            401 -> AccountActionResult.Unauthorized
            else -> AccountActionResult.Unavailable
        }
    }

    /** Sends a validation code to the business email of an authenticated account. */
    fun requestMerchantCode(
        accountToken: String,
        email: String,
    ): RequestCodeResult {
        val normalized = email.trim().lowercase()
        if (accountToken.isBlank() || !isValidEmail(normalized)) {
            return if (accountToken.isBlank()) {
                RequestCodeResult.Unavailable
            } else {
                RequestCodeResult.InvalidEmail
            }
        }
        val body = JSONObject().put("email", normalized).toString()
        val response =
            request(
                "POST",
                "/v1/account/merchants/start",
                token = accountToken,
                body = body,
            )
        return requestCodeResult(response)
    }

    /** Verifies the business email code and links the merchant to the account. */
    fun verifyMerchantCode(
        accountToken: String,
        email: String,
        code: String,
        deviceLabel: String,
    ): PairResult {
        val normalizedEmail = email.trim().lowercase()
        val normalizedCode = code.trim()
        if (accountToken.isBlank() ||
            !isValidEmail(normalizedEmail) ||
            !isSixDigitCode(normalizedCode)
        ) {
            return PairResult.InvalidCode
        }
        val body =
            JSONObject()
                .put("email", normalizedEmail)
                .put("code", normalizedCode)
                .put("device_label", deviceLabel.take(80))
                .toString()
        val response =
            request(
                "POST",
                "/v1/account/merchants/verify",
                token = accountToken,
                body = body,
            )
        return pairResponse(response)
    }

    private fun requestCodeResult(response: Response): RequestCodeResult =
        when (response.code) {
            202 -> RequestCodeResult.Sent
            409 -> RequestCodeResult.Conflict
            503 -> RequestCodeResult.Disabled
            HTTP_UPGRADE_REQUIRED -> RequestCodeResult.UpgradeRequired
            HTTP_TOO_MANY_REQUESTS -> RequestCodeResult.RateLimited(response.retryAfterSeconds())
            else -> RequestCodeResult.Unavailable
        }

    private fun accountProfileResponse(response: Response): AccountProfileResult =
        when (response.code) {
            200 -> parseAccountProfile(response.body)
            401 -> AccountProfileResult.Unauthorized
            409 -> AccountProfileResult.Conflict
            HTTP_UPGRADE_REQUIRED -> AccountProfileResult.UpgradeRequired
            else -> AccountProfileResult.Unavailable
        }

    private fun parseAccountSession(body: String): AccountVerifyResult =
        try {
            val json = JSONObject(body)
            val accountId = json.string("account_id")
            val email = json.string("email")
            val token = json.string("token")
            val displayName = json.string("display_name").trim().takeIf { it.isNotEmpty() }
            if (accountId.isBlank() || email.isBlank() || token.isBlank()) {
                AccountVerifyResult.Unavailable
            } else {
                AccountVerifyResult.Success(
                    AccountSession(accountId, email, token, displayName),
                )
            }
        } catch (_: JSONException) {
            AccountVerifyResult.Unavailable
        }

    private fun parseAccountProfile(body: String): AccountProfileResult =
        try {
            val json = JSONObject(body)
            val accountId = json.string("account_id")
            val email = json.string("email")
            if (accountId.isBlank() || email.isBlank()) {
                AccountProfileResult.Unavailable
            } else {
                AccountProfileResult.Success(
                    AccountProfile(
                        accountId = accountId,
                        email = email,
                        displayName =
                            json.string("display_name").trim().takeIf { it.isNotEmpty() },
                        merchant = parseAccountMerchant(json),
                    ),
                )
            }
        } catch (_: JSONException) {
            AccountProfileResult.Unavailable
        }

    private fun parseAccountMerchant(json: JSONObject): AccountMerchant? {
        if (json.isNull("merchant")) return null
        val item = json.optJSONObject("merchant")
        val id = item?.string("id").orEmpty()
        val email = item?.string("email").orEmpty()
        return if (id.isBlank() || email.isBlank()) null else AccountMerchant(id, email)
    }

    private fun isSixDigitCode(value: String): Boolean = value.length == 6 && value.all { it in '0'..'9' }

    private fun pairResponse(response: Response): PairResult =
        when (response.code) {
            201 -> parseDevice(response.body)
            400, 401, 422 -> PairResult.InvalidCode
            409 -> PairResult.Conflict
            HTTP_UPGRADE_REQUIRED -> PairResult.UpgradeRequired
            HTTP_TOO_MANY_REQUESTS -> PairResult.RateLimited(response.retryAfterSeconds())
            else -> PairResult.Unavailable
        }

    private fun parseDevice(body: String): PairResult =
        try {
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

    fun observations(
        token: String,
        since: Long,
        limit: Int = 100,
    ): ObservationsResult {
        val path = "/v1/observations?since=${since.coerceAtLeast(0)}&limit=${limit.coerceIn(1, 500)}"
        val response = request("GET", path, token = token)
        if (response.code == 401) return ObservationsResult.Unauthorized
        if (response.code == HTTP_UPGRADE_REQUIRED) return ObservationsResult.UpgradeRequired
        if (response.code != 200) return ObservationsResult.Unavailable
        return try {
            val array = JSONArray(response.body)
            val observations =
                buildList {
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
        val response = request("POST", "/v1/attest/challenge", signed = false)
        return when (response.code) {
            200 ->
                try {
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
        val body =
            JSONObject()
                .put("challenge", challenge)
                .put("certificates", array)
                .toString()
        val response =
            request(
                "POST",
                "/v1/attest/register",
                token = token,
                body = body,
                signed = false,
            )
        return when (response.code) {
            204 -> AttestRegisterResult.Registered
            400 -> AttestRegisterResult.InvalidChallenge
            401 -> AttestRegisterResult.Unauthorized
            403 -> AttestRegisterResult.Rejected
            HTTP_UPGRADE_REQUIRED -> AttestRegisterResult.UpgradeRequired
            else -> AttestRegisterResult.Unavailable
        }
    }

    // / The public release policy: minimum, latest, update URL and message.
    // / A failed request returns null so an offline app simply keeps working.
    fun appVersion(edition: UpdateEdition = currentUpdateEdition()): AppVersionInfo? {
        val response = request("GET", "/v1/app/version?edition=${edition.wire}")
        if (response.code != 200) return null
        return parseAppVersion(response.body, edition)
    }

    // / The merchant's own forwarding address, shown in the app. It is a
    // / credential, so it is only requested with a paired token.
    fun ingestAddress(token: String): String? {
        val response = request("GET", "/v1/me/ingest", token = token)
        if (response.code != 200) return null
        return try {
            JSONObject(response.body).optString("address").takeIf { it.isNotBlank() }
        } catch (_: JSONException) {
            null
        }
    }

    fun revoke(
        token: String,
        deviceId: String,
    ): RevokeResult {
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
    fun recordConsent(
        token: String,
        version: Int,
    ): ConsentResult {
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
    fun confirmMerchantRevoke(
        token: String,
        code: String,
    ): SelfRevokeConfirmResult {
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
            val devices =
                buildList {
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
    fun revokeMyDevice(
        token: String,
        deviceId: String,
    ): RevokeResult {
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
    fun registerPush(
        token: String,
        pushToken: String,
    ): Boolean {
        val body = pushTokenBody(pushToken) ?: return false
        return request("PUT", "/v1/me/push", token = token, body = body).code == 204
    }

    /** Sends a crash report (#16); the HTTP status, or -1 without network. */
    fun reportCrash(
        token: String,
        body: String,
    ): Int = request("POST", "/v1/crashes", token = token, body = body).code

    /** Reports the phone settings that can stop announcing (#16). */
    fun reportAppState(
        token: String,
        body: String,
    ): Boolean = request("PUT", "/v1/me/app-state", token = token, body = body).code == 204

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        body: String? = null,
        signed: Boolean = true,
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
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            Response(code, text, connection.getHeaderField("Retry-After"))
        } catch (_: IOException) {
            Response(-1, "")
        } catch (_: IllegalArgumentException) {
            Response(-1, "")
        } finally {
            connection?.disconnect()
        }
    }

    /** Entry point of the API files that keep their routes out of this class. */
    internal fun send(
        method: String,
        path: String,
        token: String,
        body: String? = null,
    ): Response = request(method, path, token = token, body = body)

    /** Raw signed POST used by premium extensions through the public extension host. */
    internal fun signedPostRaw(
        token: String,
        path: String,
        body: String,
    ): Pair<Int, String>? {
        if (!path.startsWith("/v1/")) return null
        val response = request("POST", path, token = token, body = body, signed = true)
        return response.code to response.body
    }
}
