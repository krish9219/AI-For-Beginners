package com.pocketreo.app.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Find my Reo. The pet has no GPS: it sends a short Bluetooth beacon every 30 / 60 / 180 s (by power mode). While the
 * phone can hear it, the app shows a hot/cold radar and can make it ring; every time the phone hears it (or connects
 * through App Pair) the app saves WHERE THE PHONE WAS. That is the "last seen" place shown on the map.
 */
enum class RingPhase { Idle, Waiting, Connecting, Ringing, Failed }

data class FindState(
    val scanning: Boolean = false,
    val rssi: Int? = null,              // last signal strength (dBm)
    val heardAt: Long = 0,              // when the beacon was last heard (ms)
    val batteryPct: Int? = null,
    val charging: Boolean = false,
    val ring: RingPhase = RingPhase.Idle,
)

/** One Find session for one pet: the real Bluetooth finder, or the demo pet's. */
interface Finder {
    val state: StateFlow<FindState>
    /** Emits each time the beacon is heard (the view model records the phone's location then). */
    val heard: SharedFlow<Long>
    fun start()
    fun stop()
    fun ring(seconds: Int = 30)
    fun stopRing()
    fun close()
}

data class LastSeen(val lat: Double, val lon: Double, val accuracyM: Float, val time: Long, val viaApp: Boolean) {
    fun json() = JSONObject().put("lat", lat).put("lon", lon).put("acc", accuracyM.toDouble()).put("t", time).put("app", viaApp).toString()
    /** geo: link that opens the phone's maps app with a pin. */
    fun mapUri(label: String) = android.net.Uri.parse("geo:0,0?q=$lat,$lon(${android.net.Uri.encode(label)})")
    fun distanceTo(l: Location): Float { val r = FloatArray(1); Location.distanceBetween(lat, lon, l.latitude, l.longitude, r); return r[0] }
    companion object {
        fun parse(s: String?): LastSeen? = runCatching {
            val o = JSONObject(s ?: return null)
            LastSeen(o.getDouble("lat"), o.getDouble("lon"), o.getDouble("acc").toFloat(), o.getLong("t"), o.optBoolean("app"))
        }.getOrNull()
    }
}

/** The phone's own position, without Google Play services (LocationManager only). */
object Locator {
    fun allowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun backgroundAllowed(ctx: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun enabled(ctx: Context) = ctx.getSystemService(LocationManager::class.java)?.let {
        Build.VERSION.SDK_INT < 28 || it.isLocationEnabled } ?: false

    /** A fresh fix if one arrives within [timeoutMs], else the best recent (< 3 min) last-known fix, else null. */
    @SuppressLint("MissingPermission")
    suspend fun current(ctx: Context, timeoutMs: Long = 12_000): Location? {
        if (!allowed(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val providers = lm.getProviders(true)
        val recent = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 180_000 }.minByOrNull { it.accuracy }
        if (Build.VERSION.SDK_INT >= 30) {
            val p = when {
                Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in providers -> LocationManager.FUSED_PROVIDER
                LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
                LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (p != null) {
                val fresh = withTimeoutOrNull(timeoutMs) {
                    suspendCancellableCoroutine<Location?> { k ->
                        val signal = android.os.CancellationSignal()
                        k.invokeOnCancellation { signal.cancel() }
                        runCatching { lm.getCurrentLocation(p, signal, ContextCompat.getMainExecutor(ctx)) { k.resume(it) } }
                            .onFailure { k.resume(null) }
                    }
                }
                if (fresh != null) return fresh
            }
        }
        return recent
    }
}

/** Where the "last seen" place is kept (shared by the app and the background watch). */
object FindStore {
    fun load(prefs: android.content.SharedPreferences): LastSeen? = LastSeen.parse(prefs.getString("lastSeen", null))
    fun save(prefs: android.content.SharedPreferences, l: LastSeen) { prefs.edit().putString("lastSeen", l.json()).apply() }
}
