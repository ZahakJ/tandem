package io.github.zahakj.tandem.ui

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableLongStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.zahakj.tandem.BtItem
import io.github.zahakj.tandem.BtKind
import io.github.zahakj.tandem.BtOrder
import io.github.zahakj.tandem.BtRadio
import io.github.zahakj.tandem.BtSession
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Idle
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RadioFind
import io.github.zahakj.tandem.RadioListPrefs
import io.github.zahakj.tandem.RadioSection
import io.github.zahakj.tandem.RadioSort
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.RadioLinks
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.WifiBand
import io.github.zahakj.tandem.WifiFreshness
import io.github.zahakj.tandem.WifiLink
import io.github.zahakj.tandem.WifiNet
import io.github.zahakj.tandem.WifiRadio
import io.github.zahakj.tandem.WifiSaved
import io.github.zahakj.tandem.WifiScan
import io.github.zahakj.tandem.WifiSecurity
import io.github.zahakj.tandem.WifiStatus
import io.github.zahakj.tandem.WifiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Hold A on the quick panel's Wi-Fi or Bluetooth tile (or press and hold it): what you can connect to, in a popup over
 * the panel. Two columns: on the start side the radio itself (a radar that ripples while it looks, what it is doing,
 * and for Wi-Fi the network you're on as a card of its own), on the end side the list. Over each list a search field
 * (Select) and Sort & filter (Signal or Name, your networks first, hide weak signals; remembered); L1 / R1 jump a
 * page; once you move the highlight the list holds still under it (RadioFind.settle). Wi-Fi: your saved networks in
 * range, then the others, strongest first, then "Hidden network…"; A joins (asking the password on the controller
 * keyboard when it needs one), Y has Forget. Bluetooth: connected devices, paired ones, then those found nearby,
 * strongest first; A connects, disconnects or pairs. The bottom screen shows the highlighted one. The lists are only looked
 * for while a popup is open, more slowly once nobody has touched anything for a while, and every animation here runs
 * only while it shows and only while something is under way. Radios.kt has the Android side and what works without
 * Shizuku; RadioLists.kt the parsing and ordering. docs/guide/controls.md.
 */

/** Which radio popup is open. */
object RadioPanel {
    enum class Kind { Wifi, Bluetooth }

    var open by mutableStateOf<Kind?>(null)
        private set

    const val WIFI_ROUTE = "radio-wifi"
    const val BT_ROUTE = "radio-bt"

    fun show(k: Kind) {
        if (TextEntry.request != null) return
        FocusMemory.forget(if (k == Kind.Wifi) WIFI_ROUTE else BT_ROUTE)
        WifiPanel.menu = null; BtPanel.menu = null
        // The last list shows at once (and the radar turns until it is fresh); Shizuku is known before the first read,
        // so the "no Shizuku" note never flashes up.
        if (k == Kind.Wifi && !WifiPanel.still) { WifiPanel.shizuku = io.github.zahakj.tandem.Shell.ready(); WifiPanel.listed = false }
        // Each opening starts unsearched, sorted afresh, with the highlight following the top row until you move it.
        WifiPanel.query = ""; BtPanel.query = ""
        WifiPanel.moved = false; BtPanel.moved = false
        WifiPanel.resort++; BtPanel.resort++
        open = k
    }

    /** The D-pad moved the highlight: from now on the list holds still under it (RadioFind.settle). */
    internal fun noteMove(e: androidx.compose.ui.input.key.KeyEvent) {
        if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return
        val k = e.key
        if (k != androidx.compose.ui.input.key.Key.DirectionUp && k != androidx.compose.ui.input.key.Key.DirectionDown &&
            k != androidx.compose.ui.input.key.Key.DirectionLeft && k != androidx.compose.ui.input.key.Key.DirectionRight) return
        when (open) {
            Kind.Wifi -> WifiPanel.moved = true
            Kind.Bluetooth -> BtPanel.moved = true
            null -> Unit
        }
    }

    /**
     * L1 / R1 (and L2 / R2, Tandem's page keys elsewhere): the highlight jumps a page of [keys] up or down from
     * [focused], as far as the list goes. The row it lands on takes the focus and the list brings it into view.
     */
    internal fun page(route: String, keys: List<String>, focused: String?, by: Int, size: Int): Boolean {
        val to = io.github.zahakj.tandem.RadioFind.page(keys, focused, by, size) ?: return false
        if (to == focused) return false
        FocusMemory.remember(route, to)
        Nav.focusTick++
        return true
    }

    /**
     * The popup was opened by holding A, which is still down: its repeats and its release belong to the hold, and must
     * not press the row that has just been highlighted (that would join the first network). A fresh press clears it.
     */
    private var held = false

    fun showHeld(k: Kind) { show(k); held = true }

    /** For the popup's key handling: true when [e] is the rest of the hold that opened it. */
    internal fun swallowHeld(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (!held) return false
        val k = e.key
        val select = k == androidx.compose.ui.input.key.Key.DirectionCenter || k == androidx.compose.ui.input.key.Key.Enter ||
            k == androidx.compose.ui.input.key.Key.NumPadEnter || k == androidx.compose.ui.input.key.Key.ButtonA
        if (!select) return false
        val down = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
        if (down && e.nativeKeyEvent.repeatCount == 0) { held = false; return false }
        if (!down) held = false
        return true
    }

    /** Closes the popup; the tile it came from takes the highlight back. */
    fun close() {
        if (open == null) return
        open = null; WifiPanel.menu = null; BtPanel.menu = null
        Nav.focusTick++
    }

    /** Leaves Tandem for one of Android's own pages, on this screen, closing the panels first. */
    fun openAndroid(ctx: Context, action: String) {
        close(); Panels.close()
        SystemControls.open(ctx, action)
    }
}

// --- Wi-Fi ---------------------------------------------------------------------------------------------------------

/** Joining a network, and how it went (shown on its row until a moment after). */
data class WifiJoin(val ssid: String, val phase: Phase) {
    enum class Phase { Connecting, Connected, WrongPassword, Failed }
}

object WifiPanel {
    var status by mutableStateOf<WifiStatus?>(null)
    var scans by mutableStateOf<List<WifiScan>>(emptyList())
    var saved by mutableStateOf<List<WifiSaved>>(emptyList())
    var shizuku by mutableStateOf(false)
    /** A scan is under way (the radar ripples). */
    var looking by mutableStateOf(false)
    /** A scan has been read since the popup opened, so an empty list means nothing is nearby. */
    var listed by mutableStateOf(false)
    /** How fresh the list is (RadioLists.kt): a stale one says why instead of looking empty or stuck. */
    var fresh by mutableStateOf(WifiFreshness.Unknown)
    /** When the newest result was heard (elapsedRealtime), for "Scanned 4 s ago"; 0 when the build doesn't say. */
    var heardAt by mutableLongStateOf(0L)
    var joining by mutableStateOf<WifiJoin?>(null)
    /** The highlighted row's key, for the bottom screen and Y. */
    var focused by mutableStateOf<String?>(null)
    /** The row whose Y menu is open. */
    var menu by mutableStateOf<String?>(null)
    /** Shots: the lists are set by hand and Android is never asked. */
    var still = false
    internal var rescan by mutableIntStateOf(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    const val CURRENT = "current"
    const val SETTINGS = "settings"
    const val PANEL = "panel"
    const val TURN_ON = "turnon"
    const val AGAIN = "again"
    const val HIDDEN = "hidden"
    const val TOOLS = "tools"
    const val SEARCH = "search"
    const val SORT = "sort"
    const val NO_MATCH = "nomatch"

    /** What the search field holds: the list shows only the networks it matches. Cleared each time the popup opens. */
    var query by mutableStateOf("")
    /** The highlight has been moved since the popup opened, so the list holds still under it. */
    var moved by mutableStateOf(false)
    /** Bumped to sort the list afresh (opening, X, a new sort or search). */
    var resort by mutableIntStateOf(0)
    /** The rows a page jump moves through, and how many show at once: set as the list draws. */
    internal var pageKeys: List<String> = emptyList()
    internal var pageState: androidx.compose.foundation.lazy.LazyListState? = null

    /** How the list is sorted and filtered, as last chosen (kept in Settings). */
    val prefs: RadioListPrefs get() = Store.settings.wifiList

    fun setPrefs(p: RadioListPrefs) { Store.updateSettings { it.copy(wifiList = p) }; resort++ }

    /** Select, or A on the search field: the controller keyboard, the list narrowing as you type. */
    fun search() {
        TextEntry.ask({ Tx.s(R.string.radios_wifi_search_title) }, query, onChange = { query = it.trim() }) { query = it.trim(); resort++ }
    }

    fun clearSearch() { query = ""; resort++ }

    /** Every network listed (in any order; the popup orders them), with the search and filters applied. */
    fun nets(): List<WifiNet> = WifiText.nearby(scans, saved, status?.link?.ssid, prefs, query)

    fun netKey(ssid: String) = "net:$ssid"

    fun savedFor(ssid: String): WifiSaved? = saved.firstOrNull { it.ssid == ssid }

    /** A on a network. */
    fun choose(ctx: Context, net: WifiNet) {
        if (joining?.phase == WifiJoin.Phase.Connecting) { Toasts.show(Tx.s(R.string.radios_wifi_busy)); return }
        if (!shizuku) { RadioPanel.openAndroid(ctx, Settings.Panel.ACTION_WIFI); return }
        when {
            net.security.shellArg == null -> {
                Toasts.show(Tx.s(R.string.radios_wifi_android_only, net.ssid), 4500)
                RadioPanel.openAndroid(ctx, Settings.ACTION_WIFI_SETTINGS)
            }
            !net.security.needsPassword -> join(ctx, net, null)
            // After a wrong password the next A asks again, even for a network Android kept.
            net.saved != null && joining?.takeIf { it.ssid == net.ssid }?.phase != WifiJoin.Phase.WrongPassword -> joinSaved(ctx, net, net.saved)
            else -> askPassword(ctx, net)
        }
    }

    /** The controller keyboard, hidden as you type (Y shows it); the password goes straight to [join]. */
    private fun askPassword(ctx: Context, net: WifiNet, hidden: Boolean = false) {
        TextEntry.ask({ Tx.s(R.string.radios_wifi_password_title, net.ssid) }, secret = true) { typed ->
            if (typed.isEmpty()) return@ask
            if (!WifiText.passwordFits(net.security, typed)) {
                Sounds.error()
                Toasts.show(Tx.s(if (net.security == WifiSecurity.Wep) R.string.radios_wifi_password_wep else R.string.radios_wifi_password_short))
                askPassword(ctx, net, hidden)
                return@ask
            }
            join(ctx, net, typed, hidden)
        }
    }

    /**
     * "Hidden network…": its name, then its password (left empty for an open one), and Wi-Fi looks for it by name.
     * Joined as WPA2/WPA3 (transition networks take either) or open.
     */
    fun joinHidden(ctx: Context) {
        if (joining?.phase == WifiJoin.Phase.Connecting) { Toasts.show(Tx.s(R.string.radios_wifi_busy)); return }
        if (!shizuku) { RadioPanel.openAndroid(ctx, Settings.ACTION_WIFI_SETTINGS); return }
        TextEntry.ask({ Tx.s(R.string.radios_wifi_hidden_name) }) { name ->
            val ssid = name.trim()
            if (ssid.isEmpty()) return@ask
            TextEntry.ask({ Tx.s(R.string.radios_wifi_hidden_password, ssid) }, secret = true) { typed ->
                val net = WifiNet(ssid, if (typed.isEmpty()) WifiSecurity.Open else WifiSecurity.Wpa2, -127, 0, null, false)
                if (typed.isNotEmpty() && !WifiText.passwordFits(net.security, typed)) {
                    Sounds.error(); Toasts.show(Tx.s(R.string.radios_wifi_password_short))
                    askPassword(ctx, net, hidden = true)
                    return@ask
                }
                join(ctx, net, typed.ifEmpty { null }, hidden = true)
            }
        }
    }

    private fun join(ctx: Context, net: WifiNet, password: String?, hidden: Boolean = false) {
        joining = WifiJoin(net.ssid, WifiJoin.Phase.Connecting)
        val wasSaved = savedFor(net.ssid) != null
        scope.launch {
            val asked = withContext(Dispatchers.IO) { WifiRadio.join(net.ssid, net.security, password, hidden) }
            if (!asked) { done(net.ssid, WifiJoin.Phase.Failed); return@launch }
            watch(ctx, net.ssid, forgetIfFailed = !wasSaved)
        }
    }

    /** A saved network: Android's own password, through Wi-Fi's connect call; where that can't be had, ask again. */
    private fun joinSaved(ctx: Context, net: WifiNet, saved: WifiSaved) {
        joining = WifiJoin(net.ssid, WifiJoin.Phase.Connecting)
        scope.launch {
            val ok = withContext(Dispatchers.IO) { WifiRadio.joinSaved(saved.id) }
            if (ok) { watch(ctx, net.ssid, forgetIfFailed = false); return@launch }
            joining = null
            Toasts.show(Tx.s(R.string.radios_wifi_type_again))
            askPassword(ctx, net)
        }
    }

    /** Waits up to 25 s for Wi-Fi to be on [ssid], or for it to say the password was wrong. */
    private suspend fun watch(ctx: Context, ssid: String, forgetIfFailed: Boolean) {
        var wrong = false
        val stop = WifiRadio.watchAuth(ctx) { wrong = true }
        try {
            val end = SystemClock.elapsedRealtime() + 25_000
            while (SystemClock.elapsedRealtime() < end && !wrong) {
                delay(1_000)
                val st = withContext(Dispatchers.IO) { WifiRadio.status(ctx) }
                status = st
                RadioLinks.fromPopup(st)
                if (st.link?.ssid == ssid) {
                    done(ssid, WifiJoin.Phase.Connected)
                    saved = withContext(Dispatchers.IO) { WifiRadio.saved() } ?: saved
                    return
                }
            }
        } finally { stop() }
        // A network added just now that didn't join isn't kept, so the next A asks the password afresh.
        if (forgetIfFailed) withContext(Dispatchers.IO) { WifiRadio.saved()?.firstOrNull { it.ssid == ssid }?.let { WifiRadio.forget(it.id) } }
        saved = withContext(Dispatchers.IO) { WifiRadio.saved() } ?: saved
        done(ssid, if (wrong) WifiJoin.Phase.WrongPassword else WifiJoin.Phase.Failed)
    }

    private suspend fun done(ssid: String, phase: WifiJoin.Phase) {
        val j = WifiJoin(ssid, phase)
        joining = j
        when (phase) {
            WifiJoin.Phase.Connected -> { Sounds.confirm(); Toasts.show(Tx.s(R.string.radios_wifi_joined, ssid)) }
            WifiJoin.Phase.WrongPassword -> { Sounds.error(); Toasts.show(Tx.s(R.string.radios_wifi_wrong_password, ssid), 4500) }
            WifiJoin.Phase.Failed -> { Sounds.error(); Toasts.show(Tx.s(R.string.radios_wifi_failed, ssid), 4500) }
            WifiJoin.Phase.Connecting -> Unit
        }
        // A failed row keeps saying so (and that A tries again) a while: long enough to read and act on.
        delay(if (phase == WifiJoin.Phase.Connected) 2_500 else 12_000)
        if (joining == j) joining = null
    }

    /** Y › Forget: can't be undone (the password goes with it), so it is a hold. */
    fun forget(ssid: String) {
        val id = savedFor(ssid)?.id ?: status?.link?.takeIf { it.ssid == ssid }?.netId ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) { WifiRadio.forget(id) }
            saved = withContext(Dispatchers.IO) { WifiRadio.saved() } ?: saved
            if (ok) { Sounds.confirm(); Toasts.show(Tx.s(R.string.radios_wifi_forgot, ssid)) } else Sounds.error()
        }
    }

    /** Wi-Fi off: on through Shizuku, else Android's panel. */
    fun turnOn(ctx: Context) {
        if (!shizuku) { RadioPanel.openAndroid(ctx, Settings.Panel.ACTION_WIFI); return }
        scope.launch {
            withContext(Dispatchers.IO) { SystemControls.setWifi(true) }
            Sounds.toggle(true)
            rescan++
        }
    }
}

