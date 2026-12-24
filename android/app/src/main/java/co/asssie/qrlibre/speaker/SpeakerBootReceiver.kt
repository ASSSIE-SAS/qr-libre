package co.asssie.qrlibre.speaker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.asssie.qrlibre.bluetooth.hasBluetoothReceivePermissions
import co.asssie.qrlibre.data.preferences.PairingStore

/**
 * Brings the speaker link back after a reboot (#120).
 *
 * A speaker on a counter restarts by itself after an update or a dead battery,
 * and nobody opens the app to notice it went quiet. Only the speaker role is
 * restored: its service is a `connectedDevice` one, which Android still lets an
 * app start from boot, while the `mediaPlayback` type of a capture phone is not
 * allowed there since Android 15.
 */
class SpeakerBootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val store = PairingStore(context)
        val restore =
            shouldRestoreSpeakerOnBoot(
                role = store.role(),
                peer = store.peer(),
                bluetoothGranted = hasBluetoothReceivePermissions(context),
            )
        // reconcile() already survives a start the system refuses.
        if (restore) SpeakerService.reconcile(context)
    }
}
