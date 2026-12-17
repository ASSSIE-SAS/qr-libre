package co.asssie.qrlibre.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.AdvertiseSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.preferences.ThemeStore
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.SYNC_WINDOW_MS
import co.asssie.qrlibre.domain.SyncCredit
import co.asssie.qrlibre.domain.syncCredits
import co.asssie.qrlibre.pairing.CaptureConfig
import co.asssie.qrlibre.pairing.CaptureFrame
import co.asssie.qrlibre.pairing.CaptureMessage
import co.asssie.qrlibre.pairing.encodeBase64Url
import co.asssie.qrlibre.pairing.hasAdvertisingCapacity
import co.asssie.qrlibre.pairing.isAllowedSubscriber
import co.asssie.qrlibre.pairing.isSyncRequest
import co.asssie.qrlibre.pairing.isStoredDisplay
import co.asssie.qrlibre.pairing.peerOnFirstConnection
import co.asssie.qrlibre.pairing.refreshedPeerName
import co.asssie.qrlibre.pairing.sealConfig
import co.asssie.qrlibre.pairing.sealFrame
import co.asssie.qrlibre.pairing.shouldAdvertise
import co.asssie.qrlibre.pairing.shouldBroadcast
import co.asssie.qrlibre.pairing.shouldSend
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The emitter side of the Bluetooth link: a GATT server that announces the
 * service named in the pairing QR and pushes signed capture frames to every
 * subscribed central (the speaker phone, a display, or both).
 *
 * The class fails closed. Missing runtime permission, Bluetooth off, no
 * adapter, no local payload or a failed GATT call all end in a debug log line
 * and a quiet return; no exception escapes and no capture text is logged.
 *
 * The instance is process-wide because the notification listener and the
 * pairing screen both need to reach it. [start] may be called repeatedly: it
 * reconciles the server and the advertisement with the persisted role.
 *
 * Frames longer than the negotiated MTU need the receiver to request a larger
 * ATT MTU before subscribing; the server only notifies.
 */
