package co.asssie.qrlibre.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri

private const val AVATAR_MAX_PX = 256
private const val AVATAR_SAMPLE_STEP = 2
private const val ROTATE_HALF_TURN = 180f
private const val ROTATE_QUARTER_TURN = 90f

internal data class AvatarTransform(
    val degrees: Float,
    val flipHorizontal: Boolean,
)

/** Rotation and flip of an EXIF orientation, or null when it is upright. */
internal fun avatarTransform(orientation: Int): AvatarTransform? =
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> AvatarTransform(0f, flipHorizontal = true)
        ExifInterface.ORIENTATION_ROTATE_180 -> AvatarTransform(ROTATE_HALF_TURN, flipHorizontal = false)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> AvatarTransform(ROTATE_HALF_TURN, flipHorizontal = true)
        ExifInterface.ORIENTATION_TRANSPOSE -> AvatarTransform(ROTATE_QUARTER_TURN, flipHorizontal = true)
        ExifInterface.ORIENTATION_ROTATE_90 -> AvatarTransform(ROTATE_QUARTER_TURN, flipHorizontal = false)
        ExifInterface.ORIENTATION_TRANSVERSE -> AvatarTransform(-ROTATE_QUARTER_TURN, flipHorizontal = true)
        ExifInterface.ORIENTATION_ROTATE_270 -> AvatarTransform(-ROTATE_QUARTER_TURN, flipHorizontal = false)
        else -> null
    }

private fun avatarSampleSize(bounds: BitmapFactory.Options): Int {
    var sample = AVATAR_SAMPLE_STEP
    val limit = AVATAR_MAX_PX * AVATAR_SAMPLE_STEP
    while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) {
        sample *= AVATAR_SAMPLE_STEP
    }
    return sample
}

private fun avatarOrientation(
    context: Context,
    uri: Uri,
): Int =
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

private fun applyAvatarOrientation(
    bitmap: Bitmap,
    orientation: Int,
): Bitmap {
    val transform = avatarTransform(orientation) ?: return bitmap
    val matrix =
        Matrix().apply {
            setRotate(transform.degrees)
            if (transform.flipHorizontal) postScale(-1f, 1f)
        }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/**
 * Decodes the picked image subsampled for the avatar and applies its EXIF
 * orientation, which [BitmapFactory] ignores.
 */
internal fun decodeAvatar(
    context: Context,
    uri: Uri,
): Bitmap? =
    runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // `decodeStream` returns null when only measuring, so the size in `bounds`
        // is the proof that the image could be read.
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val options = BitmapFactory.Options().apply { inSampleSize = avatarSampleSize(bounds) }
        val decoded =
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@runCatching null
        val oriented = applyAvatarOrientation(decoded, avatarOrientation(context, uri))
        if (oriented !== decoded) decoded.recycle()
        oriented
    }.getOrNull()
