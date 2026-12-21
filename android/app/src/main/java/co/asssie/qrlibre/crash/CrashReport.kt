package co.asssie.qrlibre.crash

/**
 * Builds a crash report that can be copied and shared in the QR Libre community.
 *
 * The throwable message is deliberately excluded: a parser error can carry the
 * notification text, which may contain payment data. Only the exception type
 * and stack frames are included, and the caller shows the report to the owner
 * before it is shared.
 */
internal object CrashReport {
    const val MAX_BODY = 4_000
    const val COMMUNITY_URL = "https://chat.whatsapp.com/GMOSLnJEDTs5Z8kftsyPSX"

    fun from(
        throwable: Throwable,
        appVersion: String,
        device: String,
        os: String,
    ): String {
        val frames = throwable.stackTrace.joinToString("\n") { "  at $it" }
        val report =
            buildString {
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
}
