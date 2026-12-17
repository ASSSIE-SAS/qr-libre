package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.SpeakerCredit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerHistoryFilterTest {

    private val credits = listOf(
        SpeakerCredit("n:1", "Nequi", "com.nequi", 1_797_000_000_000L, 500_000L),
        SpeakerCredit("e:2", "Bancolombia", "co.asssie.qrlibre.email", 1_797_000_060_000L, 700_000L),
    )

    @Test
    fun filtersByAppAndKeepsOrder() {
        assertEquals(
            listOf("n:1"),
            filterSpeakerCredits(credits, HistoryFilter(app = "nequi")).map { it.uid },
        )
    }

    @Test
    fun filtersByAmountText() {
        assertEquals(
            listOf("e:2"),
            filterSpeakerCredits(credits, HistoryFilter(query = "7.000")).map { it.uid },
        )
    }

    @Test
    fun emptyQueryKeepsEveryCredit() {
        assertTrue(filterSpeakerCredits(credits, HistoryFilter()).size == credits.size)
    }
}
