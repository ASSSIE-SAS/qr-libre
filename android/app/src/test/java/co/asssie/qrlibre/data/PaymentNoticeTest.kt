package co.asssie.qrlibre.data

import co.asssie.qrlibre.TestStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import co.asssie.qrlibre.domain.NoticeKind
import co.asssie.qrlibre.domain.PaymentNotice
import co.asssie.qrlibre.domain.classifyNotice
import co.asssie.qrlibre.domain.parsePaymentNotice
import co.asssie.qrlibre.domain.sanitizeSpokenMoney
import co.asssie.qrlibre.domain.spokenAmount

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
        assertEquals(
            "Aviso de pago, 1000 pesos",
            spokenAmount(parse()!!, TestStrings.spanishSpeech.paymentReceived),
        )
    }

    @Test
    fun announcesTheAmountInEveryShippedLanguage() {
        val notice = parse()!!

        assertEquals(
            "Aviso de pago, 1000 pesos",
            spokenAmount(notice, TestStrings.spanishSpeech.paymentReceived),
        )
        assertEquals(
            "Payment notice, 1000 pesos",
            spokenAmount(notice, TestStrings.englishSpeech.paymentReceived),
        )
        assertEquals(
            "付款通知，1000 比索",
            spokenAmount(notice, TestStrings.chineseSpeech.paymentReceived),
        )
    }

    @Test
    fun announcesThirtyFiveThousandPesosWithoutSeparators() {
        val notice = parse(body = "Te enviaron \$35.000. Entra a tu app y revisa tu saldo.")

        assertEquals(3_500_000L, notice!!.amountMinor)
        assertEquals("35.000", notice.rawAmount)
        assertEquals(
            "Aviso de pago, 35000 pesos",
            spokenAmount(notice, TestStrings.spanishSpeech.paymentReceived),
        )
    }

    @Test
    fun announcesAMillionsGroupingWithoutSeparatorsEither() {
        val notice = parse(body = "Te enviaron \$1.250.000. Entra a tu app y revisa tu saldo.")

        assertEquals(125_000_000L, notice!!.amountMinor)
        assertEquals(
            "Aviso de pago, 1250000 pesos",
            spokenAmount(notice, TestStrings.spanishSpeech.paymentReceived),
        )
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
            listOf(
                TestStrings.spanishSpeech.paymentReceived,
                TestStrings.englishSpeech.paymentReceived,
                TestStrings.chineseSpeech.paymentReceived,
            ).forEach { template ->
                val spoken = spokenAmount(notice, template).lowercase()
                assertFalse("must not claim a confirmation: $spoken", spoken.contains("confirm"))
                assertFalse("must not claim a confirmation: $spoken", spoken.contains("确认"))
            }
        }
    }

    // The push that the device read aloud as an incoming payment: the rule did
    // not match, the fallback read the raw body, and the es-US engine said
    // "dólares" for the "$".
    private val outgoingTitle = "Envío de plata exitoso"
    private val outgoingBody =
        "Te contamos que el envío de plata por \$1.000 fue exitoso. " +
            "Puedes revisar en tus movimientos el detalle del envío."

    @Test
    fun classifiesTheOutgoingNequiSampleAsDebit() {
        assertEquals(NoticeKind.DEBIT, classifyNotice(nequiPackage, outgoingTitle, outgoingBody))
    }

    @Test
    fun classifiesTheKnownCreditShapeAsCredit() {
        assertEquals(NoticeKind.CREDIT, classifyNotice(nequiPackage, breBTitle, sampleBody))
    }

    @Test
    fun classifiesAPlainMarketingNoticeAsUnknown() {
        assertEquals(
            NoticeKind.UNKNOWN,
            classifyNotice(nequiPackage, "Nequi", "Descarga la app y conoce tus beneficios."),
        )
    }

    @Test
    fun aNoticeThatLooksIncomingAndOutgoingResolvesToDebit() {
        assertEquals(
            NoticeKind.DEBIT,
            classifyNotice(nequiPackage, breBTitle, "Te enviaron \$1.000. Tu envío fue exitoso."),
        )
    }

    @Test
    fun aCommaUsedAsADecimalInTheAmountIsDebit() {
        assertEquals(
            NoticeKind.DEBIT,
            classifyNotice(nequiPackage, breBTitle, "Te enviaron \$1.000,50. Entra a tu app."),
        )
    }

    @Test
    fun classificationIgnoresCaseAndAccents() {
        assertEquals(NoticeKind.DEBIT, classifyNotice(nequiPackage, "ENVIO DE PLATA EXITOSO", ""))
        assertEquals(NoticeKind.DEBIT, classifyNotice(nequiPackage, "", "PAGO REALIZADO"))
        assertEquals(NoticeKind.DEBIT, classifyNotice(nequiPackage, "", "TRANSFERENCIA REALIZADA"))
        assertEquals(NoticeKind.DEBIT, classifyNotice(nequiPackage, "Enviaste plata", ""))
    }

    @Test
    fun theCreditShapeOnlyCountsForNequisOwnPackage() {
        assertEquals(
            NoticeKind.UNKNOWN,
            classifyNotice("com.bancolombia.app", breBTitle, sampleBody),
        )
    }

    @Test
    fun aSpokenAmountNeverKeepsTheDollarSign() {
        val pesos = TestStrings.spanishSpeech.currency
        assertEquals("Te enviaron 1000 pesos.", sanitizeSpokenMoney("Te enviaron \$1.000.", pesos))
        assertEquals("Te enviaron 35000 pesos.", sanitizeSpokenMoney("Te enviaron \$35.000.", pesos))
    }

    @Test
    fun sanitisingDoesNotSayPesosTwice() {
        val pesos = TestStrings.spanishSpeech.currency
        assertEquals("1000 pesos", sanitizeSpokenMoney("\$1.000 pesos", pesos))
        assertEquals("1000 pesos", sanitizeSpokenMoney("\$1.000 Pesos", pesos))
    }

    @Test
    fun theCurrencyWordFollowsTheLanguage() {
        val chinese = TestStrings.chineseSpeech.currency
        assertEquals("Te enviaron 1000 比索.", sanitizeSpokenMoney("Te enviaron \$1.000.", chinese))
        assertEquals("1000 比索", sanitizeSpokenMoney("\$1.000 比索", chinese))
    }

    @Test
    fun aLoneDollarSignBecomesTheWordPesos() {
        assertEquals(
            "Cuesta pesos",
            sanitizeSpokenMoney("Cuesta \$", TestStrings.spanishSpeech.currency),
        )
    }

    @Test
    fun noRawDollarSignSurvivesAnySpokenMoneyString() {
        listOf(
            "\$1.000",
            "\$ 35.000",
            "\$1.000 pesos",
            "Cuesta \$ 2.500 y \$3.000",
            outgoingBody,
        ).forEach { raw ->
            val spoken = sanitizeSpokenMoney(raw, TestStrings.spanishSpeech.currency)
            assertFalse("still has a dollar sign: $spoken", spoken.contains("$"))
        }
    }

    // Real Daviplata push shared by the owner (2026-12-17): amount in the first
    // sentence, followed by marketing text.
    private val daviplataPackage = "com.davivienda.daviplataapp"
    private val daviplataBody =
        "Recibiste \$1.000 desde una cuenta Davivienda. Usalos para pagar, comprar y mucho más! " +
            "Conoce todo lo que puedes hacer en www.daviplata.com"

    @Test
    fun parsesTheRealDaviplataCreditNotification() {
        val notice = parse(packageName = daviplataPackage, title = "Daviplata", body = daviplataBody)

        assertEquals(
            PaymentNotice(provider = "Daviplata", amountMinor = 100_000L, rawAmount = "1.000"),
            notice,
        )
        assertEquals(NoticeKind.CREDIT, classifyNotice(daviplataPackage, "Daviplata", daviplataBody))
        assertEquals(
            "Aviso de pago, 1000 pesos",
            spokenAmount(notice!!, TestStrings.spanishSpeech.paymentReceived),
        )
    }

    @Test
    fun parsesTheSmallDaviplataAmountToo() {
        val notice = parse(
            packageName = daviplataPackage,
            title = "Daviplata",
            body = "Recibiste \$172 desde una cuenta Davivienda. Usalos para pagar, comprar y mucho más!",
        )

        assertEquals(PaymentNotice(provider = "Daviplata", amountMinor = 17_200L, rawAmount = "172"), notice)
    }

    @Test
    fun parsesDaviplataAmountsWithThousandsGrouping() {
        val notice = parse(
            packageName = daviplataPackage,
            title = "Daviplata",
            body = "Recibiste \$1.250.000 desde una cuenta Davivienda. Usalos para pagar.",
        )

        assertEquals(125_000_000L, notice!!.amountMinor)
        assertEquals("1.250.000", notice.rawAmount)
    }

    @Test
    fun daviplataCreditRequiresItsExactPackageAndIncomingWording() {
        assertNull(parse(packageName = nequiPackage, title = "Daviplata", body = daviplataBody))
        assertNull(parse(packageName = daviplataPackage, title = "Daviplata", body = "Usalos para pagar, comprar y mucho más!"))
        assertNull(
            parse(
                packageName = daviplataPackage,
                title = "Daviplata",
                body = "Transaccion exitosa: Recibiste Plata de otra entidad usando Llaves, consulta el detalle.",
            ),
        )
        assertNull(parse(packageName = daviplataPackage, title = "Daviplata", body = "Recibiste \$172. Usalos para pagar."))
        assertEquals(
            NoticeKind.UNKNOWN,
            classifyNotice(daviplataPackage, "Daviplata", "Descarga Daviplata y conoce tus beneficios."),
        )
    }

    @Test
    fun daviplataDebitAndMalformedAmountsStayOut() {
        assertEquals(
            NoticeKind.DEBIT,
            classifyNotice(
                daviplataPackage,
                "Daviplata",
                "Recibiste \$172 desde una cuenta Davivienda. Débito de tu cuenta.",
            ),
        )
        assertNull(parse(packageName = daviplataPackage, title = "Daviplata", body = "Recibiste \$1,000 desde una cuenta Davivienda."))
        assertNull(parse(packageName = daviplataPackage, title = "Daviplata", body = "Recibiste \$0 desde una cuenta Davivienda."))
        assertNull(parse(packageName = daviplataPackage, title = "Daviplata", body = "Recibiste \$12.34 desde una cuenta Davivienda."))
    }
}
