package co.asssie.qrlibre.notifications

import co.asssie.qrlibre.notifications.ListenerUiState.ACTIVE
import co.asssie.qrlibre.notifications.ListenerUiState.CONNECTING
import co.asssie.qrlibre.notifications.ListenerUiState.NO_APPS
import co.asssie.qrlibre.notifications.ListenerUiState.PERMISSION_MISSING
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessRedirectTest {

    @Test
    fun opensOnlyAfterTheGracePeriodWhileConnecting() {
        assertFalse(shouldOpenAccessSettings(CONNECTING, elapsedMs = 0L, alreadyOpened = false))
        assertFalse(
            shouldOpenAccessSettings(
                CONNECTING,
                elapsedMs = ACCESS_REDIRECT_AFTER_MS - 1L,
                alreadyOpened = false,
            ),
        )
        assertTrue(
            shouldOpenAccessSettings(
                CONNECTING,
                elapsedMs = ACCESS_REDIRECT_AFTER_MS,
                alreadyOpened = false,
            ),
        )
        assertTrue(
            shouldOpenAccessSettings(
                CONNECTING,
                elapsedMs = ACCESS_REDIRECT_AFTER_MS + 5_000L,
                alreadyOpened = false,
            ),
        )
    }

    @Test
    fun everyOtherStateNeverOpensEvenAfterTheGracePeriod() {
        listOf(PERMISSION_MISSING, NO_APPS, ACTIVE).forEach { state ->
            assertFalse(
                "$state must not open the system screen",
                shouldOpenAccessSettings(
                    state,
                    elapsedMs = ACCESS_REDIRECT_AFTER_MS * 10L,
                    alreadyOpened = false,
                ),
            )
        }
    }

    @Test
    fun aSecondAttemptNeverOpensAgain() {
        assertFalse(
            shouldOpenAccessSettings(
                CONNECTING,
                elapsedMs = ACCESS_REDIRECT_AFTER_MS * 10L,
                alreadyOpened = true,
            ),
        )
        assertFalse(
            shouldOpenAccessSettings(
                CONNECTING,
                elapsedMs = Long.MAX_VALUE,
                alreadyOpened = true,
            ),
        )
    }

    @Test
    fun theGracePeriodIsTwentySeconds() {
        assertTrue(ACCESS_REDIRECT_AFTER_MS == 20_000L)
    }
}
