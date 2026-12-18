package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.TestStrings
import co.asssie.qrlibre.domain.CaptureSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAnnouncementTest {

    private val spanish = TestStrings.spanishSpeech
    private val english = TestStrings.englishSpeech
    private val chinese = TestStrings.chineseSpeech

    private fun nequiMessage(
        title: String = "Te enviaron plata por Bre-B",
        body: String = "Te enviaron \$1.000. Entra a tu app y revisa tu saldo.",
    ) = CaptureMessage(
        id = 7,
        app = "Nequi",
        title = title,
        body = body,
        epochMs = 1_700_000_000_000,
        verdict = null,
    )

    @Test
    fun aMatchedPaymentAnnouncesTheReceivedAmount() {
        val announcement = localAnnouncement("com.nequi.MobileApp", nequiMessage(), spanish)

        assertEquals("Aviso de pago, 1000 pesos", announcement.text)
        assertTrue("a recognised payment earns the cue", announcement.cue)
    }

    @Test
    fun aMatchedPaymentIsAnnouncedInEveryShippedLanguage() {
        val message = nequiMessage()

        assertEquals(
            "Aviso de pago, 1000 pesos",
            localAnnouncement("com.nequi.MobileApp", message, spanish).text,
        )
        assertEquals(
            "Payment notice, 1000 pesos",
            localAnnouncement("com.nequi.MobileApp", message, english).text,
        )
        assertEquals(
            "付款通知，1000 比索",
            localAnnouncement("com.nequi.MobileApp", message, chinese).text,
        )
    }

    @Test
    fun tensOfThousandsAreSpokenWithoutSeparators() {
        val message = nequiMessage(body = "Te enviaron \$35.000. Entra a tu app y revisa tu saldo.")

        assertEquals(
            "Aviso de pago, 35000 pesos",
            localAnnouncement("com.nequi.MobileApp", message, spanish).text,
        )
        assertEquals(
            "Payment notice, 35000 pesos",
            localAnnouncement("com.nequi.MobileApp", message, english).text,
        )
        assertEquals(
            "付款通知，35000 比索",
            localAnnouncement("com.nequi.MobileApp", message, chinese).text,
        )
    }

    @Test
    fun aValidatedReceiptAnnouncesItsSourceAndAmount() {
        val message = nequiMessage(title = "Bre-B", body = "Te enviaron \$300.")
            .copy(source = CaptureSource.RECEIPT)

        assertEquals(
            "Aviso por validación, 300 pesos",
            localAnnouncement("com.nequi.MobileApp", message, spanish).text,
        )
        assertEquals(
            "Validation notice, 300 pesos",
            localAnnouncement("com.nequi.MobileApp", message, english).text,
        )
        assertEquals(
            "验证通知，300 比索",
            localAnnouncement("com.nequi.MobileApp", message, chinese).text,
        )
        assertTrue(localAnnouncement("com.nequi.MobileApp", message, spanish).cue)
    }

    @Test
    fun aMatchedPaymentNeverSpeaksTheRawSentence() {
        val text = localAnnouncement("com.nequi.MobileApp", nequiMessage(), spanish)
            .text
            .orEmpty()

        assertFalse("the redundant sentence must not be read: $text", text.contains("Entra a tu app"))
        assertFalse("the app intro must not be read: $text", text.contains("Aviso de Nequi"))
    }

    @Test
    fun anUnmatchedNoticeIsNeverSpokenAndGetsNoCue() {
        val message = nequiMessage(title = "Te llegó una transferencia")

        val announcement = localAnnouncement("com.nequi.MobileApp", message, spanish)

        assertNull("an unmatched notice must stay silent", announcement.text)
        assertFalse("an unmatched notice never sounds like a payment", announcement.cue)
    }

    @Test
    fun theOutgoingSampleIsStoredButNeverSpoken() {
        val message = nequiMessage(
            title = "Envío de plata exitoso",
            body = "Te contamos que el envío de plata por \$1.000 fue exitoso. " +
                "Puedes revisar en tus movimientos el detalle del envío.",
        )

        val announcement = localAnnouncement("com.nequi.MobileApp", message, spanish)

        assertNull("a debit must never be announced as money received", announcement.text)
        assertFalse("a debit gets no cue either", announcement.cue)
    }

    @Test
    fun aDifferentPackageIsNeverSpokenEvenWithTheCreditText() {
        val message = nequiMessage()

        val announcement = localAnnouncement("com.bancolombia.app", message, spanish)

        assertNull("only Nequi's own push can be read as this payment", announcement.text)
        assertFalse("the cue belongs to the recognised source only", announcement.cue)
    }

    @Test
    fun noAnnouncementCanSpeakADollarSign() {
        listOf(spanish, english, chinese).forEach { strings ->
            listOf(
                localAnnouncement("com.nequi.MobileApp", nequiMessage(), strings),
                localAnnouncement(
                    "com.nequi.MobileApp",
                    nequiMessage(body = "Te enviaron \$35.000. Entra a tu app y revisa tu saldo."),
                    strings,
                ),
            ).forEach { announcement ->
                assertFalse(
                    "a raw \$ makes the engine say dólares: ${announcement.text}",
                    announcement.text.orEmpty().contains("$"),
                )
            }
        }
    }

    @Test
    fun theAmountAnnouncementNeverClaimsAConfirmation() {
        listOf(spanish, english, chinese).forEach { strings ->
            val text = localAnnouncement("com.nequi.MobileApp", nequiMessage(), strings)
                .text
                .orEmpty()
                .lowercase()

            assertFalse("must not claim a confirmation: $text", text.contains("confirm"))
            assertFalse("must not claim a confirmation: $text", text.contains("确认"))
        }
    }
}