class CaptureBroadcaster private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val store = PairingStore(appContext)
    private val manager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val lock = Any()
    private var server: BluetoothGattServer? = null
    private var characteristic: BluetoothGattCharacteristic? = null
    private var advertisedUuid: String? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var advertiseCallback: AdvertiseCallback? = null
    private var advertising = false
    private val connectedDevices = mutableSetOf<BluetoothDevice>()
    private val subscribers = mutableSetOf<BluetoothDevice>()

    private data class PendingFrame(
        val id: Long,
        val uid: String,
        val app: String,
        val pkg: String,
        val providerVerified: Boolean,
        val epochMs: Long,
        val verdict: String?,
        val amountMinor: Long,
        val backfill: Boolean,
    )

    private data class Outbound(val device: BluetoothDevice?, val frame: PendingFrame)

    private val handler = Handler(Looper.getMainLooper())
    private val outbound = ArrayDeque<Outbound>()
    private var drainScheduled = false
    private val drainRunnable = Runnable {
        synchronized(lock) {
            drainScheduled = false
            drainOneLocked()
        }
    }
    private val _speakerLinked = MutableStateFlow(false)

    /**
     * Whether a speaker phone (never the display) currently subscribed to
     * notifications. A stored peer that is off or out of range is not linked,
     * so the capture screen can show its local fallback instead.
     */
    val speakerLinked: StateFlow<Boolean> = _speakerLinked.asStateFlow()
    private val _displayLinked = MutableStateFlow(false)

    /** The stored display has subscribed; a bond alone is not a live link. */
    val displayLinked: StateFlow<Boolean> = _displayLinked.asStateFlow()

    private val adapterReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, ERROR_STATE)) {
                BluetoothAdapter.STATE_ON ->
                    synchronized(lock) { startLocked() }

                BluetoothAdapter.STATE_OFF,
                BluetoothAdapter.STATE_TURNING_OFF,
                -> synchronized(lock) { teardownLocked() }
            }
        }
    }

    init {
        registerAdapterReceiver()
    }

    /** Starts or reconciles the emitter side with the persisted role and peer. */
    fun start() {
        synchronized(lock) { startLocked() }
    }

    /**
     * Sends the capture phone's theme and day window to the paired speaker.
     * Displays are skipped: they only consume payment frames. Called after a
     * subscription and whenever the owner changes either setting.
     */
    fun notifyConfigChanged() {
        synchronized(lock) {
            try {
                if (store.role() != DeviceRole.CAPTURE) return
                val payload = store.localPayload() ?: return
                val server = server ?: return
                val characteristic = characteristic ?: return
                val targets = subscribers.filter { device ->
                    !isStoredDisplay(remoteAddressOf(device), store.displayAddress())
                }
                if (targets.isEmpty()) return
                val cutoff = DayCutoffStore(appContext)
                val config = CaptureConfig(
                    darkTheme = ThemeStore(appContext).isDark(),
                    dayStartHour = cutoff.startHour(),
                    dayEndHour = cutoff.endHour(),
                )
                val sealed = sealConfig(config, payload.secret).toByteArray(Charsets.UTF_8)
                var sent = 0
                for (device in targets) {
                    if (notify(server, characteristic, device, sealed)) sent++
                }
                debug("config sent to $sent subscriber(s)")
            } catch (error: Exception) {
                debug("config send failed: ${error.javaClass.simpleName}")
            }
        }
    }

    /**
     * Sends [message] to every subscribed central when this phone captures and
     * at least one subscriber is live. A stored peer is not required, so a
     * display can receive frames without a speaker ever pairing.
     *
     * Returns true only when the Bluetooth stack accepted the frame for at
     * least one subscriber, so the caller can speak the notice itself when
     * nobody else will.
     */
    fun onCaptured(message: CaptureMessage): Boolean {
        return synchronized(lock) {
            try {
                val role = store.role()
                val payload = store.localPayload()
                if (role != DeviceRole.CAPTURE || payload == null) {
                    debug("send skipped: not a configured capture phone")
                    teardownLocked()
                    return false
                }
                if (!hasBluetoothSendPermissions(appContext)) {
                    debug("send skipped: Bluetooth permission not granted")
                    return false
                }

                // A fresh install, a role change or a rotated payload leaves
                // the running server stale until the next capture.
                ensureServerLocked(payload.serviceUuid)
                if (!advertising && hasAdvertisingCapacity(connectedDevices.size)) {
                    startAdvertisingLocked(payload.serviceUuid)
                }

                if (!shouldSend(role, subscribers.size)) {
                    debug("send skipped: no subscribed consumer")
                    return false
                }
                // A debit, marketing notice or unknown notice stays on the
                // capture phone. Only a parsed credit crosses the link.
                val amountMinor = message.amountMinor
                if (!shouldBroadcast(amountMinor)) {
                    debug("send skipped: not a parsed credit")
                    return false
                }

                val pending = PendingFrame(
                    id = message.id,
                    uid = if (message.source == CaptureSource.EMAIL) {
                        "e:${message.id}"
                    } else {
                        "n:${message.id}"
                    },
                    app = message.app,
                    pkg = message.packageName,
                    providerVerified = message.providerVerified,
                    epochMs = message.epochMs,
                    verdict = message.verdict,
                    amountMinor = checkNotNull(amountMinor),
                    backfill = false,
                )
                if (outbound.isEmpty() && !drainScheduled) {
                    val server = server ?: return false
                    val characteristic = characteristic ?: return false
                    val sent = notifyFrameLocked(
                        server = server,
                        characteristic = characteristic,
                        targets = subscribers.toList(),
                        pending = pending,
                        secret = payload.secret,
                    )
                    debug("frame sent to $sent subscriber(s)")
                    return sent > 0
                }
                // A live payment must not wait behind a paced backfill.
                outbound.addFirst(Outbound(device = null, frame = pending))
                if (drainScheduled) {
                    handler.removeCallbacks(drainRunnable)
                    drainScheduled = false
                }
                scheduleDrainLocked(0L)
                true
            } catch (error: Exception) {
                // A Bluetooth problem must never propagate into the capture path.
                debug("send failed: ${error.javaClass.simpleName}")
                false
            }
        }
    }

    /** Stops advertising and releases the GATT server. */
    fun close() {
        synchronized(lock) { teardownLocked() }
        try {
            appContext.unregisterReceiver(adapterReceiver)
        } catch (_: IllegalArgumentException) {
            // Never registered, or the process is already shutting down.
        }
    }

    private fun startLocked() {
        try {
            val role = store.role()
            val peer = store.peer()
            val payload = store.localPayload()
            if (!shouldAdvertise(role, peer) || payload == null) {
                debug("advertise skipped: not a configured capture phone")
                teardownLocked()
                return
            }
            if (!hasBluetoothSendPermissions(appContext)) {
                debug("advertise skipped: Bluetooth permission not granted")
                return
            }

            val adapter = manager?.adapter
            if (adapter == null) {
                debug("advertise skipped: no Bluetooth adapter")
                return
            }
            if (!adapter.isEnabled) {
                debug("advertise skipped: Bluetooth is off")
                return
            }

            ensureServerLocked(payload.serviceUuid)
            if (hasAdvertisingCapacity(connectedDevices.size)) {
                startAdvertisingLocked(payload.serviceUuid)
            }
        } catch (error: Exception) {
            debug("start failed: ${error.javaClass.simpleName}")
        }
    }

    private fun ensureServerLocked(serviceUuid: String) {
        if (server != null && advertisedUuid == serviceUuid) return

        // A rotated identity needs a new advertisement as well as a new
        // server: keeping the old one on air hides this phone from a speaker
        // that just scanned the new QR.
        teardownLocked()
        val manager = manager ?: return
        val uuid = UUID.fromString(serviceUuid)

        val callback = object : BluetoothGattServerCallback() {
            override fun onConnectionStateChange(
                device: BluetoothDevice?,
                status: Int,
                newState: Int,
            ) {
                synchronized(lock) {
                    when (newState) {
                        BluetoothGatt.STATE_CONNECTED -> {
                            // With a provisioned display, only that public
                            // address may connect. Anything else is cancelled
                            // before it can subscribe or become the peer.
                            val displayAddress = store.displayAddress()
                            if (device != null &&
                                displayAddress != null &&
                                !isStoredDisplay(remoteAddressOf(device), displayAddress)
                            ) {
                                debug("non-display connection rejected")
                                server?.cancelConnection(device)
                                return@synchronized
                            }
                            if (device != null) connectedDevices += device
                            // Advertising may stay up while connections are
                            // active, so keep the door open until the cap is
                            // reached; one speaker must not hide the phone
                            // from the display, or the reverse.
                            if (!hasAdvertisingCapacity(connectedDevices.size)) {
                                stopAdvertisingLocked()
                            }
                            if (isStoredDisplay(remoteAddressOf(device), store.displayAddress())) {
                                // The display is a consumer, not the speaker.
                                // Recording it as the peer would make
                                // "Desemparejar" forget the wrong device.
                                debug("display connected")
                            } else {
                                recordFirstPeerLocked(device)
                                refreshPeerNameLocked(device)
                                debug("peer connected")
                            }
                        }

                        BluetoothGatt.STATE_DISCONNECTED -> {
                            if (device != null) {
                                connectedDevices -= device
                                subscribers -= device
                                outbound.removeAll { it.device == device }
                                if (outbound.isEmpty()) {
                                    handler.removeCallbacks(drainRunnable)
                                    drainScheduled = false
                                }
                            }
                            publishLinkLocked()
                            debug("peer disconnected")
                            // Re-read the role and permissions: the phone may
                            // have been unpaired, switched to speaker or lost
                            // permission while this link was up.
                            startLocked()
                        }
                    }
                }
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    debug("connection state status $status")
                }
            }

            override fun onDescriptorWriteRequest(
                device: BluetoothDevice?,
                requestId: Int,
                descriptor: BluetoothGattDescriptor?,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?,
            ) {
                val enabled = value != null &&
                    (
                        value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ||
                            value.contentEquals(BluetoothGattDescriptor.ENABLE_INDICATION_VALUE)
                        )
                var sendConfig = false
                if (descriptor?.uuid == CLIENT_CONFIG_UUID && device != null) {
                    val allowed = isAllowedSubscriber(
                        remoteAddress = remoteAddressOf(device),
                        displayAddress = store.displayAddress(),
                        peerAddress = store.peer()?.address,
                    )
                    if (enabled && !allowed) {
                        if (responseNeeded) {
                            server?.sendResponse(
                                device,
                                requestId,
                                BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION,
                                offset,
                                null,
                            )
                        }
                        debug("subscription rejected")
                        return
                    }
                    synchronized(lock) {
                        if (enabled) subscribers += device else subscribers -= device
                        publishLinkLocked()
                    }
                    @Suppress("DEPRECATION")
                    descriptor.value = if (enabled) {
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    } else {
                        BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                    }
                    sendConfig = enabled && allowed
                    debug("subscription ${if (enabled) "on" else "off"}")
                }
                if (responseNeeded) {
                    server?.sendResponse(
                        device,
                        requestId,
                        BluetoothGatt.GATT_SUCCESS,
                        offset,
                        null,
                    )
                }
                if (sendConfig) notifyConfigChanged()
            }

            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice?,
                requestId: Int,
                characteristic: BluetoothGattCharacteristic?,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?,
            ) {
                // The characteristic only carries what the emitter pushes up;
                // acks keep the peer's stack happy without reading its writes.
                if (characteristic?.uuid != CAPTURE_CHARACTERISTIC_UUID) {
                    if (responseNeeded) {
                        server?.sendResponse(
                            device,
                            requestId,
                            BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED,
                            offset,
                            null,
                        )
                    }
                    return
                }
                if (responseNeeded) {
                    server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
                }
                // The speaker asks for the capture phone's recent credits after
                // subscribing; an older speaker never writes, so it gets none.
                val raw = String(value ?: ByteArray(0), Charsets.UTF_8)
                val payload = store.localPayload()
                if (device != null && payload != null && isSyncRequest(raw, payload.secret)) {
                    synchronized(lock) { requestBackfillLocked(device) }
                }
            }
        }

        val opened = manager.openGattServer(appContext, callback) ?: run {
            debug("GATT server not available")
            return
        }

        val service = BluetoothGattService(uuid, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val captureCharacteristic = BluetoothGattCharacteristic(
            CAPTURE_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
        captureCharacteristic.addDescriptor(
            BluetoothGattDescriptor(
                CLIENT_CONFIG_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or
                    BluetoothGattDescriptor.PERMISSION_WRITE,
            ),
        )
        service.addCharacteristic(captureCharacteristic)

        if (!opened.addService(service)) {
            debug("GATT service rejected")
            opened.close()
            return
        }

        server = opened
        characteristic = captureCharacteristic
        advertisedUuid = serviceUuid
        debug("GATT service ready")
    }

    /**
     * Records the first speaker that connects, so the pairing screen can name
     * it and "Desemparejar" has something to forget.
     *
     * The scanner already holds the pairing secret and every frame is signed
     * with it, so reaching the service is the authorization; this only keeps
     * the persisted peer in step with the live link. An existing peer is never
     * replaced, and neither the remote name nor the secret reaches the log.
     * The display is excluded by address before this runs, so it never becomes
     * the stored speaker.
     */
    private fun recordFirstPeerLocked(device: BluetoothDevice?) {
        try {
            if (device == null) return
            if (store.role() != DeviceRole.CAPTURE) return
            // A provisioned display is the only consumer; never let a
            // non-display connection become the stored speaker.
            if (store.displayAddress() != null) return
            val payload = store.localPayload() ?: return
            val peer = peerOnFirstConnection(
                existing = store.peer(),
                remoteName = device.name,
                localSecretBase64Url = encodeBase64Url(payload.secret),
                serviceUuid = payload.serviceUuid,
                remoteAddress = remoteAddressOf(device),
            ) ?: return
            store.savePeer(peer)
            debug("first peer recorded")
        } catch (error: Exception) {
            // A missing permission or an unreadable name must not break the link.
            debug("peer record failed: ${error.javaClass.simpleName}")
        }
    }

    /**
     * Upgrades a peer stored under the generic fallback label once the remote
     * name is readable, so the pairing screen stops showing "Dispositivo". Only
     * the name is rewritten; an existing real name is left alone.
     *
     * Neither the remote name nor the secret reaches the log.
     */
    private fun refreshPeerNameLocked(device: BluetoothDevice?) {
        try {
            if (device == null) return
            if (store.role() != DeviceRole.CAPTURE) return
            // A provisioned display is the only consumer; never let a
            // non-display connection become the stored speaker.
            if (store.displayAddress() != null) return
            val peer = store.peer() ?: return
            val refreshed = refreshedPeerName(peer, device.name) ?: return
            store.savePeer(refreshed)
            debug("peer name refreshed")
        } catch (error: Exception) {
            // An unreadable name must not break the link; try again next time.
            debug("peer refresh failed: ${error.javaClass.simpleName}")
        }
    }

    /**
     * The remote MAC address, or null when the stack refuses to read it. The
     * address itself never reaches the log.
     */
    private fun remoteAddressOf(device: BluetoothDevice?): String? = try {
        device?.address
    } catch (_: Exception) {
        null
    }

    private fun startAdvertisingLocked(serviceUuid: String) {
        if (advertising) return

        val adapter = manager?.adapter ?: return
        if (!adapter.isEnabled) return
        val advertiser = adapter.bluetoothLeAdvertiser ?: run {
            debug("advertise skipped: peripheral mode not supported")
            return
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(UUID.fromString(serviceUuid)))
            .setIncludeTxPowerLevel(false)
            .build()
        // The name rides in the scan response so the 31-byte advertising
        // packet keeps room for the 128-bit service UUID.
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()

        val callback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                debug("advertising started")
            }

            override fun onStartFailure(errorCode: Int) {
                synchronized(lock) {
                    // A late answer about a replaced advertisement says
                    // nothing about the one on air now.
                    if (this@CaptureBroadcaster.advertiseCallback === this) advertising = false
                }
                debug("advertising failed: $errorCode")
            }
        }
        try {
            advertiser.startAdvertising(settings, data, scanResponse, callback)
            // Treat the request as live until the callback says otherwise, so a
            // second start in the same capture does not double-advertise.
            advertising = true
            this.advertiser = advertiser
            this.advertiseCallback = callback
        } catch (error: Exception) {
            advertising = false
            debug("advertising failed: ${error.javaClass.simpleName}")
        }
    }

    /** Recomputes [speakerLinked] from the currently subscribed devices. */
    private fun publishLinkLocked() {
        val displayAddress = store.displayAddress()
        _speakerLinked.value = subscribers.any { device ->
            !isStoredDisplay(remoteAddressOf(device), displayAddress)
        }
        _displayLinked.value = subscribers.any { device ->
            isStoredDisplay(remoteAddressOf(device), displayAddress)
        }
    }

    private fun stopAdvertisingLocked() {
        val advertiser = advertiser
        val callback = advertiseCallback
        if (advertiser != null && callback != null && advertising) {
            try {
                advertiser.stopAdvertising(callback)
            } catch (_: Exception) {
                // The adapter may already be off; state is what matters.
            }
        }
        advertising = false
        advertiseCallback = null
    }

    private fun scheduleDrainLocked(delayMs: Long) {
        if (drainScheduled || outbound.isEmpty()) return
        drainScheduled = true
        handler.postDelayed(drainRunnable, delayMs)
    }

    private fun drainOneLocked() {
        val item = outbound.removeFirstOrNull() ?: return
        val payload = store.localPayload()
        val server = server
        val characteristic = characteristic
        if (payload != null && server != null && characteristic != null &&
            store.role() == DeviceRole.CAPTURE
        ) {
            val targets = when {
                item.device == null -> subscribers.toList()
                item.device in subscribers -> listOf(item.device)
                else -> emptyList()
            }
            if (targets.isNotEmpty()) {
                val sent = notifyFrameLocked(
                    server = server,
                    characteristic = characteristic,
                    targets = targets,
                    pending = item.frame,
                    secret = payload.secret,
                )
                debug(
                    if (item.frame.backfill) {
                        "backfill sent to $sent subscriber(s)"
                    } else {
                        "frame sent to $sent subscriber(s)"
                    },
                )
            }
        }
        if (outbound.isNotEmpty()) {
            scheduleDrainLocked(if (item.frame.backfill) BACKFILL_INTERVAL_MS else 0L)
        }
    }

    private fun notifyFrameLocked(
        server: BluetoothGattServer,
        characteristic: BluetoothGattCharacteristic,
        targets: List<BluetoothDevice>,
        pending: PendingFrame,
        secret: ByteArray,
    ): Int {
        // The counter is allocated at send time so arrival order across live
        // frames and a paced backfill is always strictly increasing.
        val frame = CaptureFrame(
            id = pending.id,
            app = pending.app,
            pkg = pending.pkg,
            providerVerified = pending.providerVerified,
            epochMs = pending.epochMs,
            verdict = pending.verdict,
            amountMinor = pending.amountMinor,
            counter = store.nextFrameCounter(),
            backfill = pending.backfill,
            uid = pending.uid,
        )
        val sealed = try {
            sealFrame(frame, secret).toByteArray(Charsets.UTF_8)
        } catch (error: Exception) {
            debug("frame seal failed: ${error.javaClass.simpleName}")
            return 0
        }
        var sent = 0
        for (device in targets) {
            if (notify(server, characteristic, device, sealed)) sent++
        }
        return sent
    }

    private fun enqueueBackfillLocked(device: BluetoothDevice, credits: List<SyncCredit>) {
        outbound.removeAll { it.frame.backfill && it.device == device }
        credits.forEach { credit ->
            outbound.addLast(
                Outbound(
                    device = device,
                    frame = PendingFrame(
                        id = credit.frameId,
                        uid = credit.uid,
                        app = credit.app,
                        pkg = credit.pkg,
                        providerVerified = true,
                        epochMs = credit.epochMs,
                        verdict = "payment",
                        amountMinor = credit.amountMinor,
                        backfill = true,
                    ),
                ),
            )
        }
        scheduleDrainLocked(0L)
    }

    private fun requestBackfillLocked(device: BluetoothDevice) {
        if (store.role() != DeviceRole.CAPTURE) return
        if (store.localPayload() == null) return
        if (device !in subscribers) return
        Thread {
            val now = System.currentTimeMillis()
            val credits = try {
                val rows = CapturesDb.get(appContext)
                    .capturesBetween(now - SYNC_WINDOW_MS, now + 1)
                syncCredits(rows, nowMs = now)
            } catch (error: Exception) {
                debug("backfill read failed: ${error.javaClass.simpleName}")
                emptyList()
            }
            if (credits.isEmpty()) return@Thread
            handler.post {
                synchronized(lock) {
                    if (device in subscribers) {
                        enqueueBackfillLocked(device, credits)
                        debug("backfill queued ${credits.size} credit(s)")
                    }
                }
            }
        }.start()
    }

    private fun teardownLocked() {
        handler.removeCallbacks(drainRunnable)
        drainScheduled = false
        outbound.clear()
        stopAdvertisingLocked()
        closeServerLocked()
    }

    private fun closeServerLocked() {
        // Closing the server does not hang up by itself. Without this, a
        // forgotten speaker keeps showing "connected" to a dead service.
        for (device in connectedDevices) {
            try {
                server?.cancelConnection(device)
            } catch (_: Exception) {
                // The adapter or the permission may already be gone.
            }
        }
        connectedDevices.clear()
        subscribers.clear()
        publishLinkLocked()
        try {
            server?.close()
        } catch (_: Exception) {
            // Closing an already-dead server is harmless.
        }
        server = null
        characteristic = null
        advertisedUuid = null
    }

    private fun notify(
        server: BluetoothGattServer,
        characteristic: BluetoothGattCharacteristic,
        device: BluetoothDevice,
        value: ByteArray,
    ): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            server.notifyCharacteristicChanged(
                device,
                characteristic,
                false,
                value,
            ) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.value = value
            @Suppress("DEPRECATION")
            server.notifyCharacteristicChanged(device, characteristic, false)
        }
    } catch (_: Exception) {
        false
    }

    private fun registerAdapterReceiver() {
        try {
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(adapterReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(adapterReceiver, filter)
            }
        } catch (_: Exception) {
            debug("adapter receiver not registered")
        }
    }

    private fun debug(message: String) {
        // Status only: capture text and secrets never reach the log.
        Log.d(TAG, message)
    }

    companion object {
        /** The characteristic the speaker discovers and subscribes to. */
        val CAPTURE_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("8f0a2c1e-4b3d-4a6f-9e21-5c7d8b9a0f13")

        /** Standard Client Characteristic Configuration descriptor. */
        val CLIENT_CONFIG_UUID: UUID =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private const val BACKFILL_INTERVAL_MS = 40L
        private const val TAG = "QrLibreBluetooth"
        private const val ERROR_STATE = Int.MIN_VALUE

        @Volatile
        private var instance: CaptureBroadcaster? = null

        fun get(context: Context): CaptureBroadcaster =
            instance ?: synchronized(this) {
                instance ?: CaptureBroadcaster(context.applicationContext).also { instance = it }
            }
    }
}
