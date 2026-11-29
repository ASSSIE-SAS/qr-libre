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

/**
 * Longest edge decoded at full resolution. A 1080x2400 screenshot and a
 * 4096x4096 photo are decoded as-is: the QR may be a small part of the frame,
 * and downsampling first is what made real screenshots unreadable.
 */
internal const val QR_DECODE_FULL_RES_EDGE = 4096

/**
 * Once the downsample ladder has brought the longest edge down to this size,
 * further passes would only shrink a QR that is already struggling.
 */
internal const val QR_DECODE_MIN_EDGE = 2048

/**
 * Samples to try, sharpest first, for an image of [width] x [height].
 *
 * Images up to [QR_DECODE_FULL_RES_EDGE] on the longest edge start at 1 so the
 * first attempt sees every pixel. Larger images start at the largest power of
 * two that keeps the decoded edge inside the bound, avoiding an out-of-memory
 * crash. Later entries double the sample only while the previous pass was
 * still larger than [QR_DECODE_MIN_EDGE]; a successful pass ends the ladder
 * early in [decodeQrFromImage].
 */
internal fun sampleLadder(width: Int, height: Int): List<Int> {
    if (width <= 0 || height <= 0) return listOf(1)
    val longest = maxOf(width, height)
    var sample = 1
    while (longest / sample > QR_DECODE_FULL_RES_EDGE) {
        sample *= 2
    }
    val ladder = mutableListOf(sample)
    while (longest / sample > QR_DECODE_MIN_EDGE) {
        sample *= 2
        ladder += sample
    }
    return ladder
}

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
 * is measured first, then decoded at full resolution when that stays inside
 * [QR_DECODE_FULL_RES_EDGE]; only when a pass finds no QR is the next, coarser
 * sample tried. Each bitmap is recycled before the next attempt.
 */
fun decodeQrFromImage(context: Context, uri: Uri): String? {
    val bounds = readImageBounds(context, uri) ?: return null
    for (sample in sampleLadder(bounds.outWidth, bounds.outHeight)) {
        val bitmap = readBitmap(context, uri, sample) ?: continue
        val text = try {
            decodeQrFromBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
        if (text != null) return text
    }
    return null
}

private fun readImageBounds(context: Context, uri: Uri): BitmapFactory.Options? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else bounds
}.getOrNull()

private fun readBitmap(context: Context, uri: Uri, sample: Int): Bitmap? = runCatching {
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    }
}.getOrNull()
