package co.asssie.qrlibre.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

/** Longest edge kept when a picked image has to be downsampled before decoding. */
internal const val QR_DECODE_MAX_EDGE = 2048

/**
 * The QR text in [bitmap], or null when the image has no readable QR.
 *
 * Only a QR symbol is considered. The decoded text is returned verbatim and is
 * never logged: it may be the owner's Bre-B code.
 */
fun decodeQrFromBitmap(bitmap: Bitmap): String? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    return runCatching {
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val binary = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels)))
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.CHARACTER_SET to "UTF-8",
        )
        MultiFormatReader().apply { setHints(hints) }.decode(binary).text
    }.getOrNull()
}

/**
 * Decodes the QR in the image behind [uri] without any storage permission.
 *
 * The photo picker (and a share) hands out a readable content URI. The image
 * is measured first and downsampled when it is larger than [QR_DECODE_MAX_EDGE]
 * so a modern camera picture does not need a full-size bitmap in memory.
 */
fun decodeQrFromImage(context: Context, uri: Uri): String? {
    val bitmap = readDownsampledBitmap(context, uri) ?: return null
    return try {
        decodeQrFromBitmap(bitmap)
    } finally {
        bitmap.recycle()
    }
}

/** Downsampling factor that keeps the longest edge at or below [maxEdge]. */
internal fun qrSampleSize(width: Int, height: Int, maxEdge: Int = QR_DECODE_MAX_EDGE): Int {
    if (width <= 0 || height <= 0 || maxEdge <= 0) return 1
    var sample = 1
    while (maxOf(width, height) / sample > maxEdge) {
        sample *= 2
    }
    return sample
}

private fun readDownsampledBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        // Not a readable image; the caller treats it like an image without a QR.
        null
    } else {
        val options = BitmapFactory.Options().apply {
            inSampleSize = qrSampleSize(bounds.outWidth, bounds.outHeight)
        }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }
}.getOrNull()
