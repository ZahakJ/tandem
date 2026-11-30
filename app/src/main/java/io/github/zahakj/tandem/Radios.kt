package io.github.zahakj.tandem

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.SupplicantState
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import android.view.InputDevice
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method
import java.net.Inet4Address

/*
 * The Android side of the quick panel's Wi-Fi and Bluetooth lists (ui/RadioPopups.kt; the parsing and ordering are
 * in RadioLists.kt). Everything here blocks unless it says otherwise: call it off the main thread.
 *
 * Wi-Fi: Android 13 gives an ordinary app neither the scan (without the location permission, which Tandem never
 * asks for) nor a way to join a network of its choosing, so this goes through Shizuku's shell: `cmd wifi
 * start-scan`, `list-scan-results`, `list-networks`, `status`, `connect-network` and `forget-network`, each argument
 * passed on its own (no shell ever reads them, so a name or password can't run anything). Without Shizuku only the
 * network Wi-Fi is on can be read, and Android's own Wi-Fi panel does the rest. A password goes straight into the
 * one `connect-network` call and is never kept, logged or written anywhere.
 *
 * Bluetooth needs no Shizuku for the list: the paired devices, which are connected (the profiles' own lists), and
 * discovery while the popup is open. Pairing is Android's own createBond, with its own PIN dialog. Connecting,
 * disconnecting and forgetting a paired device are only Android's to do on most builds: Tandem asks, and where it
 * is refused it opens Android's Bluetooth settings instead.
 */

object WifiRadio {
    fun shizuku(): Boolean = Shell.ready()

    fun startScan() { Shell.run("cmd", "wifi", "start-scan") }

    fun scans(): List<WifiScan>? = Shell.run("cmd", "wifi", "list-scan-results")?.let(WifiText::scanResults)

    fun saved(): List<WifiSaved>? = Shell.run("cmd", "wifi", "list-networks")?.let(WifiText::savedNetworks)

    /** Wi-Fi on or off and the network it is on: from the shell with Shizuku, else what Android tells any app. */
    fun status(ctx: Context): WifiStatus {
        Shell.run("cmd", "wifi", "status")?.let(WifiText::status)?.let { shell ->
            // The shell rarely names the IP on newer builds: Android's own answer fills it in.
            if (shell.link != null && shell.link.ip == null) return shell.copy(link = shell.link.copy(ip = publicIp(ctx)))
            return shell
        }
        return publicStatus(ctx)
    }

    private fun wifi(ctx: Context): WifiManager? = runCatching { ctx.applicationContext.getSystemService(WifiManager::class.java) }.getOrNull()