/**
 * Reads Wi-Fi while the popup is open and Tandem is in front. The list Android already has shows at once, then a scan
 * is asked for and read again every 1.5 s until it arrives; after that every 3 s (slower when idle), asking for a new
 * scan every 30 s. Android paces scans: when it skips one the list says how old it is rather than looking stuck.
 */
@Composable
private fun WifiWatch() {
    if (WifiPanel.still) return
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val asked = WifiPanel.rescan
    LaunchedEffect(asked) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var round = 0
            var askedAt = 0L
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val idle = now - Idle.last
                // Past the idle budget's rest, Wi-Fi is only read (no scans) until something is pressed again.
                val resting = idle > IdleBudget.REST_AFTER_MS
                // The first round reads what Android has before asking, so the list shows without waiting for a scan.
                val ask = round > 0 && !resting && (askedAt == 0L || now - askedAt > 30_000)
                withContext(Dispatchers.IO) {
                    val sh = WifiRadio.shizuku()
                    val st = WifiRadio.status(ctx)
                    val scan = sh && st.enabled && ask
                    if (scan) WifiRadio.startScan()
                    val found = if (sh && st.enabled) WifiRadio.scans() else null
                    val saved = if (sh && round % 3 == 0) WifiRadio.saved() else null
                    withContext(Dispatchers.Main) {
                        val at = SystemClock.elapsedRealtime()
                        if (scan) askedAt = at
                        WifiPanel.shizuku = sh
                        // While a join is being watched, it updates the status itself.
                        if (WifiPanel.joining?.phase != WifiJoin.Phase.Connecting) { WifiPanel.status = st; RadioLinks.fromPopup(st) }
                        if (found != null) {
                            WifiPanel.scans = found
                            if (round > 0 || found.isNotEmpty()) WifiPanel.listed = true
                            val newest = WifiText.newestAge(found)
                            WifiPanel.heardAt = if (newest != null) at - (newest * 1000).toLong() else 0L
                            WifiPanel.fresh = WifiText.freshness(true, askedAt.takeIf { it > 0 }?.let { (at - it) / 1000.0 }, newest)
                        } else WifiPanel.fresh = WifiFreshness.Unknown
                        if (saved != null) WifiPanel.saved = saved
                        WifiPanel.looking = sh && st.enabled && (round == 0 || WifiPanel.fresh == WifiFreshness.Scanning)
                    }
                }
                round++
                delay(
                    when {
                        round == 1 || WifiPanel.fresh == WifiFreshness.Scanning -> 1_500L
                        resting -> 15_000L
                        idle > IdleBudget.SETTLE_AFTER_MS -> 8_000L
                        else -> 3_000L
                    },
                )
            }
        }
    }
}

// --- Bluetooth -----------------------------------------------------------------------------------------------------

object BtPanel {
    enum class Busy { Connecting, Disconnecting, Pairing }

