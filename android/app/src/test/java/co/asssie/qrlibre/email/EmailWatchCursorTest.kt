package co.asssie.qrlibre.email

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Priming after a fresh pairing must drain the backend history cursor page by
 * page without ever announcing it, and stop only when a page adds nothing.
 */
class EmailWatchCursorTest {

    @Test
    fun aPageWithNewerSequencesMovesTheCursorOnly() {
        assertEquals(9L, primedCursor(4L, listOf(5L, 9L, 7L)))
    }

    @Test
    fun anEmptyOrOldPageEndsPriming() {
        assertNull(primedCursor(9L, emptyList()))
        assertNull(primedCursor(9L, listOf(9L, 8L)))
    }
}
