package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.BtItem
import io.github.zahakj.tandem.BtLink
import io.github.zahakj.tandem.RadioLinks
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import io.github.zahakj.tandem.BtKind
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.WifiLink
import io.github.zahakj.tandem.WifiSaved
import io.github.zahakj.tandem.WifiScan
import io.github.zahakj.tandem.WifiSecurity
import io.github.zahakj.tandem.WifiStatus
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The quick panel's Wi-Fi and Bluetooth lists (RadioPopups.kt) on made-up networks and devices, over the quick panel,
 * at the Thor's top screen (832×468 dp), and what the bottom screen shows (468×538 dp), in English and Arabic. Only with
 * `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class RadiosShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    private fun scan(bssid: String, ssid: String, freq: Int, rssi: Int, flags: String) = WifiScan(bssid, ssid, freq, rssi, flags, 2.0)

    private fun fakeWifi(shizuku: Boolean = true) {
        // A clock far enough along for "Scanned 2 min ago".
        if (android.os.SystemClock.elapsedRealtime() < 600_000) org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(10))
        WifiPanel.still = true
        WifiPanel.shizuku = shizuku
        WifiPanel.status = WifiStatus(true, WifiLink(if (shizuku) "Maple House" else null, -47, 5180, "192.168.1.23", 0, 866))
        WifiPanel.scans = if (!shizuku) emptyList() else listOf(
            scan("02:00:5e:10:20:a4", "Maple House", 5180, -47, "[RSN-PSK-CCMP][ESS]"),
            scan("02:00:5e:10:20:a5", "Maple House", 2437, -55, "[RSN-PSK-CCMP][ESS]"),
            scan("9c:53:22:01:02:03", "Phone hotspot", 5745, -71, "[RSN-PSK-CCMP][ESS]"),
            scan("9c:53:22:01:02:04", "Café Lumière Guest", 2412, -64, "[ESS]"),
            scan("9c:53:22:01:02:05", "Café Lumière Guest", 5220, -70, "[ESS]"),
            scan("10:20:30:40:50:60", "Starlight 6E", 5955, -58, "[RSN-SAE-CCMP][ESS]"),
            scan("10:20:30:40:50:61", "Office", 5200, -76, "[RSN-EAP/SHA256-CCMP][ESS]"),
            scan("10:20:30:40:50:62", "DIRECT-tv-447", 2462, -83, "[WPA2-PSK-CCMP][ESS][WPS]"),
            scan("10:20:30:40:50:63", "", 2462, -60, "[WPA2-PSK-CCMP][ESS]"),
            scan("10:20:30:40:50:64", "Far away", 2462, -94, "[WPA2-PSK-CCMP][ESS]"), // tx-ok: made-up data
        )
        WifiPanel.saved = listOf(WifiSaved(0, "Maple House", WifiSecurity.Wpa2), WifiSaved(4, "Phone hotspot", WifiSecurity.Wpa2))
        WifiPanel.listed = true
        WifiPanel.looking = shizuku
        WifiPanel.fresh = io.github.zahakj.tandem.WifiFreshness.Fresh
        WifiPanel.heardAt = android.os.SystemClock.elapsedRealtime() - 4_000
        WifiPanel.joining = null
        WifiPanel.focused = null
    }

    private fun links(wifiOn: Boolean = true, wifiLinked: Boolean = true, btOn: Boolean = true, bt: List<BtLink> = listOf(pad, buds)) {
        RadioLinks.still = true
        RadioLinks.wifiOn = wifiOn
        RadioLinks.wifiLinked = wifiOn && wifiLinked
        RadioLinks.wifiRssi = if (wifiLinked) -62 else null
        RadioLinks.wifiName = if (wifiLinked) "Maple House" else null
        RadioLinks.btOn = btOn
        RadioLinks.btLinks = if (btOn) bt else emptyList()
    }

    private val pad = BtLink("aa:00:00:00:00:01", "Birchwood Pad", BtKind.Controller, 80)
    private val buds = BtLink("aa:00:00:00:00:02", "Wren Buds", BtKind.Headphones, 55)

    private fun fakeBt() {
        BtPanel.still = true
        BtPanel.granted = true
        BtPanel.enabled = true
        BtPanel.denied = false
        BtPanel.discovering = true
        BtPanel.items = listOf(
            BtItem("aa:00:00:00:00:01", "Birchwood Pad", BtKind.Controller, bonded = true, connected = true, battery = 80),
            BtItem("aa:00:00:00:00:02", "Wren Buds", BtKind.Headphones, bonded = true, connected = true, battery = 55),
            BtItem("aa:00:00:00:00:03", "Juniper Controller", BtKind.Controller, bonded = true, connected = false),
            BtItem("aa:00:00:00:00:04", "Otter Phone", BtKind.Phone, bonded = true, connected = false),
            BtItem("aa:00:00:00:00:05", "Pebble Pad 2C", BtKind.Controller, bonded = false, connected = false, rssi = -52),
            BtItem("aa:00:00:00:00:06", "Driftwood Speaker", BtKind.Speaker, bonded = false, connected = false, rssi = -71),
            BtItem("aa:00:00:00:00:07", "Clover Keys", BtKind.Keyboard, bonded = false, connected = false, rssi = -86),
        )
        BtPanel.busy = emptyMap()
        BtPanel.focused = null
    }

    private fun content(screen: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { screen() } }
            }
        }
        repeat(12) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(40)
        }
    }

    private fun shoot(name: String) {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun top(tag: String, name: String, kind: RadioPanel.Kind, focus: String? = null, setup: () -> Unit) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        links()
        setup()
        Panels.quick = true
        RadioPanel.show(kind)
        focus?.let { FocusMemory.remember(if (kind == RadioPanel.Kind.Wifi) RadioPanel.WIFI_ROUTE else RadioPanel.BT_ROUTE, it) }
        content { QuickPanel(); RadioPopups() }
        shoot(name)
    }

    private fun bottom(tag: String, name: String, kind: RadioPanel.Kind, setup: () -> Unit) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        setup()
        RadioPanel.show(kind)
        content { RadioBottomView() }
        shoot(name)
    }

    /** The quick panel on its own, with Wi-Fi and Bluetooth in the state [setup] leaves them. */
    private fun quick(tag: String, name: String, wifiOn: Boolean, btOn: Boolean, setup: () -> Unit) {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(app)
        Lang.choose(tag)
        @Suppress("DEPRECATION") app.getSystemService(android.net.wifi.WifiManager::class.java).isWifiEnabled = wifiOn
        android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BLUETOOTH_ON, if (btOn) 1 else 0)
        setup()
        Panels.quick = true
        content { QuickPanel() }
        shoot(name)
    }

    /** The bottom screen's status pill (Spotlight's), twice its size, in the state [setup] leaves the radios. */
    private fun pill(tag: String, name: String, setup: () -> Unit) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        setup()
        content {
            Box(Modifier.fillMaxSize().background(Palette.Night), contentAlignment = Alignment.Center) {
                Box(Modifier.graphicsLayer { scaleX = 2f; scaleY = 2f }) { StatusPill(Modifier) }
            }
        }
        shoot(name)
    }

    /**
     * The site's shot: Settings under the top bar, the quick panel over it with Wi-Fi connected and Bluetooth on with
     * nothing connected, and the top bar's pill saying the same.
     */
    @Test fun quickRadios() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(app)
        Lang.choose("en")
        org.robolectric.Shadows.shadowOf(app.getSystemService(android.os.BatteryManager::class.java))
            .setIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY, 78)
        @Suppress("DEPRECATION") app.getSystemService(android.net.wifi.WifiManager::class.java).isWifiEnabled = true
        android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BLUETOOTH_ON, 1)
        links(bt = emptyList())
        Nav.route = Route.Settings
        Panels.quick = true
        content {
            Box(Modifier.fillMaxSize().background(Palette.Night)) {
                Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SettingsScreen() }
                TopBar()
                QuickPanel()
            }
        }
        shoot("quick-radios-en")
        Nav.route = Route.Home
    }

    @Test fun quickConnected() = quick("en", "radios-quick-connected-en", wifiOn = true, btOn = true) { links() }
    @Test fun quickIdle() = quick("en", "radios-quick-idle-en", wifiOn = true, btOn = true) { links(wifiLinked = false, bt = emptyList()) }
    @Test fun quickOff() = quick("ar", "radios-quick-off-ar", wifiOn = false, btOn = true) { links(wifiOn = false, bt = listOf(pad)) }

    @Config(qualifiers = "w900dp-h200dp-land-mdpi")
    @Test fun pillConnected() = pill("en", "radios-pill-connected-en") { links() }
    @Config(qualifiers = "w900dp-h200dp-land-mdpi")
    @Test fun pillLowBattery() = pill("en", "radios-pill-lowbattery-en") { links(bt = listOf(pad, buds.copy(battery = 14))) }
    @Config(qualifiers = "w900dp-h200dp-land-mdpi")
    @Test fun pillIdle() = pill("en", "radios-pill-idle-en") { links(wifiLinked = false, bt = emptyList()) }
    @Config(qualifiers = "w900dp-h200dp-land-mdpi")
    @Test fun pillOff() = pill("en", "radios-pill-off-en") { links(wifiOn = false, btOn = false) }
    @Config(qualifiers = "w900dp-h200dp-land-mdpi")
    @Test fun pillArabic() = pill("ar", "radios-pill-connected-ar") { links(bt = listOf(pad)) }

    @Config(qualifiers = "w1920dp-h160dp-land-mdpi")
    @Test fun topBar() {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        links()
        content { Box(Modifier.fillMaxSize().background(Palette.Night)) { TopBar() } }
        shoot("radios-topbar-en")
    }

    @Test fun wifi() = top("en", "radios-wifi-en", RadioPanel.Kind.Wifi) { fakeWifi() }
    @Test fun wifiIdle() = top("en", "radios-wifi-idle-en", RadioPanel.Kind.Wifi) {
        fakeWifi(); WifiPanel.looking = false; WifiPanel.status = WifiStatus(true, null)
    }
    @Test fun wifiLoading() = top("en", "radios-wifi-loading-en", RadioPanel.Kind.Wifi) {
        fakeWifi(); WifiPanel.scans = emptyList(); WifiPanel.listed = false; WifiPanel.heardAt = 0L
    }
    @Test fun wifiStale() = top("en", "radios-wifi-stale-en", RadioPanel.Kind.Wifi) {
        fakeWifi(); WifiPanel.looking = false; WifiPanel.fresh = io.github.zahakj.tandem.WifiFreshness.Stale
        WifiPanel.heardAt = android.os.SystemClock.elapsedRealtime() - 140_000
    }
    @Test fun wifiConnected() = top("en", "radios-wifi-connected-en", RadioPanel.Kind.Wifi, focus = WifiPanel.netKey("Café Lumière Guest")) {
        fakeWifi(); WifiPanel.looking = false; WifiPanel.joining = WifiJoin("Café Lumière Guest", WifiJoin.Phase.Connected)
    }
    @Test fun wifiArabic() = top("ar", "radios-wifi-ar", RadioPanel.Kind.Wifi) { fakeWifi() }
    @Test fun wifiFrench() = top("fr", "radios-wifi-fr", RadioPanel.Kind.Wifi) { fakeWifi() }
    @Test fun wifiJoining() = top("en", "radios-wifi-joining-en", RadioPanel.Kind.Wifi, focus = WifiPanel.netKey("Café Lumière Guest")) {
        fakeWifi(); WifiPanel.joining = WifiJoin("Café Lumière Guest", WifiJoin.Phase.Connecting)
    }
    @Test fun wifiWrong() = top("ja", "radios-wifi-wrong-ja", RadioPanel.Kind.Wifi, focus = WifiPanel.netKey("Starlight 6E")) {
        fakeWifi(); WifiPanel.joining = WifiJoin("Starlight 6E", WifiJoin.Phase.WrongPassword)
    }
    @Test fun wifiNoShizuku() = top("en", "radios-wifi-noshizuku-en", RadioPanel.Kind.Wifi) { fakeWifi(shizuku = false) }
    @Test fun wifiOff() = top("zh-CN", "radios-wifi-off-zh", RadioPanel.Kind.Wifi) { fakeWifi(); WifiPanel.status = WifiStatus(false, null) }
    @Test fun bluetooth() = top("en", "radios-bt-en", RadioPanel.Kind.Bluetooth) { fakeBt() }
    @Test fun bluetoothArabic() = top("ar", "radios-bt-ar", RadioPanel.Kind.Bluetooth) { fakeBt() }
    @Test fun bluetoothPairing() = top("en", "radios-bt-pairing-en", RadioPanel.Kind.Bluetooth, focus = "dev:aa:00:00:00:00:05") {
        fakeBt(); BtPanel.busy = mapOf("aa:00:00:00:00:05" to BtPanel.Busy.Pairing)
    }
    @Test fun bluetoothNoneNearby() = top("fr", "radios-bt-none-nearby-fr", RadioPanel.Kind.Bluetooth) {
        fakeBt(); BtPanel.items = BtPanel.items.filter { it.bonded }
    }
    @Test fun bluetoothPrimer() = top("en", "radios-bt-primer-en", RadioPanel.Kind.Bluetooth) { fakeBt(); BtPanel.granted = false }

    @Test fun password() {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        TextEntry.ask("Password for Café Lumière Guest", "hunter2!", secret = true) { } // tx-ok: made-up data
        content { TextEntryOverlay() }
        shoot("radios-password-en")
        TextEntry.request = null
    }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun wifiBottom() = bottom("en", "radios-wifi-bottom-en", RadioPanel.Kind.Wifi) { fakeWifi(); WifiPanel.focused = WifiPanel.CURRENT }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun wifiBottomNet() = bottom("ar", "radios-wifi-bottom-net-ar", RadioPanel.Kind.Wifi) { fakeWifi(); WifiPanel.focused = WifiPanel.netKey("Starlight 6E") }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun btBottom() = bottom("en", "radios-bt-bottom-en", RadioPanel.Kind.Bluetooth) { fakeBt(); BtPanel.focused = "dev:aa:00:00:00:00:01" }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun wifiBottomNetEnglish() = bottom("en", "radios-wifi-bottom-net-en", RadioPanel.Kind.Wifi) { fakeWifi(); WifiPanel.focused = WifiPanel.netKey("Café Lumière Guest") }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun btBottomNearby() = bottom("en", "radios-bt-bottom-nearby-en", RadioPanel.Kind.Bluetooth) { fakeBt(); BtPanel.focused = "dev:aa:00:00:00:00:05" }
}