    var items by mutableStateOf<List<BtItem>>(emptyList())
    var granted by mutableStateOf(true)
    var enabled by mutableStateOf(true)
    /** Android said no to the permission (or won't ask again): the button opens Tandem's page in Android's settings. */
    var denied by mutableStateOf(false)
    var discovering by mutableStateOf(false)
    var busy by mutableStateOf<Map<String, Busy>>(emptyMap())
    var focused by mutableStateOf<String?>(null)
    var menu by mutableStateOf<String?>(null)
    var still = false
    internal var session: BtSession? = null
    internal var rediscover by mutableIntStateOf(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    const val SETTINGS = "bt:settings"
    const val ALLOW = "bt:allow"
    const val LATER = "bt:later"
    const val TURN_ON = "bt:on"
    const val TOOLS = "bt:tools"
    const val SEARCH = "bt:search"
    const val SORT = "bt:sort"
    const val NO_MATCH = "bt:nomatch"

    /** As WifiPanel's: the search, whether the highlight has moved, a fresh sort, and the page jump's rows. */
    var query by mutableStateOf("")
    var moved by mutableStateOf(false)
    var resort by mutableIntStateOf(0)
    internal var pageKeys: List<String> = emptyList()
    internal var pageState: androidx.compose.foundation.lazy.LazyListState? = null

    val prefs: RadioListPrefs get() = Store.settings.btList

    fun setPrefs(p: RadioListPrefs) { Store.updateSettings { it.copy(btList = p) }; resort++ }

    fun search() {
        TextEntry.ask({ Tx.s(R.string.radios_bt_search_title) }, query, onChange = { query = it.trim() }) { query = it.trim(); resort++ }
    }

    fun clearSearch() { query = ""; resort++ }

    fun key(item: BtItem) = "dev:${item.address}"

    fun item(address: String): BtItem? = items.firstOrNull { it.address == address }

    /** Reads the list again from the session (after any broadcast), and settles what was under way. */
    fun pull() {
        val s = session
        items = s?.items().orEmpty()
        discovering = s?.discovering == true
        if (s != null) RadioLinks.fromPopup(items.filter { it.connected })
        if (busy.isEmpty() || s == null) return
        val next = busy.toMutableMap()
        for ((address, what) in busy) {
            val item = item(address)
            when (what) {
                Busy.Pairing -> when (s.bondState(address)) {
                    BluetoothDevice.BOND_BONDED -> { next -= address; Sounds.confirm(); Toasts.show(Tx.s(R.string.radios_bt_paired, item?.name ?: address)) }
                    BluetoothDevice.BOND_NONE -> { next -= address; Sounds.error(); Toasts.show(Tx.s(R.string.radios_bt_pair_failed, item?.name ?: address)) }
                }
                Busy.Connecting -> if (item?.connected == true) { next -= address; Sounds.confirm() }
                Busy.Disconnecting -> if (item?.connected == false) { next -= address; Sounds.toggle(false) }
            }
        }
        if (next != busy) busy = next
    }

    private fun mark(address: String, what: Busy) {
        busy = busy + (address to what)
        // Nothing heard back in time: the row stops saying it's busy (pairing waits longer, for a code to be typed).
        scope.launch {
            delay(if (what == Busy.Pairing) 45_000 else 20_000)
            if (busy[address] == what) busy = busy - address
        }
    }

    /** A on a device: disconnect a connected one, connect a paired one, pair one found nearby. */
    fun choose(ctx: Context, item: BtItem) {
        val s = session ?: return
        if (item.address in busy) return
        when {
            item.connected -> if (s.disconnect(item.address)) mark(item.address, Busy.Disconnecting) else android(ctx, R.string.radios_bt_android_disconnect, item)
            item.bonded -> if (s.connect(item.address)) mark(item.address, Busy.Connecting) else android(ctx, R.string.radios_bt_android_connect, item)
            else -> if (s.pair(item.address)) {
                mark(item.address, Busy.Pairing)
                Toasts.show(Tx.s(R.string.radios_bt_pairing_toast, item.name), 4500)
            } else { Sounds.error(); Toasts.show(Tx.s(R.string.radios_bt_pair_failed, item.name)) }
        }
    }

    /** Y › Forget: Android's to do on most builds; where it refuses, its Bluetooth settings open. */
    fun forget(ctx: Context, item: BtItem) {
        val s = session ?: return
        if (s.forget(item.address)) { Sounds.confirm(); Toasts.show(Tx.s(R.string.radios_bt_forgot, item.name)); pull() }
        else android(ctx, R.string.radios_bt_android_forget, item)
    }

    private fun android(ctx: Context, message: Int, item: BtItem) {
        Toasts.show(Tx.s(message, item.name), 4500)
        RadioPanel.openAndroid(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
    }

    /** Bluetooth off: on through Shizuku, else Android's own "Turn on Bluetooth?" question. */
    fun turnOn(ctx: Context) {
        scope.launch {
            val done = withContext(Dispatchers.IO) { SystemControls.setBluetooth(true) }
            if (done) { Sounds.toggle(true); return@launch }
            runCatching { ctx.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { RadioPanel.openAndroid(ctx, Settings.ACTION_BLUETOOTH_SETTINGS) }
        }
    }
}

/** Bluetooth while the popup is open: the session (receiver, profiles, discovery) lives exactly as long. */
@Composable
private fun BtWatch() {
    if (BtPanel.still) return
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    // Cheap checks (a permission, the adapter's state), so a grant or Bluetooth coming on shows at once.
    LaunchedEffect(lifecycle) {
        lifecycle.everyWhileShown({ 1_500L }, now = true) {
            val was = BtPanel.granted
            BtPanel.granted = BtRadio.supported() && BtRadio.granted(ctx)
            // Just allowed: the status icons start hearing Bluetooth's connections too.
            if (BtPanel.granted && !was) RadioLinks.watchBt()
            BtPanel.enabled = BtRadio.enabled(ctx)
        }
    }
    val run = BtPanel.granted && BtPanel.enabled && BtRadio.supported()
    DisposableEffect(run) {
        val s = if (run) BtSession(ctx) { BtPanel.pull() } else null
        BtPanel.session = s
        s?.start()
        BtPanel.pull()
        onDispose {
            s?.stop()
            if (BtPanel.session === s) BtPanel.session = null
        }
    }
    // Discovery lasts about twelve seconds: it starts again while the popup is open and Tandem is in front, until
    // nothing has been pressed for a few minutes.
    val again = BtPanel.rediscover
    LaunchedEffect(run, again) {
        if (!run) return@LaunchedEffect
        if (again > 0) BtPanel.session?.discover()
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(15_000)
                if (SystemClock.elapsedRealtime() - Idle.last < IdleBudget.REST_AFTER_MS) BtPanel.session?.discover()
                BtPanel.pull()
            }
        }
    }
}

// --- The popups ----------------------------------------------------------------------------------------------------

/** Composed once, with the quick panel (HomeHost.kt): the two popups and their Y menus. */
@Composable
fun RadioPopups() {
    val ctx = LocalContext.current
    val open = RadioPanel.open
    PanelGuard(open != null)
    InterceptButtons(open != null && TextEntry.request == null && WifiPanel.menu == null && BtPanel.menu == null) { b ->
        when (b) {
            // Y: the highlighted network's or device's options; on the search field or the sort pill, Sort & filter.
            Button.Y -> when (open) {
                RadioPanel.Kind.Wifi -> WifiPanel.focused?.let { if (it == WifiPanel.SEARCH) WifiPanel.SORT else it }?.takeIf { wifiHasMenu(it) }?.let { WifiPanel.menu = it }
                RadioPanel.Kind.Bluetooth -> BtPanel.focused?.let { if (it == BtPanel.SEARCH) BtPanel.SORT else it }
                    ?.takeIf { it.startsWith("dev:") || it == BtPanel.SORT }?.let { BtPanel.menu = it }
                null -> Unit
            }
            // X looks again, and sorts the list afresh with what it finds.
            Button.X -> when (open) {
                RadioPanel.Kind.Wifi -> if (WifiPanel.shizuku) { WifiPanel.rescan++; WifiPanel.resort++; Sounds.select() }
                RadioPanel.Kind.Bluetooth -> { BtPanel.rediscover++; BtPanel.resort++; Sounds.select() }
                null -> Unit
            }
            // Select searches the list, as in Notes.
            Button.Select -> when (open) {
                RadioPanel.Kind.Wifi -> if (WifiPanel.pageKeys.contains(WifiPanel.SEARCH)) WifiPanel.search()
                RadioPanel.Kind.Bluetooth -> if (BtPanel.pageKeys.contains(BtPanel.SEARCH)) BtPanel.search()
                null -> Unit
            }
            Button.L1, Button.R1, Button.L2, Button.R2, Button.SidePanel -> {
                val by = if (b == Button.L1 || b == Button.L2) -1 else 1
                when (open) {
                    RadioPanel.Kind.Wifi -> if (RadioPanel.page(RadioPanel.WIFI_ROUTE, WifiPanel.pageKeys, WifiPanel.focused, by, pageRows(WifiPanel.pageState))) WifiPanel.moved = true
                    RadioPanel.Kind.Bluetooth -> if (RadioPanel.page(RadioPanel.BT_ROUTE, BtPanel.pageKeys, BtPanel.focused, by, pageRows(BtPanel.pageState))) BtPanel.moved = true
                    null -> Unit
                }
            }
            Button.Start -> { RadioPanel.close(); Panels.close() }
            else -> Unit
        }
        true
    }
    if (open == RadioPanel.Kind.Wifi) WifiWatch()
    if (open == RadioPanel.Kind.Bluetooth) BtWatch()
    val shown = rememberLatest(open)
    OverlayPanel(open != null, onClose = { RadioPanel.close() }) {
        Box(Modifier.onPreviewKeyEvent { RadioPanel.noteMove(it); RadioPanel.swallowHeld(it) }) {
            when (shown) {
                RadioPanel.Kind.Wifi -> WifiPopup(ctx)
                RadioPanel.Kind.Bluetooth -> BtPopup(ctx)
                null -> Unit
            }
        }
    }
    WifiMenu(ctx)
    BtMenu(ctx)
}

/** How many rows a page jump moves: one less than show at once, so the row jumped from stays in sight. */
private fun pageRows(state: androidx.compose.foundation.lazy.LazyListState?): Int =
    ((state?.layoutInfo?.visibleItemsInfo?.size ?: 6) - 1).coerceAtLeast(3)

/** How wide the radio's own column is, beside the list. */
private val SideWidth = 250.dp

/**
 * The popup's frame: on the start side the radio (its radar, name and what it is doing, then [side]); on the end
 * side the list; the button hints along the bottom.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RadioFrame(
    glyph: Glyph, color: Color, title: String, line: String, status: String?, statusColor: Color, looking: Boolean, dim: Boolean,
    side: @Composable ColumnScope.() -> Unit,
    hints: @Composable () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    PanelSurface(Modifier.width(780.dp).fillMaxHeight()) {
        Row(Modifier.weight(1f)) {
            Column(Modifier.width(SideWidth).fillMaxHeight().padding(top = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Radar(glyph, color, looking, dim, Modifier.size(78.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(line, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = linesOf(1), overflow = TextOverflow.Ellipsis)
                        // What the radio is doing, or how fresh the list is: a dot in its colour and a short line.
                        if (status != null) Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(statusColor, CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(status, style = MaterialTheme.typography.labelMedium, color = Palette.readable(statusColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                side()
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f).fillMaxHeight(), content = content)
        }
        // A long set of hints in a long language wraps to a second line rather than running off the panel.
        FlowRow(
            Modifier.padding(top = 8.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { hints() }
    }
}

/**
 * The radio's emblem: its glyph on a disc inside rings. While it looks, ripples run out from it and a soft beam
 * sweeps round; idle, the rings stand still and nothing is drawn again. [dim] for a radio that is off.
 */
@Composable
private fun Radar(glyph: Glyph, color: Color, looking: Boolean, dim: Boolean, modifier: Modifier) {
    val alive = looking && !dim && Flair.entering && rememberResumed()
    Box(modifier, contentAlignment = Alignment.Center) {
        val ring = if (dim) Palette.Muted else color
        if (alive) RadarSweep(color) else Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(ring.copy(alpha = 0.1f), r)
            drawCircle(ring.copy(alpha = 0.22f), r * 0.98f, style = Stroke(1.5.dp.toPx()))
            drawCircle(ring.copy(alpha = 0.16f), r * 0.74f, style = Stroke(1.5.dp.toPx()))
        }
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(if (dim) Palette.Muted.copy(alpha = 0.3f) else color),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(24.dp)) { GlyphIcon(glyph, if (dim) Palette.Muted else readableOn(color)) } }
    }
}

/** The moving radar: three ripples and a sweeping beam, drawn from one phase read in the draw step only. */
@Composable
private fun RadarSweep(color: Color) {
    val phase = rememberInfiniteTransition(label = "radar").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing), RepeatMode.Restart), label = "radar-phase",
    )
    Canvas(Modifier.fillMaxSize()) {
        val p = phase.value
        val r = size.minDimension / 2
        drawCircle(color.copy(alpha = 0.1f), r)
        // The beam: a wedge that fades behind its leading edge.
        rotate(p * 720f) {
            drawArc(
                Brush.sweepGradient(0f to Color.Transparent, 0.8f to Color.Transparent, 1f to color.copy(alpha = 0.45f)),
                0f, 360f, true, Offset.Zero, size,
            )
        }
        for (k in 0 until 3) {
            val q = (p * 2f + k / 3f) % 1f
            drawCircle(color.copy(alpha = 0.55f * (1f - q)), r * (0.5f + 0.5f * q), style = Stroke(2.dp.toPx()))
        }
    }
}


private fun wifiHasMenu(key: String) = key == WifiPanel.CURRENT || key == WifiPanel.SORT || key.startsWith("net:")

/** "Scanned 4 s ago", ticking once a second while the popup shows (one line recomposes, nothing else). */
@Composable
private fun scannedLine(heardAt: Long): String? {
    if (heardAt <= 0L) return null
    // Only while Tandem is in front: behind a game the line stands still.
    val owner = LocalLifecycleOwner.current
    val now by produceState(SystemClock.elapsedRealtime(), heardAt, owner) {
        owner.everyWhileShown({ 1_000L }, now = true) { value = SystemClock.elapsedRealtime() }
    }
    val s = ((now - heardAt) / 1000).coerceAtLeast(0).toInt()
    return when {
        s < 3 -> Tx.s(R.string.radios_wifi_scanned_now)
        s < 60 -> Tx.p(R.plurals.radios_wifi_scanned_seconds, s)
        else -> Tx.p(R.plurals.radios_wifi_scanned_minutes, s / 60)
    }
}

