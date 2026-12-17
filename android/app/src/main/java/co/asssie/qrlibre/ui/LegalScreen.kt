package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import co.asssie.qrlibre.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The three legal documents, shipped as plain text in `res/raw`. The body is
 * Spanish only (the Spanish version prevails); [labelRes] is the translated
 * tab label.
 */
internal enum class LegalDocument(val labelRes: Int, val rawRes: Int) {
    AVISO(R.string.legal_aviso, R.raw.legal_aviso),
    TERMINOS(R.string.legal_terminos, R.raw.legal_terminos),
    POLITICA(R.string.legal_politica, R.raw.legal_politica),
}

/**
 * Aviso, Términos and Política in one screen.
 *
 * When [gate] is true the user arrived here because a data feature (email
 * validation) needs an accepted legal version: «Acepto» accepts, «Ahora no»
 * returns without accepting. Otherwise the screen is read-only and only
 * offers «Volver». The selected document survives rotation via
 * [rememberSaveable]; the raw text is re-read only when the selection changes.
 *
 * A missing or empty `res/raw` file shows [R.string.legal_unavailable] instead
 * of crashing.
 */
@Composable
internal fun LegalScreen(
    acceptedVersion: Int,
    acceptedAt: Long,
    gate: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onBack: () -> Unit,
    hasLinkedAccount: Boolean = false,
    revoking: Boolean = false,
    revokeError: String? = null,
    onWithdrawAuthorization: () -> Unit = {},
    withdrawCodeSent: Boolean = false,
    onConfirmWithdrawCode: (String) -> Unit = {},
    onCancelWithdrawCode: () -> Unit = {},
) {
    var selected by rememberSaveable { mutableStateOf(LegalDocument.AVISO) }
    var confirmWithdraw by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<BreBAuthError?>(null) }
    val context = LocalContext.current
    val body = remember(selected) {
        runCatching {
            context.resources.openRawResource(selected.rawRes).bufferedReader().use { it.readText() }
        }.getOrNull().orEmpty()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.legal_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        if (acceptedVersion > 0) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(QrLibreColors.Green),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        R.string.legal_accepted,
                        formatAcceptedDate(acceptedAt),
                        acceptedVersion,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LegalDocument.entries.forEach { document ->
                val isSelected = document == selected
                Text(
                    text = stringResource(document.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) QrLibreColors.Text else QrLibreColors.Muted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) QrLibreColors.LimeSoft else MaterialTheme.colorScheme.surface,
                        )
                        .border(
                            1.dp,
                            if (isSelected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(50),
                        )
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { selected = document },
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        FlatCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (body.isBlank()) {
                Text(
                    text = stringResource(R.string.legal_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                ) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        if (gate) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDecline) {
                    Text(stringResource(R.string.legal_decline))
                }
                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.legal_accept))
                }
            }
        } else {
            if (revokeError != null) {
                Text(
                    text = revokeError,
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.DangerText,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack, enabled = !revoking) {
                    Text(stringResource(R.string.legal_back))
                }
                if (hasLinkedAccount) {
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        enabled = !revoking,
                        onClick = {
                            authError = null
                            confirmWithdraw = true
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.legal_withdraw_action),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (confirmWithdraw) {
        AlertDialog(
            onDismissRequest = { confirmWithdraw = false },
            title = { Text(stringResource(R.string.legal_withdraw_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.legal_withdraw_body))
                    Text(stringResource(R.string.legal_withdraw_email_note))
                    if (authError != null) {
                        val msgRes = when (authError!!) {
                            BreBAuthError.NO_SCREEN_LOCK -> R.string.breb_auth_no_screen_lock
                            BreBAuthError.LOCKED_OUT -> R.string.breb_auth_locked_out
                            BreBAuthError.UNAVAILABLE -> R.string.breb_auth_unavailable
                        }
                        Text(
                            text = stringResource(msgRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = QrLibreColors.DangerText,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val activity = context as? FragmentActivity
                        if (activity != null && hasScreenLock(activity)) {
                            authenticateToChangeBreb(
                                activity = activity,
                                titleRes = R.string.legal_withdraw_title,
                                onSuccess = {
                                    confirmWithdraw = false
                                    onWithdrawAuthorization()
                                },
                                onError = { authError = it },
                            )
                        } else {
                            // Never block Ley 1581 revocation on counter phones
                            // without a lock screen; the warning dialog confirms it.
                            confirmWithdraw = false
                            onWithdrawAuthorization()
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.legal_withdraw_confirm),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmWithdraw = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (withdrawCodeSent) {
        WithdrawCodeDialog(
            busy = revoking,
            error = revokeError,
            onConfirm = onConfirmWithdrawCode,
            onResend = onWithdrawAuthorization,
            onCancel = onCancelWithdrawCode,
        )
    }
}

/**
 * Second step of the withdrawal: the backend emailed a six-digit code to the
 * merchant's address, and only that code revokes the merchant.
 */
@Composable
private fun WithdrawCodeDialog(
    busy: Boolean,
    error: String?,
    onConfirm: (String) -> Unit,
    onResend: () -> Unit,
    onCancel: () -> Unit,
) {
    var code by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text(stringResource(R.string.legal_withdraw_code_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.legal_withdraw_code_body))
                OutlinedTextField(
                    value = code,
                    onValueChange = { value -> code = value.filter { it.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.legal_withdraw_code_label)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
                TextButton(onClick = onResend, enabled = !busy) {
                    Text(stringResource(R.string.legal_withdraw_code_resend))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(code) },
                enabled = !busy && code.length == 6,
            ) {
                Text(
                    text = stringResource(R.string.legal_withdraw_confirm),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !busy) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun formatAcceptedDate(epochMs: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(epochMs))
