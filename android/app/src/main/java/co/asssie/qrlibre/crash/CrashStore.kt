package co.asssie.qrlibre.crash

import java.io.File

/** Reads, writes and clears the last crash report without touching Android. */
internal class CrashStore(private val file: File) {
    fun read(): String? = runCatching {
        if (file.isFile) file.readText().ifBlank { null } else null
    }.getOrNull()

    fun write(report: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(report)
        }
    }

    fun clear() {
        runCatching { file.delete() }
    }
}

internal fun crashFile(filesDir: File): File = File(filesDir, "crash/last-crash.txt")