@Composable
private fun WifiPopup(ctx: Context) {
    val status = WifiPanel.status
    val on = status?.enabled != false
    val link = status?.link
    val shizuku = WifiPanel.shizuku
    val ready = on && shizuku
    val prefs = WifiPanel.prefs
    val query = WifiPanel.query
    val all = WifiText.networks(WifiPanel.scans, WifiPanel.saved, link?.ssid)
    val sorted = WifiText.arrange(all, prefs, query)
    val byKey = sorted.associateBy { WifiPanel.netKey(it.ssid) }
    // Once the highlight has been moved, the list holds still under it: rows keep their places and update in place,
    // and new ones never land above it (RadioFind.settle). Until then, and after X or a new sort or search, it is
    // simply sorted.
    val shown = remember(WifiPanel.resort, prefs, query) { arrayOf(emptyList<String>()) }
    val order = sorted.map { WifiPanel.netKey(it.ssid) }.let { fresh ->
        if (WifiPanel.moved) RadioFind.settle(shown[0], fresh, WifiPanel.focused?.takeIf { it.startsWith("net:") }) else fresh
    }
    shown[0] = order
    val nets = order.mapNotNull { byKey[it] }
    val searching = query.isNotEmpty()
    val loading = ready && all.isEmpty() && !WifiPanel.listed
    val stale = ready && WifiPanel.fresh == WifiFreshness.Stale
    // The search field and the sort pill, once there is something to search or sort.
    val tools = ready && (all.isNotEmpty() || searching)
    // The list's items in order; the skeleton rows while the first read is on its way take no focus.
    val listKeys = buildList {
        if (status != null && !on) add(WifiPanel.TURN_ON)
        if (ready) {
            if (tools) add(WifiPanel.TOOLS)
            if (stale) add("note:stale")
            addAll(order)
            if (loading) repeat(3) { add("skel:$it") }
            if (nets.isEmpty() && searching) add(WifiPanel.NO_MATCH)
            else if (nets.isEmpty() && WifiPanel.listed) add(WifiPanel.AGAIN)
            add(WifiPanel.HIDDEN)
        }
        if (on && !shizuku && status != null) add(WifiPanel.PANEL)
        add(WifiPanel.SETTINGS)
    }
    // What can hold the highlight, top to bottom: the toolbar is two of them.
    val focusKeys = listKeys.flatMap { if (it == WifiPanel.TOOLS) listOf(WifiPanel.SEARCH, WifiPanel.SORT) else listOf(it) }
        .filter { !it.startsWith("skel:") && !it.startsWith("note:") }
    val route = RadioPanel.WIFI_ROUTE
    // The first network is highlighted first (A joins the best one), the toolbar above it next; the network you're
    // on, beside the list, last.
    val tool = setOf(WifiPanel.SEARCH, WifiPanel.SORT)
    val target = rememberFocusTarget(
        route,
        focusKeys.filter { it !in tool } + focusKeys.filter { it in tool } + listOfNotNull(WifiPanel.CURRENT.takeIf { on && link != null }),
    )
    val state = rememberLazyListState()
    WifiPanel.pageKeys = focusKeys.filter { it != WifiPanel.SORT }
    WifiPanel.pageState = state
    KeepInView(state, listKeys.indexOf(if (target in tool) WifiPanel.TOOLS else target))
    // Until you move it, the highlight stays on the top row while results come in and the order settles.
    val firstNet = order.firstOrNull()
    LaunchedEffect(firstNet) {
        val f = WifiPanel.focused
        if (!WifiPanel.moved && firstNet != null && f != firstNet && f != WifiPanel.CURRENT && f !in tool && WifiPanel.menu == null && TextEntry.request == null) {
            FocusMemory.remember(route, firstNet)
            Nav.focusTick++
        }
    }
    val scanned = scannedLine(WifiPanel.heardAt)
    val line = when {
        status == null -> Tx.s(R.string.radios_wifi_reading)
        !on -> Tx.s(R.string.radios_wifi_off)
        !shizuku -> if (link == null) Tx.s(R.string.radios_wifi_not_connected) else Tx.s(R.string.radios_connected)
        loading || (WifiPanel.looking && all.isEmpty()) -> Tx.s(R.string.radios_wifi_looking)
        else -> Tx.p(R.plurals.radios_wifi_nearby, nets.size)
    }
    val scanning = ready && (WifiPanel.looking || loading)
    val said = when {
        !ready -> null
        scanning -> Tx.s(R.string.radios_wifi_scanning)
        else -> scanned
    }
    RadioFrame(
        Glyph.Wifi, Palette.Sky, Tx.s(R.string.panels_quick_wifi), line, said,
        when { scanning -> Palette.Sky; stale -> Palette.Butter; else -> Palette.Mint },
        looking = scanning, dim = status != null && !on,
        side = {
            when {
                // Off: the list beside says so, with the button.
                status != null && !on -> Unit
                link != null -> CurrentCard(link, Modifier.takesFocus(route, WifiPanel.CURRENT, target == WifiPanel.CURRENT)) { WifiPanel.menu = WifiPanel.CURRENT }
                status != null -> IdleCard()
            }
        },
        hints = {
            // A says what it does on a network; on the one you're on it opens the options, so Y isn't said twice.
            val f = WifiPanel.focused
            when {
                f == WifiPanel.CURRENT -> ButtonHint("A", Tx.s(R.string.radios_options), Palette.Mint)
                f != null && f.startsWith("net:") -> {
                    val failed = WifiPanel.joining?.takeIf { WifiPanel.netKey(it.ssid) == f }?.phase.let { it == WifiJoin.Phase.WrongPassword || it == WifiJoin.Phase.Failed }
                    ButtonHint("A", Tx.s(if (failed) R.string.radios_try_again else R.string.radios_wifi_join), Palette.Mint)
                    ButtonHint("Y", Tx.s(R.string.radios_options), Palette.Butter, glyph = Glyph.Menu)
                }
                f == WifiPanel.SEARCH -> {
                    ButtonHint("A", Tx.s(R.string.radios_search), Palette.Mint)
                    ButtonHint("Y", Tx.s(R.string.radios_sort_filter), Palette.Butter)
                }
                f == WifiPanel.SORT -> ButtonHint("A", Tx.s(R.string.radios_sort_filter), Palette.Mint)
                else -> ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
            }
            if (nets.size > 5) PageHints()
            if (tools && f != WifiPanel.SEARCH) ButtonHint("Select", Tx.s(R.string.radios_search), Palette.Sky)
            if (ready) ButtonHint("X", Tx.s(R.string.radios_look_again), Palette.Sky)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        },
    ) {
        PaddedScrolling {
            LazyColumn(
                Modifier.fillMaxSize().fadingEdges(state),
                state = state,
                contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // A section's title rides with its first row (Your networks, then Nearby), so it comes into view with it.
                val heads = HashMap<String, RadioSection>()
                if (prefs.savedFirst) nets.forEachIndexed { i, n ->
                    val s = WifiText.section(n, prefs)
                    if (i == 0 || WifiText.section(nets[i - 1], prefs) != s) heads[WifiPanel.netKey(n.ssid)] = s
                }
                items(listKeys, key = { it }) { k ->
                    val focus = Modifier.takesFocus(route, k, k == target)
                    when {
                        k == WifiPanel.TURN_ON -> BigNote(
                            Glyph.WifiOff, Palette.Sky, Tx.s(R.string.radios_wifi_off_title), Tx.s(if (shizuku) R.string.radios_wifi_off_text else R.string.radios_wifi_off_text_panel),
                            Tx.s(if (shizuku) R.string.radios_turn_on else R.string.radios_wifi_open_panel), focus, onFocus = { WifiPanel.focused = k },
                        ) { WifiPanel.turnOn(ctx) }
                        k == WifiPanel.TOOLS -> Box(Modifier.animateItem()) {
                            ListTools(
                                route, target, WifiPanel.SEARCH, WifiPanel.SORT, query, Tx.s(R.string.radios_wifi_search_title),
                                sortWord(prefs.sort), prefs.hideWeak, onFocus = { WifiPanel.focused = it },
                                onSearch = { WifiPanel.search() }, onSort = { WifiPanel.menu = WifiPanel.SORT },
                            )
                        }
                        k.startsWith("net:") -> {
                            val net = byKey[k] ?: return@items
                            val head = heads[k]?.let {
                                if (it == RadioSection.Saved) Tx.s(R.string.radios_wifi_saved_title) to Palette.Mint
                                else Tx.s(R.string.radios_wifi_nearby_title) to Palette.Sky
                            }
                            Column(Modifier.animateItem().then(if (head != null) Modifier.showsFromTop() else Modifier)) {
                                if (head != null) SectionTitle(head.first, head.second, Modifier.padding(top = if (k == listKeys.first()) 0.dp else 8.dp))
                                ArriveIn(nets.indexOf(net)) { NetRow(net, focus) { WifiPanel.choose(ctx, net) } }
                            }
                        }
                        k.startsWith("skel:") -> SkeletonRow(k.removePrefix("skel:").toInt())
                        k == "note:stale" -> StaleNote()
                        k == WifiPanel.NO_MATCH -> NoMatch(query, focus, onFocus = { WifiPanel.focused = k }) { WifiPanel.clearSearch() }
                        k == WifiPanel.AGAIN -> BigNote(
                            Glyph.Search, Palette.Sky, Tx.s(R.string.radios_wifi_none_title), Tx.s(R.string.radios_wifi_none_text),
                            Tx.s(R.string.radios_look_again), focus, onFocus = { WifiPanel.focused = k },
                        ) { WifiPanel.rescan++; WifiPanel.resort++ }
                        k == WifiPanel.HIDDEN -> Box(Modifier.animateItem().padding(top = 6.dp)) {
                            val hidden = WifiText.hiddenNearby(WifiPanel.scans)
                            PlainRow(
                                Glyph.EyeOff, Palette.Lavender, Tx.s(R.string.radios_wifi_hidden),
                                if (hidden > 0) Tx.p(R.plurals.radios_wifi_hidden_count, hidden) else Tx.s(R.string.radios_wifi_hidden_text),
                                focus, onFocus = { WifiPanel.focused = k },
                            ) { WifiPanel.joinHidden(ctx) }
                        }
                        k == WifiPanel.PANEL -> BigNote(
                            Glyph.Wifi, Palette.Sky, Tx.s(R.string.radios_wifi_shizuku_title), Tx.s(R.string.radios_wifi_shizuku_text),
                            Tx.s(R.string.radios_wifi_open_panel), focus, onFocus = { WifiPanel.focused = k },
                        ) { RadioPanel.openAndroid(ctx, Settings.Panel.ACTION_WIFI) }
                        k == WifiPanel.SETTINGS -> Box(Modifier.animateItem().onFocusChanged { if (it.hasFocus) WifiPanel.focused = k }) {
                            MenuRow(Tx.s(R.string.radios_wifi_settings), "›", k, route, target, Palette.Lavender, Glyph.Sliders) { // tx-ok: the › that opens a page
                                RadioPanel.openAndroid(ctx, Settings.ACTION_WIFI_SETTINGS)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** L1 and R1 with one word: they jump a page up or down the list. */
@Composable
private fun PageHints() {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        PairHint("L1", "R1", Tx.s(R.string.radios_page), Palette.Lavender)
    }
}

/**
 * The bar over a list: the search field (A or Select opens the keyboard, the list narrowing as you type) and the
 * pill with how it is sorted (A opens Sort & filter; a dot while weak signals are hidden). Left and Right move
 * between them and stop at the ends.
 */
@Composable
private fun ListTools(
    route: String, target: String?, searchKey: String, sortKey: String, query: String, hint: String, sort: String, filtered: Boolean,
    onFocus: (String) -> Unit, onSearch: () -> Unit, onSort: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().focusRow(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchField(
            query, hint, Modifier.weight(1f).takesFocus(route, searchKey, target == searchKey),
            onFocus = { onFocus(searchKey) }, button = "Select", onClick = onSearch,
        )
        val shape = RoundedCornerShape(BrowseBarHeight / 2)
        FocusCard(
            Modifier.widthIn(max = 190.dp).height(BrowseBarHeight).takesFocus(route, sortKey, target == sortKey),
            glow = Palette.Lavender, shape = shape, lifts = false, onFocus = { onFocus(sortKey) }, onClick = onSort,
        ) {
            Row(
                Modifier.fillMaxHeight().background(Palette.Lavender.copy(alpha = 0.16f)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Sort, Palette.Lavender) }
                Spacer(Modifier.width(8.dp))
                Text(sort, style = MaterialTheme.typography.titleSmall, color = Palette.readable(Palette.Lavender), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (filtered) {
                    Spacer(Modifier.width(7.dp))
                    Box(Modifier.size(7.dp).background(Palette.Butter, CircleShape))
                }
            }
        }
    }
}

/** The search found nothing: what was typed, and a button that clears it. */
@Composable
private fun NoMatch(query: String, focus: Modifier, onFocus: () -> Unit, onClear: () -> Unit) {
    BigNote(
        Glyph.Search, Palette.Sky, Tx.s(R.string.radios_no_match_title, query), Tx.s(R.string.radios_no_match_text),
        Tx.s(R.string.radios_search_clear), focus, onFocus = onFocus, onAction = onClear,
    )
}

/**
 * Sort & filter, for both lists: the sort (Signal or Name, stepped with Left and Right or picked from its page),
 * your networks first (Wi-Fi), hiding weak signals, and clearing the search. Remembered for the next time.
 */
private fun listOptions(prefs: RadioListPrefs, wifi: Boolean, query: String, set: (RadioListPrefs) -> Unit, clear: () -> Unit, close: () -> Any?): List<MenuAction> = buildList {
    fun sortTo(s: RadioSort) { if (s != prefs.sort) set(prefs.copy(sort = s)) }
    add(
        MenuAction(
            "sort", Tx.s(R.string.radios_sort_by), Glyph.Sort, Palette.Lavender, value = sortWord(prefs.sort),
            step = { by -> sortTo(RadioSort.entries[(prefs.sort.ordinal + by).mod(RadioSort.entries.size)]) },
            choices = RadioSort.entries.map { s -> MenuChoice(sortWord(s), s == prefs.sort) { sortTo(s) } },
        ) {},
    )
    if (wifi) add(MenuAction("saved", Tx.s(R.string.radios_saved_first), Glyph.Star, Palette.Mint, value = onOff(prefs.savedFirst)) {
        set(prefs.copy(savedFirst = !prefs.savedFirst)); Sounds.toggle(!prefs.savedFirst)
    })
    add(MenuAction("weak", Tx.s(R.string.radios_hide_weak), Glyph.EyeOff, Palette.Butter, value = onOff(prefs.hideWeak)) {
        set(prefs.copy(hideWeak = !prefs.hideWeak)); Sounds.toggle(!prefs.hideWeak)
    })
    if (query.isNotEmpty()) add(MenuAction("clear", Tx.s(R.string.radios_search_clear), Glyph.Close, Palette.Sky) { close(); clear() })
}

/** The Sort & filter menu over a list: its rows from [listOptions]. */
private fun listOptionsSpec(routeKey: String, actions: List<MenuAction>) =
    MenuSpec(routeKey, Tx.s(R.string.radios_sort_filter), null, Palette.Lavender, actions, aspect = 1f) {
        Box(Modifier.fillMaxSize().background(Palette.Lavender.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(56.dp)) { GlyphIcon(Glyph.Sort, Palette.Lavender) }
        }
    }

internal fun sortWord(s: RadioSort): String = Tx.s(when (s) {
    RadioSort.Signal -> R.string.radios_sort_signal
    RadioSort.Name -> R.string.radios_sort_name
})

/**
 * A row arriving: it rises and fades in once, the first ones a beat apart ([order]), so a list filling in reads as
 * networks being found. Short, and only the first time a row shows; nothing with reduced motion.
 */
@Composable
private fun ArriveIn(order: Int, content: @Composable () -> Unit) {
    val anim = Flair.entering
    val p = remember { Animatable(if (anim) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay((order.coerceIn(0, 6) * 40).toLong())
            p.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
    }
    Box(Modifier.graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 14.dp.toPx() }) { content() }
}

/** Android skipped the scan Tandem asked for: the list is old, and says so (with when it was fresh) above itself. */
@Composable
private fun StaleNote() {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Butter.copy(alpha = 0.12f))
            .border(1.dp, Palette.Butter.copy(alpha = 0.3f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp)) { GlyphIcon(Glyph.Clock, Palette.Butter) }
        Spacer(Modifier.width(12.dp))
        Text(
            Tx.s(R.string.radios_wifi_stale), style = MaterialTheme.typography.bodyMedium,
            color = Palette.Text.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A grey placeholder row while the first read is on its way: it breathes, so it never looks frozen. */
@Composable
private fun SkeletonRow(i: Int) {
    val breathe = if (Flair.entering) rememberInfiniteTransition(label = "skeleton").animateFloat(
        0.05f, 0.11f, infiniteRepeatable(tween(700, delayMillis = i * 120, easing = LinearEasing), RepeatMode.Reverse), label = "skeleton-alpha",
    ) else null
    Row(Modifier.fillMaxWidth().height(RowHeight).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.fillMaxSize()) {
            val a = breathe?.value ?: 0.08f
            val ink = Palette.Text.copy(alpha = a)
            val h = size.height
            drawRoundRect(ink, Offset.Zero, size, CornerRadius(18.dp.toPx()))
            drawCircle(ink, 20.dp.toPx(), Offset(10.dp.toPx() + 20.dp.toPx(), h / 2))
            drawRoundRect(ink, Offset(62.dp.toPx(), h * 0.3f), Size(size.width * (0.45f - i * 0.08f), 10.dp.toPx()), CornerRadius(5.dp.toPx()))
            drawRoundRect(ink, Offset(62.dp.toPx(), h * 0.58f), Size(size.width * 0.25f, 8.dp.toPx()), CornerRadius(4.dp.toPx()))
        }
    }
}

/** How tall a network or device row is. */
private val RowHeight = 62.dp

/** The colour that says how strong a signal is: mint strong, sky good, butter fair, peach weak. */
@Composable
internal fun signalColor(bars: Int): Color = when (bars) {
    4 -> Palette.Mint
    3 -> Palette.Sky
    2 -> Palette.Butter
    else -> Palette.Peach
}

/**
 * The network Wi-Fi is on, as a card of its own: its name, how strong (a word and the bars), the band, link speed and
 * address. A opens what can be done with it.
 */
@Composable
private fun CurrentCard(link: WifiLink, focus: Modifier, onClick: () -> Unit) {
    val name = link.ssid ?: Tx.s(R.string.radios_wifi_this_network)
    val bars = WifiText.bars(link.rssi)
    val mint = Palette.Mint
    FocusCard(
        focus.fillMaxWidth(), glow = mint, shape = RoundedCornerShape(22.dp),
        onFocus = { WifiPanel.focused = WifiPanel.CURRENT }, onClick = onClick,
    ) {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(mint.copy(alpha = 0.26f), mint.copy(alpha = 0.08f)))))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinkBadge(Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(Tx.s(R.string.radios_connected), style = MaterialTheme.typography.labelLarge, color = Palette.readable(mint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (link.rssi != null) {
                Spacer(Modifier.height(12.dp))
                // The signal, big: the bars, the word, and the level with its share underneath.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.NightDeep.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SignalMeter(bars, signalColor(bars), Modifier.size(width = 34.dp, height = 26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(signalWord(bars), style = MaterialTheme.typography.titleMedium, color = Palette.readable(signalColor(bars)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(Sides.ltr(Tx.s(R.string.radios_dbm, link.rssi)), Tx.s(R.string.common_percent, WifiText.quality(link.rssi))).joinParts(),
                            style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bandText(WifiBand.of(link.freq))?.let { Chip(it, Palette.Sky) }
                link.speedMbps?.let { Chip(Tx.s(R.string.radios_speed_value, it), Palette.Lavender) }
            }
            link.ip?.let {
                Spacer(Modifier.height(6.dp))
                Text(Sides.ltr(it), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Wi-Fi on, on no network: a quiet card where the network would be. */
@Composable
private fun IdleCard() {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).border(1.5.dp, Palette.Muted.copy(alpha = 0.3f), RoundedCornerShape(22.dp))
            .background(Palette.Text.copy(alpha = 0.03f)).padding(16.dp),
    ) {
        WifiFan(0, Palette.Muted, Modifier.size(30.dp))
        Spacer(Modifier.height(8.dp))
        Text(Tx.s(R.string.radios_wifi_not_connected), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(Tx.s(R.string.radios_wifi_idle_text), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** A network nearby: its signal as bars, its name, chips for its bands and what it asks, and what is happening. */
@Composable
private fun NetRow(net: WifiNet, focus: Modifier, onClick: () -> Unit) {
    val j = WifiPanel.joining?.takeIf { it.ssid == net.ssid }
    val key = WifiPanel.netKey(net.ssid)
    val bars = net.bars
    val failed = j?.phase == WifiJoin.Phase.WrongPassword || j?.phase == WifiJoin.Phase.Failed
    val glow = when { failed -> Palette.Peach; j?.phase == WifiJoin.Phase.Connected -> Palette.Mint; else -> Palette.Sky }
    // A wrong password shakes the row once, the way a login box says no.
    val shake = remember { Animatable(0f) }
    LaunchedEffect(j?.phase) {
        if (failed && Flair.entering) shake.animateTo(0f, keyframes { durationMillis = 420; 8f at 60; -7f at 140; 5f at 220; -3f at 300; 0f at 420 })
    }
    FocusCard(
        focus.fillMaxWidth().height(RowHeight).graphicsLayer { translationX = shake.value * density }, glow = glow, shape = RoundedCornerShape(18.dp), entry = true,
        onFocus = { WifiPanel.focused = key }, onClick = onClick,
    ) {
        Box(
            Modifier.fillMaxSize().background(
                when {
                    failed -> Palette.Peach.copy(alpha = 0.12f)
                    j?.phase == WifiJoin.Phase.Connected -> Palette.Mint.copy(alpha = 0.16f)
                    else -> Palette.Text.copy(alpha = 0.05f)
                },
            ),
        )
        Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(signalColor(bars).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                SignalMeter(bars, signalColor(bars), Modifier.size(width = 22.dp, height = 18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(net.ssid, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                when (j?.phase) {
                    WifiJoin.Phase.WrongPassword -> Text(Tx.s(R.string.radios_wifi_wrong_line), style = MaterialTheme.typography.labelMedium, color = Palette.readable(Palette.Peach), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    WifiJoin.Phase.Failed -> Text(Tx.s(R.string.radios_wifi_failed_line), style = MaterialTheme.typography.labelMedium, color = Palette.readable(Palette.Peach), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (net.saved != null) Chip(Tx.s(R.string.radios_wifi_saved), Palette.Mint, small = true)
                        when (net.security) {
                            WifiSecurity.Open, WifiSecurity.Owe -> Chip(Tx.s(R.string.radios_wifi_open), Palette.Butter, small = true)
                            WifiSecurity.Enterprise -> Chip(Tx.s(R.string.radios_wifi_enterprise), Palette.Lavender, small = true)
                            else -> Unit
                        }
                        for (b in net.bands) bandText(b)?.let { Chip(it, Palette.Muted, small = true, quiet = true) }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            when (j?.phase) {
                WifiJoin.Phase.Connecting -> { Spinner(Palette.Butter); Spacer(Modifier.width(8.dp)); StateChip(Tx.s(R.string.radios_connecting), Palette.Butter) }
                WifiJoin.Phase.Connected -> { LinkBadge(Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); StateChip(Tx.s(R.string.radios_connected), Palette.Mint, filled = true) }
                WifiJoin.Phase.WrongPassword -> StateChip(Tx.s(R.string.radios_wifi_wrong_short), Palette.Peach)
                WifiJoin.Phase.Failed -> StateChip(Tx.s(R.string.radios_wifi_failed_short), Palette.Peach)
                null -> if (net.security.needsPassword) Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Lock, Palette.Muted) }
            }
        }
        // Joining: a light running along the row's foot until Wi-Fi says how it went.
        if (j?.phase == WifiJoin.Phase.Connecting) Progress(Palette.Butter, Modifier.align(Alignment.BottomCenter))
    }
}

/** A plain row in the list: an icon, a name and a line (Hidden network…). */
@Composable
private fun PlainRow(glyph: Glyph, color: Color, title: String, line: String, focus: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    FocusCard(
        focus.fillMaxWidth().height(54.dp), glow = color, shape = RoundedCornerShape(18.dp),
        onFocus = onFocus, onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize().border(1.5.dp, Palette.Text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)))
        Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(glyph, color, size = 36.dp, round = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Rising bars, [level] of [count] lit: a signal at a glance. */
@Composable
internal fun SignalMeter(level: Int, ink: Color, modifier: Modifier = Modifier, count: Int = 4) {
    Canvas(modifier) {
        val gap = size.width * 0.12f
        val bw = (size.width - gap * (count - 1)) / count
        for (i in 0 until count) {
            val h = size.height * (0.3f + 0.7f * (i + 1) / count)
            drawRoundRect(
                if (i < level) ink else ink.copy(alpha = 0.22f), Offset(i * (bw + gap), size.height - h), Size(bw, h), CornerRadius(bw / 2.4f),
            )
        }
    }
}

/** Wi-Fi's fan: a dot and three arcs, the first [level] - 1 arcs lit (a level of 0 is all faint). */
@Composable
fun WifiFan(level: Int, ink: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val w = 2.4f * u
        val c = Offset(12f * u, 19f * u)
        val dim = ink.copy(alpha = 0.25f)
        drawCircle(if (level >= 1) ink else dim, 1.9f * u, c)
        for ((i, r) in listOf(5.2f, 9.8f, 14.4f).withIndex()) {
            val sweep = if (i == 2) 84f else 90f
            drawArc(
                if (level >= i + 2) ink else dim, 270f - sweep / 2, sweep, false,
                Offset(c.x - r * u, c.y - r * u), Size(2 * r * u, 2 * r * u), style = Stroke(w, cap = StrokeCap.Round),
            )
        }
    }
}

/** A small turning arc while something is under way (still with reduced motion). */
@Composable
private fun Spinner(color: Color) {
    val turn = if (!Flair.entering) null else rememberInfiniteTransition(label = "spinner").animateFloat(
        0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing), RepeatMode.Restart), label = "spinner-turn",
    )
    Canvas(Modifier.size(18.dp).graphicsLayer { rotationZ = turn?.value ?: 0f }) {
        val w = 2.4.dp.toPx()
        drawArc(color.copy(alpha = 0.22f), 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
        drawArc(color, -90f, 110f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** A light running along a row's foot while it is busy (a still bar with reduced motion). */
@Composable
private fun Progress(color: Color, modifier: Modifier) {
    val run = if (!Flair.entering) null else rememberInfiniteTransition(label = "progress").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1_200, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "progress-run",
    )
    Canvas(modifier.fillMaxWidth().height(3.dp).padding(horizontal = 18.dp)) {
        drawRoundRect(color.copy(alpha = 0.2f), cornerRadius = CornerRadius(size.height / 2))
        val p = run?.value ?: 0.35f
        val w = size.width * 0.3f
        val x = (size.width + w) * p - w
        drawRoundRect(color, Offset(x.coerceAtLeast(0f), 0f), Size((x + w).coerceAtMost(size.width) - x.coerceAtLeast(0f), size.height), CornerRadius(size.height / 2))
    }
}

@Composable
private fun StateChip(text: String, color: Color, filled: Boolean = false) {
    Box(
        Modifier.background(if (filled) color else color.copy(alpha = 0.18f), MarkShape).padding(horizontal = 10.dp, vertical = 4.dp),
    ) { FitText(text, MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = if (filled) readableOn(color) else Palette.readable(color)) }
}

/** A small tag under a row's name (Saved, Open, 5 GHz). [quiet]: outlined, for plain facts. */
@Composable
private fun Chip(text: String, color: Color, small: Boolean = false, quiet: Boolean = false) {
    val shape = MarkShape
    Box(
        (if (quiet) Modifier.border(1.dp, color.copy(alpha = 0.45f), shape) else Modifier.background(color.copy(alpha = 0.18f), shape))
            .padding(horizontal = if (small) 7.dp else 9.dp, vertical = if (small) 1.dp else 3.dp),
    ) {
        Text(
            text, style = (if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium),
            color = if (quiet) Palette.Muted else Palette.readable(color), maxLines = 1,
        )
    }
}

/** A note in the list (Wi-Fi off, nothing found, no Shizuku, no permission): a big glyph, two lines, one button. */
@Composable
private fun BigNote(
    glyph: Glyph, color: Color, title: String, text: String, action: String, focus: Modifier,
    onFocus: () -> Unit, onAction: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.verticalGradient(listOf(color.copy(alpha = 0.16f), color.copy(alpha = 0.05f))))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(24.dp)).padding(horizontal = if (oneNarrow) 14.dp else 22.dp, vertical = if (oneNarrow) 12.dp else 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // A small screen keeps the room for the words; the page's own head has the same glyph.
        if (!oneNarrow) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(34.dp)) { GlyphIcon(glyph, color) }
            }
            Spacer(Modifier.height(12.dp))
        }
        Text(title, style = if (oneNarrow) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = linesOf(3), overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(16.dp))
        PillButton(action, color, Modifier.fillMaxWidth(if (oneNarrow) 1f else 0.7f).then(focus).onFocusChanged { if (it.isFocused) onFocus() }, fill = true, filled = true, onClick = onAction)
    }
}

/** Y on a network: join it, forget it (held), or Android's page. */
@Composable
private fun WifiMenu(ctx: Context) {
    val open = WifiPanel.menu != null && RadioPanel.open == RadioPanel.Kind.Wifi
    val shownKey = rememberLatest(WifiPanel.menu)
    ActionMenuHost(open, onClose = { WifiPanel.menu = null; Nav.focusTick++ }) spec@{
        val k = shownKey ?: return@spec null
        val close = { WifiPanel.menu = null; Nav.focusTick++ }
        if (k == WifiPanel.SORT) return@spec listOptionsSpec("radio-wifi-menu:$k", listOptions(WifiPanel.prefs, wifi = true, WifiPanel.query, WifiPanel::setPrefs, WifiPanel::clearSearch, close))
        val current = k == WifiPanel.CURRENT
        val link = WifiPanel.status?.link
        val net = WifiPanel.nets().firstOrNull { WifiPanel.netKey(it.ssid) == k }
        val ssid = if (current) link?.ssid else net?.ssid
        val saved = ssid?.let { WifiPanel.savedFor(it) } ?: if (current) link?.netId?.let { WifiSaved(it, ssid.orEmpty(), WifiSecurity.Open) } else null
        val actions = buildList {
            if (net != null) add(MenuAction("join", Tx.s(R.string.radios_wifi_join), Glyph.Wifi, Palette.Mint) { close(); WifiPanel.choose(ctx, net) })
            if (saved != null && ssid != null && WifiPanel.shizuku) add(MenuAction("forget", Tx.s(R.string.radios_forget), Glyph.Trash, Palette.Peach, hold = true) { close(); WifiPanel.forget(ssid) })
            add(MenuAction("settings", Tx.s(R.string.radios_wifi_settings), Glyph.Sliders, Palette.Lavender) { RadioPanel.openAndroid(ctx, Settings.ACTION_WIFI_SETTINGS) })
        }
        val name = ssid ?: Tx.s(R.string.radios_wifi_this_network)
        val sub = when {
            current -> Tx.s(R.string.radios_connected)
            net != null -> listOfNotNull(securityWord(net.security), if (net.saved != null) Tx.s(R.string.radios_wifi_saved) else null).joinParts()
            else -> null
        }
        val bars = if (current) WifiText.bars(link?.rssi) else net?.bars ?: 0
        val color = if (current) Palette.Mint else Palette.Sky
        MenuSpec("radio-wifi-menu:$k", name, sub, color, actions, aspect = 1f) {
            Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                WifiFan(bars.coerceAtLeast(1), color, Modifier.size(64.dp))
            }
        }
    }
}

@Composable
private fun BtPopup(ctx: Context) {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val ok = result.isNotEmpty() && result.values.all { it }
        BtPanel.denied = !ok
        BtPanel.granted = BtRadio.granted(ctx)
        if (BtPanel.granted) RadioLinks.watchBt()
        Nav.focusTick++
    }
    val granted = BtPanel.granted && BtRadio.supported()
    val enabled = BtPanel.enabled
    val prefs = BtPanel.prefs
    val query = BtPanel.query
    val sorted = BtOrder.sections(BtPanel.items, prefs, query)
    // Devices found nearby come and go and their signal changes all the time: once the highlight has been moved onto
    // one, the nearby ones hold still under it as the Wi-Fi list does (RadioFind.settle).
    val shown = remember(BtPanel.resort, prefs, query) { arrayOf(emptyList<String>()) }
    val nearKeys = sorted.nearby.map(BtPanel::key).let { fresh ->
        if (BtPanel.moved) RadioFind.settle(shown[0], fresh, BtPanel.focused?.takeIf { it.startsWith("dev:") }) else fresh
    }
    shown[0] = nearKeys
    val nearByKey = sorted.nearby.associateBy(BtPanel::key)
    val sections = sorted.copy(nearby = nearKeys.mapNotNull { nearByKey[it] })
    val rows = sections.connected + sections.paired + sections.nearby
    val ready = granted && enabled
    val tools = ready && (BtPanel.items.isNotEmpty() || query.isNotEmpty())
    val listKeys = buildList {
        when {
            !granted -> add(BtPanel.ALLOW)
            !enabled -> add(BtPanel.TURN_ON)
            else -> {
                if (tools) add(BtPanel.TOOLS)
                rows.forEach { add(BtPanel.key(it)) }
                if (rows.isEmpty() && query.isNotEmpty()) add(BtPanel.NO_MATCH)
            }
        }
        add(BtPanel.SETTINGS)
    }
    val tool = setOf(BtPanel.SEARCH, BtPanel.SORT)
    val focusKeys = listKeys.flatMap { if (it == BtPanel.TOOLS) listOf(BtPanel.SEARCH, BtPanel.SORT) else listOf(it) }
    val route = RadioPanel.BT_ROUTE
    // The first device is highlighted first, the toolbar above it next.
    val target = rememberFocusTarget(route, focusKeys.filter { it !in tool } + focusKeys.filter { it in tool })
    val state = rememberLazyListState()
    BtPanel.pageKeys = focusKeys.filter { it != BtPanel.SORT }
    BtPanel.pageState = state
    KeepInView(state, listKeys.indexOf(if (target in tool) BtPanel.TOOLS else target))
    val firstRow = rows.firstOrNull()?.let(BtPanel::key)
    LaunchedEffect(firstRow) {
        val f = BtPanel.focused
        if (!BtPanel.moved && firstRow != null && f != firstRow && f !in tool && BtPanel.menu == null && TextEntry.request == null) {
            FocusMemory.remember(route, firstRow)
            Nav.focusTick++
        }
    }
    val line = when {
        !granted -> Tx.s(R.string.radios_bt_needs_permission)
        !enabled -> Tx.s(R.string.radios_bt_off)
        BtPanel.discovering -> Tx.s(R.string.radios_bt_looking)
        sections.connected.isNotEmpty() -> Tx.p(R.plurals.radios_bt_connected_count, sections.connected.size)
        else -> Tx.s(R.string.radios_bt_none_connected)
    }
    RadioFrame(
        Glyph.Bluetooth, Palette.Lavender, Tx.s(R.string.panels_quick_bluetooth), line, null, Palette.Muted,
        looking = ready && BtPanel.discovering, dim = !ready,
        side = {
            when {
                // No permission, or off: the list beside says so, with the button.
                !granted || !enabled -> Unit
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tally(sections.connected.size, Tx.s(R.string.radios_connected), Palette.Mint, Modifier.weight(1f))
                        Tally(sections.paired.size, Tx.s(R.string.radios_bt_paired_chip), Palette.Lavender, Modifier.weight(1f))
                        Tally(sections.nearby.size, Tx.s(R.string.radios_bt_nearby_state), Palette.Sky, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        Tx.s(if (BtPanel.discovering) R.string.radios_bt_nearby_looking else R.string.radios_bt_nearby_none),
                        Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted,
                        maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        hints = {
            val f = BtPanel.focused?.removePrefix("dev:")?.let { BtPanel.item(it) }
            val a = when {
                f == null -> null
                f.connected -> R.string.radios_bt_disconnect
                f.bonded -> R.string.radios_bt_connect
                else -> R.string.radios_bt_pair
            }
            if (a != null) ButtonHint("A", Tx.s(a), Palette.Mint)
            if (f != null) ButtonHint("Y", Tx.s(R.string.radios_options), Palette.Butter, glyph = Glyph.Menu)
            when (BtPanel.focused) {
                BtPanel.SEARCH -> {
                    ButtonHint("A", Tx.s(R.string.radios_search), Palette.Mint)
                    ButtonHint("Y", Tx.s(R.string.radios_sort_filter), Palette.Butter)
                }
                BtPanel.SORT -> ButtonHint("A", Tx.s(R.string.radios_sort_filter), Palette.Mint)
                else -> if (f == null) ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
            }
            if (rows.size > 5) PageHints()
            if (tools && BtPanel.focused != BtPanel.SEARCH) ButtonHint("Select", Tx.s(R.string.radios_search), Palette.Lavender)
            if (ready) ButtonHint("X", Tx.s(R.string.radios_look_again), Palette.Lavender)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        },
    ) {
        PaddedScrolling {
            LazyColumn(
                Modifier.fillMaxSize().fadingEdges(state),
                state = state,
                contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Each section's title rides with its first row, so it comes into view with it.
                val heads = mapOf(
                    sections.connected.firstOrNull()?.let(BtPanel::key) to (R.string.radios_bt_connected_title to Palette.Mint),
                    sections.paired.firstOrNull()?.let(BtPanel::key) to (R.string.radios_bt_paired_title to Palette.Lavender),
                    sections.nearby.firstOrNull()?.let(BtPanel::key) to (R.string.radios_bt_nearby_title to Palette.Sky),
                )
                items(listKeys, key = { it }) { k ->
                    val focus = Modifier.takesFocus(route, k, k == target)
                    when {
                        k == BtPanel.ALLOW -> BigNote(
                            Glyph.Bluetooth, Palette.Lavender, Tx.s(R.string.radios_bt_primer_title),
                            Tx.s(if (BtPanel.denied) R.string.radios_bt_primer_denied else R.string.radios_bt_primer_text),
                            Tx.s(if (BtPanel.denied) R.string.radios_bt_primer_settings else R.string.radios_bt_primer_allow), focus,
                            onFocus = { BtPanel.focused = k },
                        ) {
                            if (!BtRadio.supported()) RadioPanel.openAndroid(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
                            else if (BtPanel.denied) {
                                RadioPanel.close(); Panels.close()
                                runCatching {
                                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            } else runCatching { ask.launch(BtRadio.permissions) }
                        }
                        k == BtPanel.TURN_ON -> BigNote(
                            Glyph.Bluetooth, Palette.Lavender, Tx.s(R.string.radios_bt_off_title), Tx.s(R.string.radios_bt_off_text),
                            Tx.s(R.string.radios_turn_on), focus, onFocus = { BtPanel.focused = k },
                        ) { BtPanel.turnOn(ctx) }
                        k == BtPanel.TOOLS -> Box(Modifier.animateItem()) {
                            ListTools(
                                route, target, BtPanel.SEARCH, BtPanel.SORT, query, Tx.s(R.string.radios_bt_search_title),
                                sortWord(prefs.sort), prefs.hideWeak, onFocus = { BtPanel.focused = it },
                                onSearch = { BtPanel.search() }, onSort = { BtPanel.menu = BtPanel.SORT },
                            )
                        }
                        k == BtPanel.NO_MATCH -> NoMatch(query, focus, onFocus = { BtPanel.focused = k }) { BtPanel.clearSearch() }
                        k.startsWith("dev:") -> {
                            val item = BtPanel.item(k.removePrefix("dev:")) ?: return@items
                            val head = heads[k]
                            Column(Modifier.animateItem().then(if (head != null) Modifier.showsFromTop() else Modifier)) {
                                if (head != null) SectionTitle(Tx.s(head.first), head.second, Modifier.padding(top = if (k == listKeys.first()) 0.dp else 8.dp))
                                ArriveIn(if (item.bonded) 0 else sections.nearby.indexOf(item)) { DeviceRow(item, focus) { BtPanel.choose(ctx, item) } }
                            }
                        }
                        k == BtPanel.SETTINGS -> Column(Modifier.animateItem()) {
                            if (ready && sections.nearby.isEmpty() && query.isEmpty()) NearbyEmpty()
                            Box(Modifier.onFocusChanged { if (it.hasFocus) BtPanel.focused = k }) {
                                MenuRow(Tx.s(R.string.radios_bt_settings), "›", k, route, target, Palette.Lavender, Glyph.Sliders) { // tx-ok: the › that opens a page
                                    RadioPanel.openAndroid(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A count in the side column: how many are connected, paired, nearby. */
@Composable
private fun Tally(n: Int, label: String, color: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = if (n > 0) 0.16f else 0.06f)).padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$n", style = MaterialTheme.typography.displaySmall, color = if (n > 0) Palette.readable(color) else Palette.Muted, maxLines = 1)
        FitText(label, MaterialTheme.typography.labelMedium, color = Palette.Muted)
    }
}

/** "Available nearby" with nothing in it yet: what to do to make a device show up. */
@Composable
private fun NearbyEmpty() {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp)) {
        SectionTitle(Tx.s(R.string.radios_bt_nearby_title), Palette.Sky)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.5.dp, Palette.Sky.copy(alpha = 0.25f), RoundedCornerShape(18.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (BtPanel.discovering) Spinner(Palette.Sky) else Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Search, Palette.Sky) }
            Spacer(Modifier.width(12.dp))
            Text(
                Tx.s(if (BtPanel.discovering) R.string.radios_bt_nearby_looking else R.string.radios_bt_nearby_none),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One device: what it is, its name, its battery or signal, its state and what A would do. */
@Composable
private fun DeviceRow(item: BtItem, focus: Modifier, onClick: () -> Unit) {
    val busy = BtPanel.busy[item.address]
    val color = when { item.connected -> Palette.Mint; item.bonded -> Palette.Lavender; else -> Palette.Sky }
    FocusCard(
        focus.fillMaxWidth().height(RowHeight), glow = color, shape = RoundedCornerShape(18.dp), entry = true,
        onFocus = { BtPanel.focused = BtPanel.key(item) }, onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize().background(if (item.connected) Palette.Mint.copy(alpha = 0.14f) else Palette.Text.copy(alpha = 0.05f)))
        Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(if (item.connected) color else color.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(24.dp)) { GlyphIcon(kindGlyph(item.kind), if (item.connected) readableOn(color) else color) } }
                if (item.connected) LinkBadge(Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(17.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall.forNames().copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (busy) {
                            BtPanel.Busy.Pairing -> Tx.s(R.string.radios_bt_pairing_line)
                            else -> kindWord(item.kind)
                        },
                        style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    item.battery?.let { level ->
                        Spacer(Modifier.width(10.dp))
                        val ink = if (level <= 20) Palette.Peach else Palette.Mint
                        Box(Modifier.size(16.dp)) { BatteryIcon(level, ink) }
                        Spacer(Modifier.width(3.dp))
                        Text(Tx.s(R.string.common_percent, level), style = MaterialTheme.typography.labelMedium, color = Palette.readable(ink), maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            when (busy) {
                BtPanel.Busy.Connecting -> { Spinner(Palette.Butter); Spacer(Modifier.width(8.dp)); StateChip(Tx.s(R.string.radios_connecting), Palette.Butter) }
                BtPanel.Busy.Disconnecting -> { Spinner(Palette.Butter); Spacer(Modifier.width(8.dp)); StateChip(Tx.s(R.string.radios_bt_disconnecting), Palette.Butter) }
                BtPanel.Busy.Pairing -> { Spinner(Palette.Butter); Spacer(Modifier.width(8.dp)); StateChip(Tx.s(R.string.radios_bt_pairing), Palette.Butter) }
                // Paired ones say nothing more: their section's title already does.
                null -> when {
                    item.connected -> StateChip(Tx.s(R.string.radios_connected), Palette.Mint, filled = true)
                    item.bonded -> Unit
                    else -> item.rssi?.let { val b = btBars(it); SignalMeter(b, signalColor(b), Modifier.size(width = 22.dp, height = 18.dp)) }
                }
            }
        }
        if (busy != null) Progress(Palette.Butter, Modifier.align(Alignment.BottomCenter))
    }
}

/** Y on a device. */
@Composable
private fun BtMenu(ctx: Context) {
    val open = BtPanel.menu != null && RadioPanel.open == RadioPanel.Kind.Bluetooth
    val shownKey = rememberLatest(BtPanel.menu)
    ActionMenuHost(open, onClose = { BtPanel.menu = null; Nav.focusTick++ }) spec@{
        val k = shownKey ?: return@spec null
        val close = { BtPanel.menu = null; Nav.focusTick++ }
        if (k == BtPanel.SORT) return@spec listOptionsSpec("radio-bt-menu:$k", listOptions(BtPanel.prefs, wifi = false, BtPanel.query, BtPanel::setPrefs, BtPanel::clearSearch, close))
        val item = BtPanel.item(k.removePrefix("dev:")) ?: return@spec null
        val color = when { item.connected -> Palette.Mint; item.bonded -> Palette.Lavender; else -> Palette.Sky }
        val actions = buildList {
            val (label, glyph) = when {
                item.connected -> R.string.radios_bt_disconnect to Glyph.Unlink
                item.bonded -> R.string.radios_bt_connect to Glyph.Link
                else -> R.string.radios_bt_pair to Glyph.Plus
            }
            add(MenuAction("main", Tx.s(label), glyph, color) { close(); BtPanel.choose(ctx, item) })
            if (item.bonded) add(MenuAction("forget", Tx.s(R.string.radios_forget), Glyph.Trash, Palette.Peach, hold = true) { close(); BtPanel.forget(ctx, item) })
            add(MenuAction("settings", Tx.s(R.string.radios_bt_settings), Glyph.Sliders, Palette.Lavender) { RadioPanel.openAndroid(ctx, Settings.ACTION_BLUETOOTH_SETTINGS) })
        }
        MenuSpec("radio-bt-menu:$k", item.name, btState(item), color, actions, aspect = 1f) {
            Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(64.dp)) { GlyphIcon(kindGlyph(item.kind), color) }
            }
        }
    }
}

// --- Words and icons -----------------------------------------------------------------------------------------------

internal fun signalWord(bars: Int): String = Tx.s(when (bars) {
    4 -> R.string.radios_signal_excellent
    3 -> R.string.radios_signal_good
    2 -> R.string.radios_signal_fair
    else -> R.string.radios_signal_weak
})

internal fun bandText(b: WifiBand?): String? = when (b) {
    WifiBand.Ghz24 -> Tx.s(R.string.radios_band_24)
    WifiBand.Ghz5 -> Tx.s(R.string.radios_band_5)
    WifiBand.Ghz6 -> Tx.s(R.string.radios_band_6)
    else -> null
}

/** The row's short word: open, secured, or the kind that Tandem can't join itself. */
internal fun securityWord(s: WifiSecurity): String = Tx.s(when (s) {
    WifiSecurity.Open -> R.string.radios_wifi_open
    WifiSecurity.Owe -> R.string.radios_wifi_open
    WifiSecurity.Wpa2, WifiSecurity.Wpa3, WifiSecurity.Wep -> R.string.radios_wifi_secured
    WifiSecurity.Enterprise -> R.string.radios_wifi_enterprise
})

/** The security by name, for the details on the bottom screen. */
internal fun securityName(s: WifiSecurity): String = when (s) {
    WifiSecurity.Open -> Tx.s(R.string.radios_wifi_sec_open)
    WifiSecurity.Owe -> Tx.s(R.string.radios_wifi_sec_owe)
    WifiSecurity.Wep -> "WEP" // tx-ok: a standard's name
    WifiSecurity.Wpa2 -> "WPA2" // tx-ok: a standard's name
    WifiSecurity.Wpa3 -> "WPA3" // tx-ok: a standard's name
    WifiSecurity.Enterprise -> Tx.s(R.string.radios_wifi_sec_enterprise)
}

internal fun kindGlyph(k: BtKind): Glyph = when (k) {
    BtKind.Controller -> Glyph.Gamepad
    BtKind.Headphones -> Glyph.Headphones
    BtKind.Speaker -> Glyph.Speaker
    BtKind.Keyboard -> Glyph.Keyboard
    BtKind.Mouse -> Glyph.Mouse
    BtKind.Phone -> Glyph.Phone
    BtKind.Computer, BtKind.Tv -> Glyph.Monitor
    BtKind.Watch -> Glyph.Watch
    BtKind.Other -> Glyph.Bluetooth
}

internal fun kindWord(k: BtKind): String = Tx.s(when (k) {
    BtKind.Controller -> R.string.radios_kind_controller
    BtKind.Headphones -> R.string.radios_kind_headphones
    BtKind.Speaker -> R.string.radios_kind_speaker
    BtKind.Keyboard -> R.string.radios_kind_keyboard
    BtKind.Mouse -> R.string.radios_kind_mouse
    BtKind.Phone -> R.string.radios_kind_phone
    BtKind.Computer -> R.string.radios_kind_computer
    BtKind.Tv -> R.string.radios_kind_tv
    BtKind.Watch -> R.string.radios_kind_watch
    BtKind.Other -> R.string.radios_kind_other
})

internal fun btState(item: BtItem): String = Tx.s(when {
    item.connected -> R.string.radios_connected
    item.bonded -> R.string.radios_bt_paired_chip
    else -> R.string.radios_bt_nearby_state
})

/** A device found nearby: its signal as bars. */
internal fun btBars(rssi: Int): Int = BtOrder.bars(rssi)

// --- The bottom screen ---------------------------------------------------------------------------------------------

/** The highlighted network or device, large, with what Android says about it. */
@Composable
fun RadioBottomView() {
    Box(Modifier.fillMaxSize().clearOfNowPlaying().clearOfScrapeCard().aboveTheButtons(own = 22.dp).padding(22.dp), contentAlignment = Alignment.Center) {
        when (RadioPanel.open) {
            RadioPanel.Kind.Wifi -> WifiBottom()
            RadioPanel.Kind.Bluetooth -> BtBottom()
            null -> Unit
        }
    }
}

/** One fact on the bottom screen: a glyph, its name and its value. */
private class BottomFact(val glyph: Glyph, val label: String, val value: String)

/**
 * The bottom screen's picture of one network or device: its emblem in rings (a check when connected), the name and
 * its state, the signal as a big meter with a word and a share, then the facts two to a row.
 */
@Composable
private fun BottomHero(
    color: Color, title: String, state: String?, linked: Boolean, icon: @Composable () -> Unit,
    signal: Int?, bars: Int, facts: List<BottomFact>,
) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    // With little height the picture gives way first; what is still too tall is drawn smaller as a whole.
    val part = if (signal != null && maxHeight < 430.dp) 0.72f else 1f
    Column(Modifier.fillMaxWidth().wholeInItsRoom(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(150.dp * part), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                drawCircle(color.copy(alpha = 0.07f), r)
                drawCircle(color.copy(alpha = 0.16f), r, style = Stroke(1.5.dp.toPx()))
                drawCircle(color.copy(alpha = 0.12f), r * 0.8f)
            }
            Box(Modifier.size(92.dp * part).clip(CircleShape).background(color.copy(alpha = 0.24f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(54.dp * part)) { icon() }
            }
            if (linked) LinkBadge(Modifier.align(Alignment.BottomEnd).offset(x = (-14).dp * part, y = (-14).dp * part).size(34.dp * part))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (state != null) {
            Spacer(Modifier.height(6.dp))
            StateChip(state, color, filled = linked)
        }
        Spacer(Modifier.height(16.dp))
        if (signal != null) {
            val ink = signalColor(bars)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.Card).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SignalMeter(bars, ink, Modifier.size(width = 46.dp, height = 34.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(Tx.s(R.string.radios_fact_signal), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
                    Text(signalWord(bars), style = MaterialTheme.typography.titleLarge, color = Palette.readable(ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Tx.s(R.string.common_percent, WifiText.quality(signal)), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(Sides.ltr(Tx.s(R.string.radios_dbm, signal)), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        for (row in facts.chunked(2)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (f in row) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Palette.Card).padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(20.dp)) { GlyphIcon(f.glyph, color) }
                        Spacer(Modifier.width(10.dp))
                        Fact(f.label, f.value, Palette.Text)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    }
}

@Composable
private fun WifiBottom() {
    val k = WifiPanel.focused
    val link = WifiPanel.status?.link
    val net = WifiPanel.nets().firstOrNull { WifiPanel.netKey(it.ssid) == k }
    when {
        k == WifiPanel.CURRENT && link != null -> {
            val saved = link.ssid?.let { WifiPanel.savedFor(it) }
            BottomHero(
                Palette.Mint, link.ssid ?: Tx.s(R.string.radios_wifi_this_network), Tx.s(R.string.radios_connected), linked = true,
                { WifiFan(WifiText.bars(link.rssi).coerceAtLeast(1), Palette.Mint, Modifier.fillMaxSize()) },
                link.rssi, WifiText.bars(link.rssi),
                listOfNotNull(
                    bandText(WifiBand.of(link.freq))?.let { b -> BottomFact(Glyph.Hz, Tx.s(R.string.radios_fact_band), WifiText.channel(link.freq)?.let { Tx.s(R.string.radios_band_channel, b, it) } ?: b) },
                    link.speedMbps?.let { BottomFact(Glyph.Gauge, Tx.s(R.string.radios_fact_speed), Tx.s(R.string.radios_speed_value, it)) },
                    link.ip?.let { BottomFact(Glyph.Globe, Tx.s(R.string.radios_fact_ip), Sides.ltr(it)) },
                    saved?.let { BottomFact(Glyph.Lock, Tx.s(R.string.radios_fact_security), securityName(it.security)) },
                ),
            )
        }
        net != null -> BottomHero(
            Palette.Sky, net.ssid,
            WifiPanel.joining?.takeIf { it.ssid == net.ssid }?.let { joinWord(it.phase) } ?: if (net.saved != null) Tx.s(R.string.radios_wifi_saved) else null,
            linked = false,
            { WifiFan(net.bars, Palette.Sky, Modifier.fillMaxSize()) },
            net.rssi, net.bars,
            listOfNotNull(
                BottomFact(Glyph.Hz, Tx.s(R.string.radios_fact_band), net.bands.mapNotNull { bandText(it) }.joinParts(" + ").ifEmpty { "–" }), // tx-ok: a joiner
                WifiText.channel(net.freq)?.let { BottomFact(Glyph.Dots9, Tx.s(R.string.radios_fact_channel), "$it") },
                BottomFact(if (net.security.needsPassword || net.security == WifiSecurity.Enterprise) Glyph.Lock else Glyph.Shield, Tx.s(R.string.radios_fact_security), securityName(net.security)),
                BottomFact(Glyph.Layers, Tx.s(R.string.radios_fact_access_points), "${net.aps}"),
            ),
        )
        else -> PipNote(Tx.s(R.string.radios_wifi_bottom_title), Tx.s(if (WifiPanel.shizuku) R.string.radios_wifi_bottom_text else R.string.radios_wifi_shizuku_text), mood = 1)
    }
}

private fun joinWord(p: WifiJoin.Phase): String = Tx.s(when (p) {
    WifiJoin.Phase.Connecting -> R.string.radios_connecting
    WifiJoin.Phase.Connected -> R.string.radios_connected
    WifiJoin.Phase.WrongPassword -> R.string.radios_wifi_wrong_short
    WifiJoin.Phase.Failed -> R.string.radios_wifi_failed_short
})

@Composable
private fun BtBottom() {
    val item = BtPanel.focused?.takeIf { it.startsWith("dev:") }?.let { BtPanel.item(it.removePrefix("dev:")) }
    if (item == null) {
        PipNote(Tx.s(R.string.radios_bt_bottom_title), Tx.s(R.string.radios_bt_bottom_text), mood = 1)
        return
    }
    val color = when { item.connected -> Palette.Mint; item.bonded -> Palette.Lavender; else -> Palette.Sky }
    BottomHero(
        color, item.name, btState(item), linked = item.connected, { GlyphIcon(kindGlyph(item.kind), color) },
        item.rssi, item.rssi?.let(::btBars) ?: 0,
        listOfNotNull(
            BottomFact(kindGlyph(item.kind), Tx.s(R.string.radios_fact_kind), kindWord(item.kind)),
            item.battery?.let { BottomFact(Glyph.Battery, Tx.s(R.string.radios_fact_battery), Tx.s(R.string.common_percent, it)) },
            BottomFact(Glyph.Tag, Tx.s(R.string.radios_fact_address), Sides.ltr(item.address)),
        ),
    )
}

