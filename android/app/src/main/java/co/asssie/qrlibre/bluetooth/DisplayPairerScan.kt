package co.asssie.qrlibre.bluetooth

import android.bluetooth.BluetoothDevice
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
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.flow.update

internal fun DisplayPairer.startScanLocked(scanner: BluetoothLeScanner) {
    val owner = this
    val filter =
        ScanFilter
            .Builder()
            .setServiceUuid(ParcelUuid(DisplayPairer.SERVICE_UUID))
            .build()
    val settings =
        ScanSettings
            .Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

    val callback =
        object : ScanCallback() {
            override fun onScanResult(
                callbackType: Int,
                result: ScanResult?,
            ) {
                val scanResult = result ?: return
                val reported = scanResult.device ?: return
                handler.post {
                    synchronized(lock) {
                        if (owner.scanCallback !== this) return@synchronized
                        val address = reported.address
                        val name = displayName(scanResult)
                        if (found.put(address, FoundDisplay(name = name, address = address)) == null) {
                            _state.update {
                                it.copy(
                                    step =
                                        if (it.step == DisplayPairingStep.SEARCHING) {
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
                        if (owner.scanCallback !== this) return@synchronized
                        stopScanLocked()
                        _state.update { it.copy(step = DisplayPairingStep.FAILED) }
                    }
                }
            }
        }

    val timeout =
        Runnable {
            synchronized(lock) {
                if (!scanning) return@synchronized
                stopScanLocked()
                _state.update {
                    it.copy(
                        step =
                            if (found.isEmpty()) {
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
        handler.postDelayed(timeout, DisplayPairer.SCAN_TIMEOUT_MS)
    } catch (error: Exception) {
        debug("scan failed: ${error.javaClass.simpleName}")
        _state.update { it.copy(step = DisplayPairingStep.FAILED) }
    }
}

internal fun DisplayPairer.registerBondReceiver() {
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

internal fun DisplayPairer.debug(message: String) {
    // Status only: the secret and the Bre-B key never reach the log.
    Log.d(DisplayPairer.TAG, message)
}

internal class DisplayBondReceiver(
    private val owner: DisplayPairer,
) : BroadcastReceiver() {
    override fun onReceive(
        context: Context?,
        intent: Intent?,
    ) {
        if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
        val device = intent.deviceExtra() ?: return
        val address = device.address
        val bondState =
            intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, DisplayPairer.ERROR_STATE)
        synchronized(owner.lock) {
            if (address != owner.selectedAddress || owner.written) return
            when (bondState) {
                BluetoothDevice.BOND_BONDING ->
                    owner._state.update {
                        it.copy(
                            step = DisplayPairingStep.WAITING_CODE,
                            name = owner.selectedName,
                        )
                    }

                BluetoothDevice.BOND_BONDED -> {
                    owner.bonded = true
                    if (owner.gatt != null) {
                        owner.discoverIfReadyLocked()
                    } else {
                        owner.reconnectAfterBondLocked(device)
                    }
                }

                BluetoothDevice.BOND_NONE -> {
                    if (owner._state.value.step == DisplayPairingStep.WAITING_CODE ||
                        owner._state.value.step == DisplayPairingStep.CONNECTING
                    ) {
                        owner.failLocked()
                    }
                }
            }
        }
    }
}
