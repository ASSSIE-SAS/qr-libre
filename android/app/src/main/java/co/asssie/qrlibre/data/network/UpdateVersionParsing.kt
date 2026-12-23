package co.asssie.qrlibre.data.network

import org.json.JSONException
import org.json.JSONObject

private val SHA256_HEX = Regex("^[0-9a-f]{64}$")
private const val MAX_UPDATE_NOTES = 3

/**
 * Parses the version endpoint body. Unknown or malformed optional fields
 * (notice, notes, apk) degrade to null/empty without losing the rest.
 */
internal fun parseAppVersion(
    body: String,
    edition: UpdateEdition,
): AppVersionInfo? =
    try {
        val item = JSONObject(body)
        val latest = item.string("latest_version")
        AppVersionInfo(
            minimum = item.string("minimum_version"),
            latest = latest,
            updateUrl = item.string("update_url"),
            message = item.string("message"),
            notice = parseAppNotice(item.optJSONObject("notice")),
            notes = parseUpdateNotes(item),
            apk = parseUpdateApk(item, edition, latest),
        )
    } catch (_: JSONException) {
        null
    }

/** Short release notes, trimmed, without blanks, at most three. */
internal fun parseUpdateNotes(item: JSONObject): List<String> {
    val array = item.optJSONArray("notes") ?: return emptyList()
    return (0 until array.length())
        .asSequence()
        .mapNotNull { index -> (array.opt(index) as? String)?.trim() }
        .filter { it.isNotEmpty() }
        .take(MAX_UPDATE_NOTES)
        .toList()
}

/**
 * APK metadata is accepted only when every field is trustworthy: the path
 * points to this edition and version on the fixed backend, the hash is 64
 * lowercase hex chars and the size is within the allowed range.
 */
internal fun parseUpdateApk(
    item: JSONObject,
    edition: UpdateEdition,
    latest: String,
): UpdateApk? {
    val apk = item.optJSONObject("apk") ?: return null
    val path = apk.optString("path")
    val sha256 = apk.optString("sha256")
    val size = apk.optLong("size", 0)
    val valid =
        path == expectedApkPath(edition, latest) &&
            SHA256_HEX.matches(sha256) &&
            size in 1..MAX_UPDATE_APK_BYTES
    return if (valid) UpdateApk(path = path, sha256 = sha256, size = size) else null
}

internal fun parseAppNotice(raw: JSONObject?): AppNotice? {
    if (raw == null) return null
    val id = raw.optString("id").trim()
    val text = raw.optString("text").trim()
    return if (id.isNotEmpty() && text.isNotEmpty()) AppNotice(id, text) else null
}
