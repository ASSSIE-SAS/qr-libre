package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ReceiptRegisterResult
import co.asssie.qrlibre.data.network.ReceiptVerifyResult
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.email.observationEpochMillis
import co.asssie.qrlibre.receipt.ReceiptChannel
import co.asssie.qrlibre.receipt.announceReceipt
import co.asssie.qrlibre.receipt.announceReceiptDuplicate
import co.asssie.qrlibre.receipt.findLocalReceiptDuplicate
import co.asssie.qrlibre.receipt.receiptChannelFromSource
import co.asssie.qrlibre.receipt.recordReceiptInHistory
import com.journeyapps.barcodescanner.ScanOptions

/** What one receipt validation ended up doing. */
internal sealed interface ReceiptOutcome {
    data class Registered(val amountMinor: Long) : ReceiptOutcome
    data class Duplicate(val channel: ReceiptChannel?) : ReceiptOutcome
    object Failed : ReceiptOutcome
    object Unavailable : ReceiptOutcome
    object Unauthorized : ReceiptOutcome
    object UpgradeRequired : ReceiptOutcome
}

/** Scanner options for the Nequi receipt QR; the QR text is never logged. */
internal fun receiptScanOptions(context: Context): ScanOptions =
    ScanOptions()
        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
        .setPrompt(context.getString(R.string.receipt_validation_scan_prompt))
        .setBeepEnabled(false)
        .setOrientationLocked(false)

/**
 * Verifies the scanned QR with the backend and records a new payment. The QR
 * contents and the device token are only sent in the request; neither is
 * logged or shown on screen.
 */
internal suspend fun validateReceipt(
    context: Context,
    client: BackendClient,
    token: String,
    contents: String,
): ReceiptOutcome {
    val verified = client.verifyReceipt(token, contents)
    return when (verified) {
        ReceiptVerifyResult.Invalid -> ReceiptOutcome.Failed
        ReceiptVerifyResult.Unauthorized -> ReceiptOutcome.Unauthorized
        ReceiptVerifyResult.UpgradeRequired -> ReceiptOutcome.UpgradeRequired
        ReceiptVerifyResult.Unavailable -> ReceiptOutcome.Unavailable
        is ReceiptVerifyResult.Duplicate -> {
            announceReceiptDuplicate(context)
            ReceiptOutcome.Duplicate(
                receiptChannelFromSource(verified.payment.duplicateSource),
            )
        }
        is ReceiptVerifyResult.Valid -> {
            val payment = verified.payment
            val now = System.currentTimeMillis()
            val occurredAtMs = observationEpochMillis(payment.occurredAt, now)
            val captures = CapturesDb.get(context).recentCaptures(1000)
            val observations = EmailObservationsDb.get(context).recent(500)
            val local = findLocalReceiptDuplicate(
                amountMinor = payment.amountMinor,
                occurredAtMs = occurredAtMs,
                captures = captures,
                observations = observations,
            )
            if (local != null) {
                announceReceiptDuplicate(context)
                ReceiptOutcome.Duplicate(local.channel)
            } else {
                when (val registered = client.registerReceipt(token, contents)) {
                    is ReceiptRegisterResult.Created -> {
                        if (recordReceiptInHistory(context, registered.observation)) {
                            announceReceipt(context, registered.observation)
                        }
                        ReceiptOutcome.Registered(registered.observation.amountMinor)
                    }
                    is ReceiptRegisterResult.Duplicate -> {
                        announceReceiptDuplicate(context)
                        ReceiptOutcome.Duplicate(
                            receiptChannelFromSource(registered.observation.source),
                        )
                    }
                    ReceiptRegisterResult.Invalid -> ReceiptOutcome.Failed
                    ReceiptRegisterResult.Unauthorized -> ReceiptOutcome.Unauthorized
                    ReceiptRegisterResult.UpgradeRequired -> ReceiptOutcome.UpgradeRequired
                    ReceiptRegisterResult.Unavailable -> ReceiptOutcome.Unavailable
                }
            }
        }
    }
}

/** Modal shown over the current screen with the scan result. */
@Composable
internal fun ReceiptResultDialog(
    outcome: ReceiptOutcome,
    onDismiss: () -> Unit,
) {
    val title: String?
    val body: String
    val danger: Boolean
    when (outcome) {
        is ReceiptOutcome.Registered -> {
            title = stringResource(R.string.receipt_validation_result_registered_title)
            body = stringResource(
                R.string.receipt_validation_result_registered_body,
                formatCop(outcome.amountMinor),
            )
            danger = false
        }
        is ReceiptOutcome.Duplicate -> {
            title = stringResource(R.string.receipt_validation_result_duplicate_title)
            body = outcome.channel?.let { channel ->
                stringResource(
                    R.string.receipt_validation_result_duplicate_channel,
                    stringResource(receiptChannelLabelRes(channel)),
                )
            } ?: stringResource(R.string.receipt_validation_result_duplicate_body)
            danger = false
        }
        ReceiptOutcome.Failed -> {
            title = stringResource(R.string.receipt_validation_result_failed_title)
            body = stringResource(R.string.receipt_validation_result_failed_body)
            danger = true
        }
        ReceiptOutcome.Unavailable -> {
            title = null
            body = stringResource(R.string.receipt_validation_unavailable)
            danger = true
        }
        ReceiptOutcome.Unauthorized -> {
            title = null
            body = stringResource(R.string.receipt_validation_unauthorized)
            danger = true
        }
        ReceiptOutcome.UpgradeRequired -> {
            title = null
            body = stringResource(R.string.validation_upgrade_required)
            danger = true
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = if (title != null) {
            { Text(title) }
        } else {
            null
        },
        text = {
            Text(
                text = body,
                color = if (danger) QrLibreColors.DangerText else MaterialTheme.colorScheme.onSurface,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.app_notice_dismiss))
            }
        },
    )
}

/** Modal shown when the receipt scan runs before this phone is linked. */
@Composable
internal fun ReceiptUnpairedDialog(
    onOpenValidation: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.receipt_validation_unpaired_title)) },
        text = { Text(stringResource(R.string.receipt_validation_unpaired_body)) },
        confirmButton = {
            TextButton(onClick = onOpenValidation) {
                Text(stringResource(R.string.receipt_validation_open_validation))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.app_notice_dismiss))
            }
        },
    )
}

private fun receiptChannelLabelRes(channel: ReceiptChannel): Int = when (channel) {
    ReceiptChannel.EMAIL -> R.string.receipt_validation_channel_email
    ReceiptChannel.NOTIFICATION -> R.string.receipt_validation_channel_notification
    ReceiptChannel.RECEIPT -> R.string.receipt_validation_channel_receipt
}