    /** Without Shizuku: on or off, and the signal, band and IP of the network it is on (Android hides its name). */
    @Suppress("DEPRECATION")
    fun publicStatus(ctx: Context): WifiStatus {
        val wm = wifi(ctx) ?: return WifiStatus(false, null)
        val on = runCatching { wm.isWifiEnabled }.getOrDefault(false)
        if (!on) return WifiStatus(false, null)
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return WifiStatus(true, null)
        val net = runCatching { cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true } }.getOrNull()
            ?: return WifiStatus(true, null)
        val info = (runCatching { cm.getNetworkCapabilities(net)?.transportInfo }.getOrNull() as? WifiInfo) ?: runCatching { wm.connectionInfo }.getOrNull()
        val ssid = info?.ssid?.let(WifiText::ssidOf)?.ifEmpty { null }
        return WifiStatus(true, WifiLink(ssid, info?.rssi?.takeIf { it > -127 && it < 0 }, info?.frequency?.takeIf { it > 0 }, publicIp(ctx), speedMbps = info?.linkSpeed?.takeIf { it > 0 }))
    }

    @Suppress("DEPRECATION")
    private fun publicIp(ctx: Context): String? = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val net = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        cm.getLinkProperties(net)?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
    }.getOrNull()

    /**
     * Joins [ssid] (adding it to the saved networks), with [password] for a network that takes one. True when Android
     * took the request; whether it worked shows in [status] a few seconds later. [hidden]: a network that doesn't
     * say its name, which Wi-Fi then asks for by name (`-h`).
     */
    fun join(ssid: String, security: WifiSecurity, password: String?, hidden: Boolean = false): Boolean {
        val arg = security.shellArg ?: return false
        // Only the first three words may ever be logged: the name and the password stay out (Shell.runSecret).
        val words = buildList {
            addAll(listOf("cmd", "wifi", "connect-network", ssid, arg))
            if (password != null) add(password)
            if (hidden) add("-h")
        }
        val out = Shell.runSecret(3, *words.toTypedArray())
        return out != null && !out.contains("Invalid", ignoreCase = true) && !out.contains("Error", ignoreCase = true)
    }

    fun forget(netId: Int): Boolean = Shell.run("cmd", "wifi", "forget-network", "$netId") != null

    /**
     * Joins a saved network by its id, with the password Android already keeps: Wi-Fi's own connect call, made as the
     * shell through Shizuku (the shell may make it; Tandem may not). False when this Android won't let it be reached
     * (then the password is asked again and the network joined like a new one).
     */
    fun joinSaved(netId: Int): Boolean = runCatching {
        if (!Shell.ready()) return false
        val raw = SystemServiceHelper.getSystemService("wifi") ?: return false
        val stub = Class.forName("android.net.wifi.IWifiManager\$Stub")
        val manager = hidden(stub, "asInterface", IBinder::class.java).invoke(null, ShizukuBinderWrapper(raw)) ?: return false
        val iface = Class.forName("android.net.wifi.IWifiManager")
        val connect = iface.methods.firstOrNull { it.name == "connect" } ?: return false
        val listenerType = connect.parameterTypes.firstOrNull { it.simpleName == "IActionListener" }
        var idGiven = false
        val args = connect.parameterTypes.map { t ->
            when {
                t == Int::class.javaPrimitiveType -> if (!idGiven) { idGiven = true; netId } else 0
                t == String::class.java -> "com.android.shell"
                t == Bundle::class.java -> Bundle()
                t == IBinder::class.java -> Binder()
                // Wi-Fi answers the listener when it is done; it gets a real binder that just takes the answer, so
                // nothing on Android's side ever calls into nothing.
                t == listenerType -> listener(t)
                else -> null
            }
        }
        if (!idGiven) return false
        connect.invoke(manager, *args.toTypedArray())
        true
    }.onFailure { Log.i("Tandem", "Wi-Fi: no direct connect to a saved network (${it.cause ?: it})") }.getOrDefault(false)

    /** An IActionListener whose binder takes any call and does nothing. */
    private fun listener(type: Class<*>): Any {
        val binder = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean = true
        }
        return java.lang.reflect.Proxy.newProxyInstance(WifiRadio::class.java.classLoader, arrayOf(type)) { _, m, _ ->
            when (m.name) {
                "asBinder" -> binder
                "hashCode" -> binder.hashCode()
                "equals" -> false
                "toString" -> "TandemActionListener"
                else -> null
            }
        }
    }

    /** A method of a hidden class: as Deck.kt does it, the plain way first, then through Class itself. */
    private fun hidden(cls: Class<*>, name: String, vararg params: Class<*>): Method =
        try {
            cls.getMethod(name, *params)
        } catch (e: NoSuchMethodException) {
            val meta = Class::class.java.getMethod("getMethod", String::class.java, emptyArray<Class<*>>().javaClass)
            meta.invoke(cls, *arrayOf<Any?>(name, params)) as Method
        }

    /**
     * Watches for Wi-Fi saying the password was wrong while joining (Android's supplicant broadcast, which any app
     * with Wi-Fi state may hear): [onWrong] runs on the main thread. Call the returned function to stop.
     */
    @Suppress("DEPRECATION")
    fun watchAuth(ctx: Context, onWrong: () -> Unit): () -> Unit {
        val app = ctx.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val err = i.getIntExtra(WifiManager.EXTRA_SUPPLICANT_ERROR, -1)
                val state = runCatching { i.getParcelableExtra<SupplicantState>(WifiManager.EXTRA_NEW_STATE) }.getOrNull()
                if (err == WifiManager.ERROR_AUTHENTICATING && state != SupplicantState.COMPLETED) onWrong()
            }
        }
        val ok = runCatching {
            // A protected broadcast: only Android may send it.
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, IntentFilter(WifiManager.SUPPLICANT_STATE_CHANGED_ACTION), Context.RECEIVER_EXPORTED)
            else app.registerReceiver(receiver, IntentFilter(WifiManager.SUPPLICANT_STATE_CHANGED_ACTION))
        }.isSuccess
        return { if (ok) runCatching { app.unregisterReceiver(receiver) } }
    }
}

