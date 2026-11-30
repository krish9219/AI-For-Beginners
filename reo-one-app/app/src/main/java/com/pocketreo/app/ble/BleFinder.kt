package com.pocketreo.app.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import com.pocketreo.app.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/**
 * Find my Reo over Bluetooth (firmware src/find_core.h, docs/APP_PROTOCOL.md "Find my Reo beacon").
 *
 * Listens for the pet's beacon (filtered by its Bluetooth address) for the radar and "last seen". To ring, it uses the
 * App Pair connection if one is open ([viaApp]); otherwise it waits for the next beacon, connects during the pet's
 * 1-second window (the phone is already bonded, so the link encrypts without a passkey) and writes F1 <seconds>.
 */
@SuppressLint("MissingPermission")
class BleFinder(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val address: String,
    private val viaApp: suspend (ByteArray) -> Boolean?,      // null = no App Pair connection right now
) : Finder {
    private val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
    private val _state = MutableStateFlow(FindState())
    override val state = _state.asStateFlow()
    private val _heard = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    override val heard = _heard.asSharedFlow()

    private var wantRing = 0                  // seconds requested while waiting for a beacon
    private var gatt: BluetoothGatt? = null
    private var ringJob: Job? = null
    private var stopAfter: Job? = null

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) {
            val b = FindFrame.parseBeacon(r.scanRecord?.getManufacturerSpecificData(FindFrame.COMPANY))
            val now = System.currentTimeMillis()
            _state.value = _state.value.copy(rssi = r.rssi, heardAt = now, batteryPct = b?.batteryPct ?: _state.value.batteryPct,
                charging = b?.charging ?: _state.value.charging)
            _heard.tryEmit(now)
            if (wantRing > 0 && gatt == null) connectAndRing(r.device, wantRing)
        }
        override fun onScanFailed(errorCode: Int) { _state.value = _state.value.copy(scanning = false) }
    }

    override fun start() {
        val s = adapter?.bluetoothLeScanner ?: return
        if (_state.value.scanning) return
        val filter = ScanFilter.Builder().setDeviceAddress(address).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { s.startScan(listOf(filter), settings, scanCb) }.onSuccess { _state.value = _state.value.copy(scanning = true) }
    }

    override fun stop() {
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCb) }
        _state.value = _state.value.copy(scanning = false)
    }

    override fun ring(seconds: Int) {
        val s = seconds.coerceIn(1, FindFrame.RING_MAX_S)
        ringJob?.cancel()
        ringJob = scope.launch {
            when (viaApp(FindFrame.ring(s))) {
                true -> { ringing(s); return@launch }
                false -> { _state.value = _state.value.copy(ring = RingPhase.Failed); return@launch }
                null -> {}
            }
            wantRing = s
            _state.value = _state.value.copy(ring = RingPhase.Waiting)
            start()
            // The longest gap between beacons is 180 s (Deep saver) + margin.
            delay(200_000)
            if (_state.value.ring == RingPhase.Waiting) { wantRing = 0; _state.value = _state.value.copy(ring = RingPhase.Failed) }
        }
    }

    private fun ringing(s: Int) {
        _state.value = _state.value.copy(ring = RingPhase.Ringing)
        stopAfter?.cancel()
        stopAfter = scope.launch { delay(s * 1000L); if (_state.value.ring == RingPhase.Ringing) _state.value = _state.value.copy(ring = RingPhase.Idle); hangUp() }
    }

    override fun stopRing() {
        wantRing = 0
        scope.launch {
            val g = gatt
            if (g != null) write(g, FindFrame.stop()) else viaApp(FindFrame.stop())
            hangUp()
            ringJob?.cancel(); stopAfter?.cancel()
            _state.value = _state.value.copy(ring = RingPhase.Idle)
        }
    }

    // ------------------------------------------------------------ the short find connection
    private var written: CompletableDeferred<Boolean>? = null
    private var ready: CompletableDeferred<Boolean>? = null

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                ready?.complete(false); written?.complete(false)
                g.close(); if (gatt === g) gatt = null
            }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { ready?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            written?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }
    }

    private fun connectAndRing(device: BluetoothDevice, s: Int) {
        wantRing = 0
        _state.value = _state.value.copy(ring = RingPhase.Connecting)
        ready = CompletableDeferred()
        gatt = device.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE)
        scope.launch {
            val g = gatt
            val ok = g != null && withTimeoutOrNull(4000) { ready?.await() } == true && write(g, FindFrame.ring(s))
            if (ok) ringing(s) else { hangUp(); _state.value = _state.value.copy(ring = RingPhase.Failed) }
        }
    }

    private suspend fun write(g: BluetoothGatt, data: ByteArray): Boolean {
        val c = g.getService(ReoUuids.SETTINGS_SERVICE)?.getCharacteristic(ReoUuids.SETTINGS_EXT) ?: return false
        written = CompletableDeferred()
        val started = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; c.value = data; g.writeCharacteristic(c) }
        return started && withTimeoutOrNull(4000) { written?.await() } == true
    }

    private fun hangUp() { gatt?.let { it.disconnect(); it.close() }; gatt = null }

    override fun close() { stop(); ringJob?.cancel(); stopAfter?.cancel(); hangUp() }
}
