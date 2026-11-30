package com.pocketreo.app.demo

import com.pocketreo.app.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.random.Random

/** Find my Reo for the demo pet: a believable signal that drifts around "near", and a ring that goes through the
 *  demo pet's own …1202 handling (the same F1 / F0 frames the real pet accepts). */
class DemoFinder(private val scope: CoroutineScope, private val pet: DemoPet) : Finder {
    private val _state = MutableStateFlow(FindState())
    override val state = _state.asStateFlow()
    private val _heard = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    override val heard = _heard.asSharedFlow()
    private var scan: Job? = null
    private var ringJob: Job? = null
    private var rssi = -62.0

    override fun start() {
        if (scan?.isActive == true) return
        _state.value = _state.value.copy(scanning = true)
        scan = scope.launch {
            while (isActive) {
                rssi = (rssi + Random.nextDouble(-4.0, 4.0)).coerceIn(-84.0, -48.0)
                val now = System.currentTimeMillis()
                val st = pet.pet.value?.status
                _state.value = _state.value.copy(rssi = rssi.toInt(), heardAt = now, batteryPct = st?.batteryPct, charging = st?.usb == true)
                _heard.tryEmit(now)
                delay(1500)
            }
        }
    }

    override fun stop() { scan?.cancel(); _state.value = _state.value.copy(scanning = false) }

    override fun ring(seconds: Int) {
        ringJob?.cancel()
        ringJob = scope.launch {
            _state.value = _state.value.copy(ring = RingPhase.Connecting)
            delay(900)
            if (!pet.writeExt(FindFrame.ring(seconds.coerceIn(1, FindFrame.RING_MAX_S)))) { _state.value = _state.value.copy(ring = RingPhase.Failed); return@launch }
            _state.value = _state.value.copy(ring = RingPhase.Ringing)
            delay(seconds * 1000L)
            _state.value = _state.value.copy(ring = RingPhase.Idle)
        }
    }

    override fun stopRing() { ringJob?.cancel(); scope.launch { pet.writeExt(FindFrame.stop()) }; _state.value = _state.value.copy(ring = RingPhase.Idle) }
    override fun close() { stop(); ringJob?.cancel() }
}
