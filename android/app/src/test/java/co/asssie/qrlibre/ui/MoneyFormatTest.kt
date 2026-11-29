package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatTest {

    @Test
    fun zeroIsReadable() {
        assertEquals("\$ 0", formatCop(0))
    }

    @Test
    fun centavosAreDroppedAndPesosAreGrouped() {
        assertEquals("\$ 12.500", formatCop(1_250_000))
        assertEquals("\$ 35.000", formatCop(3_500_000))
    }

    @Test
    fun anExactThousandKeepsItsGroup() {
        assertEquals("\$ 1.000", formatCop(100_000))
    }

    @Test
    fun smallAmountsHaveNoSeparator() {
        assertEquals("\$ 99", formatCop(9_900))
    }

    @Test
    fun largeAmountsKeepTheSameGrouping() {
        assertEquals("\$ 123.456.789", formatCop(12_345_678_900))
    }

    @Test
    fun anEmptyDayCostsNothing() {
        assertEquals(0L, todayTotalMinor(emptyList()))
    }

    @Test
    fun theTotalIsTheSumOfTheCredits() {
        assertEquals(4_500_000L, todayTotalMinor(listOf(1_000_000L, 3_500_000L)))
        assertEquals(7_000_000L, todayTotalMinor(listOf(1_000_000L, 2_500_000L, 3_500_000L)))
    }

    @Test
    fun anOverflowingTotalSaturatesInsteadOfWrapping() {
        assertEquals(Long.MAX_VALUE, todayTotalMinor(listOf(Long.MAX_VALUE, 1L)))
        assertEquals(Long.MAX_VALUE, todayTotalMinor(listOf(Long.MAX_VALUE / 2, Long.MAX_VALUE / 2, 10L)))
    }
}
