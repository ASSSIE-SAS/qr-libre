package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.TestStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SpeakerAnnouncementTest {

    private val spanish = TestStrings.spanishSpeech
    private val english = TestStrings.englishSpeech
    private val chinese = TestStrings.chineseSpeech

    private fun frame(
        amountMinor: Long? = 5_000_000,
        app: String = "Nequi",
    ) = CaptureFrame(
        id = 7,
        app = app,
        pkg = "com.nequi.MobileApp",
        providerVerified = true,
        epochMs = 1_700_000_000_000,
        verdict = "payment",
        amountMinor = amountMinor,
        counter = 42,
    )

    @Test
    fun aCreditAmountIsSpokenWithThePaymentTemplate() {
        assertEquals("Aviso de pago, 50000 pesos", speakerAnnouncement(frame(), spanish).text)
        assertEquals("Payment notice, 50000 pesos", speakerAnnouncement(frame(), english).text)
        assertEquals("付款通知，50000 比索", speakerAnnouncement(frame(), chinese).text)
    }

    @Test
    fun theSpeakerNeverAddsACue() {
        assertFalse("the speaker only speaks; the capture phone owns the cue", speakerAnnouncement(frame(), spanish).cue)
    }

    @Test
    fun aFrameWithoutAParsedAmountStaysSilent() {
        assertNull(speakerAnnouncement(frame(amountMinor = null), spanish).text)
    }

    @Test
    fun aNonPositiveAmountStaysSilent() {
        assertNull(speakerAnnouncement(frame(amountMinor = 0), spanish).text)
        assertNull(speakerAnnouncement(frame(amountMinor = -1), spanish).text)
    }

    @Test
    fun theAppNameIsNotPartOfTheSpokenSentence() {
        val text = speakerAnnouncement(frame(app = "Banco Demo"), spanish).text.orEmpty()

        assertFalse("the speaker must not read the app label: $text", text.contains("Banco Demo"))
        assertFalse("a raw \$ makes the engine say dólares: $text", text.contains("$"))
    }

    @Test
    fun theSentenceNeverClaimsAConfirmationInAnyLanguage() {
        listOf(spanish, english, chinese).forEach { strings ->
            val text = speakerAnnouncement(frame(), strings).text.orEmpty().lowercase()

            assertFalse("must not claim a confirmation: $text", text.contains("confirm"))
            assertFalse("must not claim a confirmation: $text", text.contains("确认"))
        }
    }
}
