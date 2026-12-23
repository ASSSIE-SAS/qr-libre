@file:Suppress("FunctionNaming", "ktlint:standard:function-naming")

package co.asssie.qrlibre.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.ext.QrLibreExtension
import co.asssie.qrlibre.ext.ReceiptHostImpl
import java.util.ServiceLoader

/** Action that opens the shell receipt chooser from Home and the QR tab. */
internal val LocalReceiptEntryAction = compositionLocalOf<(() -> Unit)?> { null }

private fun loadQrLibreExtension(): QrLibreExtension? = ServiceLoader.load(QrLibreExtension::class.java).firstOrNull()

/** Optional shortcut inside the home hero that opens the receipt chooser. */
@Composable
internal fun ReceiptHomeAction(onOpen: () -> Unit) {
    val extension = remember { loadQrLibreExtension() } ?: return
    val label = extension.ReceiptEntryLabels().homeAction?.takeIf { it.isNotBlank() } ?: return
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        LemonActionButton(iconRes = R.drawable.ic_qr, label = label, onClick = onOpen)
    }
}

/** Optional receipt card at the bottom of the QR tab. */
@Composable
internal fun ReceiptQrEntryCard(onOpen: () -> Unit) {
    val extension = remember { loadQrLibreExtension() } ?: return
    val labels = extension.ReceiptEntryLabels()
    val title = labels.qrTitle?.takeIf { it.isNotBlank() } ?: return
    Spacer(Modifier.height(16.dp))
    ReceiptQrCard(
        title = title,
        detail = labels.qrDetail.orEmpty(),
        action = labels.qrAction?.takeIf { it.isNotBlank() } ?: title,
        onOpen = onOpen,
    )
}

@Composable
private fun ReceiptQrCard(
    title: String,
    detail: String,
    action: String,
    onOpen: () -> Unit,
) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ReceiptQrAction(action = action, onOpen = onOpen)
        }
    }
}

@Composable
private fun ReceiptQrAction(
    action: String,
    onOpen: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpen,
                ).padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_qr),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Hosts the extension chooser and result dialog above the whole shell. */
@Composable
internal fun ReceiptValidationOverlayHost(state: QrLibreAppState) {
    val extension = remember { loadQrLibreExtension() } ?: return
    val host = remember(state.context) { ReceiptHostImpl(state.context) }
    extension.ReceiptValidationOverlay(
        host = host,
        open = state.showReceiptChooser,
        onDismiss = { state.showReceiptChooser = false },
    )
}
