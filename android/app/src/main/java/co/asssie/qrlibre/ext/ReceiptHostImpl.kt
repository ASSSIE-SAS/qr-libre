package co.asssie.qrlibre.ext

import android.content.Context
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.attest.ensureDeviceAttestation
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import co.asssie.qrlibre.email.EMAIL_CURRENCY
import co.asssie.qrlibre.email.isCreditObservation
import co.asssie.qrlibre.email.observationEpochMillis
import co.asssie.qrlibre.receipt.announceDuplicateReceipt
import co.asssie.qrlibre.receipt.announceValidatedReceipt

private const val CAPTURE_LIMIT = 1000
private const val OBSERVATION_LIMIT = 500

internal class ReceiptHostImpl(
    private val context: Context,
) : ReceiptExtensionHost {
    override fun hasDeviceToken(): Boolean = DeviceTokenStore(context).load() != null

    override suspend fun announceReceipt(receipt: ValidatedReceipt) {
        announceValidatedReceipt(context, receipt)
    }

    override suspend fun announceReceiptDuplicate() {
        announceDuplicateReceipt(context)
    }

    override suspend fun signedPost(
        path: String,
        body: String,
    ): ReceiptHttpResponse? {
        val stored = DeviceTokenStore(context).load()
        val client = BackendClient(signer = DeviceAttestation(context))
        val response =
            if (stored == null) {
                null
            } else {
                runCatching { ensureDeviceAttestation(context, client, stored.deviceId, stored.token) }
                client.signedPostRaw(stored.token, path, body)
            }
        return response?.let { (code, responseBody) -> ReceiptHttpResponse(code, responseBody) }
    }

    override suspend fun recentAlerts(): List<ReceiptAlert> = captureAlerts() + observationAlerts()

    private fun captureAlerts(): List<ReceiptAlert> =
        CapturesDb.get(context).recentCaptures(CAPTURE_LIMIT).mapNotNull { capture ->
            val credit =
                classifyNotice(capture.packageName, capture.title, capture.body) == NoticeKind.CREDIT
            val notice =
                if (credit) {
                    parsePaymentNotice(capture.packageName, capture.title, capture.body)
                } else {
                    null
                }
            notice?.let {
                ReceiptAlert(it.provider, it.amountMinor, capture.epochMs, channelOf(capture.source))
            }
        }

    private fun observationAlerts(): List<ReceiptAlert> =
        EmailObservationsDb.get(context).recent(OBSERVATION_LIMIT).mapNotNull { observation ->
            val valid =
                isCreditObservation(observation) &&
                    observation.status == ObservationStatus.VERIFIED &&
                    observation.currency.trim() == EMAIL_CURRENCY
            val epochMs = if (valid) observationEpochMillis(observation.occurredAt, 0L) else 0L
            if (epochMs > 0L) {
                ReceiptAlert(observation.provider, observation.amountMinor, epochMs, "email")
            } else {
                null
            }
        }

    private fun channelOf(source: CaptureSource): String =
        when (source) {
            CaptureSource.EMAIL -> "email"
            CaptureSource.RECEIPT -> "receipt"
            else -> "notification"
        }
}
