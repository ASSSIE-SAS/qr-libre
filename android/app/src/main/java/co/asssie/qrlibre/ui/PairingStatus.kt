package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.pairing.PairingStatus
import co.asssie.qrlibre.pairing.PairingSummary

@Composable
internal fun PairingStatusLine(summary: PairingSummary) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (summary.paired) {
                                QrLibreColors.Green
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = pairingStatusText(summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
internal fun UnpairButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = QrLibreColors.DangerText),
    ) {
        Text(
            text = stringResource(R.string.pairing_unpair),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/**
 * Plain explanation plus the system request. Every permission here is
 * optional: Bluetooth off only stops the forward, and a hidden notification
 * only hides the visible handle, so the copy always says what still works.
 */
@Composable
internal fun PermissionCard(
    title: String,
    body: String,
    action: String,
    onRequest: () -> Unit,
) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onRequest,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
            ) {
                Text(
                    text = action,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

internal fun reconcileBluetooth(context: Context) {
    try {
        CaptureBroadcaster.get(context).start()
    } catch (_: Exception) {
        // Bluetooth is optional: the capture path never depends on it.
    }
}

/** The screen-level status line; the settings row has its own shorter copy. */
@Composable
internal fun pairingStatusText(summary: PairingSummary): String =
    when (summary.status) {
        PairingStatus.CAPTURE_UNPAIRED -> stringResource(R.string.pairing_status_capture_unpaired)
        PairingStatus.CAPTURE_PAIRED ->
            stringResource(R.string.pairing_status_capture_paired, summary.peerName.orEmpty())

        PairingStatus.SPEAKER_UNPAIRED -> stringResource(R.string.pairing_status_speaker_unpaired)
        PairingStatus.SPEAKER_PAIRED ->
            stringResource(R.string.pairing_status_speaker_paired, summary.peerName.orEmpty())
    }

/** One line for the Settings entry, independent of the full screen copy. */
@Composable
internal fun pairingSettingsDetail(summary: PairingSummary): String =
    when (summary.status) {
        PairingStatus.CAPTURE_UNPAIRED ->
            stringResource(R.string.pairing_settings_capture_unpaired)

        PairingStatus.CAPTURE_PAIRED ->
            stringResource(R.string.pairing_settings_capture_paired, summary.peerName.orEmpty())

        PairingStatus.SPEAKER_UNPAIRED ->
            stringResource(R.string.pairing_settings_speaker_unpaired)

        PairingStatus.SPEAKER_PAIRED ->
            stringResource(R.string.pairing_settings_speaker_paired, summary.peerName.orEmpty())
    }
