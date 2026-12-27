package co.asssie.qrlibre.ui

import android.content.Context
import androidx.annotation.StringRes
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.StoredDevice
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.email.mirrorEmailObservationsToHistory

internal data class ValidationStep(
    @StringRes val title: Int,
    @StringRes val body: Int,
)

/**
 * The educational order matters: the forwarding address comes before the
 * token, because the token is for reading, never for forwarding.
 */
internal val validationSteps =
    listOf(
        ValidationStep(R.string.validation_step_email_title, R.string.validation_step_email_body),
        ValidationStep(R.string.validation_step_forward_title, R.string.validation_step_forward_body),
        ValidationStep(R.string.validation_step_token_title, R.string.validation_step_token_body),
    )

internal val validationTokenPoints =
    listOf(
        R.string.validation_token_forward,
        R.string.validation_token_scope,
        R.string.validation_token_server,
        R.string.validation_token_not_proof,
    )

/** The backend refuses a fourth code inside its window; keeps the UI honest. */
internal const val OTP_SEND_LIMIT = 3

/** "Too many attempts", with the server's wait when it sent one. */
internal fun rateLimitedMessage(
    context: Context,
    retryAfterSeconds: Long?,
): String =
    if (retryAfterSeconds != null && retryAfterSeconds > 0) {
        context.getString(R.string.validation_rate_limited, retryAfterSeconds.toInt())
    } else {
        context.getString(R.string.validation_rate_limited_later)
    }

internal suspend fun syncObservations(
    context: Context,
    device: StoredDevice,
    client: BackendClient,
    tokenStore: DeviceTokenStore,
    observationsDb: EmailObservationsDb,
): ObservationsResult {
    val result = client.observations(device.token, tokenStore.lastSeq())
    if (result is ObservationsResult.Success) {
        observationsDb.upsert(result.observations)
        RadarStore(context).recordEmailObservations(result.observations)
        mirrorEmailObservationsToHistory(context, result.observations)
        val newest = result.observations.maxOfOrNull { it.seq } ?: 0L
        if (newest > 0) tokenStore.setLastSeq(newest)
        // The first successful sync already checked the existing history, so
        // the watch must not drain the next real payment as priming.
        EmailWatchSetting(context).primed = true
    }
    return result
}
