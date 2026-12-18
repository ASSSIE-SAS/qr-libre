package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.network.AppNotice
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.domain.LegalGate
import java.net.URI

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
 * Whether this launch may ask the backend for a newer release.
 *
 * The check sends one request to ASSSIE SAS, so it only runs after the owner
 * accepted the legal version that discloses internet use. A phone in local
 * mode (no acceptance) keeps the network completely silent, as the data
 * policy promises.
 */
internal fun shouldCheckForUpdates(acceptedLegalVersion: Int): Boolean =
    LegalGate.canUseDataFeatures(acceptedLegalVersion)

/** The notice to show, or null when absent or already dismissed by id. */
internal fun noticeToShow(notice: AppNotice?, dismissedId: String?): AppNotice? =
    notice?.takeIf { it.id.isNotBlank() && it.text.isNotBlank() && it.id != dismissedId }

/** Re-show a dismissed optional update after a day, so it is never lost. */
internal const val UPDATE_PROMPT_REPEAT_MS = 24 * 60 * 60 * 1000L

internal fun promptDue(
    dismissedVersion: String?,
    dismissedAtMs: Long,
    latest: String,
    nowMs: Long,
): Boolean {
    if (dismissedVersion != latest) return true
    return dismissedAtMs <= 0L || nowMs - dismissedAtMs >= UPDATE_PROMPT_REPEAT_MS
}

/** Opens the validated release page; no other URL is ever opened. */
internal fun openUpdate(context: android.content.Context, url: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
    }
}

/**
 * Where to send the owner to download the new build.
 *
 * The backend may name a URL, but it is only trusted when it is an HTTPS link
 * on this project's GitHub releases with a `tag/` or `download/` segment and
 * no `.`, `..` or percent-encoded path segment. Anything else falls back to
 * the conventional tag link for the running edition. This keeps a compromised
 * version response from redirecting the owner to another host, a non-HTTPS
 * scheme, an intent handler or a path that escapes the releases directory.
 */
internal fun updateUrl(info: AppVersionInfo, lite: Boolean): String =
    trustedReleaseUrl(info.updateUrl) ?: editionReleaseUrl(info.latest, lite)

/**
 * The validated release URL, or null when [raw] is not exactly one of this
 * project's release paths.
 */
internal fun trustedReleaseUrl(raw: String): String? {
    val candidate = raw.trim()
    val uri = try {
        URI(candidate)
    } catch (_: Exception) {
        return null
    }
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    if (uri.host != "github.com") return null
    if (uri.userInfo != null || uri.port != -1) return null
    if (uri.rawQuery != null || uri.rawFragment != null) return null
    val path = uri.rawPath ?: return null
    // A percent-encoded octet could hide a dot segment (`%2e%2e`) or a path
    // separator (`%2f`), so no encoding is accepted inside the path.
    if (path.contains('%') || path.contains('\\')) return null
    if (!path.startsWith(RELEASES_PATH)) return null
    val segments = path.removePrefix(RELEASES_PATH).split('/')
    if (segments.size < 2) return null
    if (segments.first() != "tag" && segments.first() != "download") return null
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
    return candidate
}

/** The fixed release tag for [latest] on the running edition. */
private fun editionReleaseUrl(latest: String, lite: Boolean): String {
    val version = versionNumbers(latest).joinToString(".")
    val suffix = if (lite) "-lite-android" else "-android"
    return "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v$version$suffix"
}

private const val RELEASES_PATH = "/ASSSIE-SAS/qr-libre/releases/"
