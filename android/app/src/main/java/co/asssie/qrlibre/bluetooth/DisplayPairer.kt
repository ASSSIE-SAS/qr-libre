package co.asssie.qrlibre.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.encodeBase64Url
import co.asssie.qrlibre.pairing.displayProvisioningFits
import co.asssie.qrlibre.pairing.encodeDisplayPairing
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Where the provisioning screen is in the scan/connect/bond/write sequence. */
enum class DisplayPairingStep {
    IDLE,
    SEARCHING,
    FOUND,
    NONE_FOUND,
    CONNECTING,
    WAITING_CODE,
    PAIRED,
    FAILED,
}

/** Why pairing failed, when the UI can say something more useful than "try again". */
enum class DisplayPairingError {
    PROVISIONING_TOO_LARGE,
}

/** One display the scan reported, named as advertised or by its address. */
data class FoundDisplay(
    val name: String,
    val address: String,
)

/** What [DisplayPairer] publishes: the step, the scan results and a name. */
data class DisplayPairingUiState(
    val step: DisplayPairingStep = DisplayPairingStep.IDLE,
    val found: List<FoundDisplay> = emptyList(),
    /** The selected device while connecting, or the paired device afterwards. */
    val name: String? = null,
    /** A specific failure the screen can explain, or null for the generic one. */
    val error: DisplayPairingError? = null,
)

/**
 * The provisioning side of the ESP32 display link: scans for the display
 * service, connects as a GATT client, lets the system create the LE bond with
 * the 6-digit passkey shown on the device, then writes the one provisioning
 * object to [WRITE_CHARACTERISTIC_UUID].
 *
 * The scan is filtered by [SERVICE_UUID], never by the device name alone, and
 * times out after [SCAN_TIMEOUT_MS]. Every failure ends in a quiet
 * [DisplayPairingStep.FAILED]; no exception escapes into the caller and no
 * secret or key reaches the log.
 *
 * The instance is process-wide so leaving and re-entering the screen reuses the
 * same adapter state. The screen owns the lifecycle: it calls [startScan] and
 * [connect] and calls [stop] when it leaves.
 */
