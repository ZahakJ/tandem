package io.github.zahakj.tandem.remote

import android.content.Context
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.os.SystemClock

/**
 * Keeps the processor and the Wi-Fi going with the screens off, only while a game is coming from the PC: [PcGames]
 * holds it with every tick of a running download and lets go with the last. Main thread only. Should that ever fail,
 * Android takes the processor's lock back by itself after [MOST].
 */
internal object Awake {
    private const val MOST = 10 * 60_000L
    private var cpu: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var until = 0L

    val held: Boolean get() = cpu?.isHeld == true || wifi?.isHeld == true

    fun hold(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (cpu?.isHeld == true && until - now > MOST / 2) return
        until = now + MOST
        runCatching {
            val c = cpu ?: ctx.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tandem:get").apply { setReferenceCounted(false) }.also { cpu = it }
            c.acquire(MOST)
            // Without it the Wi-Fi naps between beacons once the screens are off, and a big game takes many times as long.
            @Suppress("DEPRECATION")
            val w = wifi ?: ctx.applicationContext.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "tandem:get").apply { setReferenceCounted(false) }.also { wifi = it }
            if (!w.isHeld) w.acquire()
        }.onFailure { android.util.Log.w("Tandem", "downloads: ${it.javaClass.simpleName}") }
    }

    fun letGo() {
        runCatching { cpu?.takeIf { it.isHeld }?.release() }
        runCatching { wifi?.takeIf { it.isHeld }?.release() }
    }
}
