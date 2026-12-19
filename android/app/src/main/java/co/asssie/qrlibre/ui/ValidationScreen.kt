package co.asssie.qrlibre.ui

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.attest.ensureDeviceAttestation
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.network.PAIRING_CODE_LENGTH
import co.asssie.qrlibre.data.network.PairResult
import co.asssie.qrlibre.data.network.RequestCodeResult
import co.asssie.qrlibre.data.network.RevokeResult
import co.asssie.qrlibre.data.preferences.StoredDevice
import co.asssie.qrlibre.data.network.normalizePairingCode
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.email.correctEmailHistory
import co.asssie.qrlibre.email.mirrorEmailObservationsToHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ValidationStep(@StringRes val title: Int, @StringRes val body: Int)

/**
 * The educational order matters: the forwarding address comes before the
 * token, because the token is for reading, never for forwarding.
 */
internal val validationSteps = listOf(
    ValidationStep(R.string.validation_step_email_title, R.string.validation_step_email_body),
    ValidationStep(R.string.validation_step_forward_title, R.string.validation_step_forward_body),
    ValidationStep(R.string.validation_step_token_title, R.string.validation_step_token_body),
)

internal val validationTokenPoints = listOf(
    R.string.validation_token_forward,
    R.string.validation_token_scope,
    R.string.validation_token_server,
    R.string.validation_token_not_proof,
)

/**
 * Optional email validation hub. Pairing exchanges a one-use code for a device
 * token; sync is manual and read-only. Nothing is uploaded: the app only reads
 * the observations that already reached the backend by email.
 */
private const val OTP_SEND_LIMIT = 3

