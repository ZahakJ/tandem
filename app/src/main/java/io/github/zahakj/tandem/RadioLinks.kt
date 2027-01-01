package io.github.zahakj.tandem

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/*
 * Whether Wi-Fi and Bluetooth are on and connected, for the status pills on both screens (ui/RadioStatus.kt) and the
 * quick panel's tiles. Nothing here polls: while Tandem is started Android calls in (a network callback for Wi-Fi,
 * the Wi-Fi and Bluetooth state broadcasts, Bluetooth's connection and battery broadcasts), and when it stops every
 * one of them is let go. The few reads a change needs (the paired devices that are connected, the network's name
 * through Shizuku) run on one background thread, once per change.
 */
object RadioLinks {
    var wifiOn by mutableStateOf(false)
    var wifiLinked by mutableStateOf(false)
    /** The level of the network Wi-Fi is on, in dBm, when Android says it. */
    var wifiRssi by mutableStateOf<Int?>(null)
    /** Its name: only known with Shizuku (Android hides it from apps without the location permission). */
    var wifiName by mutableStateOf<String?>(null)
    var btOn by mutableStateOf(false)
    var btLinks by mutableStateOf<List<BtLink>>(emptyList())
    /** Shots: the values are set by hand and Android is never asked. */
    var still = false

    private val main = Handler(Looper.getMainLooper())
    private val worker by lazy { Executors.newSingleThreadExecutor { Thread(it, "tandem-radio-links").apply { isDaemon = true } } }
    private var users = 0
    private var app: Context? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var states: BroadcastReceiver? = null
    private var links: BroadcastReceiver? = null
    private var btSetting: android.database.ContentObserver? = null

    /** From the main thread, as an activity starts; each [start] is matched by a [stop]. */
    fun start(ctx: Context) {
        if (still || users++ > 0) return
        val a = ctx.applicationContext
        app = a
        wifiOn = runCatching { a.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false)
        btOn = BtRadio.enabled(a)
        // Whatever changed while Tandem was stopped: the callback says at once if Wi-Fi is on a network.
        wifiLinked = false; wifiRssi = null
        val st = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                        wifiOn = i.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN) == WifiManager.WIFI_STATE_ENABLED
                        if (!wifiOn) { wifiLinked = false; wifiRssi = null; wifiName = null }
                    }
                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        btOn = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF) == BluetoothAdapter.STATE_ON
                        if (btOn) readBt() else btLinks = emptyList()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        // Protected broadcasts (only Android sends them): exported to reach here, as Radios.kt does.
        if (register(a, st, filter)) states = st
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { main.post { wifiLinked = true; readName() } }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val level = caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && it < 0 }
                main.post { wifiLinked = true; if (level != null) wifiRssi = level }
            }
            override fun onLost(network: Network) { main.post { wifiLinked = false; wifiRssi = null; wifiName = null } }
        }
        runCatching {
            a.getSystemService(ConnectivityManager::class.java)
                .registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb)
            callback = cb
        }
        // Android's own Bluetooth setting too: on some builds its state broadcast needs a permission Tandem may not have.
        val obs = object : android.database.ContentObserver(main) {
            override fun onChange(selfChange: Boolean) {
                val on = BtRadio.enabled(a)
                if (on != btOn) { btOn = on; if (on) readBt() else btLinks = emptyList() }
            }
        }
        if (runCatching { a.contentResolver.registerContentObserver(android.provider.Settings.Global.getUriFor(android.provider.Settings.Global.BLUETOOTH_ON), false, obs) }.isSuccess) btSetting = obs
        watchBt()
    }

    fun stop() {
        if (still || users == 0 || --users > 0) return
        val a = app ?: return
        callback?.let { cb -> runCatching { a.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) } }
        callback = null
        states?.let { runCatching { a.unregisterReceiver(it) } }
        states = null
        links?.let { runCatching { a.unregisterReceiver(it) } }
        links = null
        btSetting?.let { runCatching { a.contentResolver.unregisterContentObserver(it) } }
        btSetting = null
    }

    /**
     * Bluetooth's connection and battery broadcasts need the Nearby devices permission: listened to once it is
     * granted (the Bluetooth popup calls this again after asking for it).
     */
    fun watchBt() {
        val a = app ?: return
        if (users == 0) return
        if (links == null && BtRadio.supported() && BtRadio.granted(a)) {
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) { readBt() }
            }
            val f = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            }
            if (register(a, r, f)) links = r
        }
        readBt()
    }

    /** What the Bluetooth popup read just now, which knows each profile's connections: the freshest there is. */
    fun fromPopup(connected: List<BtItem>) {
        if (still) return
        btLinks = connected.map { BtLink(it.address, it.name, it.kind, it.battery) }
    }

    /** What the Wi-Fi popup read through Shizuku just now. */
    fun fromPopup(status: WifiStatus) {
        if (still) return
        wifiOn = status.enabled
        status.link?.ssid?.let { wifiName = it }
    }

    private fun readBt() {
        val a = app ?: return
        if (!btOn) { btLinks = emptyList(); return }
        worker.execute {
            // A device's battery and its profiles settle a moment after the link comes up.
            val found = runCatching { BtRadio.connected(a) }.getOrDefault(emptyList())
            main.post { btLinks = found }
        }
    }

    private fun readName() {
        val a = app ?: return
        worker.execute {
            val name = if (Shell.ready()) runCatching { WifiRadio.status(a).link?.ssid }.getOrNull() else null
            main.post { if (wifiLinked) wifiName = name }
        }
    }

    private fun register(a: Context, r: BroadcastReceiver, f: IntentFilter): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 33) a.registerReceiver(r, f, Context.RECEIVER_EXPORTED) else a.registerReceiver(r, f)
    }.isSuccess
}
