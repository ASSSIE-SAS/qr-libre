package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tab strip and the swipe pager share one page order: pager pages are
 * RootTab ordinals. These tests pin that contract so a reordered enum can
 * never silently flip which way a finger swipe lands.
 */
class RootTabTest {

    @Test
    fun tabsAreOrderedHomePortfolioQrHistory() {
        // A finger dragged from left to right walks the strip in this exact
        // order; page N of the pager must be entries[N].
        assertEquals(
            listOf(RootTab.INICIO, RootTab.PORTAFOLIO, RootTab.QR, RootTab.HISTORIAL),
            RootTab.entries.toList(),
        )
    }

    @Test
    fun ordinalsAreContiguousForPagerIndices() {
        // The pager asks for a page count and indexes with Int ordinals;
        // gaps would break the entries[page] lookup.
        assertEquals(0, RootTab.INICIO.ordinal)
        assertEquals(1, RootTab.PORTAFOLIO.ordinal)
        assertEquals(2, RootTab.QR.ordinal)
        assertEquals(3, RootTab.HISTORIAL.ordinal)
        assertEquals(4, RootTab.entries.size)
        assertTrue(RootTab.entries.zipWithNext().all { (a, b) -> b.ordinal == a.ordinal + 1 })
    }

    @Test
    fun topTabsAreTheFirstTwoRootTabs() {
        // The Inicio | Portafolio strip above the balance card switches to the
        // first two pager pages, so it must match their order.
        assertEquals(InicioPortafolioTabs, RootTab.entries.take(2))
    }
}
