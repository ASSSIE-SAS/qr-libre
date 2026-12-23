package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.data.update.InstallOutcome
import co.asssie.qrlibre.data.update.UpdateFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateFlowTest {
    @Test
    fun onlyIdleFailedOrPermissionStatesCanBeDismissedWhenOptional() {
        assertTrue(canDismissUpdate(UpdateUiState.Ready, forced = false))
        assertTrue(canDismissUpdate(UpdateUiState.Failed(UpdateFailure.Network), forced = false))
        assertTrue(canDismissUpdate(UpdateUiState.NeedsPermission, forced = false))
        assertFalse(canDismissUpdate(UpdateUiState.Downloading(10), forced = false))
        assertFalse(canDismissUpdate(UpdateUiState.Verifying, forced = false))
        assertFalse(canDismissUpdate(UpdateUiState.AwaitingUser, forced = false))
        assertFalse(canDismissUpdate(UpdateUiState.Ready, forced = true))
        assertTrue(isBusy(UpdateUiState.Downloading(0)))
        assertTrue(isBusy(UpdateUiState.AwaitingUser))
        assertFalse(isBusy(UpdateUiState.Failed(UpdateFailure.Hash)))
    }

    @Test
    fun forcedUpdatesNeverDismissAndIdleStatesAreNotBusy() {
        assertFalse(canDismissUpdate(UpdateUiState.Failed(UpdateFailure.Network), forced = true))
        assertFalse(canDismissUpdate(UpdateUiState.NeedsPermission, forced = true))
        assertFalse(canDismissUpdate(UpdateUiState.Downloading(50), forced = true))
        assertTrue(isBusy(UpdateUiState.Verifying))
        assertFalse(isBusy(UpdateUiState.Ready))
        assertFalse(isBusy(UpdateUiState.NeedsPermission))
    }

    @Test
    fun aNewerRequeryUpdatesTheDialogWhileRollbackOrEqualDismisses() {
        val events = mutableListOf<String>()
        applyRequeryResult(version("0.8.17"), "0.8.16", recordingCallbacks(events))
        assertEquals(listOf("versionChanged:0.8.17", "state:${UpdateUiState.Ready}"), events)

        for (latest in listOf("0.8.16", "0.8.15")) {
            val dismissed = mutableListOf<String>()
            applyRequeryResult(version(latest), "0.8.16", recordingCallbacks(dismissed))
            assertEquals(listOf("dismiss"), dismissed)
        }
    }

    @Test
    fun aFailedRequeryLeavesARetryThatRequeriesFirst() {
        val events = mutableListOf<String>()
        applyRequeryResult(null, "0.8.16", recordingCallbacks(events))
        val failed = UpdateUiState.Failed(UpdateFailure.Network, requeryRequired = true)
        assertEquals(listOf("state:$failed"), events)
        assertTrue(retryNeedsRequery(failed))
        assertFalse(retryNeedsRequery(UpdateUiState.Failed(UpdateFailure.Network)))
        assertFalse(retryNeedsRequery(UpdateUiState.Failed(UpdateFailure.Install)))
        assertFalse(retryNeedsRequery(UpdateUiState.Ready))
    }

    @Test
    fun installWaitTimesOutToRetryableFailureAndSuccessDismisses() {
        assertEquals(120_000L, UPDATE_INSTALL_TIMEOUT_MS)
        assertEquals(InstallWaitDecision.Dismiss, installWaitDecision(InstallOutcome.Success))
        assertEquals(InstallWaitDecision.Fail, installWaitDecision(InstallOutcome.Failed("x")))
        assertEquals(InstallWaitDecision.Fail, installWaitDecision(null))

        val timedOut = UpdateUiState.Failed(UpdateFailure.Install)
        assertTrue(canDismissUpdate(timedOut, forced = false))
        assertFalse(canDismissUpdate(timedOut, forced = true))
        assertFalse(isBusy(timedOut))
    }

    @Test
    fun cacheFileNameSanitizesTheLatestVersion() {
        assertEquals("qr-libre-0.8.16.apk", updateCacheFileName("0.8.16"))
        assertEquals("qr-libre-0.9.0-lite.apk", updateCacheFileName("0.9.0-lite"))
        val unsafe = listOf("../../etc/passwd", "..", ".", "", "a/b\\c", "..\\..\\x")
        for (raw in unsafe) {
            val name = updateCacheFileName(raw)
            assertTrue(name.startsWith("qr-libre-") && name.endsWith(".apk"))
            assertFalse(name.contains('/'))
            assertFalse(name.contains('\\'))
            assertFalse(name.contains(".."))
            assertTrue(name.removePrefix("qr-libre-").removeSuffix(".apk").isNotEmpty())
        }
        assertEquals(updateCacheFileName("../.."), updateCacheFileName("../.."))
        assertNotEquals(updateCacheFileName("../.."), updateCacheFileName("..\\.."))
    }

    @Test
    fun busyGuardRejectsASecondStartUntilFinished() {
        val guard = UpdateBusyGuard()
        assertTrue(guard.tryStart())
        assertFalse(guard.tryStart())
        guard.finish()
        assertTrue(guard.tryStart())
    }

    private fun recordingCallbacks(events: MutableList<String>): UpdateFlowCallbacks =
        UpdateFlowCallbacks(
            onState = { events += "state:$it" },
            onVersionChanged = { events += "versionChanged:${it.latest}" },
            onDismiss = { events += "dismiss" },
        )

    private fun version(latest: String): AppVersionInfo =
        AppVersionInfo(
            minimum = "0.0.0",
            latest = latest,
            updateUrl = "",
            message = "",
        )
}
