package co.asssie.qrlibre.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LocalSpokenTextTest {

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
    fun aMatchedPaymentSpeaksOnlyTheAmount() {
        val text = localSpokenText("com.nequi.MobileApp", nequiMessage())

        assertEquals("1000 pesos", text)
    }

    @Test
    fun aMatchedPaymentNeverSpeaksTheRawSentence() {
        val text = localSpokenText("com.nequi.MobileApp", nequiMessage())

        assertFalse("the redundant sentence must not be read: $text", text.contains("Entra a tu app"))
        assertFalse("the app intro must not be read: $text", text.contains("Aviso"))
    }

    @Test
    fun anUnmatchedNoticeKeepsTodaysBehaviour() {
        val message = nequiMessage(title = "Te llegó una transferencia")

        assertEquals(spokenText(message), localSpokenText("com.nequi.MobileApp", message))
    }

    @Test
    fun aDifferentPackageKeepsTodaysBehaviourEvenWithIdenticalText() {
        val message = nequiMessage()

        assertEquals(spokenText(message), localSpokenText("com.bancolombia.app", message))
    }

    @Test
    fun theAmountAnnouncementNeverClaimsAConfirmation() {
        val text = localSpokenText("com.nequi.MobileApp", nequiMessage()).lowercase()

        assertFalse("must not claim a confirmation: $text", text.contains("confirm"))
    }
}
