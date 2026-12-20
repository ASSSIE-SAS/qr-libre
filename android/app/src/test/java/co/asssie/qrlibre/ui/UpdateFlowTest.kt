package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.update.UpdateFailure
import org.junit.Assert.assertFalse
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
}
