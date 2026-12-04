package co.asssie.qrlibre.crash

import java.net.URLEncoder

/**
 * Builds a crash report that can be attached to a prefilled GitHub issue.
 *
 * The throwable message is deliberately excluded: a parser error can carry the
 * notification text, which may contain payment data. Only the exception type
 * and stack frames are included, and the caller shows the issue to the owner
 * before it is submitted.
 */
internal object CrashReport {
    private const val MAX_BODY = 4_000
    private const val ISSUE_URL = "https://github.com/ASSSIE-SAS/qr-libre/issues/new"

    fun from(throwable: Throwable, appVersion: String, device: String, os: String): String {
        val frames = throwable.stackTrace.joinToString("\n") { "  at $it" }
        val report = buildString {
            appendLine("QR Libre crash report")
            appendLine("App: $appVersion")
            appendLine("Device: $device")
            appendLine("OS: Android $os")
            appendLine("Error: ${throwable::class.java.name}")
            appendLine("Stack:")
            append(frames)
        }
        return report.take(MAX_BODY)
    }

    fun issueUrl(report: String): String {
        val title = URLEncoder.encode("Crash report", "UTF-8")
        val body = URLEncoder.encode(report, "UTF-8")
        return "$ISSUE_URL?title=$title&body=$body"
    }
}
