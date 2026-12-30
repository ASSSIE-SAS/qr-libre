package co.asssie.qrlibre.data.network

import co.asssie.qrlibre.data.transfer.readImportText
import co.asssie.qrlibre.domain.EmailObservation
import co.asssie.qrlibre.domain.ObservationStatus
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream

/** 1 MiB: a full page of 500 observations is a small fraction of it. */
internal const val MAX_RESPONSE_BYTES = 1024 * 1024
private const val MAX_EMAIL_LENGTH = 254
private const val MAX_COUNTERPARTY_CHARS = 80
private const val MAX_PUSH_TOKEN_LENGTH = 4096
internal const val HTTP_UPGRADE_REQUIRED = 426
internal const val HTTP_TOO_MANY_REQUESTS = 429
internal val DEVICE_ID = Regex("""[0-9a-fA-F-]{36}""")

internal fun isValidEmail(value: String): Boolean {
    val normalized = value.trim()
    val at = normalized.lastIndexOf('@')
    val hasDomain = at in 1 until normalized.lastIndex
    val domain = if (hasDomain) normalized.substring(at + 1) else ""
    return normalized.isNotEmpty() &&
        normalized.length <= MAX_EMAIL_LENGTH &&
        normalized.none(Char::isWhitespace) &&
        domain.contains('.') &&
        !domain.startsWith('.') &&
        !domain.endsWith('.')
}

internal fun normalizePairingCode(code: String): String =
    code
        .filter { it in '0'..'9' || it in 'A'..'Z' || it in 'a'..'z' }
        .uppercase()

/**
 * Reads a whole answer up to [MAX_RESPONSE_BYTES]. A longer one fails like a
 * dropped connection, so no answer can grow until it fills the memory.
 */
internal fun readResponseText(stream: InputStream): String =
    readImportText(stream, MAX_RESPONSE_BYTES) ?: throw IOException("response too large")

internal fun parseObservation(item: JSONObject): EmailObservation? {
    val seq = item.optLong("seq", 0)
    val provider = item.optString("provider")
    if (seq <= 0 || provider.isBlank()) return null
    val amountMinor = item.optLong("amount_minor", 0)
    val currency = item.optString("currency")
    return EmailObservation(
        seq = seq,
        provider = provider,
        amountMinor = amountMinor,
        currency = currency,
        occurredAt =
            if (item.isNull("occurred_at")) {
                null
            } else {
                item.optString("occurred_at").takeIf { it.isNotBlank() }
            },
        status =
            ObservationStatus.parse(
                if (item.isNull("status")) null else item.optString("status"),
            ),
        direction =
            if (item.isNull("direction")) {
                "credit"
            } else {
                item.optString("direction").ifBlank { "credit" }
            },
        accountLast4 =
            if (item.isNull("account_last4")) {
                null
            } else {
                item.optString("account_last4").takeIf { it.isNotBlank() }
            },
        counterparty =
            if (item.isNull("counterparty")) {
                null
            } else {
                item
                    .optString("counterparty")
                    .trim()
                    .takeIf { it.isNotBlank() }
                    ?.take(MAX_COUNTERPARTY_CHARS)
            },
        source =
            if (item.isNull("source")) {
                null
            } else {
                item.optString("source").takeIf { it.isNotBlank() }
            },
    )
}

/**
 * Body of `PUT /v1/me/push` (#65): the FCM token of this device. Null for an
 * empty or oversized token, which the backend rejects anyway.
 */
internal fun pushTokenBody(token: String): String? {
    val trimmed = token.trim()
    val valid =
        trimmed.length in 16..MAX_PUSH_TOKEN_LENGTH &&
            trimmed.all { it.isLetterOrDigit() || it in "-_.:" }
    return if (valid) JSONObject().put("token", trimmed).toString() else null
}

/**
 * The delay-seconds form of `Retry-After`. The HTTP-date form, a negative or
 * an absurd value yields null, and the caller shows a message without a number.
 */
internal fun parseRetryAfterSeconds(value: String?): Long? =
    value?.trim()?.toLongOrNull()?.takeIf { it in 0..MAX_RETRY_AFTER_SECONDS }

private const val MAX_RETRY_AFTER_SECONDS = 24L * 60 * 60

internal data class Response(
    val code: Int,
    val body: String,
    val retryAfter: String? = null,
)

internal fun Response.retryAfterSeconds(): Long? = parseRetryAfterSeconds(retryAfter)

internal fun JSONObject.string(name: String): String = if (isNull(name)) "" else optString(name)
