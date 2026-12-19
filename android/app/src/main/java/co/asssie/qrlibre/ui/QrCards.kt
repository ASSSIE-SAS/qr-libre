package co.asssie.qrlibre.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun QrEmptyCard(
    pasteOpen: Boolean,
    pasteText: String,
    invalid: Boolean,
    importError: ImportError,
    onScan: () -> Unit,
    onPasteToggle: () -> Unit,
    onPasteTextChange: (String) -> Unit,
    onSavePaste: () -> Unit,
    onImport: () -> Unit,
) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(QrLibreColors.LimeSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_qr),
                    contentDescription = null,
                    tint = QrLibreColors.OnLimeSoft,
                    modifier = Modifier.size(36.dp),
                )
            }
            Text(
                text = stringResource(R.string.breb_qr_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onScan,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_camera),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.breb_qr_scan),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            OutlinedButton(
                onClick = onPasteToggle,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_clipboard),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.breb_qr_paste),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            OutlinedButton(
                onClick = onImport,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_image),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.breb_qr_import),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (pasteOpen) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = { onPasteTextChange(it) },
                        label = { Text(stringResource(R.string.breb_qr_paste_label)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = onSavePaste,
                        enabled = pasteText.isNotBlank(),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = QrLibreColors.Lime,
                                contentColor = QrLibreColors.OnLime,
                                disabledContainerColor = QrLibreColors.Divider,
                                disabledContentColor = QrLibreColors.Muted,
                            ),
                    ) {
                        Text(
                            text = stringResource(R.string.breb_qr_save),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            if (invalid) {
                InvalidLine()
            }
            if (importError != ImportError.NONE) {
                ImportErrorLine(importError)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.breb_qr_empty_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun QrStoredCard(
    storedCode: String,
    invalid: Boolean,
    importError: ImportError,
    onScan: () -> Unit,
    onDelete: () -> Unit,
) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LimeChip(text = stringResource(R.string.breb_qr_stored_label))
            var qr by remember(storedCode) { mutableStateOf<ImageBitmap?>(null) }
            var renderFailed by remember(storedCode) { mutableStateOf(false) }
            LaunchedEffect(storedCode) {
                val rendered =
                    withContext(Dispatchers.Default) {
                        runCatching { breBQrImage(storedCode) }.getOrNull()
                    }
                qr = rendered
                renderFailed = rendered == null
            }
            val renderedBitmap = qr
            if (renderFailed) {
                // A payload can pass the length checks and still be too
                // large for a QR symbol. Nothing is lost: the owner can
                // delete it.
                Text(
                    text = stringResource(R.string.breb_qr_render_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.DangerText,
                    textAlign = TextAlign.Center,
                )
            } else if (renderedBitmap != null) {
                Image(
                    bitmap = renderedBitmap,
                    contentDescription = stringResource(R.string.breb_qr_content_description),
                    modifier =
                        Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .padding(4.dp),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .padding(4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onScan,
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_camera),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.breb_qr_change),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                IconButton(
                    modifier =
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    onClick = onDelete,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trash),
                        contentDescription = stringResource(R.string.breb_qr_delete),
                        tint = QrLibreColors.DangerText,
                    )
                }
            }
            if (invalid) {
                InvalidLine()
            }
            if (importError != ImportError.NONE) {
                ImportErrorLine(importError)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.breb_qr_empty_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
