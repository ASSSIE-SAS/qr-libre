package co.asssie.qrlibre

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.notifications.ListenerConnection
import co.asssie.qrlibre.notifications.NotificationAccess
import co.asssie.qrlibre.speaker.SpeakerService
import co.asssie.qrlibre.ui.QrLibreApp
import co.asssie.qrlibre.ui.QrLibreTheme

class MainActivity : ComponentActivity() {

    private var notificationAccess by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is light only, so both system bars keep dark icons. The scrim
        // matches the page so devices that respect it do not show a mismatched
        // band and the first frame never flashes white-on-white.
        val pageScrim = 0xFFF5F4F0.toInt()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(pageScrim, pageScrim),
            navigationBarStyle = SystemBarStyle.light(pageScrim, pageScrim),
        )
        setContent {
            QrLibreTheme {
                val listenerConnected by
                    ListenerConnection.connected.collectAsStateWithLifecycle()
                // The speaker link and its voice belong to SpeakerService. The
                // activity only renders the settings surface; the pairing
                // screen reads the service state directly.
                QrLibreApp(
                    notificationAccess = notificationAccess,
                    listenerConnected = listenerConnected,
                    onOpenNotificationSettings = ::openNotificationSettings,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The service keeps the speaker link alive across a lock or a
        // backgrounded app. Reconcile on launch so a speaker that was force-
        // stopped or restarted comes back listening; the capture role only
        // stops a leftover service.
        SpeakerService.reconcile(this)
    }

    override fun onResume() {
        super.onResume()
        // The user may have flipped the switch in system settings.
        notificationAccess = NotificationAccess.isGranted(this)
        // A force-stop or a reboot leaves the listener unbound even while the
        // setting stays on. Asking the system to rebind fixes that on open.
        NotificationAccess.requestRebind(this)
    }

    private fun openNotificationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                // No settings activity to open on this device. The permission
                // card still explains what is missing.
            }
        }
    }
}
