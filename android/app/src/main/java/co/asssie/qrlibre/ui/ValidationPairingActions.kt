package co.asssie.qrlibre.ui

import android.os.Build
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.ensureDeviceAttestation
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.network.PAIRING_CODE_LENGTH
import co.asssie.qrlibre.data.network.PairResult
import co.asssie.qrlibre.data.network.RequestCodeResult
import co.asssie.qrlibre.data.network.normalizePairingCode
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.ProfileStore
import co.asssie.qrlibre.data.preferences.StoredDevice
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.email.EmailWatchSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun ValidationScreenState.sendCode(
    codeRequests: Int,
    onCodeRequest: () -> Unit,
) {
    if (busy) return
    if (codeRequests >= OTP_SEND_LIMIT) {
        error = context.getString(R.string.validation_otp_limit)
        return
    }
    val normalized = email.trim().lowercase()
    if (!normalized.contains('@') || normalized.length > 254) {
        error = context.getString(R.string.validation_email_invalid)
        return
    }
    busy = true
    error = null
    feedback = null
    val session = accountSession
    val mode = validationMode(session != null)
    scope.launch {
        val result =
            withContext(Dispatchers.IO) {
                when (mode) {
                    ValidationMode.ACCOUNT ->
                        client.requestMerchantCode(session?.token.orEmpty(), normalized)
                    ValidationMode.LEGACY -> client.requestPairingCode(normalized)
                }
            }
        busy = false
        when (result) {
            RequestCodeResult.Sent -> {
                codeSent = true
                otp = ""
                resendRemaining = 60
                onCodeRequest()
            }

            RequestCodeResult.InvalidEmail ->
                error = context.getString(R.string.validation_email_invalid)

            RequestCodeResult.Conflict ->
                error = context.getString(R.string.validation_account_has_merchant)

            RequestCodeResult.Disabled ->
                error = context.getString(R.string.validation_email_disabled)

            RequestCodeResult.UpgradeRequired ->
                error = context.getString(R.string.validation_upgrade_required)

            is RequestCodeResult.RateLimited ->
                error = rateLimitedMessage(context, result.retryAfterSeconds)

            RequestCodeResult.Unavailable ->
                error = context.getString(R.string.validation_email_unavailable)
        }
    }
}

internal fun ValidationScreenState.verifyCode() {
    if (busy) return
    val normalizedEmail = email.trim().lowercase()
    if (!normalizedEmail.contains('@') || otp.length != 6) {
        error = context.getString(R.string.validation_code_invalid)
        return
    }
    busy = true
    error = null
    feedback = null
    val session = accountSession
    val mode = validationMode(session != null)
    scope.launch {
        val result =
            withContext(Dispatchers.IO) {
                when (mode) {
                    ValidationMode.ACCOUNT ->
                        client.verifyMerchantCode(session?.token.orEmpty(), normalizedEmail, otp, Build.MODEL)
                    ValidationMode.LEGACY -> client.verifyPairingCode(normalizedEmail, otp, Build.MODEL)
                }
            }
        when (result) {
            is PairResult.Success -> {
                val stored =
                    StoredDevice(
                        token = result.device.token,
                        deviceId = result.device.deviceId,
                        merchantId = result.device.merchantId,
                        label = Build.MODEL,
                    )
                val saved =
                    withContext(Dispatchers.IO) {
                        // A new token never inherits the previous pairing's
                        // watch cursor: the backend numbers each merchant's
                        // payments from 1, so it must start (and prime) again.
                        EmailWatchSetting.resetCursor(context)
                        tokenStore.save(stored, 0)
                    }
                if (!saved) {
                    busy = false
                    error = context.getString(R.string.validation_save_failed)
                    return@launch
                }
                device = stored
                if (shouldRememberLegacyValidationEmail(hasAccount = session != null)) {
                    ProfileStore(context).rememberEmail(normalizedEmail)
                }
                codeSent = false
                otp = ""
                val synced =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            ensureDeviceAttestation(
                                context,
                                client,
                                stored.deviceId,
                                stored.token,
                            )
                        }
                        val legalStore = LegalStore(context)
                        if (legalStore.acceptedVersion() >= LegalGate.LEGAL_VERSION &&
                            legalStore.syncedVersion() < LegalGate.LEGAL_VERSION
                        ) {
                            if (
                                client.recordConsent(
                                    stored.token,
                                    LegalGate.LEGAL_VERSION,
                                ) == ConsentResult.Recorded
                            ) {
                                legalStore.markSynced(LegalGate.LEGAL_VERSION)
                            }
                        }
                        syncObservations(context, stored, client, tokenStore, observationsDb)
                    }
                // A watch left enabled re-reads its cursor for the new
                // pairing instead of polling on with the old one.
                if (EmailWatchSetting.isEnabled(context)) {
                    runCatching { EmailWatchSetting.start(context) }
                }
                busy = false
                if (synced is ObservationsResult.Success) {
                    feedback = context.getString(R.string.validation_synced)
                } else {
                    error = context.getString(R.string.validation_network)
                }
            }

            is PairResult.RateLimited -> {
                busy = false
                error = rateLimitedMessage(context, result.retryAfterSeconds)
            }

            else -> {
                busy = false
                error =
                    context.getString(
                        validationPairErrorRes(result) ?: R.string.validation_network,
                    )
            }
        }
    }
}

