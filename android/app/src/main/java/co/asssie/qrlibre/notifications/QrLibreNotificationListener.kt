package co.asssie.qrlibre.notifications

import android.app.Notification
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.preferences.SelectedApps
import co.asssie.qrlibre.data.events.SelectionEvents
import co.asssie.qrlibre.domain.parsePaymentNotice
import co.asssie.qrlibre.domain.radarAccountForPaymentNotice
import co.asssie.qrlibre.domain.radarRecordForNotification
import co.asssie.qrlibre.pairing.CaptureMessage
import co.asssie.qrlibre.speaker.AndroidCueSink
import co.asssie.qrlibre.speaker.AnnouncementGate
import co.asssie.qrlibre.speaker.LocalAnnouncer
import co.asssie.qrlibre.speaker.notificationAnnouncementEligible
import co.asssie.qrlibre.speaker.shouldAnnounceAsFallback
import co.asssie.qrlibre.speaker.shouldAnnounceLocally
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Stores the text of notifications from the apps the user picked.
 * It never posts, dismisses or answers notifications.
 *
 * The callback thread is only used to copy the few strings it needs; the row,
 * the signature check and the Bluetooth send run on one sequential worker, so
 * notifications are processed in the order the system posted them and the main
 * thread never waits on SQLite or the package manager.
 *
 * It is also the voice of the single-phone mode right after a reboot: Android
 * 15 refuses a `mediaPlayback` foreground start there, so this listener
 * attaches a [AndroidCueSink] to [LocalAnnouncer] and speaks the capture
 * itself. The foreground service takes the queue over when it is running, and
 * the queue keeps exactly one consumer either way.
 */
class QrLibreNotificationListener : NotificationListenerService() {

    private val store by lazy { PairingStore(this) }
    private val selected by lazy { SelectedApps(this) }

    /**
     * The whole capture pipeline, one event at a time. The system can deliver
     * several notifications in a burst; a single-parallelism dispatcher keeps
     * the stored rows and the queue in the same order without a lock.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    /** Separate from the worker: this one waits on change signals, not rows. */
    private val observerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The selected packages, refreshed on the app's own selection signal. */
    @Volatile
    private var selectedPackages: Set<String> = emptySet()

    /** The local-voice decision, refreshed on every pairing change. */
    @Volatile
    private var announceHere = false

    /**
     * Whether this phone speaks a notice its paired speaker did not get, refreshed with the same snapshot.
     */
    @Volatile
    private var announceIfUndelivered = false

    /** Whether this phone emits frames, refreshed with the same snapshot. */
    @Volatile
    private var captureRole = false

    /** The player this listener attached to [LocalAnnouncer], when it owns it. */
    private var cuePlayer: AndroidCueSink? = null

