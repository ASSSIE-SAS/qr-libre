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

internal class ReceiptHostImpl(private val context: Context) : ReceiptExtensionHost {
    override fun hasDeviceToken(): Boolean = DeviceTokenStore(context).load() != null

    override suspend fun signedPost(path: String, body: String): ReceiptHttpResponse? {
        val stored = DeviceTokenStore(context).load() ?: return null
        val client = BackendClient(signer = DeviceAttestation(context))
        runCatching { ensureDeviceAttestation(context, client, stored.deviceId, stored.token) }
        val (code, responseBody) = client.signedPostRaw(stored.token, path, body) ?: return null
        return ReceiptHttpResponse(code, responseBody)
    }

    override suspend fun recentAlerts(): List<ReceiptAlert> {
        val alerts = mutableListOf<ReceiptAlert>()
        for (capture in CapturesDb.get(context).recentCaptures(1000)) {
            if (classifyNotice(capture.packageName, capture.title, capture.body) != NoticeKind.CREDIT) continue
            val notice = parsePaymentNotice(capture.packageName, capture.title, capture.body) ?: continue
            val channel = when (capture.source) {
                CaptureSource.EMAIL -> "email"
                CaptureSource.RECEIPT -> "receipt"
                else -> "notification"
            }
            alerts.add(ReceiptAlert(notice.provider, notice.amountMinor, capture.epochMs, channel))
        }
        for (observation in EmailObservationsDb.get(context).recent(500)) {
            if (!isCreditObservation(observation)) continue
            if (observation.status != ObservationStatus.VERIFIED) continue
            if (observation.currency.trim() != EMAIL_CURRENCY) continue
            val epochMs = observationEpochMillis(observation.occurredAt, 0L)
            if (epochMs <= 0L) continue
            alerts.add(
                ReceiptAlert(
                    provider = observation.provider,
                    amountMinor = observation.amountMinor,
                    epochMs = epochMs,
                    channel = "email",
                ),
            )
        }
        return alerts
    }
}
