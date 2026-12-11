package co.asssie.qrlibre.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.domain.BreBMerchant
/**
 * Why the device check could not be completed, in the three cases the screen
 * can explain.
 */
internal enum class BreBAuthError {
    /** No PIN, pattern, password or biometrics: changing or deleting is blocked. */
    NO_SCREEN_LOCK,

    /** Too many failed attempts; the platform locks the prompt for a while. */
    LOCKED_OUT,

    /** Hardware or enrolment is temporarily unusable, or the prompt itself failed. */
    UNAVAILABLE,
}

/**
 * Whether storing a payment QR has to pass the device check first.
 *
 * Only the very first code a merchant ever stores is saved without a prompt.
 * [current] also covers an install that stored a code before the change date
 * existed, and [changedAt] survives a delete, so deleting and then scanning a
 * new code cannot slip past the confirmation.
 */
internal fun breBSaveNeedsConfirmation(current: String?, changedAt: Long?): Boolean =
    current != null || changedAt != null

/**
 * Whether [candidate] keeps the same merchant name as [current] while changing
 * the destination account key, a lookalike pattern worth calling out in red.
 */
internal fun breBDestinationAccountChanged(
    current: BreBMerchant,
    candidate: BreBMerchant,
): Boolean {
    val currentName = current.name?.trim().orEmpty()
    val candidateName = candidate.name?.trim().orEmpty()
    if (currentName.isEmpty() || !currentName.equals(candidateName, ignoreCase = true)) {
        return false
    }
    if (current.key == null && candidate.key == null) return false
    return current.key != candidate.key
}

/**
 * Maps a [BiometricPrompt] error code to what the screen should say, or null
 * when the owner simply cancelled and no message is due.
 */
internal fun breBAuthErrorFor(errorCode: Int): BreBAuthError? = when (errorCode) {
    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> BreBAuthError.NO_SCREEN_LOCK
    BiometricPrompt.ERROR_LOCKOUT,
    BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
    -> BreBAuthError.LOCKED_OUT
    BiometricPrompt.ERROR_HW_NOT_PRESENT,
    BiometricPrompt.ERROR_HW_UNAVAILABLE,
    BiometricPrompt.ERROR_NO_BIOMETRICS,
    BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
    BiometricPrompt.ERROR_NO_SPACE,
    BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED,
    BiometricPrompt.ERROR_VENDOR,
    -> BreBAuthError.UNAVAILABLE
    else -> null
}

/** "Name, city" plus the destination key, or a neutral placeholder when unknown. */
@Composable
private fun targetLine(merchant: BreBMerchant): String {
    val identity = listOfNotNull(merchant.name, merchant.city)
        .joinToString(", ")
        .takeIf { it.isNotEmpty() }
    val key = merchant.key?.let { stringResource(R.string.breb_confirm_key, it) }
    return listOfNotNull(identity, key).joinToString(" · ").ifBlank { "—" }
}

/** The message for an authentication failure, shared by both dialogs. */
@Composable
private fun AuthErrorText(error: BreBAuthError) {
    Text(
        text = stringResource(
            when (error) {
                BreBAuthError.NO_SCREEN_LOCK -> R.string.breb_auth_no_screen_lock
                BreBAuthError.LOCKED_OUT -> R.string.breb_auth_locked_out
                BreBAuthError.UNAVAILABLE -> R.string.breb_auth_unavailable
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = QrLibreColors.DangerText,
    )
}

/**
 * Confirms that the owner really wants to replace the stored payment QR.
 *
 * The dialog shows the merchant identity and the destination key of the
 * current code and of the new one, because that is the fact the owner can
 * verify without reading the raw payload. Saving happens only after
 * [onConfirm], which the caller wires to the device check. [error] stays in the
 * dialog after a failed check so the owner sees why nothing changed.
 */
@Composable
internal fun ConfirmBrebDialog(
    current: BreBMerchant,
    candidate: BreBMerchant,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    error: BreBAuthError? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.breb_confirm_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.breb_confirm_current, targetLine(current)) +
                        "\n" +
                        stringResource(R.string.breb_confirm_next, targetLine(candidate)),
                )
                if (breBDestinationAccountChanged(current, candidate)) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.breb_confirm_different_account),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    AuthErrorText(error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.breb_confirm_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/**
 * Confirms that the owner really wants to delete the stored payment QR.
 *
 * Deleting is as sensitive as replacing it, so it shows the code that would be
 * lost and only removes it after [onConfirm] (the device check) succeeds.
 * [error] stays in the dialog after a failed check so the owner sees why
 * nothing was deleted.
 */
@Composable
internal fun ConfirmBrebDeleteDialog(
    current: BreBMerchant,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    error: BreBAuthError? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.breb_confirm_delete_title)) },
        text = {
            Column {
                Text(stringResource(R.string.breb_confirm_delete_text, targetLine(current)))
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    AuthErrorText(error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.breb_qr_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/**
 * Asks the system for a strong biometric or the device PIN before [onSuccess].
 *
 * The accepted authenticators follow what the platform supports: strong
 * biometrics or the device credential on API 30+, weak biometrics or the
 * device credential on API 28-29 (strong is not allowed there), and weak
 * biometrics alone on older releases. A device without any screen lock is
 * rejected before the prompt: [onError] gets [BreBAuthError.NO_SCREEN_LOCK]
 * and nothing is changed or deleted. [activity] must be a [FragmentActivity]
 * (the app's single activity is one).
 */
internal fun authenticateToChangeBreb(
    activity: FragmentActivity,
    titleRes: Int = R.string.breb_confirm_title,
    onSuccess: () -> Unit,
    onError: (BreBAuthError) -> Unit,
) {
    if (!hasScreenLock(activity)) {
        onError(BreBAuthError.NO_SCREEN_LOCK)
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(
                result: BiometricPrompt.AuthenticationResult,
            ) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                breBAuthErrorFor(errorCode)?.let(onError)
            }
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(titleRes))
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            info.setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
            info.setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        // Below API 28 the credential fallback is unavailable, so the prompt
        // keeps its negative button and only weak biometrics are accepted.
        else -> info
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .setNegativeButtonText(activity.getString(R.string.action_cancel))
    }
    prompt.authenticate(info.build())
}

/** Whether the device has a PIN, pattern, password or enrolled biometrics. */
internal fun hasScreenLock(activity: FragmentActivity): Boolean {
    val keyguard = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        ?: return false
    return keyguard.isDeviceSecure
}
