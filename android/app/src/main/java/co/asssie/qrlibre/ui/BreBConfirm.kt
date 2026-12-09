package co.asssie.qrlibre.ui

import androidx.biometric.BiometricPrompt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.BreBMerchant
import co.asssie.qrlibre.data.breBMerchant

/** "Nombre, ciudad" for a merchant, or a neutral placeholder when unknown. */
private fun merchantLine(merchant: BreBMerchant): String {
    val parts = listOfNotNull(merchant.name, merchant.city)
    return parts.joinToString(", ").ifBlank { "—" }
}

/**
 * Confirms that the owner really wants to replace the stored payment QR.
 *
 * The dialog shows the merchant identity of the current code and of the new
 * one, because that is the fact the owner can verify without reading the raw
 * payload. Saving happens only after [onConfirm], which the caller wires to a
 * biometric check.
 */
@Composable
fun ConfirmBrebDialog(
    current: BreBMerchant,
    candidate: BreBMerchant,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.breb_confirm_title)) },
        text = {
            Text(
                stringResource(R.string.breb_confirm_current, merchantLine(current)) +
                    "\n" +
                    stringResource(R.string.breb_confirm_next, merchantLine(candidate)),
            )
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
 * Asks the system for a fingerprint or the device PIN before [onSuccess].
 *
 * [activity] must be a [FragmentActivity] (the app's single activity is one).
 * A cancelled or failed attempt does nothing: the candidate is not saved.
 */
fun confirmWithBiometric(activity: FragmentActivity, onSuccess: () -> Unit) {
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
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.breb_confirm_title))
        .setNegativeButtonText(activity.getString(R.string.action_cancel))
        .build()
    prompt.authenticate(info)
}
