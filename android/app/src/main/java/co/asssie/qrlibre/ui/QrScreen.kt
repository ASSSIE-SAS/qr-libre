package co.asssie.qrlibre.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.PairingStore
import co.asssie.qrlibre.pairing.pairingQrMatrix
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/** One rasterisation per payload; 1024px keeps the modules sharp. */
private const val BREB_QR_PIXELS = 1024

/**
 * The owner's own Bre-B collection code.
 *
 * With nothing stored the screen offers the two ways in: the same embedded
 * ZXing scanner the pairing screen uses, or pasting the bank's string. Once a
 * payload is stored it is painted as a large dark-on-white code and can be
 * replaced or removed. The payload is never parsed: whatever the bank issued
 * is what is stored and drawn.
 */
@Composable
internal fun QrScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { PairingStore(context) }
    var code by remember { mutableStateOf(store.breBCode()) }
    var pasteOpen by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }

    // The scanner activity owns the camera permission prompt, exactly as it
    // does on the pairing screen. A cancelled scan changes nothing.
    val scanOptions = remember(context) {
        ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt(context.getString(R.string.breb_qr_scan_prompt))
            .setBeepEnabled(false)
            .setOrientationLocked(false)
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents ?: return@rememberLauncherForActivityResult
        if (store.saveBreBCode(contents)) {
            code = store.breBCode()
            pasteOpen = false
            pasteText = ""
            invalid = false
        } else {
            invalid = true
        }
    }
    val launchScan: () -> Unit = {
        invalid = false
        try {
            scan.launch(scanOptions)
        } catch (_: Exception) {
            // No scanner activity to handle the request.
            invalid = true
        }
    }
    val savePasted: () -> Unit = {
        if (store.saveBreBCode(pasteText)) {
            code = store.breBCode()
            pasteOpen = false
            pasteText = ""
            invalid = false
        } else {
            invalid = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
    ) {
        QrHeader(
            showIntro = code == null,
            onOpenSettings = onOpenSettings,
        )
        Spacer(Modifier.height(20.dp))

        val storedCode = code
        if (storedCode == null) {
            Button(
                onClick = launchScan,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.breb_qr_scan),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            TextButton(
                onClick = {
                    pasteOpen = !pasteOpen
                    invalid = false
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.breb_qr_paste),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (pasteOpen) {
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = {
                        pasteText = it
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.breb_qr_paste_label)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = savePasted,
                    enabled = pasteText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.breb_qr_save),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            if (invalid) {
                InvalidLine()
            }
        } else {
            Text(
                text = stringResource(R.string.breb_qr_stored_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            val qr = remember(storedCode) {
                runCatching { breBQrImage(storedCode) }.getOrNull()
            }
            if (qr == null) {
                // A payload can pass the length checks and still be too large
                // for a QR symbol. Nothing is lost: the owner can delete it.
                Text(
                    text = stringResource(R.string.breb_qr_render_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.DangerText,
                )
            } else {
                Box(
                    modifier = Modifier
                        // The 24dp padding is the quiet zone; it is larger than
                        // the 16dp the code needs to stay scannable.
                        .widthIn(max = 512.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(QrLibreColors.Card)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = qr,
                        contentDescription = stringResource(R.string.breb_qr_content_description),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = launchScan) {
                    Text(
                        text = stringResource(R.string.breb_qr_change),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                TextButton(
                    onClick = {
                        store.clearBreBCode()
                        code = null
                        pasteOpen = false
                        pasteText = ""
                        invalid = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = QrLibreColors.DangerText,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.breb_qr_delete),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            if (invalid) {
                InvalidLine()
            }
        }
    }
}

/** Headline, the one muted explanation while empty, and the Settings gear. */
@Composable
private fun QrHeader(
    showIntro: Boolean,
    onOpenSettings: () -> Unit,
) {
    val settingsLabel = stringResource(R.string.settings_open)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.breb_qr_headline),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (showIntro) {
                Text(
                    text = stringResource(R.string.breb_qr_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(48.dp)
                .semantics {
                    contentDescription = settingsLabel
                },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun InvalidLine() {
    Text(
        text = stringResource(R.string.breb_qr_invalid),
        style = MaterialTheme.typography.bodySmall,
        color = QrLibreColors.DangerText,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/**
 * Renders the bank's payload on the white card colour. Dark modules use the
 * app's near-black ink, matching the pairing QR, so the code is a standard
 * dark-on-light symbol with maximum contrast.
 */
private fun breBQrImage(payload: String) =
    pairingQrMatrix(payload, BREB_QR_PIXELS).let { matrix ->
        val dark = QrLibreColorValues.Text.toInt()
        val light = QrLibreColorValues.Card.toInt()
        val pixels = IntArray(matrix.width * matrix.height)
        var index = 0
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[index++] = if (matrix.get(x, y)) dark else light
            }
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
