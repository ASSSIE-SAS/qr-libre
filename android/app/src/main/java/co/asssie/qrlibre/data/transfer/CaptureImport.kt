package co.asssie.qrlibre.data.transfer
import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.json.JSONArray
import org.json.JSONObject
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.Verdict

/** A parsed backup: the valid captures and how many rows were unreadable. */
data class ParsedImport(val captures: List<Capture>, val invalid: Int)

/** Result of merging a parsed backup into the local table. */
data class ImportSummary(val imported: Int, val skipped: Int, val invalid: Int)

/** The largest backup document the app will read, in bytes (4 MiB). */
internal const val MAX_IMPORT_BYTES = 4 * 1024 * 1024

private const val IMPORT_CHUNK_BYTES = 8 * 1024

/**
 * Reads a backup stream up to [maxBytes]. A longer document returns null
 * before it can grow past the limit, so a hostile or corrupt file never
 * reaches the parser with an unbounded string in memory.
 */
internal fun readImportText(input: InputStream, maxBytes: Int = MAX_IMPORT_BYTES): String? {
    val buffer = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
    val chunk = ByteArray(IMPORT_CHUNK_BYTES)
    var total = 0
    while (true) {
        val read = input.read(chunk)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        buffer.write(chunk, 0, read)
    }
    return buffer.toString(Charsets.UTF_8.name())
}

/**
 * Parses the JSON document produced by [exportCaptures]. A malformed document
 * yields no captures and one invalid row so the UI can say the file failed;
 * individual malformed rows are skipped without discarding the rest.
 *
 * A document larger than [MAX_IMPORT_BYTES] is treated as malformed. The
 * verified flag travels with the row, so a backup of this phone's own verified
 * credits keeps contributing to "Hoy" after a reinstall while every unverified
 * row stays out of the total.
 */
fun parseImport(json: String): ParsedImport {
    if (json.length > MAX_IMPORT_BYTES) {
        return ParsedImport(emptyList(), 1)
    }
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
            verified = obj.optBoolean("verified", false),
        )
    }
    return ParsedImport(captures, invalid)
}
