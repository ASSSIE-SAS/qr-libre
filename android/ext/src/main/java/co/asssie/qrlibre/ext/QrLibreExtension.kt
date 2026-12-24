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

/** A receipt the backend registered from a manual scan; the core owns the voice. */
data class ValidatedReceipt(
    val seq: Long,
    val provider: String,
    val amountMinor: Long,
    val currency: String,
    val occurredAt: String?,
)

/** Services the public core lends to an extension without knowing its features. */
interface ReceiptExtensionHost {
    fun hasDeviceToken(): Boolean
    suspend fun signedPost(path: String, body: String): ReceiptHttpResponse?
    suspend fun recentAlerts(): List<ReceiptAlert>
    suspend fun announceReceipt(receipt: ValidatedReceipt)
    suspend fun announceReceiptDuplicate()
}

/** Localized copy for the receipt-validation entry points hosted by the core. */
data class ReceiptEntryLabels(
    val homeAction: String? = null,
    val qrTitle: String? = null,
    val qrDetail: String? = null,
    val qrAction: String? = null,
)

/**
 * Loaded through ServiceLoader from the premium module. The public build has no
 * implementation, so the core never references premium code.
 */
interface QrLibreExtension {
    val id: String

    /** Localized labels for the optional receipt-validation entry points. */
    @Composable
    fun ReceiptEntryLabels(): ReceiptEntryLabels = ReceiptEntryLabels()

    /**
     * Floating receipt chooser and result dialog, hosted at the shell level so
     * the chooser can overlay the whole app.
     */
    @Composable
    fun ReceiptValidationOverlay(
        host: ReceiptExtensionHost,
        open: Boolean,
        onDismiss: () -> Unit,
    )

    /** Optional localized disclosure appended to the privacy page. */
    @Composable
    fun PrivacyDisclosure(): ExtensionDisclosure? = null
}

/** A localized privacy disclosure contributed by an extension. */
data class ExtensionDisclosure(
    val title: String,
    val body: String,
)
