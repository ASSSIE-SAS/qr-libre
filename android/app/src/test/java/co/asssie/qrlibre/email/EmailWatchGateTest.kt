package co.asssie.qrlibre.email

import co.asssie.qrlibre.domain.LegalGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The watch only runs, and a push only starts it, with the watch on, the phone
 * linked and the current legal version accepted.
 */
class EmailWatchGateTest {

    @Test
    fun theWatchStartsOnlyWithTheCurrentLegalVersion() {
        assertFalse(canStartEmailWatch(0))
        assertFalse(canStartEmailWatch(LegalGate.LEGAL_VERSION - 1))
        assertTrue(canStartEmailWatch(LegalGate.LEGAL_VERSION))
    }

    @Test
    fun launchAsksForAcceptanceOnlyForAPairedWatchWithAnOldVersion() {
        val old = LegalGate.LEGAL_VERSION - 1
        val current = LegalGate.LEGAL_VERSION

        assertTrue(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = true, acceptedLegalVersion = 0))
        assertTrue(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = true, acceptedLegalVersion = old))
        assertFalse(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = true, acceptedLegalVersion = current))
        assertFalse(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = true, hasToken = false, acceptedLegalVersion = old))
        assertFalse(shouldPromptLegalAcceptanceOnLaunch(watchEnabled = false, hasToken = true, acceptedLegalVersion = old))
    }

    @Test
    fun aPushNeverStartsAWatchThatWouldStopAtOnce() {
        val old = LegalGate.LEGAL_VERSION - 1
        val current = LegalGate.LEGAL_VERSION

        assertTrue(shouldPollOnPush(watchEnabled = true, hasToken = true, acceptedLegalVersion = current))
        assertFalse(shouldPollOnPush(watchEnabled = false, hasToken = true, acceptedLegalVersion = current))
        assertFalse(shouldPollOnPush(watchEnabled = true, hasToken = false, acceptedLegalVersion = current))
        assertFalse(shouldPollOnPush(watchEnabled = true, hasToken = true, acceptedLegalVersion = old))
    }
}
