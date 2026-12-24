package co.asssie.qrlibre.email

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun aCursorFromAnotherPairingIsNeverReused() {
        val old = cursorOwner(deviceId = "device-a", merchantId = "merchant-a")
        val fresh = cursorOwner(deviceId = "device-b", merchantId = "merchant-b")
        assertEquals(0L, ownedCursor(storedOwner = old, storedSeq = 250L, owner = fresh))
    }

    @Test
    fun reconnectingTheSameAccountWithANewDeviceAlsoStartsOver() {
        val old = cursorOwner(deviceId = "device-a", merchantId = "merchant-a")
        val fresh = cursorOwner(deviceId = "device-b", merchantId = "merchant-a")
        assertEquals(0L, ownedCursor(storedOwner = old, storedSeq = 250L, owner = fresh))
    }

    @Test
    fun theSamePairingKeepsItsCursor() {
        val owner = cursorOwner(deviceId = "device-a", merchantId = "merchant-a")
        assertEquals(250L, ownedCursor(storedOwner = owner, storedSeq = 250L, owner = owner))
    }

    @Test
    fun aLegacyCursorWithoutOwnerIsAdoptedOnce() {
        val owner = cursorOwner(deviceId = "device-a", merchantId = "merchant-a")
        assertEquals(250L, ownedCursor(storedOwner = null, storedSeq = 250L, owner = owner))
    }

    @Test
    fun aCursorWrittenAfterAResetIsNotAdopted() {
        // A reset marks the owner as empty; a late write from a watch still on
        // the old token must not survive into the next pairing.
        val owner = cursorOwner(deviceId = "device-b", merchantId = "merchant-b")
        assertEquals(0L, ownedCursor(storedOwner = "", storedSeq = 250L, owner = owner))
    }

    @Test
    fun aFreshPairingPrimesFromZero() {
        // Old account left the watch at 250; the new pairing's first payments
        // (seq 1..250) must be read, not skipped.
        val owner = cursorOwner(deviceId = "device-b", merchantId = "merchant-b")
        val watchSeq = ownedCursor(cursorOwner("device-a", "merchant-a"), 250L, owner)
        val resume = watchResume(watchSeq = watchSeq, syncSeq = 0L, primed = false)
        assertEquals(0L, resume.cursor)
        assertTrue(resume.priming)
    }

    @Test
    fun aShopWithNoPaymentsYetHearsItsFirstOneAfterARestart() {
        // Both cursors are still at zero when the push for the very first
        // payment restarts the watch. Priming again would swallow it.
        val resume = watchResume(watchSeq = 0L, syncSeq = 0L, primed = true)
        assertEquals(0L, resume.cursor)
        assertFalse(resume.priming)
    }

    @Test
    fun aPairingAlreadySyncedResumesAfterTheSyncWithoutPriming() {
        val resume = watchResume(watchSeq = 0L, syncSeq = 12L, primed = false)
        assertEquals(12L, resume.cursor)
        assertFalse(resume.priming)
    }

    @Test
    fun theWatchCursorWinsWhenItIsSet() {
        val resume = watchResume(watchSeq = 30L, syncSeq = 12L, primed = false)
        assertEquals(30L, resume.cursor)
        assertFalse(resume.priming)
    }
}
