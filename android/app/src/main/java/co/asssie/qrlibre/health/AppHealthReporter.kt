package co.asssie.qrlibre.health

import android.content.Context
import android.os.PowerManager
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.crash.CrashStore
import co.asssie.qrlibre.crash.pendingCrashUploadFile
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.appStateBody
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.domain.AppHealthState
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.domain.SpeakerLink
import co.asssie.qrlibre.domain.shouldReportAppHealth
import co.asssie.qrlibre.notifications.NotificationAccess
import co.asssie.qrlibre.pairing.SpeakerConnection
import co.asssie.qrlibre.speaker.SpeakerServiceControl
import co.asssie.qrlibre.speaker.hasNotificationPermission
import kotlin.concurrent.thread

/**
 * Tells the backend, for a paired phone, what can stop QR Libre from
 * announcing (#16): the last crash, once, and the phone settings when they
 * change and at least once a day. Best effort and silent: without network it
 * is retried on the next call.
 */
internal object AppHealthReporter {
    private const val PREFS = "qr_libre_app_health"
    private const val KEY_LAST = "last_state"
    private const val KEY_LAST_AT = "last_state_at"
    private const val HTTP_CREATED = 201
    private const val HTTP_BAD_REQUEST = 400

    /** From the UI thread: does the work on a background thread. */
    fun sync(context: Context) {
        val appContext = context.applicationContext
        thread(name = "app-health") { syncBlocking(appContext) }
    }

    /** From a background thread, such as the email poll. */
    fun syncBlocking(
        context: Context,
        client: BackendClient = BackendClient(signer = DeviceAttestation(context)),
    ) {
        val device = DeviceTokenStore(context).load() ?: return
        if (!LegalGate.canUseDataFeatures(LegalStore(context).acceptedVersion())) return
        runCatching { sendPendingCrash(context, client, device.token) }
        runCatching { sendStateIfDue(context, client, device.token) }
    }

    private fun sendPendingCrash(
        context: Context,
        client: BackendClient,
        token: String,
    ) {
        val store = CrashStore(pendingCrashUploadFile(context.filesDir))
        val body = store.read() ?: return
        val code = client.reportCrash(token, body)
        // A report the backend refuses as malformed is dropped too: resending
        // it would only be refused again.
        if (code == HTTP_CREATED || code == HTTP_BAD_REQUEST) store.clear()
    }

    private fun sendStateIfDue(
        context: Context,
        client: BackendClient,
        token: String,
    ) {
        val state = currentState(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val due =
            shouldReportAppHealth(
                currentKey = state.key(),
                lastKey = prefs.getString(KEY_LAST, null),
                lastSentAtMs = prefs.getLong(KEY_LAST_AT, 0L),
                nowMs = now,
            )
        if (due && client.reportAppState(token, appStateBody(state))) {
            prefs
                .edit()
                .putString(KEY_LAST, state.key())
                .putLong(KEY_LAST_AT, now)
                .apply()
        }
    }

    internal fun currentState(context: Context): AppHealthState {
        val power = context.getSystemService(PowerManager::class.java)
        return AppHealthState(
            notificationAccess = !BuildConfig.LITE && NotificationAccess.isGranted(context),
            postNotifications = hasNotificationPermission(context),
            batteryUnrestricted =
                power?.isIgnoringBatteryOptimizations(context.packageName) == true,
            speaker = speakerLink(context),
        )
    }

    /** Reads the live link only when a peer is stored, so an unpaired phone
     * never creates the Bluetooth broadcaster just to report. */
    private fun speakerLink(context: Context): SpeakerLink {
        val pairing = PairingStore(context)
        if (pairing.peer() == null) return SpeakerLink.UNPAIRED
        val linked =
            when (pairing.role()) {
                DeviceRole.CAPTURE -> CaptureBroadcaster.get(context).speakerLinked.value
                DeviceRole.SPEAKER ->
                    SpeakerServiceControl.state.value.connection == SpeakerConnection.CONNECTED
            }
        return SpeakerLink.of(hasPeer = true, linked = linked)
    }
}
