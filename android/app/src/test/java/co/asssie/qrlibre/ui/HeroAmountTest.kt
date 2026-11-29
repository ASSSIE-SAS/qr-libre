package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroAmountTest {

    private val amountMinor = 1_250_000L

    @Test
    fun visibleAmountIsTheFormattedTotal() {
        assertEquals(formatCop(amountMinor), heroAmountText(amountMinor, hidden = false))
    }

    @Test
    fun hiddenAmountIsSixBullets() {
        assertEquals("••••••", heroAmountText(amountMinor, hidden = true))
    }

    @Test
    fun visibleDescriptionCarriesTheAmount() {
        assertTrue(
            heroAmountDescription(amountMinor, hidden = false).contains(formatCop(amountMinor)),
        )
    }

    @Test
    fun hiddenDescriptionNeverCarriesTheAmount() {
        val description = heroAmountDescription(amountMinor, hidden = true)
        assertTrue(description.contains("Saldo oculto"))
        assertFalse(description.contains(formatCop(amountMinor)))
        assertFalse(description.any(Char::isDigit))
    }
}
