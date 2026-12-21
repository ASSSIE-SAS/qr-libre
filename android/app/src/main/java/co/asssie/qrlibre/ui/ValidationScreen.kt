package co.asssie.qrlibre.ui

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

/**
 * Optional email validation hub. Pairing exchanges a one-use code for a device
 * token; sync is manual and read-only. Nothing is uploaded: the app only reads
 * the observations that already reached the backend by email.
 */
@Composable
internal fun ValidationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state =
        remember(context) {
            ValidationScreenState(context, scope).apply {
                if (device == null &&
                    email.isBlank() &&
                    validationMode(accountSession != null) == ValidationMode.LEGACY
                ) {
                    email = accountEmail(context)
                }
            }
        }
    // The backend refuses a fourth code inside its window; this keeps the
    // owner from tapping into a silent no-op and explains why.
    var codeRequests by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(Unit) { state.refreshAccountSession() }
    LaunchedEffect(state.device) { state.refreshIngestAddress() }
    LaunchedEffect(state.resendRemaining) { state.tickResend() }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.validation_headline),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            Text(
                text =
                    stringResource(
                        if (BuildConfig.LITE) R.string.validation_intro_lite else R.string.validation_intro,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )

            state.error?.let { message ->
                ValidationNotice(message = message, isError = true)
                Spacer(Modifier.height(12.dp))
            }
            state.feedback?.let { message ->
                ValidationNotice(message = message, isError = false)
                Spacer(Modifier.height(12.dp))
            }

            val stored = state.device
            if (stored == null) {
                if (!state.operatorMode) {
                    LimeChip(
                        text =
                            stringResource(
                                R.string.validation_step_of,
                                if (state.codeSent) 2 else 1,
                                2,
                            ),
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                if (state.operatorMode) {
                    PairingCard(
                        code = state.code,
                        busy = state.busy,
                        onCodeChange = state::updateCode,
                        onConnect = state::connect,
                    )
                    TextButton(onClick = { state.changeOperatorMode(false) }) {
                        Text(stringResource(R.string.validation_email_toggle))
                    }
                } else if (state.codeSent) {
                    CodeCard(
                        email = state.email,
                        code = state.otp,
                        busy = state.busy,
                        resendRemaining = state.resendRemaining,
                        onCodeChange = state::updateOtp,
                        onVerify = state::verifyCode,
                        onResend = { state.sendCode(codeRequests) { codeRequests += 1 } },
                        onChangeEmail = state::changeEmail,
                        sendLimitReached = codeRequests >= OTP_SEND_LIMIT,
                    )
                } else {
                    EmailCard(
                        email = state.email,
                        busy = state.busy,
                        onEmailChange = state::updateEmail,
                        onSend = { state.sendCode(codeRequests) { codeRequests += 1 } },
                    )
                    TextButton(onClick = { state.changeOperatorMode(true) }) {
                        Text(stringResource(R.string.validation_operator_toggle))
                    }
                }
            } else {
                ConnectedSummaryCard(
                    label = stored.label,
                    busy = state.busy,
                    onSync = state::sync,
                )
                Spacer(Modifier.height(12.dp))
                WatchCard(
                    enabled = state.emailWatch,
                    onToggle = state::toggleWatch,
                )
                Spacer(Modifier.height(12.dp))
                IngestAddressCard(address = state.ingestAddress)
                Spacer(Modifier.height(12.dp))
                LinkedDevicesSection(
                    stored = stored,
                    client = state.client,
                    onUnauthorized = state::handleUnauthorized,
                )
                Spacer(Modifier.height(8.dp))
                DangerActions(
                    busy = state.busy,
                    onDisconnect = state::disconnect,
                    onDeleteLocal = state::requestLocalDelete,
                )
            }

            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = state::toggleHelp,
                modifier = Modifier.fillMaxWidth(),
                colors =
                    ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            ) {
                Text(
                    text =
                        stringResource(
                            if (state.showHelp) {
                                R.string.validation_help_hide
                            } else {
                                R.string.validation_help_show
                            },
                        ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (state.showHelp) {
                Spacer(Modifier.height(12.dp))
                HelpSection()
            }
        }
    }

    if (state.confirmLocalDelete) {
        AlertDialog(
            onDismissRequest = state::dismissLocalDelete,
            title = { Text(stringResource(R.string.validation_local_delete_title)) },
            text = { Text(stringResource(R.string.validation_local_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.dismissLocalDelete()
                        state.clearLocal()
                    },
                ) {
                    Text(stringResource(R.string.validation_local_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = state::dismissLocalDelete) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