/**
 * Bluetooth while the popup is open: [start] when it opens (with the permissions granted and Bluetooth on), [stop]
 * when it closes, so nothing listens or scans the rest of the time. [onChange] runs on the main thread whenever the
 * list may have changed; [items] is then read again.
 */
@SuppressLint("MissingPermission")
class BtSession(ctx: Context, private val onChange: () -> Unit) {
    private val app = ctx.applicationContext
    private val adapter: BluetoothAdapter? = BtRadio.adapter(app)
    private val proxies = HashMap<Int, BluetoothProfile>()
    private val nearby = LinkedHashMap<String, BtItem>()
    private val aclUp = HashSet<String>()
    private val aclDown = HashSet<String>()
    private val battery = HashMap<String, Int>()
    private var started = false
    var discovering = false
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val d = device(i)
            when (i.action) {
                BluetoothDevice.ACTION_FOUND -> d?.let { dev ->
                    val name = runCatching { dev.alias ?: dev.name }.getOrNull() ?: i.getStringExtra(BluetoothDevice.EXTRA_NAME)
                    // A device with no name says nothing to choose it by: left out.
                    if (!name.isNullOrBlank()) {
                        val rssi = i.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt().takeIf { it != Short.MIN_VALUE.toInt() }
                        nearby[dev.address] = BtItem(dev.address, name, BtRadio.kindOf(dev, name), bonded = false, connected = false, rssi = rssi)
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> d?.address?.let { aclUp += it; aclDown -= it }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> d?.address?.let { aclDown += it; aclUp -= it }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> discovering = true
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> discovering = false
                BATTERY_CHANGED -> d?.address?.let { a -> i.getIntExtra(EXTRA_BATTERY, -1).takeIf { it in 0..100 }?.let { battery[a] = it } }
            }
            onChange()
        }
    }

