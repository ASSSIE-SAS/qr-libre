package co.asssie.qrlibre.data

import co.asssie.qrlibre.domain.DAVIPLATA_PACKAGE
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.domain.entityDisplayName
import co.asssie.qrlibre.domain.entityKeyForBank
import co.asssie.qrlibre.domain.entityKeyForPackage
import co.asssie.qrlibre.domain.parseDebitNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DebitNoticeTest {
    private val nequiBody = "Te contamos que el envío de plata por \$500 fue exitoso. " +
        "Puedes revisar en tus movimientos el detalle del envío"

    private val daviplataBody = "Pasaste \$100 a otro DaviPlata. Para saber mas, consulta tus movimientos."

    @Test fun parsesRealNequiOutgoingSample() {
        val d = parseDebitNotice(NEQUI_PACKAGE, "Envío de plata exitoso", nequiBody)!!
        assertEquals("nequi", d.entityKey)
        assertEquals(50_000L, d.amountMinor)
    }

    @Test fun parsesGroupedThousandsInNequiAmount() {
        val body = "Te contamos que el envío de plata por \$1.000 fue exitoso. " +
            "Puedes revisar en tus movimientos el detalle del envío"
        assertEquals(100_000L, parseDebitNotice(NEQUI_PACKAGE, "Envío de plata exitoso", body)!!.amountMinor)
    }

    @Test fun parsesRealDaviplataOutgoingSample() {
        val d = parseDebitNotice(DAVIPLATA_PACKAGE, "DaviPlata", daviplataBody)!!
        assertEquals("daviplata", d.entityKey)
        assertEquals(10_000L, d.amountMinor)
    }

    @Test fun parsesGroupedThousandsInDaviplataDebit() {
        val body = "Pasaste \$1.000 a otro DaviPlata. Para saber mas, consulta tus movimientos."
        assertEquals(
            100_000L,
            parseDebitNotice(DAVIPLATA_PACKAGE, "DaviPlata", body)!!.amountMinor,
        )
    }

    @Test fun usesDaviplataIncomingSampleAsNotADebit() {
        assertNull(
            parseDebitNotice(
                DAVIPLATA_PACKAGE,
                "DaviPlata",
                "Recibiste \$1.000 desde una cuenta Davivienda. Usalos para pagar, comprar y mucho más!",
            ),
        )
        assertNull(parseDebitNotice("com.otra.app", "DaviPlata", daviplataBody))
    }

    @Test fun rejectsCreditTextOtherPackageAndMissingAmount() {
        assertNull(parseDebitNotice(NEQUI_PACKAGE, "Bre-B", "Te enviaron \$500."))
        assertNull(parseDebitNotice("com.otra.app", "Envío de plata exitoso", nequiBody))
        assertNull(
            parseDebitNotice(NEQUI_PACKAGE, "Envío de plata exitoso", "El envío de plata fue exitoso."),
        )
    }

    @Test fun entityMappingCoversVerifiedProvidersAndEmailBanks() {
        assertEquals("nequi", entityKeyForPackage(NEQUI_PACKAGE))
        assertEquals("daviplata", entityKeyForPackage(DAVIPLATA_PACKAGE))
        assertNull(entityKeyForPackage("co.com.bancolombia.personas.superapp"))
        assertEquals("bancolombia", entityKeyForBank("Bancolombia"))
        assertEquals("nequi", entityKeyForBank("Nequi"))
        assertNull(entityKeyForBank("Otro Banco"))
        assertEquals("Nequi", entityDisplayName("nequi"))
        assertEquals("Daviplata", entityDisplayName("daviplata"))
        assertEquals("Bancolombia", entityDisplayName("bancolombia"))
    }
}