@Composable
internal fun ValidationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokenStore = remember(context) { DeviceTokenStore(context) }
    val observationsDb = remember(context) { EmailObservationsDb.get(context) }
    val client = remember(context) { BackendClient(signer = DeviceAttestation(context)) }

    var device by remember { mutableStateOf(tokenStore.load()) }
    var code by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }
    var operatorMode by remember { mutableStateOf(false) }
    var resendRemaining by remember { mutableStateOf(0) }
    // The backend refuses a fourth code inside its window; this keeps the
    // owner from tapping into a silent no-op and explains why.
    var codeRequests by rememberSaveable { mutableStateOf(0) }
    var emailWatch by remember { mutableStateOf(EmailWatchSetting.isEnabled(context)) }
    var ingestAddress by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var confirmLocalDelete by remember { mutableStateOf(false) }

    LaunchedEffect(device) {
        ingestAddress = device?.let { stored ->
            withContext(Dispatchers.IO) { client.ingestAddress(stored.token) }
        }
    }

    LaunchedEffect(resendRemaining) {
        if (resendRemaining > 0) {
            delay(1_000)
            resendRemaining -= 1
        }
    }

    fun sync() {
        val stored = device ?: return
        if (busy) return
        busy = true
        error = null
        feedback = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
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
                    feedback = context.getString(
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

                ObservationsResult.Unavailable ->
                    error = context.getString(R.string.validation_network)
            }
        }
    }

    fun sendCode() {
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
        scope.launch {
            val result = withContext(Dispatchers.IO) { client.requestPairingCode(normalized) }
            busy = false
            when (result) {
                RequestCodeResult.Sent -> {
                    codeSent = true
                    otp = ""
                    resendRemaining = 60
                    codeRequests += 1
                }

                RequestCodeResult.InvalidEmail ->
                    error = context.getString(R.string.validation_email_invalid)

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

    fun verifyCode() {
        if (busy) return
        val normalizedEmail = email.trim().lowercase()
        if (!normalizedEmail.contains('@') || otp.length != 6) {
            error = context.getString(R.string.validation_code_invalid)
            return
        }
        busy = true
        error = null
        feedback = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                client.verifyPairingCode(normalizedEmail, otp, Build.MODEL)
            }
            when (result) {
                is PairResult.Success -> {
                    val stored = StoredDevice(
                        token = result.device.token,
                        deviceId = result.device.deviceId,
                        merchantId = result.device.merchantId,
                        label = Build.MODEL,
                    )
                    val saved = withContext(Dispatchers.IO) {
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
                    codeSent = false
                    otp = ""
                    val synced = withContext(Dispatchers.IO) {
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
                            if (client.recordConsent(stored.token, LegalGate.LEGAL_VERSION) == ConsentResult.Recorded) {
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

                PairResult.InvalidCode -> {
                    busy = false
                    error = context.getString(R.string.validation_code_invalid)
                }

                PairResult.UpgradeRequired -> {
                    busy = false
                    error = context.getString(R.string.validation_upgrade_required)
                }

                is PairResult.RateLimited -> {
                    busy = false
                    error = rateLimitedMessage(context, result.retryAfterSeconds)
                }

                PairResult.Unavailable -> {
                    busy = false
                    error = context.getString(R.string.validation_network)
                }
            }
        }
    }

    fun changeEmail() {
        codeSent = false
        otp = ""
        resendRemaining = 0
        error = null
        feedback = null
    }

    fun connect() {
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
            val result = withContext(Dispatchers.IO) {
                client.pair(normalized, Build.MODEL)
            }
            when (result) {
                is PairResult.Success -> {
                    val stored = StoredDevice(
                        token = result.device.token,
                        deviceId = result.device.deviceId,
                        merchantId = result.device.merchantId,
                        label = Build.MODEL,
                    )
                    val saved = withContext(Dispatchers.IO) {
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
                    code = ""
                    operatorMode = false
                    val synced = withContext(Dispatchers.IO) {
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
                            if (client.recordConsent(stored.token, LegalGate.LEGAL_VERSION) == ConsentResult.Recorded) {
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

                PairResult.InvalidCode -> {
                    busy = false
                    error = context.getString(R.string.validation_code_invalid)
                }

                PairResult.UpgradeRequired -> {
                    busy = false
                    error = context.getString(R.string.validation_upgrade_required)
                }

                is PairResult.RateLimited -> {
                    busy = false
                    error = rateLimitedMessage(context, result.retryAfterSeconds)
                }

                PairResult.Unavailable -> {
                    busy = false
                    error = context.getString(R.string.validation_network)
                }
            }
        }
    }

    fun disconnect() {
        val stored = device ?: return
        if (busy) return
        busy = true
        error = null
        feedback = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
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

    fun clearLocal() {
        EmailWatchSetting.stop(context)
        emailWatch = false
        tokenStore.clear()
        EmailWatchSetting.resetCursor(context)
        observationsDb.clear()
        device = null
        error = null
        feedback = context.getString(R.string.validation_local_deleted)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.validation_headline),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(
                    if (BuildConfig.LITE) R.string.validation_intro_lite else R.string.validation_intro,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )

            if (error != null) {
                ValidationNotice(message = error.orEmpty(), isError = true)
                Spacer(Modifier.height(12.dp))
            }
            if (feedback != null) {
                ValidationNotice(message = feedback.orEmpty(), isError = false)
                Spacer(Modifier.height(12.dp))
            }

            val stored = device
            if (stored == null) {
                if (!operatorMode) {
                    LimeChip(
                        text = stringResource(
                            R.string.validation_step_of,
                            if (codeSent) 2 else 1,
                            2,
                        ),
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                if (operatorMode) {
                    PairingCard(
                        code = code,
                        busy = busy,
                        onCodeChange = { value ->
                            code = value
                                .filter {
                                    it in '0'..'9' || it in 'A'..'Z' || it in 'a'..'z' || it == '-'
                                }
                                .uppercase()
                                .take(12)
                            error = null
                        },
                        onConnect = ::connect,
                    )
                    TextButton(
                        onClick = {
                            operatorMode = false
                            error = null
                            feedback = null
                        },
                    ) {
                        Text(stringResource(R.string.validation_email_toggle))
                    }
                } else if (codeSent) {
                    CodeCard(
                        email = email,
                        code = otp,
                        busy = busy,
                        resendRemaining = resendRemaining,
                        onCodeChange = { value ->
                            otp = value.filter { it in '0'..'9' }.take(6)
                            error = null
                        },
                        onVerify = ::verifyCode,
                        onResend = ::sendCode,
                        onChangeEmail = ::changeEmail,
                        sendLimitReached = codeRequests >= OTP_SEND_LIMIT,
                    )
                } else {
                    EmailCard(
                        email = email,
                        busy = busy,
                        onEmailChange = { value ->
                            email = value
                            error = null
                        },
                        onSend = ::sendCode,
                    )
                    TextButton(
                        onClick = {
                            operatorMode = true
                            error = null
                            feedback = null
                        },
                    ) {
                        Text(stringResource(R.string.validation_operator_toggle))
                    }
                }
            } else {
                ConnectedSummaryCard(
                    label = stored.label,
                    busy = busy,
                    onSync = ::sync,
                )
                Spacer(Modifier.height(12.dp))
                WatchCard(
                    enabled = emailWatch,
                    onToggle = { enabled ->
                        if (enabled) {
                            EmailWatchSetting.start(context)
                        } else {
                            EmailWatchSetting.stop(context)
                        }
                        emailWatch = enabled
                    },
                )
                Spacer(Modifier.height(12.dp))
                IngestAddressCard(address = ingestAddress)
                Spacer(Modifier.height(12.dp))
                LinkedDevicesSection(
                    stored = stored,
                    client = client,
                    onUnauthorized = {
                        EmailWatchSetting.stop(context)
                        emailWatch = false
                        tokenStore.clear()
                        EmailWatchSetting.resetCursor(context)
                        observationsDb.clear()
                        device = null
                        error = context.getString(R.string.validation_revoked)
                    },
                )
                Spacer(Modifier.height(8.dp))
                DangerActions(
                    busy = busy,
                    onDisconnect = ::disconnect,
                    onDeleteLocal = { confirmLocalDelete = true },
                )
            }

            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { showHelp = !showHelp },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(
                    text = stringResource(
                        if (showHelp) R.string.validation_help_hide else R.string.validation_help_show,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (showHelp) {
                Spacer(Modifier.height(12.dp))
                HelpSection()
            }
        }
    }

    if (confirmLocalDelete) {
        AlertDialog(
            onDismissRequest = { confirmLocalDelete = false },
            title = { Text(stringResource(R.string.validation_local_delete_title)) },
            text = { Text(stringResource(R.string.validation_local_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLocalDelete = false
                        clearLocal()
                    },
                ) {
                    Text(stringResource(R.string.validation_local_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLocalDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** "Too many attempts", with the server's wait when it sent one. */
private fun rateLimitedMessage(context: Context, retryAfterSeconds: Long?): String =
    if (retryAfterSeconds != null && retryAfterSeconds > 0) {
        context.getString(R.string.validation_rate_limited, retryAfterSeconds.toInt())
    } else {
        context.getString(R.string.validation_rate_limited_later)
    }

private suspend fun syncObservations(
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
    }
    return result
}
