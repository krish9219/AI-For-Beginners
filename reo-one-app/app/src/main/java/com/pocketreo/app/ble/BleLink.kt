package com.pocketreo.app.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.pocketreo.app.R
import com.pocketreo.app.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * The real link to a Pocket Reo over Bluetooth LE (firmware 3.2 protocol, docs/APP_PROTOCOL.md).
 *
 * The pet only accepts a phone while its App Pair window is open (Settings -> App Pair on the pet, 6-digit passkey,
 * LE Secure Connections, bonded). Android shows the system passkey dialog the first time an encrypted characteristic
 * is read. All GATT operations are serialised through one mutex because Android allows one outstanding operation.
 */
@SuppressLint("MissingPermission")
class BleLink(private val ctx: Context, private val scope: CoroutineScope, private val device: BluetoothDevice) : PetLink {
    private val _link = MutableStateFlow(LinkState(LinkPhase.Connecting, false, device.name ?: "Pocket Reo", device.address))
    private val _pet = MutableStateFlow<PetSnapshot?>(null)
    private val _inbox = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _events = MutableSharedFlow<PetEvent>(extraBufferCapacity = 32)
    private val _ota = MutableStateFlow<OtaProgress?>(null)
    private val _log = MutableStateFlow<List<String>>(emptyList())
    override val link = _link.asStateFlow(); override val pet = _pet.asStateFlow(); override val inbox = _inbox.asStateFlow()
    override val events = _events.asSharedFlow(); override val ota = _ota.asStateFlow(); override val log = _log.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private val op = Mutex()
    private var pending: CompletableDeferred<Pair<Int, ByteArray>>? = null
    private val writeDone = Channel<Int>(Channel.CONFLATED)
    private var mtu = 23
    private var pollJob: Job? = null
    private var otaJob: Job? = null
    private val otaEvents = Channel<Ota.Event>(Channel.UNLIMITED)

