package co.asssie.qrlibre.data

import org.json.JSONArray
import org.json.JSONObject

/** A parsed backup: the valid captures and how many rows were unreadable. */
data class ParsedImport(val captures: List<Capture>, val invalid: Int)

/** Result of merging a parsed backup into the local table. */
data class ImportSummary(val imported: Int, val skipped: Int, val invalid: Int)

/**
 * Parses the JSON document produced by [exportCaptures]. A malformed document
 * yields no captures and one invalid row so the UI can say the file failed;
 * individual malformed rows are skipped without discarding the rest.
 */
fun parseImport(json: String): ParsedImport {
    val array = try {
        JSONArray(json.trim())
    } catch (_: Exception) {
        return ParsedImport(emptyList(), 1)
    }
    val captures = mutableListOf<Capture>()
    var invalid = 0
    for (index in 0 until array.length()) {
        val obj = array.optJSONObject(index)
        if (obj == null) {
            invalid++
            continue
        }
        val packageName = obj.optString("package", "")
        val app = obj.optString("app", "")
        val title = obj.optString("title", "")
        val body = obj.optString("body", "")
        val epochMs = obj.optLong("epoch_ms", -1L)
        if (packageName.isBlank() || app.isBlank() || epochMs <= 0L) {
            invalid++
            continue
        }
        val rawVerdict = obj.opt("verdict")
        val verdict = when (rawVerdict) {
            null, JSONObject.NULL -> null
            is String -> Verdict.fromWire(rawVerdict)
            else -> null
        }
        captures += Capture(
            id = 0,
            packageName = packageName,
            app = app,
            title = title,
            body = body,
            epochMs = epochMs,
            verdict = verdict,
            source = CaptureSource.IMPORTED,
            verified = false,
        )
    }
    return ParsedImport(captures, invalid)
}
