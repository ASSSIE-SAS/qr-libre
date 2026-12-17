package co.asssie.qrlibre.data

import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.domain.radarRecordForNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadarNoticeTest {
    private val body = "Te contamos que el envío de plata por \$500 fue exitoso. " +
        "Puedes revisar en tus movimientos el detalle del envío"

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
}
