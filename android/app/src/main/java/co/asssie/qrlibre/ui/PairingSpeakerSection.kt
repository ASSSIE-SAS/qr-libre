package co.asssie.qrlibre.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.pairing.CaptureFrame
import co.asssie.qrlibre.pairing.PairingSummary
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.pairing.SpeakerUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SpeakerSection(
    summary: PairingSummary,
    receiverState: SpeakerUiState,
    scanError: Boolean,
    bluetoothNeedsPermission: Boolean,
    onRequestBluetooth: () -> Unit,
    notificationNeedsPermission: Boolean,
    onRequestNotifications: () -> Unit,
    onScan: () -> Unit,
    onUnpair: () -> Unit,
) {
    PairingStatusLine(summary)
    if (summary.canUnpair) {
        Spacer(Modifier.height(10.dp))
        UnpairButton(onUnpair)
    }
    if (bluetoothNeedsPermission) {
        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = stringResource(R.string.pairing_bluetooth_permission_title),
            body = stringResource(R.string.pairing_speaker_permission_body),
            action = stringResource(R.string.pairing_bluetooth_permission_action),
            onRequest = onRequestBluetooth,
        )
    }
    if (notificationNeedsPermission) {
        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = stringResource(R.string.pairing_speaker_notification_permission_title),
            body = stringResource(R.string.pairing_speaker_notification_permission_body),
            action = stringResource(R.string.pairing_speaker_notification_permission_action),
            onRequest = onRequestNotifications,
        )
        Text(
            text = stringResource(R.string.pairing_speaker_notification_hidden),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    Spacer(Modifier.height(12.dp))
    SpeakerLinkLine(receiverState.connection)
    // One peer is the limit: once this phone is paired there is nothing left to
    // scan, so the action and its guidance only appear while unpaired.
    if (summary.showsScanAction) {
        Spacer(Modifier.height(12.dp))
        FlatCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onScan,
                    enabled = summary.scanEnabled,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pairing_scan),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(
                    text = stringResource(R.string.pairing_scan_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (scanError) {
                    Text(
                        text = stringResource(R.string.pairing_scan_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    Text(
                        text = stringResource(R.string.pairing_speaker_android_11),
                        style = MaterialTheme.typography.bodySmall,
                        color = QrLibreColors.DangerText,
                    )
                }
            }
        }
    }
    if (summary.paired) {
        Spacer(Modifier.height(16.dp))
        SpeakerLastMessage(receiverState)
        if (receiverState.droppedFrames > 0) {
            Text(
                text =
                    stringResource(
                        R.string.pairing_speaker_dropped,
                        receiverState.droppedFrames,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
    Text(
        text = stringResource(R.string.pairing_speaker_open_notice),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp),
    )
}

/** One line for the live link, with the colour the rest of the app uses. */
@Composable
internal fun SpeakerLinkLine(connection: SpeakerConnection) {
    val text =
        when (connection) {
            SpeakerConnection.IDLE -> stringResource(R.string.pairing_speaker_link_idle)
            SpeakerConnection.CONNECTING -> stringResource(R.string.pairing_speaker_link_connecting)
            SpeakerConnection.CONNECTED -> stringResource(R.string.pairing_speaker_link_connected)
            SpeakerConnection.DISCONNECTED -> stringResource(R.string.pairing_speaker_link_disconnected)
        }
    val dotColor =
        when (connection) {
            SpeakerConnection.CONNECTED -> QrLibreColors.Green
            SpeakerConnection.DISCONNECTED -> QrLibreColors.DangerText
            SpeakerConnection.IDLE, SpeakerConnection.CONNECTING -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The last frame that passed signature verification. An unverified frame never
 * reaches this card; the dropped counter below it is the only trace it leaves.
 */
@Composable
internal fun SpeakerLastMessage(receiverState: SpeakerUiState) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.pairing_speaker_last_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val message = receiverState.lastMessage
            if (message == null) {
                Text(
                    text = stringResource(R.string.pairing_speaker_no_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SpeakerMessageBody(message)
            }
        }
    }
}

@Composable
internal fun SpeakerMessageBody(message: CaptureFrame) {
    Text(
        text =
            stringResource(
                R.string.pairing_speaker_last_meta,
                message.app,
                speakerTime(message.epochMs),
            ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // The wire carries no title or body. Only a parsed credit has an amount;
    // everything else stays silent here too.
    message.amountMinor?.takeIf { it > 0 }?.let { amount ->
        Text(
            text = formatCop(amount),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

internal fun speakerTime(epochMs: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
