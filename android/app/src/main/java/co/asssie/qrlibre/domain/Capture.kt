package co.asssie.qrlibre.domain
data class Capture(
    val id: Long,
    val packageName: String,
    val app: String,
    val title: String,
    val body: String,
    val epochMs: Long,
    val verdict: Verdict? = null,
    val source: CaptureSource = CaptureSource.NOTIFICATION,
    val verified: Boolean = false,
)
