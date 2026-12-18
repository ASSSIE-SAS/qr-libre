package co.asssie.qrlibre.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ReceiptRegisterResult
import co.asssie.qrlibre.data.network.ReceiptVerifyResult
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.email.observationEpochMillis
import co.asssie.qrlibre.receipt.ReceiptChannel
import co.asssie.qrlibre.receipt.announceReceipt
import co.asssie.qrlibre.receipt.announceReceiptDuplicate
import co.asssie.qrlibre.receipt.findLocalReceiptDuplicate
import co.asssie.qrlibre.receipt.receiptChannelFromSource
import co.asssie.qrlibre.receipt.recordReceiptInHistory
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What one receipt validation ended up doing. */
internal sealed interface ReceiptOutcome {
    data class Registered(val amountMinor: Long) : ReceiptOutcome
    data class Duplicate(val channel: ReceiptChannel?) : ReceiptOutcome
    object Failed : ReceiptOutcome
    object Unavailable : ReceiptOutcome
    object Unauthorized : ReceiptOutcome
    object UpgradeRequired : ReceiptOutcome
}

/**
 * Scans the QR printed on a Nequi receipt and asks the backend to validate it.
 * The QR text and the device token are only sent in the request; neither is
 * logged or shown on screen.
 */
@Composable
internal fun ReceiptScreen(
    onBack: () -> Unit,
    onOpenValidation: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokenStore = remember(context) { DeviceTokenStore(context) }
    val client = remember { BackendClient() }
    var device by remember { mutableStateOf(tokenStore.load()) }
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<ReceiptOutcome?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        device = tokenStore.load()
    }

    fun validate(contents: String) {
        val stored = device ?: return
        if (busy) return
        busy = true
        outcome = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val verified = client.verifyReceipt(stored.token, contents)
                when (verified) {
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
                            when (val registered = client.registerReceipt(stored.token, contents)) {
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
            outcome = result
            busy = false
        }
    }

    val scanOptions = remember(context) {
        ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt(context.getString(R.string.receipt_validation_scan_prompt))
            .setBeepEnabled(false)
            .setOrientationLocked(false)
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents ?: return@rememberLauncherForActivityResult
        validate(contents)
    }
    val launchScan: () -> Unit = {
        if (!busy) {
            try {
                scan.launch(scanOptions)
            } catch (_: Exception) {
                outcome = ReceiptOutcome.Unavailable
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.receipt_validation_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.receipt_validation_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (device == null) {
                FlatCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.receipt_validation_unpaired_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.receipt_validation_unpaired_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onOpenValidation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.receipt_validation_open_validation))
                        }
                    }
                }
            } else {
                Button(
                    onClick = launchScan,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Text(
                        text = stringResource(
                            when {
                                busy -> R.string.receipt_validation_validating
                                outcome == null -> R.string.receipt_validation_scan
                                else -> R.string.receipt_validation_scan_again
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                val current = outcome
                if (current != null) {
                    ReceiptResultCard(current)
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun ReceiptResultCard(outcome: ReceiptOutcome) {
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
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (danger) QrLibreColors.DangerText else MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = if (title == null || danger) {
                    QrLibreColors.DangerText
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

private fun receiptChannelLabelRes(channel: ReceiptChannel): Int = when (channel) {
    ReceiptChannel.EMAIL -> R.string.receipt_validation_channel_email
    ReceiptChannel.NOTIFICATION -> R.string.receipt_validation_channel_notification
    ReceiptChannel.RECEIPT -> R.string.receipt_validation_channel_receipt
}
