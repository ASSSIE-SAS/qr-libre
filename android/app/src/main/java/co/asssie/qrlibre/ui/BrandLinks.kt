package co.asssie.qrlibre.ui

import android.content.Context
import android.content.Intent
import android.net.Uri

internal const val TIKTOK_URL = "https://www.tiktok.com/@devconhijos"
internal const val TIKTOK_HANDLE = "@devconhijos"

/** Opens the creator's TikTok channel; fixed HTTPS link, only on user tap. */
internal fun openTikTok(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TIKTOK_URL))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
    }
}
