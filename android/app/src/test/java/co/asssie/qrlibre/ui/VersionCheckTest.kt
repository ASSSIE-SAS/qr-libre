package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.network.AppNotice
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.domain.LegalGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCheckTest {

    @Test
    fun aNewerPatchIsDetected() {
        assertTrue(isNewerVersion("0.8.1", "0.8.0"))
        assertTrue(isNewerVersion("0.9.0", "0.8.9"))
        assertTrue(isNewerVersion("1.0.0", "0.9.9"))
    }

    @Test
    fun theEditionSuffixDoesNotChangeTheComparison() {
        assertFalse(isNewerVersion("0.8.1", "0.8.1-lite"))
        assertTrue(isNewerVersion("0.8.2", "0.8.1-lite"))
    }

    @Test
    fun theSameVersionIsNotNewer() {
        assertFalse(isNewerVersion("0.8.1", "0.8.1"))
        assertFalse(isNewerVersion("0.8.0", "0.8.1"))
    }

    @Test
    fun theDownloadLinkFollowsTheEdition() {
        val info = AppVersionInfo(minimum = "0.0.0", latest = "0.8.2", updateUrl = "", message = "")

        assertEquals(
            "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android",
            updateUrl(info, lite = false),
        )
        assertEquals(
            "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-lite-android",
            updateUrl(info, lite = true),
        )
    }

    @Test
    fun aTrustedReleaseUrlWins() {
        val info = AppVersionInfo(
            minimum = "0.0.0",
            latest = "0.8.2",
            updateUrl = "https://github.com/ASSSIE-SAS/qr-libre/releases/download/v0.8.2-android/QR-Libre-0.8.2-signed.apk",
            message = "",
        )

        assertEquals(
            "https://github.com/ASSSIE-SAS/qr-libre/releases/download/v0.8.2-android/QR-Libre-0.8.2-signed.apk",
            updateUrl(info, lite = true),
        )
    }

    @Test
    fun anUntrustedUpdateUrlFallsBackToTheEditionLink() {
        val urls = listOf(
            "https://example.com/qr",
            "http://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android",
            "intent://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android#Intent;end",
            "https://github.com/OTHER/qr-libre/releases/tag/v0.8.2-android",
            "https://github.com.evil.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android",
            "https://evil@github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android",
            "https://github.com:444/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android",
            "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android?next=evil",
            "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android#frag",
        )
        for (url in urls) {
            val info = AppVersionInfo(
                minimum = "0.0.0",
                latest = "0.8.2",
                updateUrl = url,
                message = "",
            )
            assertNull("expected $url to be rejected", trustedReleaseUrl(url))
            assertEquals(
                "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android",
                updateUrl(info, lite = false),
            )
        }
    }

    @Test
    fun aPathTraversalUpdateUrlIsRejected() {
        val urls = listOf(
            "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/../v0.8.2-android",
            "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/%2e%2e/v0.8.2-android",
            "https://github.com/ASSSIE-SAS/qr-libre/releases/download/%2e%2e/QR-Libre.apk",
            "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/./v0.8.2-android",
        )
        for (url in urls) {
            val info = AppVersionInfo(
                minimum = "0.0.0",
                latest = "0.8.2",
                updateUrl = url,
                message = "",
            )
            assertEquals(
                "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.8.2-android",
                updateUrl(info, lite = false),
            )
        }
    }

    @Test
    fun aReleaseUrlNeedsATagOrDownloadSegment() {
        val url = "https://github.com/ASSSIE-SAS/qr-libre/releases/evil/v0.8.2-android"

        assertNull(trustedReleaseUrl(url))
    }

    @Test
    fun aValidReleaseUrlIsAccepted() {
        val tag = "https://github.com/ASSSIE-SAS/qr-libre/releases/tag/v0.9.0-android"
        val download =
            "https://github.com/ASSSIE-SAS/qr-libre/releases/download/v0.8.2-android/QR-Libre-0.8.2-signed.apk"

        assertEquals(tag, trustedReleaseUrl(tag))
        assertEquals(download, trustedReleaseUrl(download))
    }

    @Test
    fun localModeDoesNotCheckForUpdates() {
        assertFalse(shouldCheckForUpdates(0))
    }

    @Test
    fun acceptingTheLegalVersionEnablesTheUpdateCheck() {
        assertTrue(shouldCheckForUpdates(LegalGate.LEGAL_VERSION))
    }

    @Test
    fun aNoticeIsShownUnlessItsIdWasDismissed() {
        val notice = AppNotice("n1", "Hola")

        assertEquals(notice, noticeToShow(notice, dismissedId = null))
        assertEquals(notice, noticeToShow(notice, dismissedId = "n0"))
        assertNull(noticeToShow(notice, dismissedId = "n1"))
        assertNull(noticeToShow(null, dismissedId = null))
    }

    @Test
    fun aDismissedUpdateComesBackAfterADay() {
        val now = 1_000_000_000L
        assertTrue(promptDue(dismissedVersion = null, dismissedAtMs = 0L, latest = "0.8.13", nowMs = now))
        assertTrue(promptDue(dismissedVersion = "0.8.12", dismissedAtMs = now, latest = "0.8.13", nowMs = now))
        assertFalse(promptDue(dismissedVersion = "0.8.13", dismissedAtMs = now, latest = "0.8.13", nowMs = now))
        assertTrue(
            promptDue(
                dismissedVersion = "0.8.13",
                dismissedAtMs = now - UPDATE_PROMPT_REPEAT_MS,
                latest = "0.8.13",
                nowMs = now,
            ),
        )
        // Old installs that stored only the version are prompted again.
        assertTrue(promptDue(dismissedVersion = "0.8.13", dismissedAtMs = 0L, latest = "0.8.13", nowMs = now))
    }
}
