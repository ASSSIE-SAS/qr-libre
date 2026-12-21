@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.PAIRING_CODE_LENGTH
import co.asssie.qrlibre.data.network.isValidEmail
import co.asssie.qrlibre.data.network.normalizePairingCode

@Composable
internal fun EmailCard(
    email: String,
    busy: Boolean,
    onEmailChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    FlatCard {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.validation_email_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.validation_email_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = email,
                onValueChange = onEmailChange,
                label = { Text(stringResource(R.string.validation_email_label)) },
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
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
            ) {
                Text(
                    stringResource(
                        if (busy) R.string.validation_sending else R.string.validation_send_code,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun CodeCard(
    email: String,
    code: String,
    busy: Boolean,
    resendRemaining: Int,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
    sendLimitReached: Boolean,
) {
    FlatCard {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.validation_code_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.validation_code_sent_to, email),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = code,
                onValueChange = onCodeChange,
                label = { Text(stringResource(R.string.validation_otp_label)) },
                singleLine = true,
                enabled = !busy,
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
                enabled = !busy && code.length == 6,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
            ) {
                Text(
                    stringResource(
                        if (busy) R.string.validation_validating else R.string.validation_validate,
                    ),
                )
            }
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
            Text(
                text =
                    stringResource(
                        if (sendLimitReached) {
                            R.string.validation_otp_limit
                        } else {
                            R.string.validation_code_spam_hint
                        },
                    ),
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (sendLimitReached) {
                        QrLibreColors.DangerText
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@Composable
internal fun PairingCard(
    code: String,
    busy: Boolean,
    onCodeChange: (String) -> Unit,
    onConnect: () -> Unit,
) {
    FlatCard {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.validation_pair_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.validation_pair_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = code,
                onValueChange = onCodeChange,
                label = { Text(stringResource(R.string.validation_code_label)) },
                singleLine = true,
                enabled = !busy,
                textStyle =
                    MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.sp,
                        textAlign = TextAlign.Center,
                    ),
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done,
                    ),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = onConnect,
                enabled = !busy && normalizePairingCode(code).length == PAIRING_CODE_LENGTH,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
            ) {
                Text(
                    stringResource(
                        if (busy) R.string.validation_connecting else R.string.validation_connect,
                    ),
                )
            }
        }
    }
}
