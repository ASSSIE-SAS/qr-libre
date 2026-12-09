package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.AppVersionInfo

/**
 * The numeric parts of a version, ignoring the edition suffix. `0.8.1-lite`
 * and `0.8.1` compare equal; the edition only changes the download URL.
 */
internal fun versionNumbers(version: String): List<Int> =
    version
        .substringBefore('-')
        .split('.')
        .map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

/** Whether [latest] is strictly newer than [current]. */
internal fun isNewerVersion(latest: String, current: String): Boolean {
    val newer = versionNumbers(latest)
    val running = versionNumbers(current)
    for (index in 0 until maxOf(newer.size, running.size)) {
        val left = newer.getOrElse(index) { 0 }
        val right = running.getOrElse(index) { 0 }
        if (left != right) return left > right
    }
    return false
}

/**
 * Where to send the owner to download the new build.
 *
 * The backend may name a URL, but it is only trusted when it points at this
 * project's releases on GitHub; anything else is ignored in favour of the
 * conventional tag link for the running edition. This keeps a compromised
 * version response from sending the owner to another domain, a non-HTTPS
 * scheme or an intent handler.
 */
internal fun updateUrl(info: AppVersionInfo, lite: Boolean): String {
    if (info.updateUrl.startsWith(TRUSTED_RELEASE_PREFIX)) return info.updateUrl
    val version = versionNumbers(info.latest).joinToString(".")
    val suffix = if (lite) "-lite-android" else "-android"
    return "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v$version$suffix"
}

private const val TRUSTED_RELEASE_PREFIX =
    "https://github.com/ASSSIE-SAS/qr-libre/releases/"