    private fun log(s: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())
        _log.value = (_log.value + "$t $s").takeLast(300)
    }
    private fun hex(b: ByteArray, max: Int = 12) = b.take(max).joinToString(" ") { "%02x".format(it) } + if (b.size > max) " …(${b.size})" else ""
    private fun phase(p: LinkPhase, d: Int = 0) { _link.value = _link.value.copy(phase = p, detail = d) }

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val d: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            if (d?.address != device.address) return
            when (i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)) {
                BluetoothDevice.BOND_BONDING -> { log("bonding: enter the 6-digit code shown on your pet"); phase(LinkPhase.Pairing, R.string.d_enter_code) }
                BluetoothDevice.BOND_BONDED -> log("bonded")
                BluetoothDevice.BOND_NONE -> log("bond removed / failed")
            }
        }
    }

    private val cb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            log("connection state $newState (status $status)")
            if (newState == BluetoothProfile.STATE_CONNECTED) scope.launch { setup(g) }
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                pending?.complete(-1 to ByteArray(0)); writeDone.trySend(-1)
                pollJob?.cancel()
                val ota = _ota.value
                if (ota != null && ota.phase == OtaPhase.Sending) otaEvents.trySend(Ota.Event(Ota.EVT_FINAL, Ota.Err.Aborted, 0))
                phase(LinkPhase.Disconnected, if (ota?.phase == OtaPhase.Restarting) R.string.d_restarting else R.string.d_reconnect)
                g.close(); gatt = null
            }
        }
        override fun onMtuChanged(g: BluetoothGatt, m: Int, status: Int) { mtu = m; log("MTU $m"); pending?.complete(status to ByteArray(0)) }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { pending?.complete(status to ByteArray(0)) }
        @Deprecated("pre-33") override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            @Suppress("DEPRECATION") pending?.complete(status to (c.value ?: ByteArray(0)))
        }
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            pending?.complete(status to value)
        }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (c.uuid == ReoUuids.OTA_DATA) writeDone.trySend(status) else pending?.complete(status to ByteArray(0))
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { pending?.complete(status to ByteArray(0)) }
        @Deprecated("pre-33") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") notified(c.uuid, c.value ?: ByteArray(0))
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = notified(c.uuid, value)
    }

    init {
        ctx.registerReceiver(bondReceiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
        log("connecting to ${device.address}")
        gatt = device.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE)
    }

    private fun char(uuid: UUID): BluetoothGattCharacteristic? {
        val svc = if (uuid.toString().startsWith("da7e13")) ReoUuids.OTA_SERVICE else ReoUuids.SETTINGS_SERVICE
        return gatt?.getService(svc)?.getCharacteristic(uuid)
    }

    private suspend fun await(timeoutMs: Long, start: () -> Boolean): Pair<Int, ByteArray>? {
        val d = CompletableDeferred<Pair<Int, ByteArray>>(); pending = d
        if (!start()) { pending = null; return null }
        return withTimeoutOrNull(timeoutMs) { d.await() }.also { pending = null }
    }

    private suspend fun read(uuid: UUID, timeout: Long = 30_000): ByteArray? = op.withLock {
        val c = char(uuid) ?: return null
        val r = await(timeout) { gatt?.readCharacteristic(c) == true } ?: return null
        if (r.first != BluetoothGatt.GATT_SUCCESS) { log("read ${uuid.short()} failed ${r.first}"); return null }
        r.second
    }

    private suspend fun write(uuid: UUID, data: ByteArray): Boolean = op.withLock {
        val c = char(uuid) ?: return false
        log("write ${uuid.short()}: ${hex(data)}")
        val r = await(10_000) {
            if (Build.VERSION.SDK_INT >= 33) gatt?.writeCharacteristic(c, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; c.value = data; gatt?.writeCharacteristic(c) == true }
        }
        r?.first == BluetoothGatt.GATT_SUCCESS
    }

    private suspend fun enableNotify(uuid: UUID): Boolean = op.withLock {
        val c = char(uuid) ?: return false
        val g = gatt ?: return false
        g.setCharacteristicNotification(c, true)
        val d = c.getDescriptor(ReoUuids.CCCD) ?: return false
        val v = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val r = await(30_000) {
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, v) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { d.value = v; g.writeDescriptor(d) }
        }
        r?.first == BluetoothGatt.GATT_SUCCESS
    }

    private fun UUID.short() = toString().substring(4, 8)

    private suspend fun setup(g: BluetoothGatt) {
        phase(LinkPhase.Syncing, R.string.d_setting_up)
        op.withLock { await(5000) { g.requestMtu(247) } }
        op.withLock { await(15_000) { g.discoverServices() } }
        if (g.getService(ReoUuids.SETTINGS_SERVICE) == null) { phase(LinkPhase.Error, R.string.d_not_reo); return }
        if (g.getService(ReoUuids.SETTINGS_SERVICE)?.getCharacteristic(ReoUuids.SETTINGS_EXT) == null)
            log("pet firmware has no 1202/1203: update it to 3.2 for status and messages")
        phase(LinkPhase.Pairing, R.string.d_enter_code)
        // The first encrypted read triggers bonding (system passkey dialog). Some phones fail that read while the dialog
        // is up, so wait for the bond and try again (up to 3 attempts).
        var first: ByteArray? = null
        for (attempt in 1..3) {
            first = read(ReoUuids.SETTINGS_VALUE, 60_000)
            if (first != null && !first.all { it.toInt() == 0 }) break
            log("first read failed (attempt $attempt); waiting for the bond")
            withTimeoutOrNull(45_000) { while (device.bondState != BluetoothDevice.BOND_BONDED) delay(300) }
            delay(600)
        }
        if (first == null || first.all { it.toInt() == 0 }) {
            phase(LinkPhase.Error, R.string.d_pair_failed)
            return
        }
        enableNotify(ReoUuids.SETTINGS_MSG); enableNotify(ReoUuids.OTA_CTRL)
        // Keep the pet's clock right.
        write(ReoUuids.SETTINGS_VALUE, SettingsFrame.build(SettingsFrame.M_CLOCK, clock = System.currentTimeMillis() / 1000 + tzOffset()))
        refresh(); readInbox()
        phase(LinkPhase.Connected)
        pollJob = scope.launch { while (isActive) { delay(4000); if (_ota.value?.phase != OtaPhase.Sending) refresh() } }
    }

    private fun tzOffset() = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000L

    override suspend fun refresh() {
        val s = read(ReoUuids.SETTINGS_VALUE)?.let { SettingsFrame.parse(it) } ?: return
        val st = read(ReoUuids.SETTINGS_EXT)?.let { ExtFrame.parse(it) }
        val info = read(ReoUuids.OTA_INFO)?.let { Ota.parseInfo(it) } ?: return
        val status = st ?: legacyStatus(s, info)
        _pet.value = PetSnapshot(s, status, info, System.currentTimeMillis())
    }

    /** Firmware 3.1 has no status characteristic: build what we can from INFO so the app still works (and offers the update). */
    private fun legacyStatus(s: SettingsFrame.Snapshot, i: Ota.Info) = ExtFrame.Status(i.batteryPct, 0, i.usb,
        if (i.usb) ChargeState.Charging else ChargeState.NotCharging, i.switchOn, s.paired, i.devMode, i.batteryPct <= 15, false,
        PowerMode.Normal, PowerMode.Normal, 0, s.sound, false, false, false, 0, 0, 0, 0, 0, false, s.face)

    private suspend fun readInbox() {
        val out = ArrayList<ChatMessage>()
        var count = 1; var k = 0
        while (k < count && k < MsgFrame.INBOX_N) {
            if (!write(ReoUuids.SETTINGS_MSG, MsgFrame.select(k))) break
            val e = read(ReoUuids.SETTINGS_MSG)?.let { MsgFrame.parse(it) } ?: break
            count = e.count
            if (k < count) out += ChatMessage(e.id, e.sent, e.isFace, e.face, e.text, if (e.time > 0) (e.time - tzOffset()) * 1000 else 0,
                if (e.sent) (if (e.flag) Delivery.Delivered else Delivery.Sending) else Delivery.Received, read = !e.sent && e.flag || e.sent)
            k++
        }
        _inbox.value = out.reversed()
    }

    private fun notified(uuid: UUID, v: ByteArray) {
        log("notify ${uuid.short()}: ${hex(v)}")
        when (uuid) {
            ReoUuids.OTA_CTRL -> Ota.parseEvent(v)?.let { otaEvents.trySend(it) }
            ReoUuids.SETTINGS_MSG -> MsgFrame.parseEvent(v)?.let { e ->
                scope.launch {
                    if (e.type == MsgFrame.EVT_SEND_RESULT && e.error != 0) _events.emit(PetEvent.Notice(MsgFrame.sendErrorText(e.error), true))
                    val before = _inbox.value.map { it.id }.toSet()
                    readInbox(); refresh()
                    _inbox.value.filter { it.id !in before && !it.sent }.forEach { _events.emit(PetEvent.Message(it)) }
                    if (e.type == MsgFrame.EVT_DELIVERY) _inbox.value.lastOrNull { it.sent && it.delivery == Delivery.Delivered }?.let { _events.emit(PetEvent.Delivered(it.id)) }
                }
            }
        }
    }

    override suspend fun writeSettings(frame: ByteArray) = write(ReoUuids.SETTINGS_VALUE, frame).also { refresh() }
    override suspend fun writeExt(frame: ByteArray) = write(ReoUuids.SETTINGS_EXT, frame).also { delay(150); refresh() }
    override suspend fun sendText(text: String) = write(ReoUuids.SETTINGS_MSG, MsgFrame.sendText(text)).also { delay(200); readInbox() }
    override suspend fun sendFace(face: Int) = write(ReoUuids.SETTINGS_MSG, MsgFrame.sendFace(face)).also { delay(200); readInbox() }
    override suspend fun markRead() { write(ReoUuids.SETTINGS_MSG, MsgFrame.markRead()); readInbox() }
    override suspend fun dev(cmd: ByteArray) = write(ReoUuids.OTA_DEV, cmd).also { delay(300); refresh() }

    /** Streams the package: BEGIN (with response) -> DATA (no response, seq u16 + payload) -> END. Resumes on event 0x84. */
    override fun startOta(pkg: OtaPackage) {
        if (otaJob?.isActive == true) return
        otaJob = scope.launch {
            while (otaEvents.tryReceive().isSuccess) { }
            val fw = pkg.firmware; val total = fw.size.toLong()
            _ota.value = OtaProgress(OtaPhase.Preparing, 0, total)
            if (!write(ReoUuids.OTA_CTRL, Ota.begin(pkg.beginFrame))) { _ota.value = OtaProgress(OtaPhase.Failed, 0, total, error = Ota.Err.NotStarted); return@launch }
            val begin = withTimeoutOrNull(10_000) { var e: Ota.Event; do { e = otaEvents.receive() } while (e.type != Ota.EVT_BEGIN); e }
            if (begin == null || begin.err != Ota.Err.Ok) { _ota.value = OtaProgress(OtaPhase.Failed, 0, total, error = begin?.err ?: Ota.Err.Timeout); return@launch }
            val chunk = (mtu - 5).coerceIn(20, 242)
            var seq = 0; var resumes = 0
            val t0 = System.currentTimeMillis()
            val c = char(ReoUuids.OTA_DATA)!!
            while (seq * chunk < fw.size) {
                otaEvents.tryReceive().getOrNull()?.let { e ->
                    when (e.type) {
                        Ota.EVT_OUT_OF_ORDER -> { seq = e.value.toInt(); resumes++; log("resume from seq $seq") }
                        Ota.EVT_FINAL -> { _ota.value = OtaProgress(OtaPhase.Failed, seq.toLong() * chunk, total, error = e.err); return@launch }
                        else -> {}
                    }
                }
                val off = seq * chunk; val payload = fw.copyOfRange(off, minOf(off + chunk, fw.size))
                val frame = Ota.data(seq, payload)
                val ok = op.withLock {
                    while (writeDone.tryReceive().isSuccess) { }
                    val started = if (Build.VERSION.SDK_INT >= 33) gatt?.writeCharacteristic(c, frame, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == BluetoothStatusCodes.SUCCESS
                        else @Suppress("DEPRECATION") run { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE; c.value = frame; gatt?.writeCharacteristic(c) == true }
                    started && withTimeoutOrNull(5000) { writeDone.receive() } == BluetoothGatt.GATT_SUCCESS
                }
                if (!ok) { delay(30); if (gatt == null) { _ota.value = OtaProgress(OtaPhase.Failed, off.toLong(), total, error = Ota.Err.Aborted); return@launch }; continue }
                seq++
                if (seq % 16 == 0) {
                    val el = (System.currentTimeMillis() - t0) / 1000.0
                    val sent = minOf(seq.toLong() * chunk, total)
                    _ota.value = OtaProgress(OtaPhase.Sending, sent, total, sent / el.coerceAtLeast(0.05), resumes = resumes)
                }
            }
            _ota.value = OtaProgress(OtaPhase.Verifying, total, total, resumes = resumes)
            write(ReoUuids.OTA_CTRL, Ota.end())
            val fin = withTimeoutOrNull(30_000) { var e: Ota.Event; do { e = otaEvents.receive() } while (e.type != Ota.EVT_FINAL); e }
            if (fin == null || fin.err != Ota.Err.Ok) { _ota.value = OtaProgress(OtaPhase.Failed, total, total, error = fin?.err ?: Ota.Err.Timeout); return@launch }
            _ota.value = OtaProgress(OtaPhase.Restarting, total, total)
            // The pet restarts ~2.5 s after END. Reconnecting needs App Pair again; the new version is confirmed on the next sync.
            delay(4000)
            _ota.value = OtaProgress(OtaPhase.Done, total, total)
        }
    }

    override fun abortOta() {
        otaJob?.cancel(); scope.launch { write(ReoUuids.OTA_CTRL, Ota.abort()) }
        _ota.value = _ota.value?.copy(phase = OtaPhase.Failed, error = Ota.Err.Aborted)
    }

    override fun close() {
        pollJob?.cancel(); otaJob?.cancel()
        runCatching { ctx.unregisterReceiver(bondReceiver) }
        gatt?.disconnect(); gatt?.close(); gatt = null
        phase(LinkPhase.Disconnected)
    }
}
