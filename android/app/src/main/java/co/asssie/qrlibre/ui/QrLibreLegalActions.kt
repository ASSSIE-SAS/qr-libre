package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.network.SelfRevokeConfirmResult
import co.asssie.qrlibre.data.network.SelfRevokeStartResult
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.email.EmailWatchSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Accepts the current legal version and continues to the pending feature. */
internal fun QrLibreAppState.acceptLegal() {
    legalStore.markAccepted(LegalGate.LEGAL_VERSION)
    scope.launch {
        val stored =
            withContext(Dispatchers.IO) {
                DeviceTokenStore(context).load()
            }
        if (stored != null) {
            val consent =
                withContext(Dispatchers.IO) {
                    BackendClient(signer = DeviceAttestation(context)).recordConsent(
                        stored.token,
                        LegalGate.LEGAL_VERSION,
                    )
                }
            if (consent == ConsentResult.Recorded) {
                legalStore.markSynced(LegalGate.LEGAL_VERSION)
            }
            if (EmailWatchSetting.isEnabled(context)) {
                runCatching { EmailWatchSetting.start(context) }
            }
        }
    }
    if (pendingReceipt) {
        pendingReceipt = false
        pendingValidation = false
        dest = receiptParent
        launchReceiptScan()
    } else if (pendingValidation) {
        pendingValidation = false
        dest = Dest.VALIDATION
    } else {
        dest = Dest.SETTINGS
    }
}

/** Declines the legal gate and returns to whoever asked for the feature. */
internal fun QrLibreAppState.declineLegal() {
    val wasReceipt = pendingReceipt
    pendingReceipt = false
    pendingValidation = false
    dest = if (wasReceipt) receiptParent else validationParent
}

/** Leaves Legal without accepting, clearing any pending gate. */
internal fun QrLibreAppState.backFromLegal() {
    val wasReceipt = pendingReceipt
    val wasValidation = pendingValidation
    pendingReceipt = false
    pendingValidation = false
    revokeLegalError = null
    withdrawCodeSent = false
    dest =
        when {
            wasReceipt -> receiptParent
            wasValidation -> validationParent
            else -> Dest.SETTINGS
        }
}

/** Requests the withdrawal code from the backend for the linked merchant. */
internal fun QrLibreAppState.withdrawAuthorization() {
    if (revokingLegal) return
    revokingLegal = true
    revokeLegalError = null
    scope.launch {
        val outcome =
            withContext(Dispatchers.IO) {
                val stored =
                    DeviceTokenStore(context).load()
                        ?: return@withContext SelfRevokeStartResult.Revoked
                BackendClient(signer = DeviceAttestation(context)).requestMerchantRevoke(stored.token)
            }
        revokingLegal = false
        when (outcome) {
            SelfRevokeStartResult.CodeSent -> {
                withdrawCodeSent = true
            }

            SelfRevokeStartResult.Revoked, SelfRevokeStartResult.Unauthorized -> {
                clearLinkedAccount()
            }

            SelfRevokeStartResult.NoEmail -> {
                revokeLegalError = context.getString(R.string.legal_withdraw_no_email)
            }

            SelfRevokeStartResult.UpgradeRequired -> {
                revokeLegalError = context.getString(R.string.validation_upgrade_required)
            }

            SelfRevokeStartResult.Unavailable -> {
                revokeLegalError = context.getString(R.string.legal_withdraw_failed)
            }
        }
    }
}

/** Confirms the emailed withdrawal code; a wrong code changes nothing local. */
internal fun QrLibreAppState.confirmWithdrawCode(code: String) {
    if (revokingLegal) return
    revokingLegal = true
    revokeLegalError = null
    scope.launch {
        val outcome =
            withContext(Dispatchers.IO) {
                val stored =
                    DeviceTokenStore(context).load()
                        ?: return@withContext SelfRevokeConfirmResult.Revoked
                BackendClient(signer = DeviceAttestation(context)).confirmMerchantRevoke(
                    stored.token,
                    code,
                )
            }
        revokingLegal = false
        when (outcome) {
            SelfRevokeConfirmResult.Revoked -> {
                clearLinkedAccount()
            }
            // A wrong code revokes nothing: keep every local setting and let
            // the owner retry.
            SelfRevokeConfirmResult.WrongCode -> {
                revokeLegalError = context.getString(R.string.validation_code_invalid)
            }

            SelfRevokeConfirmResult.UpgradeRequired -> {
                revokeLegalError = context.getString(R.string.validation_upgrade_required)
            }

            SelfRevokeConfirmResult.Unavailable -> {
                revokeLegalError = context.getString(R.string.legal_withdraw_failed)
            }
        }
    }
}

/** Cancels the withdrawal-code step without touching the account. */
internal fun QrLibreAppState.cancelWithdrawCode() {
    withdrawCodeSent = false
    revokeLegalError = null
}