    private fun device(i: Intent): BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    fun start() {
        val a = adapter ?: return
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BATTERY_CHANGED)
        }
        runCatching {
            // Protected broadcasts only (no other app may send them), from the Bluetooth app: exported to reach here.
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            else app.registerReceiver(receiver, filter)
        }
        for (p in PROFILES) runCatching {
            a.getProfileProxy(app, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (started) { proxies[profile] = proxy; onChange() } else runCatching { a.closeProfileProxy(profile, proxy) }
                }
                override fun onServiceDisconnected(profile: Int) { proxies.remove(profile) }
            }, p)
        }
        discover()
    }

    /** Starts looking for devices nearby (about twelve seconds; the popup asks again while it stays open). */
    fun discover() {
        val a = adapter ?: return
        if (!started || runCatching { a.isDiscovering }.getOrDefault(false)) return
        discovering = runCatching { a.startDiscovery() }.getOrDefault(false)
    }

    fun stop() {
        if (!started) return
        started = false
        val a = adapter
        runCatching { a?.cancelDiscovery() }
        runCatching { app.unregisterReceiver(receiver) }
        for ((p, proxy) in proxies) runCatching { a?.closeProfileProxy(p, proxy) }
        proxies.clear()
        discovering = false
    }

    /** Paired devices (with which are connected) and the ones found nearby. */
    fun items(): List<BtItem> {
        val a = adapter ?: return emptyList()
        val connected = HashSet<String>()
        for (proxy in proxies.values) runCatching { proxy.connectedDevices.forEach { connected += it.address } }
        val bonded = runCatching { a.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val pads = BtRadio.padBatteries(app)
        val list = bonded.map { d ->
            val name = runCatching { d.alias ?: d.name }.getOrNull()?.ifBlank { null } ?: d.address
            val on = when {
                d.address in aclDown -> false
                d.address in connected || d.address in aclUp -> true
                else -> BtRadio.isConnected(d)
            }
            val kind = BtRadio.kindOf(d, name)
            val level = battery[d.address] ?: BtRadio.batteryOf(d) ?: if (kind == BtKind.Controller) pads[name] else null
            BtItem(d.address, name, kind, bonded = true, connected = on, battery = level?.takeIf { on })
        }
        val known = list.mapTo(HashSet()) { it.address }
        return list + nearby.values.filter { it.address !in known }
    }

    /** Asks Android to connect [address] (each profile that may take it). False when Android refuses. */
    fun connect(address: String): Boolean = profileCall(address, "connect")

    fun disconnect(address: String): Boolean = profileCall(address, "disconnect")

    private fun profileCall(address: String, name: String): Boolean {
        val a = adapter ?: return false
        val d = runCatching { a.getRemoteDevice(address) }.getOrNull() ?: return false
        runCatching { a.cancelDiscovery() }
        var any = false
        for (proxy in proxies.values) {
            val ok = runCatching { proxy.javaClass.getMethod(name, BluetoothDevice::class.java).invoke(proxy, d) as? Boolean }.getOrNull()
            if (ok == true) any = true
        }
        return any
    }

    /** Starts pairing; Android shows its own dialog for a PIN or a code to confirm. */
    fun pair(address: String): Boolean {
        val a = adapter ?: return false
        runCatching { a.cancelDiscovery() }
        return runCatching { a.getRemoteDevice(address).createBond() }.getOrDefault(false)
    }

    /** Forgets a paired device, where Android lets Tandem; false sends you to Android's Bluetooth settings. */
    fun forget(address: String): Boolean {
        val d = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: return false
        return runCatching { d.javaClass.getMethod("removeBond").invoke(d) as? Boolean }.getOrNull() == true
    }

    fun bondState(address: String): Int = runCatching { adapter?.getRemoteDevice(address)?.bondState }.getOrNull() ?: BluetoothDevice.BOND_NONE

    companion object {
        // Headset, A2DP, input devices (HID host, 4: not public, but a profile Android hands any app), hearing aids, LE audio.
        private val PROFILES = listOf(BluetoothProfile.HEADSET, BluetoothProfile.A2DP, 4, 21, 22)
        private const val BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATTERY = "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}

object BtRadio {
    fun adapter(ctx: Context): BluetoothAdapter? = runCatching { ctx.getSystemService(BluetoothManager::class.java)?.adapter }.getOrNull()

    /** The popup lists devices on Android 12 and newer, where "Nearby devices" is a permission of its own. */
    fun supported(): Boolean = Build.VERSION.SDK_INT >= 31

    val permissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()

    fun granted(ctx: Context): Boolean = permissions.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    @SuppressLint("MissingPermission")
    fun enabled(ctx: Context): Boolean = runCatching { adapter(ctx)?.isEnabled == true }.getOrDefault(false)

    fun isConnected(d: BluetoothDevice): Boolean =
        runCatching { d.javaClass.getMethod("isConnected").invoke(d) as? Boolean }.getOrNull() == true

    fun batteryOf(d: BluetoothDevice): Int? =
        runCatching { d.javaClass.getMethod("getBatteryLevel").invoke(d) as? Int }.getOrNull()?.takeIf { it in 0..100 }

    /** Controllers report their battery as input devices (Android 12+): by name, as a percentage. */
    fun padBatteries(app: Context): Map<String, Int> {
        if (Build.VERSION.SDK_INT < 31) return emptyMap()
        val im = app.getSystemService(InputManager::class.java) ?: return emptyMap()
        val out = HashMap<String, Int>()
        for (id in runCatching { im.inputDeviceIds }.getOrDefault(IntArray(0))) runCatching {
            val dev = InputDevice.getDevice(id) ?: return@runCatching
            val b = dev.batteryState
            if (b.isPresent && !b.capacity.isNaN()) out[dev.name] = (b.capacity * 100).toInt().coerceIn(0, 100)
        }
        return out
    }

    @SuppressLint("MissingPermission")
    fun kindOf(d: BluetoothDevice, name: String?): BtKind {
        val cls = runCatching { d.bluetoothClass }.getOrNull()
        return BtKinds.of(cls?.majorDeviceClass ?: 0x1F00, cls?.deviceClass ?: 0, name)
    }

    /**
     * The paired devices connected now, with their kind and battery where Android knows it: a handful of quick
     * calls, made only when a broadcast says something changed (RadioLinks) or the popup reads its list.
     */
    @SuppressLint("MissingPermission")
    fun connected(ctx: Context): List<BtLink> {
        if (!supported() || !granted(ctx)) return emptyList()
        val a = adapter(ctx) ?: return emptyList()
        if (!runCatching { a.isEnabled }.getOrDefault(false)) return emptyList()
        val bonded = runCatching { a.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val on = bonded.filter { isConnected(it) }
        if (on.isEmpty()) return emptyList()
        val pads = padBatteries(ctx.applicationContext)
        return on.map { d ->
            val name = runCatching { d.alias ?: d.name }.getOrNull()?.ifBlank { null } ?: d.address
            val kind = BtRadio.kindOf(d, name)
            BtLink(d.address, name, kind, batteryOf(d) ?: if (kind == BtKind.Controller) pads[name] else null)
        }
    }
}
