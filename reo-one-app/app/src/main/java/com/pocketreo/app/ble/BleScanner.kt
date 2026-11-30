package com.pocketreo.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import com.pocketreo.app.core.ReoUuids
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FoundPet(val device: BluetoothDevice, val name: String, val rssi: Int, val bonded: Boolean)

/** Finds pets whose App Pair window is open: they advertise the settings service UUID. */
@SuppressLint("MissingPermission")
class BleScanner(ctx: Context) {
    private val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
    private val _found = MutableStateFlow<List<FoundPet>>(emptyList())
    val found = _found.asStateFlow()
    private val _scanning = MutableStateFlow(false)
    val scanning = _scanning.asStateFlow()
    val available get() = adapter != null
    val enabled get() = adapter?.isEnabled == true

    private val cb = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) {
            val d = r.device
            val p = FoundPet(d, r.scanRecord?.deviceName ?: d.name ?: "Pocket Reo", r.rssi, d.bondState == BluetoothDevice.BOND_BONDED)
            _found.value = (_found.value.filter { it.device.address != d.address } + p).sortedByDescending { it.rssi }
        }
        override fun onScanFailed(errorCode: Int) { _scanning.value = false }
    }

    fun start() {
        val s = adapter?.bluetoothLeScanner ?: return
        _found.value = emptyList()
        val f = ScanFilter.Builder().setServiceUuid(ParcelUuid(ReoUuids.SETTINGS_SERVICE)).build()
        runCatching { s.startScan(listOf(f), ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb); _scanning.value = true }
    }

    fun stop() {
        runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) }
        _scanning.value = false
    }

    fun remembered(address: String): BluetoothDevice? = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
}
