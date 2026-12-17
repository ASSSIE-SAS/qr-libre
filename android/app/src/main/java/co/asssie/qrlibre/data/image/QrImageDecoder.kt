package co.asssie.qrlibre.data.image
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
 * Longest edge decoded in one pass. A 12 MP camera photo never fits under it,
 * so the image is subsampled before the first `Bitmap` is allocated: allocating
 * the full bitmap would decode tens of megabytes for a QR that a fraction of
 * that resolution still reads.
 */
internal const val QR_DECODE_MAX_EDGE = 1600

/**
 * Once the downsample ladder has brought the longest edge down to this size,
 * further passes would only shrink a QR that is already struggling.
 */
internal const val QR_DECODE_MIN_EDGE = 800

/**
 * Samples to try, sharpest first, for an image of [width] x [height].
 *
 * Images whose longest edge fits [QR_DECODE_MAX_EDGE] start at 1. Larger images
 * start at the first power of two whose subsampled edge is inside the bound, so
 * no pass ever allocates more than the bound allows. Later entries double the
 * sample only while the previous pass was still larger than
 * [QR_DECODE_MIN_EDGE]; a successful pass ends the ladder early in
 * [decodeQrFromImage].
 */
internal fun sampleLadder(width: Int, height: Int): List<Int> {
    if (width <= 0 || height <= 0) return listOf(1)
    val longest = maxOf(width, height)
    var sample = 1
    while (longest / sample > QR_DECODE_MAX_EDGE) {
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
 * is measured with [BitmapFactory.Options.inJustDecodeBounds] so only its
 * dimensions are read, then every pass allocates a subsampled bitmap whose
 * longest edge stays inside [QR_DECODE_MAX_EDGE]; only when a pass finds no QR
 * is the next, coarser sample tried. Each bitmap is recycled before the next
 * attempt.
 */
fun decodeQrFromImage(context: Context, uri: Uri): String? {
    // Shares and pickers hand over content:// URIs. A file:// or any other
    // scheme from another app could point the resolver at this app's own
    // private files, so it is refused before anything is opened.
    if (!isReadableImageScheme(uri.scheme)) return null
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

/**
 * Decodes one subsampled pass as RGB_565.
 *
 * The QR decoder only needs luminance, so the extra alpha channel of ARGB_8888
 * would double the allocation for nothing. The platform may still hand back an
 * ARGB bitmap for an image that carries transparency; the hint is honoured
 * whenever it applies.
 */
private fun readBitmap(context: Context, uri: Uri, sample: Int): Bitmap? = runCatching {
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    }
}.getOrNull()

/**
 * Only `content://` URIs are opened; the share sheet and pickers use no other.
 * The literal matches `ContentResolver.SCHEME_CONTENT` and keeps this check
 * testable on the JVM without the Android stubs.
 */
internal fun isReadableImageScheme(scheme: String?): Boolean =
    scheme.equals("content", ignoreCase = true)
