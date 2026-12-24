package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.network.RevokeResult
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.email.correctEmailHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun ValidationScreenState.sync() {
    val stored = device ?: return
    if (busy) return
    busy = true
    error = null
    feedback = null
    scope.launch {
        val result =
            withContext(Dispatchers.IO) {
                syncObservations(context, stored, client, tokenStore, observationsDb).also {
                    // History rows an older version mirrored as verified
                    // follow the server's status once it is synced.
                    if (it is ObservationsResult.Success && correctEmailHistory(context) > 0) {
                        CaptureEvents.notifyChanged()
                    }
                }
            }
        busy = false
        when (result) {
            is ObservationsResult.Success -> {
                feedback =
                    context.getString(
                        if (result.observations.isEmpty()) {
                            R.string.validation_no_new
                        } else {
                            R.string.validation_synced
                        },
                    )
            }

            ObservationsResult.Unauthorized -> {
                tokenStore.clear()
                EmailWatchSetting.resetCursor(context)
                observationsDb.clear()
                device = null
                error = context.getString(R.string.validation_revoked)
            }

            ObservationsResult.UpgradeRequired ->
                error = context.getString(R.string.validation_upgrade_required)

            is ObservationsResult.RateLimited ->
                error = rateLimitedMessage(context, result.retryAfterSeconds)

            ObservationsResult.Unavailable ->
                error = context.getString(R.string.validation_network)
        }
    }
}

internal fun ValidationScreenState.disconnect() {
    val stored = device ?: return
    if (busy) return
    busy = true
    error = null
    feedback = null
    scope.launch {
        val result =
            withContext(Dispatchers.IO) {
                client.revoke(stored.token, stored.deviceId)
            }
        busy = false
        when (result) {
            RevokeResult.Revoked, RevokeResult.Unauthorized -> {
                EmailWatchSetting.stop(context)
                emailWatch = false
                tokenStore.clear()
                EmailWatchSetting.resetCursor(context)
                observationsDb.clear()
                device = null
                feedback = context.getString(R.string.validation_disconnected)
            }

            RevokeResult.UpgradeRequired ->
                error = context.getString(R.string.validation_disconnect_upgrade_required)

            RevokeResult.Unavailable ->
                error = context.getString(R.string.validation_disconnect_failed)
        }
    }
}

internal fun ValidationScreenState.clearLocal() {
    EmailWatchSetting.stop(context)
    emailWatch = false
    tokenStore.clear()
    EmailWatchSetting.resetCursor(context)
    observationsDb.clear()
    device = null
    error = null
    feedback = context.getString(R.string.validation_local_deleted)
}
