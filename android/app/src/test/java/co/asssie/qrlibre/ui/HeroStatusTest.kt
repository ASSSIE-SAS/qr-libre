package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The status line on Hoy must describe where notices actually go right now.
 * A stored speaker that is not connected is not a destination, so the phone
 * falls back to its local voice when that fallback is enabled.
 */
class HeroStatusTest {

    @Test
    fun unpairedLocalAnnouncerShowsLocal() {
        assertEquals(
            HeroStatus.ANNOUNCING_LOCAL,
            heroStatus(
                emailOnly = false,
                emailWatch = false,
                announcingLocally = true,
                peerPaired = false,
                speakerConnected = false,
                localFallbackEnabled = false,
            ),
        )
    }

    @Test
    fun pairedAndConnectedShowsSendingToSpeaker() {
        assertEquals(
            HeroStatus.SENDING_TO_SPEAKER,
            heroStatus(
                emailOnly = false,
                emailWatch = false,
                announcingLocally = false,
                peerPaired = true,
                speakerConnected = true,
                localFallbackEnabled = true,
            ),
        )
    }

    @Test
    fun pairedButDisconnectedWithFallbackShowsLocal() {
        assertEquals(
            HeroStatus.ANNOUNCING_LOCAL,
            heroStatus(
                emailOnly = false,
                emailWatch = false,
                announcingLocally = false,
                peerPaired = true,
                speakerConnected = false,
                localFallbackEnabled = true,
            ),
        )
    }

    @Test
    fun pairedButDisconnectedWithoutFallbackStaysQuiet() {
        assertEquals(
            HeroStatus.LISTENING,
            heroStatus(
                emailOnly = false,
                emailWatch = false,
                announcingLocally = false,
                peerPaired = true,
                speakerConnected = false,
                localFallbackEnabled = false,
            ),
        )
    }

    @Test
    fun emailOnlyKeepsItsOwnStatus() {
        assertEquals(
            HeroStatus.EMAIL_WATCH_ON,
            heroStatus(
                emailOnly = true,
                emailWatch = true,
                announcingLocally = false,
                peerPaired = false,
                speakerConnected = false,
                localFallbackEnabled = false,
            ),
        )
        assertEquals(
            HeroStatus.EMAIL_WATCH_OFF,
            heroStatus(
                emailOnly = true,
                emailWatch = false,
                announcingLocally = false,
                peerPaired = false,
                speakerConnected = false,
                localFallbackEnabled = false,
            ),
        )
    }

    @Test
    fun displayLinkAndFallbackAreReportedWithoutPretendingItIsASpeaker() {
        for (connected in listOf(false, true)) {
            for (fallback in listOf(false, true)) {
                val expected = when {
                    connected -> HeroStatus.SHOWING_ON_DISPLAY
                    fallback -> HeroStatus.ANNOUNCING_LOCAL
                    else -> HeroStatus.LISTENING
                }
                assertEquals(
                    "display linked=$connected fallback=$fallback",
                    expected,
                    heroStatus(
                        emailOnly = false, emailWatch = false, announcingLocally = false,
                        peerPaired = false, speakerConnected = false, localFallbackEnabled = fallback,
                        displayBonded = true, displayConnected = connected,
                    ),
                )
            }
        }
    }

    @Test
    fun forgettingBothDestinationsNeverClaimsAnOldLinkIsSending() {
        assertEquals(
            HeroStatus.LISTENING,
            heroStatus(
                emailOnly = false, emailWatch = false, announcingLocally = false,
                peerPaired = false, speakerConnected = true, localFallbackEnabled = false,
                displayBonded = false, displayConnected = true,
            ),
        )
    }

    @Test
    fun skeletonsMirrorTheListTheyReplaceOnEveryTab() {
        // A skeleton must hold the exact room its loaded row will take:
        // enough rows to read as a list, never a bare spinner.
        assertEquals(6, skeletonRowCount(HistoryTab.ALL))
        assertEquals(6, skeletonRowCount(HistoryTab.TODAY))
        assertTrue(skeletonRowCount(HistoryTab.ALL) > 2)
    }

    @Test
    fun aKnownZeroWeekDoesNotRepeatItselfOnTheHero() {
        // "Esta semana: $ 0 · en 0 pagos" under "$ 0" says nothing the
        // empty-day line does not: a known-zero week stays quiet. An
        // unknown week (still counting) and a non-zero week both paint.
        assertFalse(showsWeekSummary(weekCount = 0L))
        assertTrue(showsWeekSummary(weekCount = null))
        assertTrue(showsWeekSummary(weekCount = 9L))
    }

    @Test
    fun hiddenBalanceOnAZeroDayHidesTheCountLine() {
        // A masked total over "0 pagos" leaks exactly what the owner chose to
        // hide; on a zero day the count line disappears while hidden.
        assertFalse(showsTodayCount(0, hideBalance = true))
        assertTrue(showsTodayCount(0, hideBalance = false))
        assertTrue(showsTodayCount(3, hideBalance = true))
        assertTrue(showsTodayCount(null, hideBalance = true))
    }

    @Test
    fun theHeroStaysUpWhileTheSystemConnectsTheListener() {
        // Stored totals do not need the listener: the hero (and its eye)
        // exists during CONNECTING with a connecting status line, so the
        // first tap after a cold open never lands on an empty screen. Only
        // a failed grace swaps the hero for the recovery card.
        assertTrue(showsHeroWhileConnecting(graceExpired = false))
        assertFalse(showsHeroWhileConnecting(graceExpired = true))
    }
}
