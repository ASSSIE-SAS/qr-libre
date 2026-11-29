package co.asssie.qrlibre.pairing

import co.asssie.qrlibre.TestStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenTextTest {

    private val spanish = TestStrings.spanishSpeech
    private val english = TestStrings.englishSpeech
    private val chinese = TestStrings.chineseSpeech

    private fun message(
        app: String = "Banco Demo",
        title: String = "Te llegó un pago",
        body: String = "Recibiste \$50.000",
        verdict: String? = "payment",
    ) = CaptureMessage(
        id = 7,
        app = app,
        title = title,
        body = body,
        epochMs = 1_700_000_000_000,
        verdict = verdict,
    )

    @Test
    fun saysTheAppThenTheBody() {
        assertEquals(
            "Aviso de Banco Demo. Recibiste 50000 pesos",
            spokenText(message(), spanish),
        )
    }

    @Test
    fun saysTheNoticeInEveryShippedLanguage() {
        val notice = message(app = "Nequi", body = "Recibiste \$50.000")

        assertEquals(
            "Aviso de Nequi. Recibiste 50000 pesos",
            spokenText(notice, spanish),
        )
        assertEquals(
            "Notice from Nequi. Recibiste 50000 pesos",
            spokenText(notice, english),
        )
        assertEquals(
            "来自 Nequi 的通知。 Recibiste 50000 比索",
            spokenText(notice, chinese),
        )
    }

    @Test
    fun neverSpeaksADollarSignAsDollars() {
        listOf(spanish, english, chinese).forEach { strings ->
            val text = spokenText(message(body = "Recibiste \$50.000"), strings)

            assertFalse("a raw \$ makes the engine say dólares: $text", text.contains("$"))
            assertTrue("the amount is still heard: $text", text.contains("50000"))
        }
    }

    @Test
    fun fallsBackToTheTitleWhenTheBodyIsEmpty() {
        assertEquals(
            "Aviso de Banco Demo. Te llegó un pago",
            spokenText(message(body = ""), spanish),
        )
        assertEquals(
            "Notice from Banco Demo. Te llegó un pago",
            spokenText(message(body = ""), english),
        )
        assertEquals(
            "来自 Banco Demo 的通知。 Te llegó un pago",
            spokenText(message(body = ""), chinese),
        )
    }

    @Test
    fun saysOnlyTheHeadlineWhenThereIsNoTextAtAll() {
        assertEquals(
            "Aviso de Banco Demo.",
            spokenText(message(title = " ", body = ""), spanish),
        )
        assertEquals(
            "Notice from Banco Demo.",
            spokenText(message(title = " ", body = ""), english),
        )
        assertEquals(
            "来自 Banco Demo 的通知。",
            spokenText(message(title = " ", body = ""), chinese),
        )
    }

    @Test
    fun usesAGenericIntroWhenTheAppNameIsBlank() {
        val text = spokenText(message(app = "  "), spanish)

        assertTrue("a blank app must not leave a dangling 'de'", text.startsWith("Aviso. "))
        assertFalse(text.contains("Aviso de ."))
        assertTrue(spokenText(message(app = "  "), english).startsWith("Notice. "))
        assertTrue(spokenText(message(app = "  "), chinese).startsWith("通知。 "))
    }

    @Test
    fun collapsesWhitespaceSoTheVoiceDoesNotStutter() {
        assertEquals(
            "Aviso de Banco Demo. Linea1 Linea2 fin",
            spokenText(message(body = "  Linea1\n\nLinea2\t fin  "), spanish),
        )
    }

    @Test
    fun truncatesALongBodyAndMarksTheCut() {
        val longBody = "palabra ".repeat(40) + "FINAL"

        val text = spokenText(message(body = longBody), spanish)

        assertTrue("a long body must be cut", text.endsWith("…"))
        assertTrue("the sentence stays short enough to speak", text.length < 220)
        assertFalse("the cut must drop the tail", text.contains("FINAL"))
    }

    @Test
    fun keepsAccentsAndEmoji() {
        assertTrue(spokenText(message(body = "Café ☕ listo"), spanish).contains("Café ☕ listo"))
    }

    @Test
    fun neverClaimsAPaymentWasConfirmedInAnyLanguage() {
        for (verdict in listOf("payment", "not_payment", null)) {
            listOf(spanish, english, chinese).forEach { strings ->
                val text = spokenText(message(verdict = verdict), strings)

                assertFalse(
                    "the sentence must not add a confirmation the app cannot make: $text",
                    text.contains("confirmad", ignoreCase = true),
                )
                assertFalse(
                    "the sentence must not add a confirmation the app cannot make: $text",
                    text.contains("confirm", ignoreCase = true),
                )
                assertFalse(
                    "the sentence must not add a confirmation the app cannot make: $text",
                    text.contains("确认"),
                )
            }
        }
    }
}
