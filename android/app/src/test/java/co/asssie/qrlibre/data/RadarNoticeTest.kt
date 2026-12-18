package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.domain.DAVIPLATA_PACKAGE
import co.asssie.qrlibre.domain.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.domain.RadarRecord
import co.asssie.qrlibre.domain.radarAccountForObservation
import co.asssie.qrlibre.domain.radarAccountForPaymentNotice
import co.asssie.qrlibre.domain.radarRecordForNotification
import co.asssie.qrlibre.domain.radarRecordForObservation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadarNoticeTest {
    private val body = "Te contamos que el envío de plata por \$500 fue exitoso. " +
        "Puedes revisar en tus movimientos el detalle del envío"

    private fun emailObservation(
        provider: String = "Bancolombia",
        amountMinor: Long = 20_000,
        direction: String = "debit",
        status: ObservationStatus = ObservationStatus.VERIFIED,
        occurredAt: String? = "2026-12-13T16:02:00-05:00",
        counterparty: String? = null,
    ) = EmailObservation(
        seq = 1,
        provider = provider,
        amountMinor = amountMinor,
        currency = "COP",
        occurredAt = occurredAt,
        status = status,
        direction = direction,
        counterparty = counterparty,
    )

    @Test fun verifiedNequiOutgoingBecomesRecord() {
        val r = radarRecordForNotification(NEQUI_PACKAGE, "Envío de plata exitoso", body, 1000L, true)!!
        assertEquals("nequi", r.entityKey)
        assertEquals("Nequi", r.displayName)
        assertEquals(50_000L, r.amountMinor)
        assertEquals(1000L, r.occurredAtMs)
        assertEquals("notification", r.source)
    }

    @Test fun unverifiedSignatureDoesNotSum() {
        assertNull(radarRecordForNotification(NEQUI_PACKAGE, "Envío de plata exitoso", body, 1000L, false))
    }

    @Test fun verifiedButNotADebitIsIgnored() {
        assertNull(radarRecordForNotification(NEQUI_PACKAGE, "Bre-B", "Te enviaron \$500.", 1000L, true))
    }

    @Test fun verifiedEmailDebitBecomesRecord() {
        val record = radarRecordForObservation(emailObservation(), 1_766_000_000_000L)
        assertEquals(
            RadarRecord(
                entityKey = "bancolombia",
                displayName = "Bancolombia",
                amountMinor = 20_000,
                occurredAtMs = 1_766_000_000_000L,
                source = "email",
            ),
            record,
        )
    }

    @Test fun emailCreditIsIgnored() {
        assertNull(
            radarRecordForObservation(
                emailObservation(direction = "credit"),
                1_766_000_000_000L,
            ),
        )
    }

    @Test fun unverifiedEmailDebitIsIgnored() {
        assertNull(
            radarRecordForObservation(
                emailObservation(status = ObservationStatus.UNVERIFIED),
                1_766_000_000_000L,
            ),
        )
    }

    @Test fun staleEmailDebitIsIgnored() {
        assertNull(
            radarRecordForObservation(
                emailObservation(status = ObservationStatus.STALE),
                1_766_000_000_000L,
            ),
        )
    }

    @Test fun unknownBankEmailDebitIsIgnored() {
        assertNull(
            radarRecordForObservation(
                emailObservation(provider = "Davivienda"),
                1_766_000_000_000L,
            ),
        )
    }

    @Test fun verifiedDaviplataIncomingNoticeRegistersAccount() {
        val account = radarAccountForPaymentNotice(
            DAVIPLATA_PACKAGE,
            "Daviplata",
            "Recibiste \$172 desde una cuenta Davivienda. Usalos para pagar, comprar y mucho más!",
            true,
        )!!
        assertEquals("daviplata", account.entityKey)
        assertEquals("Daviplata", account.displayName)
    }

    @Test fun verifiedDaviplataOutgoingBecomesRecord() {
        val record = radarRecordForNotification(
            DAVIPLATA_PACKAGE,
            "DaviPlata",
            "Pasaste \$100 a otro DaviPlata. Para saber mas, consulta tus movimientos.",
            2000L,
            true,
        )!!
        assertEquals("daviplata", record.entityKey)
        assertEquals("Daviplata", record.displayName)
        assertEquals(10_000L, record.amountMinor)
        assertEquals(2000L, record.occurredAtMs)
        assertEquals("notification", record.source)
    }

    @Test fun unverifiedDaviplataOutgoingIsIgnored() {
        assertNull(
            radarRecordForNotification(
                DAVIPLATA_PACKAGE,
                "DaviPlata",
                "Pasaste \$100 a otro DaviPlata. Para saber mas, consulta tus movimientos.",
                2000L,
                false,
            ),
        )
    }

    @Test fun verifiedNequiIncomingNoticeRegistersAccount() {
        val account = radarAccountForPaymentNotice(
            NEQUI_PACKAGE,
            "Bre-B",
            "Te enviaron \$500.",
            true,
        )!!
        assertEquals("nequi", account.entityKey)
        assertEquals("Nequi", account.displayName)
    }

    @Test fun mirroredEmailCreditCaptureRegistersBankAccount() {
        val account = radarAccountForPaymentNotice(
            EMAIL_MIRROR_PACKAGE,
            "Bancolombia",
            "Te enviaron \$500.",
            true,
        )!!
        assertEquals("bancolombia", account.entityKey)
        assertEquals("Bancolombia", account.displayName)
    }

    @Test fun unverifiedOrDebitNoticeDoesNotRegisterIncomingAccount() {
        assertNull(
            radarAccountForPaymentNotice(NEQUI_PACKAGE, "Bre-B", "Te enviaron \$500.", false),
        )
        assertNull(
            radarAccountForPaymentNotice(NEQUI_PACKAGE, "Envío de plata exitoso", body, true),
        )
    }

    @Test fun verifiedEmailCreditRegistersAccount() {
        val account = radarAccountForObservation(emailObservation(direction = "credit"))!!
        assertEquals("bancolombia", account.entityKey)
        assertEquals("Bancolombia", account.displayName)
    }

    @Test fun unverifiedOrUnknownBankEmailCreditDoesNotRegisterAccount() {
        assertNull(
            radarAccountForObservation(
                emailObservation(direction = "credit", status = ObservationStatus.UNVERIFIED),
            ),
        )
        assertNull(
            radarAccountForObservation(
                emailObservation(provider = "Davivienda", direction = "credit"),
            ),
        )
    }

    @Test fun verifiedEmailDebitKeepsTheRecipient() {
        val record = radarRecordForObservation(
            emailObservation(counterparty = "DESTINATARIO"),
            1_766_000_000_000L,
        )!!
        assertEquals("DESTINATARIO", record.counterparty)
    }
}
