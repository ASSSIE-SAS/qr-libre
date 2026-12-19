package co.asssie.qrlibre.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.pairing.pairingQrMatrix

/** Headline and the Settings gear, matching the other root screens. */

/** One rasterisation per payload; 1024px keeps the modules sharp. */
private const val BREB_QR_PIXELS = 1024

@Composable
internal fun QrHeader(onOpenSettings: () -> Unit) {
    val settingsLabel = stringResource(R.string.settings_open)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.breb_qr_headline),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onOpenSettings,
            modifier =
                Modifier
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
internal fun InvalidLine() {
    Text(
        text = stringResource(R.string.breb_qr_invalid),
        style = MaterialTheme.typography.bodySmall,
        color = QrLibreColors.DangerText,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Why an imported image or a share was not stored. */
internal enum class ImportError {
    NONE,
    IMAGE,
    SHARE,
    SHARE_IMAGE,
}

@Composable
internal fun ImportErrorLine(error: ImportError) {
    Text(
        text =
            stringResource(
                when (error) {
                    ImportError.SHARE -> R.string.breb_share_invalid
                    ImportError.SHARE_IMAGE -> R.string.breb_share_image_unreadable
                    ImportError.IMAGE, ImportError.NONE -> R.string.breb_qr_import_invalid
                },
            ),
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
internal fun breBQrImage(payload: String) =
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
        Bitmap
            .createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