internal fun ValidationScreenState.connect() {
    if (busy) return
    val normalized = normalizePairingCode(code)
    if (normalized.length != PAIRING_CODE_LENGTH) {
        error = context.getString(R.string.validation_code_invalid)
        return
    }
    busy = true
    error = null
    feedback = null
    scope.launch {
        val result =
            withContext(Dispatchers.IO) {
                client.pair(normalized, Build.MODEL)
            }
        when (result) {
            is PairResult.Success -> {
                val stored =
                    StoredDevice(
                        token = result.device.token,
                        deviceId = result.device.deviceId,
                        merchantId = result.device.merchantId,
                        label = Build.MODEL,
                    )
                val saved =
                    withContext(Dispatchers.IO) {
                        // A new token never inherits the previous pairing's
                        // watch cursor: the backend numbers each merchant's
                        // payments from 1, so it must start (and prime) again.
                        EmailWatchSetting.resetCursor(context)
                        tokenStore.save(stored, 0)
                    }
                if (!saved) {
                    busy = false
                    error = context.getString(R.string.validation_save_failed)
                    return@launch
                }
                device = stored
                if (validationMode(accountSession != null) == ValidationMode.LEGACY) {
                    ProfileStore(context).clear()
                }
                code = ""
                operatorMode = false
                val synced =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            ensureDeviceAttestation(
                                context,
                                client,
                                stored.deviceId,
                                stored.token,
                            )
                        }
                        val legalStore = LegalStore(context)
                        if (legalStore.acceptedVersion() >= LegalGate.LEGAL_VERSION &&
                            legalStore.syncedVersion() < LegalGate.LEGAL_VERSION
                        ) {
                            if (
                                client.recordConsent(
                                    stored.token,
                                    LegalGate.LEGAL_VERSION,
                                ) == ConsentResult.Recorded
                            ) {
                                legalStore.markSynced(LegalGate.LEGAL_VERSION)
                            }
                        }
                        syncObservations(context, stored, client, tokenStore, observationsDb)
                    }
                // A watch left enabled re-reads its cursor for the new
                // pairing instead of polling on with the old one.
                if (EmailWatchSetting.isEnabled(context)) {
                    runCatching { EmailWatchSetting.start(context) }
                }
                busy = false
                if (synced is ObservationsResult.Success) {
                    feedback = context.getString(R.string.validation_synced)
                } else {
                    error = context.getString(R.string.validation_network)
                }
            }

            is PairResult.RateLimited -> {
                busy = false
                error = rateLimitedMessage(context, result.retryAfterSeconds)
            }

            else -> {
                busy = false
                error =
                    context.getString(
                        validationPairErrorRes(result) ?: R.string.validation_network,
                    )
            }
        }
    }
}
