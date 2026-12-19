package co.asssie.qrlibre.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import co.asssie.qrlibre.pairing.pairingQrMatrix

/** The QR is rasterised once per payload; 1024px keeps the modules sharp. */
private const val QR_PIXELS = 1024

/**
 * Turns the QR matrix into a bitmap on the white card colour. Dark modules use
 * the near-black ink so the code keeps maximum contrast against `#FFFFFF` and
 * stays a standard dark-on-light code.
 */
internal fun pairingQrImage(encodedPayload: String) =
    pairingQrMatrix(encodedPayload, QR_PIXELS).let { matrix ->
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
