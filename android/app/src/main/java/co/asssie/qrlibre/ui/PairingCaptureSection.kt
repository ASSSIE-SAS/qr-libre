package co.asssie.qrlibre.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.pairing.PairingPayload
import co.asssie.qrlibre.pairing.PairingSummary
import co.asssie.qrlibre.pairing.encode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CaptureSection(
    payload: PairingPayload?,
    summary: PairingSummary,
    onUnpair: () -> Unit,
    bluetoothNeedsPermission: Boolean,
    onRequestBluetooth: () -> Unit,
    announcementToggle: (@Composable () -> Unit)? = null,
) {
    PairingStatusLine(summary)
    if (announcementToggle != null) {
        Spacer(Modifier.height(12.dp))
        FlatCard(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
            ) {
                announcementToggle()
            }
        }
    }
    if (summary.canUnpair) {
        Spacer(Modifier.height(12.dp))
        UnpairButton(onUnpair)
    }
    if (bluetoothNeedsPermission) {
        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = stringResource(R.string.pairing_bluetooth_permission_title),
            body = stringResource(R.string.pairing_bluetooth_permission_body),
            action = stringResource(R.string.pairing_bluetooth_permission_action),
            onRequest = onRequestBluetooth,
        )
    }
    // One peer is the limit: a given code has nothing left to claim, so the QR
    // only appears while this phone is unpaired.
    if (!summary.showsQr) return
    if (payload == null) return

    val encodedPayload = remember(payload) { payload.encode() }
    var qr by remember(payload) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(encodedPayload) {
        qr =
            withContext(Dispatchers.Default) {
                runCatching { pairingQrImage(encodedPayload) }.getOrNull()
            }
    }
    // The QR carries the pairing secret: keep it out of screenshots, screen
    // recordings, casting and the recents thumbnail while it is on screen.
    SecureWindowWhileShown()
    Spacer(Modifier.height(12.dp))
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val rendered = qr
            if (rendered != null) {
                Image(
                    bitmap = rendered,
                    contentDescription = stringResource(R.string.pairing_qr_label),
                    modifier =
                        Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .padding(8.dp),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f),
                )
            }
            Text(
                text = stringResource(R.string.pairing_qr_name, payload.deviceName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.pairing_qr_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
