package co.asssie.qrlibre.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAnnouncementTest {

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
        val announcement = localAnnouncement("com.nequi.MobileApp", nequiMessage())

        assertEquals("Pago recibido, 1000 pesos", announcement.text)
        assertTrue("a recognised payment earns the cue", announcement.cue)
    }

    @Test
    fun tensOfThousandsAreSpokenWithoutSeparators() {
        val message = nequiMessage(body = "Te enviaron \$35.000. Entra a tu app y revisa tu saldo.")

        assertEquals("Pago recibido, 35000 pesos", localAnnouncement("com.nequi.MobileApp", message).text)
    }

    @Test
    fun aMatchedPaymentNeverSpeaksTheRawSentence() {
        val text = localAnnouncement("com.nequi.MobileApp", nequiMessage()).text.orEmpty()

        assertFalse("the redundant sentence must not be read: $text", text.contains("Entra a tu app"))
        assertFalse("the app intro must not be read: $text", text.contains("Aviso"))
    }

    @Test
    fun anUnmatchedNoticeIsNeverSpokenAndGetsNoCue() {
        val message = nequiMessage(title = "Te llegó una transferencia")

        val announcement = localAnnouncement("com.nequi.MobileApp", message)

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

        val announcement = localAnnouncement("com.nequi.MobileApp", message)

        assertNull("a debit must never be announced as money received", announcement.text)
        assertFalse("a debit gets no cue either", announcement.cue)
    }

    @Test
    fun aDifferentPackageIsNeverSpokenEvenWithTheCreditText() {
        val message = nequiMessage()

        val announcement = localAnnouncement("com.bancolombia.app", message)

        assertNull("only Nequi's own push can be read as this payment", announcement.text)
        assertFalse("the cue belongs to the recognised source only", announcement.cue)
    }

    @Test
    fun noAnnouncementCanSpeakADollarSign() {
        listOf(
            localAnnouncement("com.nequi.MobileApp", nequiMessage()),
            localAnnouncement(
                "com.nequi.MobileApp",
                nequiMessage(body = "Te enviaron \$35.000. Entra a tu app y revisa tu saldo."),
            ),
        ).forEach { announcement ->
            assertFalse(
                "a raw \$ makes the engine say dólares: ${announcement.text}",
                announcement.text.orEmpty().contains("$"),
            )
        }
    }

    @Test
    fun theAmountAnnouncementNeverClaimsAConfirmation() {
        val text = localAnnouncement("com.nequi.MobileApp", nequiMessage()).text.orEmpty().lowercase()

        assertFalse("must not claim a confirmation: $text", text.contains("confirm"))
    }
}
