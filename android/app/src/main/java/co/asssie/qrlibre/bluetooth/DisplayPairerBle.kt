package co.asssie.qrlibre.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanResult
import android.os.Build
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.pairing.encodeBase64Url
import co.asssie.qrlibre.pairing.encodeDisplayPairing
import kotlinx.coroutines.flow.update

internal fun DisplayPairer.connectLocked(device: BluetoothDevice) {
    closeGattLocked()
    discoveryStarted = false
    mtuRequested = false
    mtuReady = false
    bonded = false
    written = false
    val opened =
        try {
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

internal fun DisplayPairer.requestBondLocked(device: BluetoothDevice?) {
    if (device == null) {
        failLocked()
        return
    }
    _state.update { it.copy(step = DisplayPairingStep.WAITING_CODE, name = selectedName) }
    val started =
        try {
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

internal fun DisplayPairer.requestMtuLocked(gatt: BluetoothGatt) {
    if (mtuRequested) return
    mtuRequested = true
    val requested =
        try {
            gatt.requestMtu(DisplayPairer.MTU)
        } catch (_: Exception) {
            false
        }
    if (!requested) {
        mtuReady = true
        discoverIfReadyLocked()
    }
}

internal fun DisplayPairer.discoverIfReadyLocked() {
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

internal fun DisplayPairer.reconnectAfterBondLocked(device: BluetoothDevice) {
    if (written || gatt != null) return
    scheduleReconnectLocked(device)
}

/**
 * One delayed reconnect at a time. The device commonly drops the GATT link
 * around bonding, so both the disconnect callback and the bond broadcast
 * can ask for the same retry.
 */
internal fun DisplayPairer.scheduleReconnectLocked(device: BluetoothDevice) {
    if (written || gatt != null || reconnectScheduled) return
    if (reconnectAttempts >= DisplayPairer.MAX_RECONNECTS) {
        failLocked()
        return
    }
    reconnectAttempts++
    reconnectScheduled = true
    _state.update { it.copy(step = DisplayPairingStep.CONNECTING, name = selectedName) }
    val address = selectedAddress
    val runnable =
        Runnable {
            synchronized(lock) {
                reconnectScheduled = false
                reconnectRunnable = null
                if (address == selectedAddress && !written && gatt == null) {
                    connectLocked(device)
                }
            }
        }
    reconnectRunnable = runnable
    handler.postDelayed(runnable, DisplayPairer.RECONNECT_DELAY_MS)
}

internal fun DisplayPairer.cancelReconnectLocked() {
    reconnectRunnable?.let(handler::removeCallbacks)
    reconnectRunnable = null
    reconnectScheduled = false
}

internal fun DisplayPairer.provisioningPayload(): String? {
    if (store.role() != DeviceRole.CAPTURE) return null
    val payload = store.localPayload() ?: store.localPayloadOrCreate(Build.MODEL)
    return encodeDisplayPairing(
        secretBase64Url = encodeBase64Url(payload.secret),
        captureServiceUuid = payload.serviceUuid,
        key = store.breBKeyText(),
        qr = store.breBCode(),
    )
}

internal fun DisplayPairer.writeLocked(
    gatt: BluetoothGatt,
    characteristic: BluetoothGattCharacteristic,
    payload: String,
): Boolean =
    try {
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

internal fun DisplayPairer.stopScanLocked() {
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

internal fun DisplayPairer.closeGattLocked() {
    val open = gatt
    gatt = null
    try {
        open?.disconnect()
        open?.close()
    } catch (_: Exception) {
        // Closing an already-dead link is harmless.
    }
}

internal fun DisplayPairer.resetLinkLocked() {
    bonded = false
    mtuRequested = false
    mtuReady = false
    discoveryStarted = false
    written = false
    reconnectAttempts = 0
    cancelReconnectLocked()
}

internal fun DisplayPairer.failLocked(error: DisplayPairingError? = null) {
    stopScanLocked()
    closeGattLocked()
    resetLinkLocked()
    _state.update {
        it.copy(step = DisplayPairingStep.FAILED, name = selectedName, error = error)
    }
}

internal fun DisplayPairer.bondStateOf(device: BluetoothDevice?): Int =
    try {
        device?.bondState ?: DisplayPairer.ERROR_STATE
    } catch (_: Exception) {
        DisplayPairer.ERROR_STATE
    }

internal fun DisplayPairer.displayName(result: ScanResult): String {
    val scanned =
        try {
            result.scanRecord?.deviceName
        } catch (_: Exception) {
            null
        }
    if (!scanned.isNullOrBlank()) return scanned
    val remote =
        try {
            result.device?.name
        } catch (_: Exception) {
            null
        }
    return remote?.takeIf { it.isNotBlank() }
        ?: (
            try {
                result.device?.address
            } catch (_: Exception) {
                null
            }
        )
        ?: DisplayPairer.UNKNOWN_NAME
}
