package co.asssie.qrlibre.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.displayProvisioningFits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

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
class DisplayPairer private constructor(
    context: Context,
) {
    internal val appContext = context.applicationContext
    internal val store = PairingStore(appContext)
    private val manager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    internal val handler = Handler(Looper.getMainLooper())
    internal val lock = Any()

    internal val _state = MutableStateFlow(DisplayPairingUiState())

    /** The scan results, the selected device and the live link, for the screen. */
    val state: StateFlow<DisplayPairingUiState> = _state.asStateFlow()

    internal var scanner: BluetoothLeScanner? = null
    internal var scanCallback: ScanCallback? = null
    internal var scanTimeout: Runnable? = null
    internal var scanning = false

    internal val found = LinkedHashMap<String, FoundDisplay>()

    internal var gatt: BluetoothGatt? = null
    internal var selectedAddress: String? = null
    internal var selectedName: String? = null
    internal var bonded = false
    internal var mtuRequested = false
    internal var mtuReady = false
    internal var discoveryStarted = false
    internal var written = false
    internal var reconnectAttempts = 0
    internal var reconnectScheduled = false
    internal var reconnectRunnable: Runnable? = null

    internal val gattCallback =
        object : BluetoothGattCallback() {
            override fun onConnectionStateChange(
                gatt: BluetoothGatt,
                status: Int,
                newState: Int,
            ) {
                val device =
                    try {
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

            override fun onMtuChanged(
                gatt: BluetoothGatt,
                mtu: Int,
                status: Int,
            ) {
                synchronized(lock) {
                    if (gatt !== this@DisplayPairer.gatt) return@synchronized
                    // Even a refused request can discover: the write is short and
                    // only needs the negotiated MTU for a single ATT packet.
                    mtuReady = true
                    discoverIfReadyLocked()
                }
            }

            override fun onServicesDiscovered(
                gatt: BluetoothGatt,
                status: Int,
            ) {
                synchronized(lock) {
                    if (gatt !== this@DisplayPairer.gatt) return@synchronized
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        failLocked()
                        return@synchronized
                    }
                    val service =
                        try {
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
                    _state.value =
                        DisplayPairingUiState(
                            step = DisplayPairingStep.PAIRED,
                            name = label,
                        )
                    closeGattLocked()
                }
            }
        }
    internal val bondReceiver = DisplayBondReceiver(this)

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
            val scanner =
                try {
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

            val device =
                try {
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

    companion object {
        /** The provisioning service the display advertises. */
        val SERVICE_UUID: UUID = UUID.fromString("6f2a0001-9c3b-4d1e-8a55-7b0d6c1e2f10")

        /** The write-only characteristic that accepts the provisioning object. */
        val WRITE_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("6f2a0002-9c3b-4d1e-8a55-7b0d6c1e2f10")

        /** The scan gives up after ten seconds and reports what it found. */
        const val SCAN_TIMEOUT_MS = 10_000L

        internal const val MTU = 517
        internal const val MAX_RECONNECTS = 2
        internal const val RECONNECT_DELAY_MS = 600L
        internal const val UNKNOWN_NAME = "Pantalla"
        internal const val TAG = "QrLibreDisplay"
        internal const val ERROR_STATE = Int.MIN_VALUE

        @Volatile
        private var instance: DisplayPairer? = null

        fun get(context: Context): DisplayPairer =
            instance ?: synchronized(this) {
                instance ?: DisplayPairer(context.applicationContext).also { instance = it }
            }
    }
}

/** API 33 takes a type; older releases keep the deprecated extra read. */
internal fun Intent.deviceExtra(): BluetoothDevice? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
    }