    private val storeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshPairingSnapshot() }

    override fun onCreate() {
        super.onCreate()
        store.observe(storeListener)
        selectedPackages = selected.selected()
        refreshPairingSnapshot()
        // The app emits this signal from the one writer of the selection, so
        // the callback thread can decide with a field read instead of a
        // preference lookup per notification.
        observerScope.launch {
            SelectionEvents.version.collect { selectedPackages = selected.selected() }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ListenerConnection.onListenerConnected()
        // A rebind may be the first callback after the process restarted, so
        // the cached decisions are re-read once here.
        selectedPackages = selected.selected()
        refreshPairingSnapshot()
        // A capture phone may already have a role, a QR payload and a peer.
        // This reconciles advertising after a reboot or a rebind.
        try {
            CaptureBroadcaster.get(this).start()
        } catch (error: Exception) {
            Log.d(TAG, "Bluetooth start skipped")
        }
        // Catch up on notifications posted while the service was not bound
        // (an app update, a force-stop or a system rebind): store them without
        // announcing or broadcasting an old notice.
        scope.launch {
            val active = runCatching { activeNotifications }.getOrNull() ?: return@launch
            val now = System.currentTimeMillis()
            active.forEach { posted ->
                val payload = payloadFrom(posted) ?: return@forEach
                // Only recover notices posted around the rebind; an old
                // notification still parked in the shade is not new money.
                if (now - payload.epochMs > ACTIVE_CATCHUP_WINDOW_MS) return@forEach
                handleNotification(
                    payload.sourcePackage,
                    payload.title,
                    payload.body,
                    payload.epochMs,
                    announce = false,
                )
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ListenerConnection.onListenerDisconnected()
    }

    override fun onDestroy() {
        // The process may outlive this service instance. Clear the signal here
        // too, so a killed or unbound listener cannot leave a stale "connected".
        ListenerConnection.onListenerDisconnected()
        store.stopObserving(storeListener)
        observerScope.cancel()
        // Only the player this listener owns is detached and closed; a service
        // that owns the queue keeps speaking.
        if (cuePlayer != null) LocalAnnouncer.detach()
        cuePlayer?.close()
        cuePlayer = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val payload = payloadFrom(sbn) ?: return
        // Only these strings leave the callback thread; the rest is sequential.
        scope.launch {
            handleNotification(
                payload.sourcePackage,
                payload.title,
                payload.body,
                payload.epochMs,
            )
        }
    }

    private data class NotificationPayload(
        val sourcePackage: String,
        val title: String,
        val body: String,
        val epochMs: Long,
    )

    /** Copies the selected notification text on the callback thread. */
    private fun payloadFrom(posted: StatusBarNotification?): NotificationPayload? {
        val sbn = posted ?: return null
        val sourcePackage = sbn.packageName ?: return null
        if (sourcePackage == packageName) return null
        if (sourcePackage !in selectedPackages) return null

        val extras = sbn.notification?.extras ?: return null
        val title = normalizeNotificationText(
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        )
        val body = normalizeBody(extras)
        if (title.isEmpty() && body.isEmpty()) return null
        val epochMs = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()
        return NotificationPayload(sourcePackage, title, body, epochMs)
    }

    /** Stores one notification and, when this phone speaks alone, announces it. */
    private suspend fun handleNotification(
        sourcePackage: String,
        title: String,
        body: String,
        epochMs: Long,
        announce: Boolean = true,
    ) {
        try {
            val db = CapturesDb.get(this)
            if (db.hasRecentDuplicate(sourcePackage, title, body, epochMs)) {
                // A second callback for a post that is already stored: skip the
                // row and the frame, so the speaker announces it only once.
                Log.d(TAG, "Duplicate notification skipped for $sourcePackage")
                return
            }
            // Only the real provider can mark a credit. A sideloaded lookalike
            // with the same package is stored but never announced or summed.
            val app = appLabel(sourcePackage)
            val providerVerified = ProviderVerifier.isTrusted(this, sourcePackage)
            val rowId = db.insertCapture(
                packageName = sourcePackage,
                app = app,
                title = title,
                body = body,
                epochMs = epochMs,
                source = CaptureSource.NOTIFICATION,
                verified = providerVerified,
            )
            if (rowId <= 0) return
            CaptureEvents.notifyChanged()
            val amountMinor = if (providerVerified) {
                parsePaymentNotice(sourcePackage, title, body)?.amountMinor
            } else {
                null
            }
            // Verified incoming payments register their account, and verified
            // outgoing debits feed the 4x1000 radar; unverified lookalikes and
            // unrecognised notices never reach the store.
            val radar = RadarStore(this)
            radarAccountForPaymentNotice(sourcePackage, title, body, providerVerified)?.let { account ->
                radar.ensureAccount(account.entityKey, account.displayName)
            }
            radarRecordForNotification(sourcePackage, title, body, epochMs, providerVerified)?.let { record ->
                radar.ensureAccount(record.entityKey, record.displayName)
                radar.recordDebit(record.entityKey, record.amountMinor, record.occurredAtMs, record.source)
            }
            val message = CaptureMessage(
                id = rowId,
                app = app,
                title = title,
                body = body,
                epochMs = epochMs,
                verdict = null,
                amountMinor = amountMinor,
                packageName = sourcePackage,
                providerVerified = providerVerified,
            )
            // The cross-channel gate runs once, before any sound or Bluetooth
            // frame, so a payment also announced by email stays silent on
            // whichever phone would have played it.
            val announceAllowed =
                announce &&
                    providerVerified &&
                    amountMinor != null &&
                    notificationAnnouncementEligible(
                        captureRole = captureRole,
                        announceHere = announceHere,
                        announceIfUndelivered = announceIfUndelivered,
                    ) &&
                    AnnouncementGate.shouldAnnounce(
                        amountMinor,
                        AnnouncementGate.Source.NOTIFICATION,
                        System.currentTimeMillis(),
                    )
            val delivered = if (announceAllowed) broadcastCapture(message) else false
            // Only a row that exists reaches the local voice, and only after
            // the Bluetooth send. The decision comes from the pairing snapshot
            // refreshed on every change, so the worker does not re-read the
            // store for each notice. A paired speaker that did not get
            // this notice leaves it to this phone, so it is never lost.
            val speakHere = announceAllowed && (announceHere || (announceIfUndelivered && !delivered))
            if (speakHere) {
                announceLocally(sourcePackage, message)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // A listener must never crash the notification pipeline. Only the
            // exception type is logged: Log.w survives R8 in release builds and
            // an exception message or its causes may carry notification text.
            Log.w(TAG, "Could not save notification from $sourcePackage: ${error.javaClass.simpleName}")
        }
    }

    /**
     * Queues one stored capture for this phone's voice.
     *
     * The player is built on the main thread because the speech engine wants a
     * looper, and it is kept for the life of the listener. When the service
     * already owns the queue, nothing is built: [LocalAnnouncer.publish] hands
     * the notice to that consumer instead.
     */
    private suspend fun announceLocally(packageName: String, message: CaptureMessage) {
        if (!LocalAnnouncer.isAttached()) {
            val player = cuePlayer ?: withContext(Dispatchers.Main.immediate) {
                AndroidCueSink(this@QrLibreNotificationListener).also { cuePlayer = it }
            }
            LocalAnnouncer.ensure(player)
        }
        LocalAnnouncer.publish(packageName, message)
    }

    /**
     * Re-reads the pairing once per change instead of once per notification:
     * the peer secret has to be decrypted, and the callback thread must not
     * pay for it.
     */
    private fun refreshPairingSnapshot() {
        val role = store.role()
        val peer = store.peer()
        val enabled = store.announceLocal()
        captureRole = role == DeviceRole.CAPTURE
        announceHere = shouldAnnounceLocally(role, peer, enabled)
        announceIfUndelivered = shouldAnnounceAsFallback(
            role,
            peer,
            enabled,
            delivered = false,
        )
    }

    /**
     * Forwards an already stored capture when this phone is the emitter.
     *
     * Guarded separately from the insert: a Bluetooth failure is logged without
     * text and can never roll back or hide the capture that is already stored.
     * Returns whether some subscriber was sent the frame.
     */
    private fun broadcastCapture(message: CaptureMessage): Boolean =
        try {
            captureRole && CaptureBroadcaster.get(this).onCaptured(message)
        } catch (error: Exception) {
            Log.d(TAG, "Bluetooth send skipped: ${error.javaClass.simpleName}")
            false
        }

    /** Reads the four text fields the app cares about, without duplicates. */
    private fun normalizeBody(extras: Bundle): String =
        listOf(
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_SUB_TEXT,
        )
            .mapNotNull { key -> extras.getCharSequence(key)?.toString() }
            .map(::normalizeNotificationText)
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")

    private fun appLabel(packageName: String): String {
        val pm = packageManager
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private companion object {
        /** Window used to recover notifications posted while unbound. */
        private const val ACTIVE_CATCHUP_WINDOW_MS = 15L * 60L * 1000L

        const val TAG = "QrLibreListener"
    }
}
