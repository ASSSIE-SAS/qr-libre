package co.asssie.qrlibre.crash

import org.json.JSONObject
import java.io.File

/**
 * Body of `POST /v1/crashes` (#16). Like [CrashReport] it leaves out the
 * throwable message, which can carry notification text: only the exception
 * type and the stack frames go, and the backend redacts them again.
 */
internal object CrashUpload {
    const val MAX_STACK = 8_000
    private const val MAX_DEVICE = 80
    private const val MAX_TYPE = 120

    fun body(
        throwable: Throwable,
        appVersion: String,
        versionCode: Long,
        device: String,
    ): String? {
        val frames = throwable.stackTrace.joinToString("\n") { "at $it" }.take(MAX_STACK)
        if (frames.isBlank()) return null
        return JSONObject()
            .put("app_version", appVersion)
            .put("version_code", versionCode)
            .put("device", device.take(MAX_DEVICE))
            .put("exception_type", throwable::class.java.name.take(MAX_TYPE))
            .put("message", "")
            .put("stack_trace", frames)
            .toString()
    }
}

/** The crash waiting to be sent, kept apart from the one the dialog shows. */
internal fun pendingCrashUploadFile(filesDir: File): File = File(filesDir, "crash/pending-upload.json")