class DisplayPairer private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val store = PairingStore(appContext)
    private val manager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private val _state = MutableStateFlow(DisplayPairingUiState())

    /** The scan results, the selected device and the live link, for the screen. */
    val state: StateFlow<DisplayPairingUiState> = _state.asStateFlow()

    private var scanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private var scanTimeout: Runnable? = null
    private var scanning = false

    private val found = LinkedHashMap<String, FoundDisplay>()

    private var gatt: BluetoothGatt? = null
    private var selectedAddress: String? = null
    private var selectedName: String? = null
    private var bonded = false
    private var mtuRequested = false
    private var mtuReady = false
    private var discoveryStarted = false
    private var written = false
    private var reconnectAttempts = 0
    private var reconnectScheduled = false
    private var reconnectRunnable: Runnable? = null

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
            val device = intent.deviceExtra() ?: return
            val address = device.address
            val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, ERROR_STATE)
            synchronized(lock) {
                if (address != selectedAddress || written) return
                when (bondState) {
                    BluetoothDevice.BOND_BONDING ->
                        _state.update {
                            it.copy(step = DisplayPairingStep.WAITING_CODE, name = selectedName)
                        }

                    BluetoothDevice.BOND_BONDED -> {
                        bonded = true
                        if (gatt != null) {
                            discoverIfReadyLocked()
                        } else {
                            reconnectAfterBondLocked(device)
                        }
                    }

                    BluetoothDevice.BOND_NONE -> {
                        if (_state.value.step == DisplayPairingStep.WAITING_CODE ||
                            _state.value.step == DisplayPairingStep.CONNECTING
                        ) {
                            failLocked()
                        }
                    }
                }
            }
        }
    }

    init {
        registerBondReceiver()
    }

    /** Starts a fresh scan. Any previous results and link are dropped. */
    fun startScan() {
        synchronized(lock) {
            if (!hasBluetoothReceivePermissions(appContext)) {
                failLocked()
                return
            }
            val adapter = manager?.adapter
            if (adapter == null || !adapter.isEnabled) {
                failLocked()
                return
            }
            val scanner = try {
                adapter.bluetoothLeScanner
            } catch (_: Exception) {
                null
            }
            if (scanner == null) {
                failLocked()
                return
            }

            stopScanLocked()
            closeGattLocked()
            selectedAddress = null
            selectedName = null
            resetLinkLocked()
            found.clear()
            _state.value = DisplayPairingUiState(step = DisplayPairingStep.SEARCHING)
            startScanLocked(scanner)
        }
    }

    /**
     * Connects to the display at [address], then bonds if needed. The write
     * happens after the bond and service discovery complete.
     */
    fun connect(address: String) {
        synchronized(lock) {
            val adapter = manager?.adapter
            if (adapter == null || !adapter.isEnabled) {
                failLocked()
                return
            }

            stopScanLocked()
            closeGattLocked()
            resetLinkLocked()
            selectedAddress = address
            selectedName = found[address]?.name ?: address
            _state.update {
                it.copy(step = DisplayPairingStep.CONNECTING, name = selectedName)
            }

            val device = try {
                adapter.getRemoteDevice(address)
            } catch (_: Exception) {
                null
            }
            if (device == null) {
                failLocked()
                return
            }
            connectLocked(device)
        }
    }

    /** Forgets the stored display and returns to the initial state. */
    fun forget() {
        synchronized(lock) {
            stopScanLocked()
            closeGattLocked()
            resetLinkLocked()
            selectedAddress = null
            selectedName = null
            found.clear()
            store.clearDisplay()
            // A photographed provisioning secret must not survive forgetting
            // the display. If a speaker peer is still paired it shares the
            // same secret, so rotating would break it; that re-pair is a 0.7
            // task until the display has its own secret.
            if (store.peer() == null) store.rotateLocalPayload()
            _state.value = DisplayPairingUiState()
        }
    }

    /**
     * Stops scanning and drops any half-open link. Called when the screen leaves
     * the composition; a completed pairing was already persisted.
     */
    fun stop() {
        synchronized(lock) {
            stopScanLocked()
            closeGattLocked()
            resetLinkLocked()
            selectedAddress = null
            selectedName = null
            found.clear()
            _state.value = DisplayPairingUiState()
        }
    }

    private fun startScanLocked(scanner: BluetoothLeScanner) {
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                val scanResult = result ?: return
                val reported = scanResult.device ?: return
                handler.post {
                    synchronized(lock) {
                        if (this@DisplayPairer.scanCallback !== this) return@synchronized
                        val address = reported.address
                        val name = displayName(scanResult)
                        if (found.put(address, FoundDisplay(name = name, address = address)) == null) {
                            _state.update {
                                it.copy(
                                    step = if (it.step == DisplayPairingStep.SEARCHING) {
                                        DisplayPairingStep.FOUND
                                    } else {
                                        it.step
                                    },
                                    found = found.values.toList(),
                                )
                            }
                        }
                    }
                }
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                results?.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
            }

            override fun onScanFailed(errorCode: Int) {
                handler.post {
                    synchronized(lock) {
                        if (this@DisplayPairer.scanCallback !== this) return@synchronized
                        stopScanLocked()
                        _state.update { it.copy(step = DisplayPairingStep.FAILED) }
                    }
                }
            }
        }

        val timeout = Runnable {
            synchronized(lock) {
                if (!scanning) return@synchronized
                stopScanLocked()
                _state.update {
                    it.copy(
                        step = if (found.isEmpty()) {
                            DisplayPairingStep.NONE_FOUND
                        } else {
                            DisplayPairingStep.FOUND
                        },
                    )
                }
            }
        }

        try {
            scanner.startScan(listOf(filter), settings, callback)
            this.scanner = scanner
            this.scanCallback = callback
            scanning = true
            scanTimeout = timeout
            handler.postDelayed(timeout, SCAN_TIMEOUT_MS)
        } catch (error: Exception) {
            debug("scan failed: ${error.javaClass.simpleName}")
            _state.update { it.copy(step = DisplayPairingStep.FAILED) }
        }
    }

    private fun connectLocked(device: BluetoothDevice) {
        closeGattLocked()
        discoveryStarted = false
        mtuRequested = false
        mtuReady = false
        bonded = false
        written = false
        val opened = try {
            device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (error: Exception) {
            debug("connect failed: ${error.javaClass.simpleName}")
            null
        }
        if (opened == null) {
            failLocked()
            return
        }
        gatt = opened
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val device = try {
                gatt.device
            } catch (_: Exception) {
                null
            }
            synchronized(lock) {
                if (gatt !== this@DisplayPairer.gatt) return@synchronized
                if (status == BluetoothGatt.GATT_SUCCESS &&
                    newState == BluetoothProfile.STATE_CONNECTED
                ) {
                    requestMtuLocked(gatt)
                    when (bondStateOf(device)) {
                        BluetoothDevice.BOND_BONDED -> {
                            bonded = true
                            discoverIfReadyLocked()
                        }

                        BluetoothDevice.BOND_BONDING ->
                            _state.update {
                                it.copy(
                                    step = DisplayPairingStep.WAITING_CODE,
                                    name = selectedName,
                                )
                            }

                        else -> requestBondLocked(device)
                    }
                    return@synchronized
                }

                if (newState == BluetoothProfile.STATE_DISCONNECTED ||
                    status != BluetoothGatt.GATT_SUCCESS
                ) {
                    closeGattLocked()
                    if (_state.value.step == DisplayPairingStep.PAIRED) return@synchronized

                    // The display may drop the link while the system bonds it.
                    // Now that the bond exists, one short reconnect can still
                    // land the provisioning write before the screen is used.
                    if (!written &&
                        device != null &&
                        bondStateOf(device) == BluetoothDevice.BOND_BONDED
                    ) {
                        scheduleReconnectLocked(device)
                    } else {
                        failLocked()
                    }
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            synchronized(lock) {
                if (gatt !== this@DisplayPairer.gatt) return@synchronized
                // Even a refused request can discover: the write is short and
                // only needs the negotiated MTU for a single ATT packet.
                mtuReady = true
                discoverIfReadyLocked()
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            synchronized(lock) {
                if (gatt !== this@DisplayPairer.gatt) return@synchronized
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    failLocked()
                    return@synchronized
                }
                val service = try {
                    gatt.getService(SERVICE_UUID)
                } catch (_: Exception) {
                    null
                }
                val characteristic = service?.getCharacteristic(WRITE_CHARACTERISTIC_UUID)
                if (characteristic == null) {
                    failLocked()
                    return@synchronized
                }
                val payload = provisioningPayload()
                if (payload == null) {
                    failLocked()
                    return@synchronized
                }
                if (!displayProvisioningFits(payload)) {
                    failLocked(DisplayPairingError.PROVISIONING_TOO_LARGE)
                    return@synchronized
                }
                if (!writeLocked(gatt, characteristic, payload)) {
                    failLocked()
                }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (characteristic.uuid != WRITE_CHARACTERISTIC_UUID) return
            synchronized(lock) {
                if (gatt !== this@DisplayPairer.gatt) return@synchronized
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    failLocked()
                    return@synchronized
                }
                if (written) return@synchronized
                written = true
                // The address is the display's identity; the label is only what
                // it advertised, and every board advertises the same name.
                val address = selectedAddress ?: return@synchronized
                val label = selectedName ?: address
                store.saveDisplay(address = address, label = label)
                // The device leaves provisioning mode after the write. Release
                // the link first so its disconnect callback cannot overwrite
                // the successful state.
                _state.value = DisplayPairingUiState(
                    step = DisplayPairingStep.PAIRED,
                    name = label,
                )
                closeGattLocked()
            }
        }
    }

    private fun requestBondLocked(device: BluetoothDevice?) {
        if (device == null) {
            failLocked()
            return
        }
        _state.update { it.copy(step = DisplayPairingStep.WAITING_CODE, name = selectedName) }
        val started = try {
            device.createBond()
        } catch (error: Exception) {
            debug("bond failed: ${error.javaClass.simpleName}")
            false
        }
        if (!started) {
            // A race can report false when the bond finished in the meantime.
            if (bondStateOf(device) == BluetoothDevice.BOND_BONDED) {
                bonded = true
                discoverIfReadyLocked()
            } else {
                failLocked()
            }
        }
    }

    private fun requestMtuLocked(gatt: BluetoothGatt) {
        if (mtuRequested) return
        mtuRequested = true
        val requested = try {
            gatt.requestMtu(MTU)
        } catch (_: Exception) {
            false
        }
        if (!requested) {
            mtuReady = true
            discoverIfReadyLocked()
        }
    }

    private fun discoverIfReadyLocked() {
        if (!bonded || !mtuReady || discoveryStarted) return
        val gatt = gatt ?: return
        discoveryStarted = true
        try {
            if (!gatt.discoverServices()) failLocked()
        } catch (error: Exception) {
            debug("discovery failed: ${error.javaClass.simpleName}")
            failLocked()
        }
    }

    private fun reconnectAfterBondLocked(device: BluetoothDevice) {
        if (written || gatt != null) return
        scheduleReconnectLocked(device)
    }

    /**
     * One delayed reconnect at a time. The device commonly drops the GATT link
     * around bonding, so both the disconnect callback and the bond broadcast
     * can ask for the same retry.
     */
    private fun scheduleReconnectLocked(device: BluetoothDevice) {
        if (written || gatt != null || reconnectScheduled) return
        if (reconnectAttempts >= MAX_RECONNECTS) {
            failLocked()
            return
        }
        reconnectAttempts++
        reconnectScheduled = true
        _state.update { it.copy(step = DisplayPairingStep.CONNECTING, name = selectedName) }
        val address = selectedAddress
        val runnable = Runnable {
            synchronized(lock) {
                reconnectScheduled = false
                reconnectRunnable = null
                if (address == selectedAddress && !written && gatt == null) {
                    connectLocked(device)
                }
            }
        }
        reconnectRunnable = runnable
        handler.postDelayed(runnable, RECONNECT_DELAY_MS)
    }

    private fun cancelReconnectLocked() {
        reconnectRunnable?.let(handler::removeCallbacks)
        reconnectRunnable = null
        reconnectScheduled = false
    }

    private fun provisioningPayload(): String? {
        if (store.role() != DeviceRole.CAPTURE) return null
        val payload = store.localPayload() ?: store.localPayloadOrCreate(Build.MODEL)
        return encodeDisplayPairing(
            secretBase64Url = encodeBase64Url(payload.secret),
            captureServiceUuid = payload.serviceUuid,
            key = store.breBKeyText(),
            qr = store.breBCode(),
        )
    }

    private fun writeLocked(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: String,
    ): Boolean = try {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(
                characteristic,
                bytes,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
            ) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            characteristic.value = bytes
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(characteristic)
        }
    } catch (error: Exception) {
        debug("write failed: ${error.javaClass.simpleName}")
        false
    }

    private fun stopScanLocked() {
        val scanner = scanner
        val callback = scanCallback
        this.scanner = null
        this.scanCallback = null
        scanning = false
        scanTimeout?.let(handler::removeCallbacks)
        scanTimeout = null
        if (scanner != null && callback != null) {
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {
                // The adapter may already be off; state is what matters.
            }
        }
    }

    private fun closeGattLocked() {
        val open = gatt
        gatt = null
        try {
            open?.disconnect()
            open?.close()
        } catch (_: Exception) {
            // Closing an already-dead link is harmless.
        }
    }

    private fun resetLinkLocked() {
        bonded = false
        mtuRequested = false
        mtuReady = false
        discoveryStarted = false
        written = false
        reconnectAttempts = 0
        cancelReconnectLocked()
    }

    private fun failLocked(error: DisplayPairingError? = null) {
        stopScanLocked()
        closeGattLocked()
        resetLinkLocked()
        _state.update {
            it.copy(step = DisplayPairingStep.FAILED, name = selectedName, error = error)
        }
    }

    private fun bondStateOf(device: BluetoothDevice?): Int = try {
        device?.bondState ?: ERROR_STATE
    } catch (_: Exception) {
        ERROR_STATE
    }

    private fun displayName(result: ScanResult): String {
        val scanned = try {
            result.scanRecord?.deviceName
        } catch (_: Exception) {
            null
        }
        if (!scanned.isNullOrBlank()) return scanned
        val remote = try {
            result.device?.name
        } catch (_: Exception) {
            null
        }
        return remote?.takeIf { it.isNotBlank() }
            ?: (try {
                result.device?.address
            } catch (_: Exception) {
                null
            })
            ?: UNKNOWN_NAME
    }

    private fun registerBondReceiver() {
        try {
            val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(
                    bondReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(bondReceiver, filter)
            }
        } catch (_: Exception) {
            debug("bond receiver not registered")
        }
    }

    private fun debug(message: String) {
        // Status only: the secret and the Bre-B key never reach the log.
        Log.d(TAG, message)
    }

    companion object {
        /** The provisioning service the display advertises. */
        val SERVICE_UUID: UUID = UUID.fromString("6f2a0001-9c3b-4d1e-8a55-7b0d6c1e2f10")

        /** The write-only characteristic that accepts the provisioning object. */
        val WRITE_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("6f2a0002-9c3b-4d1e-8a55-7b0d6c1e2f10")

        /** The scan gives up after ten seconds and reports what it found. */
        const val SCAN_TIMEOUT_MS = 10_000L

        private const val MTU = 517
        private const val MAX_RECONNECTS = 2
        private const val RECONNECT_DELAY_MS = 600L
        private const val UNKNOWN_NAME = "Pantalla"
        private const val TAG = "QrLibreDisplay"
        private const val ERROR_STATE = Int.MIN_VALUE

        @Volatile
        private var instance: DisplayPairer? = null

        fun get(context: Context): DisplayPairer =
            instance ?: synchronized(this) {
                instance ?: DisplayPairer(context.applicationContext).also { instance = it }
            }
    }
}

/** API 33 takes a type; older releases keep the deprecated extra read. */
private fun Intent.deviceExtra(): BluetoothDevice? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
    }
