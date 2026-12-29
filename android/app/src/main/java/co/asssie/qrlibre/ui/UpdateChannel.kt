package co.asssie.qrlibre.ui

import android.content.Context
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.data.network.AppVersionInfo

/**
 * Whether [info] deserves an update prompt over [current].
 *
 * The backend announces GitHub releases, which can be ahead of Google Play. A
 * Play build therefore only speaks up when [current] is below the minimum the
 * server accepts; Play delivers every optional update on its own.
 */
internal fun announcesUpdate(
    info: AppVersionInfo,
    current: String,
    playStore: Boolean = BuildConfig.PLAY_STORE,
): Boolean = isNewerVersion(if (playStore) info.minimum else info.latest, current)

/** The running edition's page on Google Play. */
internal fun playListingUrl(applicationId: String = BuildConfig.APPLICATION_ID): String =
    "https://play.google.com/store/apps/details?id=$applicationId"

/** Opens this app's Google Play page, in the Play app when it is installed. */
internal fun openPlayListing(context: Context) = openUpdate(context, playListingUrl())
