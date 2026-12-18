package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DestTest {

    @Test
    fun backFromHistoryLetsTheActivityFinish() {
        assertNull(
            "the product screen is the root: back there must not invent a destination",
            backDestination(Dest.HISTORY),
        )
    }

    @Test
    fun backFromEverySubScreenReturnsToHistory() {
        assertEquals(
            "Settings is one level deep",
            Dest.HISTORY,
            backDestination(Dest.SETTINGS),
        )
        assertEquals(
            "Apps is one level deep",
            Dest.HISTORY,
            backDestination(Dest.APPS),
        )
        assertEquals(
            "Privacy is one level deep",
            Dest.HISTORY,
            backDestination(Dest.PRIVACY),
        )
    }

    @Test
    fun backFromPairingReturnsToSettings() {
        assertEquals(
            "pairing is reached from Settings, so back returns there instead of jumping home",
            Dest.SETTINGS,
            backDestination(Dest.PAIRING),
        )
    }

    @Test
    fun backFromDataReturnsToSettings() {
        assertEquals(
            "data is reached from Settings, so back returns there",
            Dest.SETTINGS,
            backDestination(Dest.DATA),
        )
    }

    @Test
    fun backFromValidationReturnsToSettings() {
        assertEquals(
            "validation is reached from Settings, so back returns there instead of jumping home",
            Dest.SETTINGS,
            backDestination(Dest.VALIDATION),
        )
    }

    @Test
    fun backFromReceiptReturnsToSettings() {
        assertEquals(
            "receipt validation is reached from Settings or the QR tab, whose default back is Settings",
            Dest.SETTINGS,
            backDestination(Dest.RECEIPT),
        )
    }

    @Test
    fun gearFromHistoryOpensSettings() {
        assertEquals(
            "the gear in the history header opens Settings",
            Dest.SETTINGS,
            gearDestination(Dest.HISTORY),
        )
    }

    @Test
    fun gearFromSettingsStaysOnSettings() {
        assertEquals(
            "tapping the same affordance twice must not stack destinations",
            Dest.SETTINGS,
            gearDestination(Dest.SETTINGS),
        )
    }

    @Test
    fun gearTargetAlwaysHasABackPath() {
        for (dest in Dest.values()) {
            val target = gearDestination(dest)
            assertEquals(
                "a gear tap must never land on a screen that cannot go back to History",
                Dest.HISTORY,
                backDestination(target),
            )
        }
    }

    @Test
    fun backIsASingleStep() {
        assertEquals(Dest.HISTORY, backDestination(Dest.SETTINGS))
        assertNull(
            "a second back from History exits instead of bouncing between screens",
            backDestination(backDestination(Dest.SETTINGS)!!),
        )
    }
}
