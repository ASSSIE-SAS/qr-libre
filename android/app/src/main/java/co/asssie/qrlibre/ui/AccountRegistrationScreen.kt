@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.isValidEmail
import co.asssie.qrlibre.data.preferences.AccountTokenStore
import co.asssie.qrlibre.data.preferences.ProfileStore
import co.asssie.qrlibre.data.sync.AccountSyncStorage

private fun rateLimitedText(
    context: Context,
    retryAfterSeconds: Long?,
): String =
    if (retryAfterSeconds != null && retryAfterSeconds > 0) {
        context.getString(R.string.validation_rate_limited, retryAfterSeconds.toInt())
    } else {
        context.getString(R.string.account_register_limit)
    }

private val registrationErrorResources =
    mapOf(
        AccountRegistrationError.EmailInvalid to R.string.account_register_email_invalid,
        AccountRegistrationError.CodeInvalid to R.string.account_register_invalid_code,
        AccountRegistrationError.AccountHasMerchant to R.string.validation_account_has_merchant,
        AccountRegistrationError.Disabled to R.string.account_register_disabled,
        AccountRegistrationError.UpgradeRequired to R.string.validation_upgrade_required,
        AccountRegistrationError.Unavailable to R.string.account_register_unavailable,
        AccountRegistrationError.SaveFailed to R.string.validation_save_failed,
        AccountRegistrationError.SendLimitReached to R.string.account_register_send_limit,
    )

private fun registrationErrorText(
    context: Context,
    error: AccountRegistrationError,
): String =
    if (error is AccountRegistrationError.RateLimited) {
        rateLimitedText(context, error.retryAfterSeconds)
    } else {
        context.getString(registrationErrorResources[error] ?: R.string.account_register_unavailable)
    }

@Composable
private fun RegistrationEmailCard(
    email: String,
    busy: Boolean,
    onEmailChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    FlatCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = email,
                onValueChange = onEmailChange,
                label = { Text(stringResource(R.string.account_register_email_label)) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = onSend,
                enabled = !busy && isValidEmail(email),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(
                        if (busy) {
                            R.string.account_register_sending
                        } else {
                            R.string.account_register_send
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun RegistrationCodeActions(
    busy: Boolean,
    resendRemaining: Int,
    sendLimitReached: Boolean,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(
            onClick = onResend,
            enabled = !busy && resendRemaining == 0 && !sendLimitReached,
        ) {
            Text(
                if (resendRemaining > 0) {
                    stringResource(R.string.validation_resend_in, resendRemaining)
                } else {
                    stringResource(R.string.validation_resend)
                },
            )
        }
        TextButton(onClick = onChangeEmail, enabled = !busy) {
            Text(stringResource(R.string.validation_change_email))
        }
    }
}

@Composable
private fun RegistrationCodeHints(
    resendRemaining: Int,
    sendLimitReached: Boolean,
) {
    if (sendLimitReached) {
        Text(
            text = stringResource(R.string.account_register_send_limit),
            style = MaterialTheme.typography.bodySmall,
            color = QrLibreColors.DangerText,
        )
    } else if (resendRemaining == 0) {
        Text(
            text = stringResource(R.string.validation_code_not_arrived),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RegistrationCodeField(
    state: AccountRegistrationState,
    onVerify: () -> Unit,
) {
    OutlinedTextField(
        value = state.otp,
        onValueChange = state::updateOtp,
        label = { Text(stringResource(R.string.account_register_code_label)) },
        singleLine = true,
        enabled = !state.busy,
        textStyle =
            MaterialTheme.typography.headlineSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 8.sp,
                textAlign = TextAlign.Center,
            ),
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { onVerify() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = onVerify,
        enabled = !state.busy && state.otp.length == 6,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(
            stringResource(
                if (state.busy) {
                    R.string.account_register_creating
                } else {
                    R.string.account_register_verify
                },
            ),
        )
    }
}

@Composable
private fun RegistrationCodeCard(
    state: AccountRegistrationState,
    sendLimitReached: Boolean,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
) {
    FlatCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.account_register_code_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text =
                    stringResource(
                        R.string.account_register_code_sent,
                        state.email.trim().lowercase(),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RegistrationCodeField(state = state, onVerify = onVerify)
            RegistrationCodeActions(
                busy = state.busy,
                resendRemaining = state.resendRemaining,
                sendLimitReached = sendLimitReached,
                onResend = onResend,
                onChangeEmail = onChangeEmail,
            )
            RegistrationCodeHints(state.resendRemaining, sendLimitReached)
        }
    }
}

@Composable
private fun AccountRegistrationIntro() {
    Text(
        text = stringResource(R.string.account_register_headline),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 4.dp),
    )
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.account_register_intro),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 14.dp),
    )
}

@Composable
private fun AccountRegistrationForm(
    state: AccountRegistrationState,
    codeRequests: Int,
    onCodeRequest: () -> Unit,
    onRegistered: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
    ) {
        AccountRegistrationIntro()
        state.error?.let { error ->
            ValidationNotice(
                message = registrationErrorText(context, error),
                isError = true,
            )
            Spacer(Modifier.height(12.dp))
        }
        if (state.codeSent) {
            LimeChip(
                text = stringResource(R.string.validation_step_of, 2, 2),
                modifier = Modifier.padding(bottom = 10.dp),
            )
            RegistrationCodeCard(
                state = state,
                sendLimitReached = codeRequests >= OTP_SEND_LIMIT,
                onVerify = { state.verifyCode(onRegistered) },
                onResend = { state.sendCode(codeRequests, onCodeRequest) },
                onChangeEmail = state::changeEmail,
            )
        } else {
            LimeChip(
                text = stringResource(R.string.validation_step_of, 1, 2),
                modifier = Modifier.padding(bottom = 10.dp),
            )
            RegistrationEmailCard(
                email = state.email,
                busy = state.busy,
                onEmailChange = state::updateEmail,
                onSend = { state.sendCode(codeRequests, onCodeRequest) },
            )
        }
    }
}

/**
 * Passwordless account registration: personal email, six-digit code and
 * session persistence. The personal email can differ from the business one.
 */
@Composable
internal fun AccountRegistrationScreen(
    onBack: () -> Unit,
    onRegistered: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accountStore = remember(context) { AccountTokenStore(context) }
    val profileStore = remember(context) { ProfileStore(context) }
    val state =
        remember(context) {
            AccountRegistrationState(
                scope = scope,
                client = BackendClient(signer = DeviceAttestation(context)),
                persistAccount = { stored ->
                    val saved = accountStore.save(stored)
                    if (saved) {
                        profileStore.setDisplayName(stored.displayName.orEmpty())
                        profileStore.setEmail(stored.email)
                        AccountSyncStorage(context).onSignedIn(stored.accountId)
                        ConfigEvents.notifyChanged()
                    }
                    saved
                },
            )
        }
    var codeRequests by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(state.resendRemaining) { state.tickResend() }
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.account_register_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        AccountRegistrationForm(
            state = state,
            codeRequests = codeRequests,
            onCodeRequest = { codeRequests += 1 },
            onRegistered = onRegistered,
        )
    }
}
