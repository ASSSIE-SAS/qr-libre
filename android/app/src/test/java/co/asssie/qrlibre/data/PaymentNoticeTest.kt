package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentNoticeTest {

    // Shape of the Nequi push captured on the device: thousands use ".",
    // there are no decimals, and the sentence period follows the amount.
    private val nequiPackage = "com.nequi.MobileApp"
    private val breBTitle = "Te enviaron plata por Bre-B"
    private val sampleBody = "Te enviaron \$1.000. Entra a tu app y revisa tu saldo."

    private fun parse(
        packageName: String = nequiPackage,
        title: String = breBTitle,
        body: String = sampleBody,
    ): PaymentNotice? = parsePaymentNotice(packageName, title, body)

    @Test
    fun parsesTheRealNequiBreBSample() {
        val notice = parse()

        assertEquals(PaymentNotice(provider = "Nequi", amountMinor = 100_000L, rawAmount = "1.000"), notice)
    }

    @Test
    fun announcesOneThousandPesosWithoutSeparators() {
        assertEquals("Pago recibido, 1000 pesos", spokenAmount(parse()!!))
    }

    @Test
    fun announcesThirtyFiveThousandPesosWithoutSeparators() {
        val notice = parse(body = "Te enviaron \$35.000. Entra a tu app y revisa tu saldo.")

        assertEquals(3_500_000L, notice!!.amountMinor)
        assertEquals("35.000", notice.rawAmount)
        assertEquals("Pago recibido, 35000 pesos", spokenAmount(notice))
    }

    @Test
    fun announcesAMillionsGroupingWithoutSeparatorsEither() {
        val notice = parse(body = "Te enviaron \$1.250.000. Entra a tu app y revisa tu saldo.")

        assertEquals(125_000_000L, notice!!.amountMinor)
        assertEquals("Pago recibido, 1250000 pesos", spokenAmount(notice))
    }

    @Test
    fun acceptsAnAmountThatEndsTheBody() {
        assertEquals(100_000L, parse(body = "Te enviaron \$1.000.")!!.amountMinor)
    }

    @Test
    fun rejectsADifferentTitle() {
        assertNull(parse(title = "Te llegó una transferencia"))
    }

    @Test
    fun rejectsABodyWithRecibisteInsteadOfTeEnviaron() {
        assertNull(parse(body = "Recibiste \$1.000. Entra a tu app y revisa tu saldo."))
    }

    @Test
    fun rejectsADebitBodyEvenWithTheMatchingPrefix() {
        assertNull(parse(body = "Te enviaron \$1.000. Débito de tu cuenta."))
        assertNull(parse(body = "Te enviaron \$1.000. Debito de tu cuenta."))
    }

    @Test
    fun rejectsMalformedGrouping() {
        assertNull(parse(body = "Te enviaron \$1.00.0. Entra a tu app y revisa tu saldo."))
        assertNull(parse(body = "Te enviaron \$1.0000. Entra a tu app y revisa tu saldo."))
        assertNull(parse(body = "Te enviaron \$12.34. Entra a tu app y revisa tu saldo."))
    }

    @Test
    fun rejectsANumberWithAComma() {
        assertNull(parse(body = "Te enviaron \$1,000. Entra a tu app y revisa tu saldo."))
        assertNull(parse(body = "Te enviaron \$1.000,50. Entra a tu app y revisa tu saldo."))
    }

    @Test
    fun rejectsZeroAndAnEmptyAmount() {
        assertNull(parse(body = "Te enviaron \$0. Entra a tu app y revisa tu saldo."))
        assertNull(parse(body = "Te enviaron \$0.000. Entra a tu app y revisa tu saldo."))
        assertNull(parse(body = "Te enviaron \$. Entra a tu app y revisa tu saldo."))
    }

    @Test
    fun rejectsANumberWithoutTheSentencePeriod() {
        assertNull(parse(body = "Te enviaron \$1.000 Entra a tu app y revisa tu saldo."))
    }

    @Test
    fun neverMatchesANonNequiPackageEvenWithIdenticalText() {
        assertNull(parse(packageName = "com.nequi.MobileApp.debug"))
        assertNull(parse(packageName = "com.bancolombia.app"))
        assertNull(parse(packageName = ""))
    }

    @Test
    fun rejectsBlankOrUnrelatedText() {
        assertNull(parse(title = "", body = ""))
        assertNull(parse(body = "Te enviaron plata. Entra a tu app y revisa tu saldo."))
    }

    @Test
    fun theSpokenAmountNeverClaimsAConfirmation() {
        listOf(
            parse()!!,
            parse(body = "Te enviaron \$35.000. Entra a tu app y revisa tu saldo.")!!,
        ).forEach { notice ->
            val spoken = spokenAmount(notice).lowercase()
            assertFalse("must not claim a confirmation: $spoken", spoken.contains("confirm"))
        }
    }
}
