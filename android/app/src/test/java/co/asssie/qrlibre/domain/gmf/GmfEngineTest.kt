package co.asssie.qrlibre.domain.gmf

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GmfEngineTest {
    private val rule = GmfRules.forYear(2026)!!
    private val bogota = ZoneId.of("America/Bogota")
    private val nowDec = 1_797_354_000_000L // 2026-12-15T17:00:00Z = 12:00 Bogotá
    private val dec5 = 1_796_256_000_000L   // 2026-12-05T12:00:00Z
    private val dec10 = 1_796_688_000_000L  // 2026-12-10T12:00:00Z

    private fun account(key: String, product: AccountProduct, marked: Boolean = false) =
        RadarAccount(key, key, product, marked)

    @Test fun limitsUseUvt2026WithArticle868Rounding() {
        assertEquals(18_331_000L, limitPesos(350, rule))
        assertEquals(3_404_000L, limitPesos(65, rule))
        assertEquals(17_430_000L, limitPesos(350, GmfRules.forYear(2025)!!))
        assertEquals(3_237_000L, limitPesos(65, GmfRules.forYear(2025)!!))
        assertNull(GmfRules.forYear(2024))
    }

    @Test fun corrientePaysFourPerThousandFromTheFirstPeso() {
        val summary = summarize(
            listOf(account("bancolombia", AccountProduct.CORRIENTE)),
            listOf(RadarDebit("bancolombia", 100_000_000L, dec5)),
            nowDec, rule,
        )
        val u = summary.usages.single()
        assertEquals(100_000_000L, u.spentMinor)
        assertEquals(400_000L, u.gmfMinor) // $4.000
        assertNull(u.limitMinor); assertNull(u.remainingMinor); assertTrue(u.configured)
        assertEquals(400_000L, summary.totalGmfMinor)
    }

    @Test fun ahorroMarkedStaysExemptUntil350UvtThenTaxesOnlyExcess() {
        val below = summarize(
            listOf(account("bancolombia", AccountProduct.AHORRO, marked = true)),
            listOf(RadarDebit("bancolombia", 1_000_000_000L, dec5)), // $10.000.000
            nowDec, rule,
        ).usages.single()
        assertEquals(0L, below.gmfMinor)
        assertEquals(1_833_100_000L, below.limitMinor)
        assertEquals(833_100_000L, below.remainingMinor)

        val above = summarize(
            listOf(account("bancolombia", AccountProduct.AHORRO, marked = true)),
            listOf(RadarDebit("bancolombia", 1_900_000_000L, dec5)), // $19.000.000
            nowDec, rule,
        ).usages.single()
        assertEquals(267_600L, above.gmfMinor) // $2.676 sobre $669.000
        assertEquals(0L, above.remainingMinor)
    }

    @Test fun markedAccountsShareOne350UvtLimitInChronologicalOrder() {
        val summary = summarize(
            listOf(
                account("a", AccountProduct.AHORRO, marked = true),
                account("b", AccountProduct.AHORRO, marked = true),
            ),
            listOf(
                RadarDebit("a", 1_000_000_000L, dec5),  // $10.000.000
                RadarDebit("b", 900_000_000L, dec10),   // $9.000.000
            ),
            nowDec, rule,
        )
        assertEquals(0L, summary.usages[0].gmfMinor)
        assertEquals(267_600L, summary.usages[1].gmfMinor)
        assertEquals(0L, summary.usages[0].remainingMinor)
        assertEquals(0L, summary.usages[1].remainingMinor)
        assertEquals(267_600L, summary.totalGmfMinor)
    }

    @Test fun bajoMontoHasItsOwn65UvtLimitPerAccount() {
        val below = summarize(
            listOf(account("nequi", AccountProduct.BAJO_MONTO)),
            listOf(RadarDebit("nequi", 100_000_000L, dec5)), // $1.000.000
            nowDec, rule,
        ).usages.single()
        assertEquals(0L, below.gmfMinor)
        assertEquals(240_400_000L, below.remainingMinor)

        val above = summarize(
            listOf(account("nequi", AccountProduct.BAJO_MONTO)),
            listOf(RadarDebit("nequi", 400_000_000L, dec5)), // $4.000.000
            nowDec, rule,
        ).usages.single()
        assertEquals(238_400L, above.gmfMinor) // $2.384 sobre $596.000
        assertEquals(0L, above.remainingMinor)
    }

    @Test fun unmarkedAhorroIsNotExempt() {
        val u = summarize(
            listOf(account("nequi", AccountProduct.AHORRO, marked = false)),
            listOf(RadarDebit("nequi", 100_000_000L, dec5)),
            nowDec, rule,
        ).usages.single()
        assertEquals(400_000L, u.gmfMinor)
        assertNull(u.limitMinor); assertNull(u.remainingMinor); assertTrue(u.configured)
    }

    @Test fun unconfiguredAccountShowsSpendWithoutGmf() {
        val u = summarize(
            listOf(account("bancolombia", AccountProduct.DESCONOCIDO)),
            listOf(RadarDebit("bancolombia", 100_000_000L, dec5)),
            nowDec, rule,
        ).usages.single()
        assertEquals(100_000_000L, u.spentMinor)
        assertEquals(0L, u.gmfMinor)
        assertNull(u.remainingMinor)
        assertFalse(u.configured)
    }

    @Test fun monthWindowUsesBogotaMidnight() {
        val w = monthWindow(nowDec, bogota)
        assertEquals(1_796_101_200_000L, w.startMs)          // 2026-12-01T05:00:00Z
        assertEquals(1_798_779_600_000L, w.endExclusiveMs)   // 2027-01-01T05:00:00Z

        val novLastSecond = summarize(
            listOf(account("nequi", AccountProduct.CORRIENTE)),
            listOf(RadarDebit("nequi", 100_000_000L, 1_796_101_199_000L)),
            nowDec, rule,
        ).usages.single()
        assertEquals(0L, novLastSecond.spentMinor)

        val decFirstSecond = summarize(
            listOf(account("nequi", AccountProduct.CORRIENTE)),
            listOf(RadarDebit("nequi", 100_000_000L, 1_796_101_200_000L)),
            nowDec, rule,
        ).usages.single()
        assertEquals(100_000_000L, decFirstSecond.spentMinor)
    }

    @Test fun emptyAccountsProduceZeroTotal() {
        val summary = summarize(emptyList(), emptyList(), nowDec, rule)
        assertEquals(0L, summary.totalGmfMinor)
        assertTrue(summary.usages.isEmpty())
    }
}
