package co.asssie.qrlibre.ext

import androidx.compose.runtime.Composable

/** Result of a signed call to the app backend. */
data class ReceiptHttpResponse(val code: Int, val body: String)

/** One payment alert already captured locally by the app. */
data class ReceiptAlert(
    val provider: String,
    val amountMinor: Long,
    val epochMs: Long,
    val channel: String,
)

/** Services the public core lends to an extension without knowing its features. */
interface ReceiptExtensionHost {
    fun hasDeviceToken(): Boolean
    suspend fun signedPost(path: String, body: String): ReceiptHttpResponse?
    suspend fun recentAlerts(): List<ReceiptAlert>
}

/**
 * Loaded through ServiceLoader from the premium module. The public build has no
 * implementation, so the core never references premium code.
 */
interface QrLibreExtension {
    val id: String

    @Composable
    fun ReceiptValidationEntry(host: ReceiptExtensionHost)

    /** Optional localized disclosure appended to the privacy page. */
    @Composable
    fun PrivacyDisclosure(): ExtensionDisclosure? = null
}

/** A localized privacy disclosure contributed by an extension. */
data class ExtensionDisclosure(
    val title: String,
    val body: String,
)
