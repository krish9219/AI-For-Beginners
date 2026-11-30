package com.pocketreo.app.work

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.*
import com.pocketreo.app.core.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Background watch for Find my Reo (optional, off by default). Every ~15 minutes it listens for the pet's beacon for a
 * little longer than the pet's beacon period. If it hears it, it saves where the phone is ("last seen"). If the pet was
 * with you at the last check and is not now, it sends one "Did you leave Reo behind?" notification. Deep saver beacons
 * only every 3 minutes, so it does not send that alert while the pet is in Deep saver (it would be wrong too often).
 */
class FindWatchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences("reo", Context.MODE_PRIVATE)
        val address = prefs.getString("device", null) ?: return Result.success()
        if (!prefs.getBoolean("findWatch", false)) return Result.success()
        if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val scanner = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return Result.success()
        val mode = PowerMode.entries[prefs.getInt("findMode", 0).coerceIn(0, 3)]
        val listenMs = (FindFrame.beaconPeriodS(mode).coerceAtMost(60) + 5) * 1000L

        val heard = CompletableDeferred<Boolean>()
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) { heard.complete(true) }
            override fun onScanFailed(errorCode: Int) { heard.complete(false) }
        }
        runCatching {
            scanner.startScan(listOf(ScanFilter.Builder().setDeviceAddress(address).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        }.onFailure { return Result.success() }
        val got = withTimeoutOrNull(listenMs) { heard.await() } == true
        runCatching { scanner.stopScan(cb) }

        val now = System.currentTimeMillis()
        if (got) {
            Locator.current(ctx)?.let { FindStore.save(prefs, LastSeen(it.latitude, it.longitude, it.accuracy, now, false)) }
            prefs.edit().putLong("watchSeenAt", now).putBoolean("watchWith", true).apply()
        } else if (prefs.getBoolean("watchWith", false)) {
            prefs.edit().putBoolean("watchWith", false).apply()
            if (mode != PowerMode.Deep && prefs.getBoolean("findAlert", true)) {
                val mins = ((now - prefs.getLong("watchSeenAt", now)) / 60_000).toInt().coerceAtLeast(1)
                Notifier(ctx).leftBehind(prefs.getString("pet", "Reo") ?: "Reo", mins)
            }
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "find-watch"
        fun schedule(ctx: Context, on: Boolean) {
            val wm = WorkManager.getInstance(ctx)
            if (!on) { wm.cancelUniqueWork(NAME); return }
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<FindWatchWorker>(15, TimeUnit.MINUTES).build())
        }
    }
}
