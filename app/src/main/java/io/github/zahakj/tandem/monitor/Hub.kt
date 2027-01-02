package io.github.zahakj.tandem.monitor

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.PerformancePlan
import io.github.zahakj.tandem.R
import kotlin.math.roundToInt
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.SystemControls
import java.util.concurrent.Executors

/*
 * Tandem's panel on the bottom screen: what the middle button opens. ui/MonitorHub.kt draws it; this holds what it
 * shows and moves the highlight (HubNav.kt).
 *
 * Home is the monitor: the game (or the handheld), its frame rate and numbers, and a row of chips for the refresh rate, the
 * performance mode and the fan. Everything else AYN's own panel has is one step away: Controls (the switches, both
 * screens' brightness and volume), and the bar under it: in the companion, Companion (back to it), the screens and
 * Controls; on its own, Controls and the screens. No ✕ and no Close game: B and the middle button leave, and closing
 * the game is the companion's (its header). The parity, item by item, is in docs/guide/monitor.md.
 *
 * Switches change on [worker], one at a time, and the panel reads the device again after each. Nothing runs while the
 * panel is shut, and nothing polls while it is open (the numbers come from the monitor's own sampler).
 */

/** Home is the monitor (the game, its frame rate, the numbers); the others are one step from it. */
enum class HubSection { Home, Controls;

    /** Where B goes from here. */
    val parent: HubSection? get() = if (this == Home) null else Home
}

/** The handheld's switches: refresh on Home's chips, the ones flipped most as Controls' round toggles ([quick]), the rest as rows there. */
enum class HubSetting { Refresh, Focus, Style, Bypass, Vibrate, Led, Landscape, Wifi, Bluetooth }

/** Home's round toggles: the switches people flip, and Clean memory. */
enum class HubQuick { Wifi, Bluetooth, Vibrate, Bypass, Led, Clean }

/** Something the highlight can be on. */
sealed interface HubItem {
    data object Perf : HubItem
    data object Fan : HubItem
    data object Brightness : HubItem
    data object Volume : HubItem
    /** The bottom screen's own brightness, and the bottom speaker's level (AYN's Mode page). */
    data object BottomBrightness : HubItem
    data object BottomVolume : HubItem
    data class Open(val section: HubSection) : HubItem
    data class Setting(val setting: HubSetting) : HubItem
    /** 0 both screens, 1 top only, 2 bottom only. */
    data class Screens(val mode: Int) : HubItem
    data object Clean : HubItem
    data class Quick(val quick: HubQuick) : HubItem
    /** The bar's buttons: back to the companion (in it), and the screens (one press steps both, bottom only, top only). */
    data object ToCompanion : HubItem
    data object CycleScreens : HubItem
}

/** What the panel asks of the window that holds it (MonitorService). */
interface HubHost {
    fun close()
    /** Gives the controller back to the game and keeps the panel up, watching. */
    fun watch()

    /** The panel is the companion's Monitor view (Tandem's process), not Tandem Monitor's own window. */
    val inCompanion: Boolean get() = false

    /** Back to the companion (its Companion button); only asked [inCompanion]. */
    fun companion() = close()
}

class Hub(ctx: Context, private val host: HubHost) {
    private val app = ctx.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "tandem-panel") }

    var section by mutableStateOf(HubSection.Home)
        private set
    var spot by mutableStateOf(Spot(0, 0))
        private set
    var device by mutableStateOf(DeviceState())
        private set
    /** The game in front (its package and name); null out of a game. */
    var game by mutableStateOf<Pair<String, String>?>(null)
    /** A short line: what a switch just did. Cleared by the panel after a few seconds. */
    var note by mutableStateOf<String?>(null)
    /** Which of Home's rows of buttons the page drawn has ("chips", "bar"): the highlight skips a row that isn't there. */
    var shows by mutableStateOf(setOf("chips", "bar"))
    /** The panel has the controller (opened by the middle button): the highlight shows. */
    var controller by mutableStateOf(false)

    // ---- what each section holds ----

    fun sections(d: DeviceState = device): List<HubSection> =
        listOf(HubSection.Controls)

    /** The bar under the monitor. */
    fun bar(d: DeviceState = device): List<HubItem> =
        if (host.inCompanion) listOfNotNull(HubItem.ToCompanion, HubItem.CycleScreens.takeIf { d.screens != null }, HubItem.Open(HubSection.Controls))
        else listOfNotNull(HubItem.Open(HubSection.Controls), HubItem.CycleScreens.takeIf { d.screens != null })

    /** Controls' rows: the switches that aren't round toggles. */
    fun settings(d: DeviceState = device): List<HubSetting> =
        if (d.ayn) listOfNotNull(
            // Which screen has the buttons: nothing to choose with one.
            HubSetting.Focus.takeIf { io.github.zahakj.tandem.ui.ScreenRoles.hasBottom }, HubSetting.Style, HubSetting.Landscape,
        ) else emptyList()

    /** Home's chips: the refresh rate (AYN's "60 FPS mode"), the performance mode and the fan. */
    fun chips(d: DeviceState = device): List<HubItem> = buildList {
        if (d.rates.size > 1) add(HubItem.Setting(HubSetting.Refresh))
        if (d.ayn) { add(HubItem.Perf); add(HubItem.Fan) }
    }

    fun quick(d: DeviceState = device): List<HubQuick> = buildList {
        add(HubQuick.Wifi); add(HubQuick.Bluetooth); add(HubQuick.Vibrate)
        if (d.ayn) { add(HubQuick.Bypass); if (d.led != null) add(HubQuick.Led) }
        add(HubQuick.Clean)
    }

    /** The switch behind a round toggle (null: Clean memory, an action). */
    fun settingOf(q: HubQuick): HubSetting? = when (q) {
        HubQuick.Wifi -> HubSetting.Wifi
        HubQuick.Bluetooth -> HubSetting.Bluetooth
        HubQuick.Vibrate -> HubSetting.Vibrate
        HubQuick.Bypass -> HubSetting.Bypass
        HubQuick.Led -> HubSetting.Led
        HubQuick.Clean -> null
    }

    /** The rows of things to highlight, top to bottom. */
    fun rows(): List<List<HubItem>> = when (section) {
        HubSection.Home -> listOfNotNull(chips().takeIf { it.isNotEmpty() && "chips" in shows }, bar().takeIf { "bar" in shows })
        HubSection.Controls -> buildList {
            add(quick().map { HubItem.Quick(it) })
            // The levels are drawn two to a line (top and bottom screen); the highlight goes through them in reading order.
            add(listOf(HubItem.Brightness)); if (Brightness.Of.Bottom in brights()) add(listOf(HubItem.BottomBrightness))
            add(listOf(HubItem.Volume)); if (device.bottomVolume != null) add(listOf(HubItem.BottomVolume))
            settings().forEach { add(listOf(HubItem.Setting(it))) }
        }
    }

    /** The brightness levels shown: each screen's, or one for both. */
    fun brights(d: DeviceState = device): List<Brightness.Of> = Brightness.of(d.brightTogether, d.bottomBrightness.takeIf { !d.lowerStuck })

    /** Why the bottom screen has no slider of its own where it would be; null where it has one, and before that is known. */
    fun lowerSays(d: DeviceState = device): String? = when {
        !looked || !d.lowerThere || d.bottomBrightness != null && !d.lowerStuck -> null
        !d.canWrite -> Tx.s(R.string.home_play_needs_shizuku)
        else -> Tx.s(R.string.monitor_bright_lower_fixed)
    }

    /** The device was read since the panel opened. From then on a slider that is there stays there. */
    private var looked by mutableStateOf(false)

    private fun grid() = Grid(rows().map { it.size })

    fun at(s: Spot = spot): HubItem? = rows().getOrNull(s.row)?.getOrNull(s.col)

    fun isAt(i: HubItem): Boolean = controller && at() == i

    // ---- opening and moving ----

    /** The panel opens: [withController] from the middle button, else by touch (Details, watching). */
    fun opened(withController: Boolean) {
        controller = withController
        note = null
        section = HubSection.Home
        spot = Spot(0, 0)
        looked = false
        device = device.copy(lowerThere = Brightness.lowerThere(app), lowerStuck = Brightness.stuck, bottomBrightness = device.bottomBrightness ?: Brightness.lower?.roundToInt())
        refresh()
    }

    fun refresh() = worker.execute {
        val levels = Brightness.mark()
        val d = runCatching { DeviceLink.read(app) }.onFailure { Log.w(MonitorPrefs.TAG, "Panel couldn't read the switches", it) }.getOrNull() ?: return@execute
        main.post {
            // A level pressed meanwhile stays as pressed: what was read is from before it.
            val now = if (Brightness.fresh(levels)) d else d.copy(brightness = device.brightness, bottomBrightness = d.bottomBrightness?.let { device.bottomBrightness ?: it })
            // No slider goes while the panel is open, not even one that turned out to do nothing: that is said then, and the
            // next time the panel opens the words stand in its place.
            device = if (!looked) now else now.copy(bottomBrightness = now.bottomBrightness ?: device.bottomBrightness, lowerStuck = device.lowerStuck, lowerThere = device.lowerThere || now.lowerThere)
            looked = true
            spot = grid().clamp(spot)
        }
    }

    /** The lower screen refused: that is said, and what it really has is read again. */
    private val levelSet: (Boolean) -> Unit = { took -> if (!took) { refresh(); main.post { note = Tx.s(R.string.monitor_bright_lower_fixed_note) } } }

    /** A volume moved somewhere else (the volume keys, AYN's panel): the two sliders follow, nothing else is read. */
    fun levels() = worker.execute {
        val top = runCatching { SystemControls.volume(app) }.getOrNull() ?: return@execute
        val bottom = runCatching { android.provider.Settings.System.getInt(app.contentResolver, AynKeys.BOTTOM_VOLUME) }.getOrNull()
        main.post {
            val d = device
            device = d.copy(volume = top, bottomVolume = d.bottomVolume?.let { bottom ?: it })
        }
    }

    fun open(s: HubSection) {
        val from = section
        section = s
        spot = if (from.parent == s) {
            // Back: on the button that opened the section.
            val rows = rows()
            Spot(rows.lastIndex, rows.last().indexOf(HubItem.Open(from)).coerceAtLeast(0))
        } else Spot(0, 0)
    }

    /** A button or D-pad press while the panel has the controller. True when the panel used it. */
    fun onPad(p: Pad): Boolean {
        val rtl = Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        when (p) {
            Pad.Up, Pad.Down -> spot = grid().move(spot, p, rtl)
            Pad.Left, Pad.Right -> {
                val forward = (p == Pad.Right) != rtl
                val i = at()
                if (i != null && steps(i)) step(i, if (forward) 1 else -1) else spot = grid().move(spot, p, rtl)
            }
            Pad.A -> at()?.let(::press)
            Pad.B -> section.parent?.let(::open) ?: host.close()
            Pad.X -> Unit
            Pad.Y -> host.watch()
            Pad.L1, Pad.R1 -> {
                val all = listOf(HubSection.Home) + sections()
                val k = all.indexOf(section).coerceAtLeast(0)
                open(all[(k + (if (p == Pad.R1) 1 else -1) + all.size) % all.size])
            }
            Pad.Start -> host.close()
        }
        return true
    }

    /** A tap: the same as highlighting it and pressing A. */
    fun tap(i: HubItem) {
        locate(i)?.let { spot = it }
        press(i)
    }

    /** A tap on one choice of a segmented row (or a slider's end): highlight the row and set it. */
    fun tapChoice(i: HubItem, value: Int) {
        locate(i)?.let { spot = it }
        set(i, if (i is HubItem.Brightness || i is HubItem.BottomBrightness) Brightness.hold(value) else value)
    }

    /** A tap on a level's − or +. */
    fun tapStep(i: HubItem, by: Int) {
        locate(i)?.let { spot = it }
        step(i, by)
    }

    /** Puts the highlight on [i] (opening Controls on the level that was asked for). */
    fun focus(i: HubItem) { locate(i)?.let { spot = it } }

    private fun locate(i: HubItem): Spot? {
        rows().forEachIndexed { r, row -> row.indexOf(i).takeIf { it >= 0 }?.let { return Spot(r, it) } }
        return null
    }

    // ---- values ----

    /** Whether Left and Right change [i] (rather than move the highlight). */
    fun steps(i: HubItem): Boolean = section != HubSection.Home &&
        (i is HubItem.Perf || i is HubItem.Fan || i is HubItem.Brightness || i is HubItem.Volume || i is HubItem.BottomBrightness || i is HubItem.BottomVolume || i is HubItem.Setting)

    /** The choices of a segmented row, by value, with their words. */
    fun choices(i: HubItem, d: DeviceState = device): List<Pair<Int, String>> = when (i) {
        HubItem.Perf -> DevicePlan.perfModes.map { it to Tx.s(when (it) { 0 -> R.string.play_perf_standard; 1 -> R.string.play_perf_performance; else -> R.string.monitor_hub_perf_high }) }
        HubItem.Fan -> DevicePlan.fans(d.perf).map { it to PerformancePlan.fanName(it) }
        is HubItem.Setting -> when (i.setting) {
            HubSetting.Refresh -> d.rates.distinct().sorted().map { it to PerformancePlan.hzName(it) }
            HubSetting.Focus -> listOf(0 to Tx.s(R.string.monitor_hub_focus_touch), 1 to Tx.s(R.string.monitor_hub_focus_top), 2 to Tx.s(R.string.monitor_hub_focus_bottom))
            HubSetting.Style -> listOf(1 to Tx.s(R.string.monitor_hub_style_standard), 0 to Tx.s(R.string.monitor_hub_style_xbox), 2 to Tx.s(R.string.monitor_hub_style_off))
            else -> listOf(0 to Tx.s(R.string.common_off), 1 to Tx.s(R.string.common_on))
        }
        else -> emptyList()
    }

    /** Where [i] stands now, as one of its [choices] (or a level for the sliders). */
    fun value(i: HubItem, d: DeviceState = device): Int? = when (i) {
        HubItem.Perf -> d.perf
        HubItem.Fan -> d.fan
        HubItem.Brightness -> d.brightness
        HubItem.BottomBrightness -> d.bottomBrightness
        HubItem.BottomVolume -> d.bottomVolume
        HubItem.Volume -> d.volume
        is HubItem.Setting -> when (i.setting) {
            HubSetting.Refresh -> d.hz
            HubSetting.Focus -> d.focus
            HubSetting.Style -> d.style ?: 1
            HubSetting.Bypass -> d.bypass.bit()
            HubSetting.Vibrate -> d.vibrate.bit()
            HubSetting.Led -> d.led.bit()
            HubSetting.Landscape -> d.landscape.bit()
            HubSetting.Wifi -> d.wifi.bit()
            HubSetting.Bluetooth -> d.bluetooth.bit()
        }
        is HubItem.Screens -> d.screens
        else -> null
    }

    private fun Boolean?.bit() = if (this == true) 1 else 0

    /** A switch that is just on or off. */
    fun isToggle(s: HubSetting) = s in setOf(HubSetting.Bypass, HubSetting.Vibrate, HubSetting.Led, HubSetting.Landscape, HubSetting.Wifi, HubSetting.Bluetooth)

    fun step(i: HubItem, by: Int) {
        when (i) {
            HubItem.Brightness -> set(i, Brightness.step(device.brightness, by, device.brightStep))
            HubItem.BottomBrightness -> set(i, Brightness.step(device.bottomBrightness ?: 0, by, device.brightStep))
            HubItem.BottomVolume -> set(i, ((device.bottomVolume ?: 0) + by).coerceIn(0, DevicePlan.BOTTOM_VOLUME_MAX))
            HubItem.Volume -> set(i, (device.volume + by).coerceIn(0, device.maxVolume))
            is HubItem.Setting -> if (isToggle(i.setting)) set(i, if (by > 0) 1 else 0) else DevicePlan.step(choices(i).map { it.first }, value(i), by)?.let { set(i, it) }
            else -> DevicePlan.step(choices(i).map { it.first }, value(i), by)?.let { set(i, it) }
        }
    }

    // ---- what A does ----

    fun press(i: HubItem) {
        when (i) {
            HubItem.Perf, HubItem.Fan -> DevicePlan.next(choices(i).map { it.first }, value(i))?.let { set(i, it) }
            HubItem.Brightness, HubItem.Volume, HubItem.BottomBrightness, HubItem.BottomVolume -> Unit
            is HubItem.Setting -> DevicePlan.next(choices(i).map { it.first }, value(i))?.let { set(i, it) }
            is HubItem.Open -> open(i.section)
            is HubItem.Screens -> set(i, i.mode)
            HubItem.CycleScreens -> {
                val to = DevicePlan.nextScreens(device.screens ?: 0)
                set(HubItem.Screens(to), to)
                // Top only: the bottom screen goes dark under its cover, the panel with it.
                if (to == 1) host.close()
            }
            HubItem.ToCompanion -> host.companion()
            HubItem.Clean -> clean()
            is HubItem.Quick -> settingOf(i.quick)?.let { s -> set(HubItem.Setting(s), if (value(HubItem.Setting(s)) == 1) 0 else 1) } ?: clean()
        }
    }

    /** Sets [i] to [v]: at once on the panel, then on the device. */
    fun set(i: HubItem, v: Int) {
        val d = device
        // Together, the lower screen may still stand elsewhere: then the top one's own level is a change too.
        val both = i is HubItem.Brightness && Brightness.Of.Both in brights(d)
        if (value(i, d) == v && i !is HubItem.Screens && !(both && d.bottomBrightness != v)) return
        val needsShell = i !is HubItem.Brightness && i !is HubItem.Volume
        if (needsShell && !d.canWrite || i is HubItem.Brightness && !d.canBright) { note = Tx.s(R.string.play_perf_needs_shizuku_toast); return }
        val on = v == 1
        when (i) {
            HubItem.Brightness -> {
                device = d.copy(brightness = v, bottomBrightness = if (both) v else d.bottomBrightness)
                Brightness.put(app, if (both) Brightness.Of.Both else Brightness.Of.Top, v, levelSet); return
            }
            HubItem.BottomBrightness -> { device = d.copy(bottomBrightness = v); Brightness.put(app, Brightness.Of.Bottom, v, levelSet); return }
            HubItem.BottomVolume -> { device = d.copy(bottomVolume = v); worker.execute { DeviceLink.put(listOf(AynKeys.BOTTOM_VOLUME to v.toString())) }; return }
            HubItem.Volume -> { device = d.copy(volume = v); SystemControls.setVolume(app, v); return }
            HubItem.Perf -> { device = d.copy(perf = v, fan = DevicePlan.fanFor(v, d.fan) ?: d.fan); change { DeviceLink.setPerf(v, d.fan) } }
            HubItem.Fan -> { device = d.copy(fan = v); change { DeviceLink.setFan(v) } }
            is HubItem.Screens -> { device = d.copy(screens = v); change { DeviceLink.setScreens(app, v) } }
            is HubItem.Setting -> when (i.setting) {
                HubSetting.Refresh -> { device = d.copy(hz = v); change { DeviceLink.setHz(app, v) } }
                HubSetting.Focus -> { device = d.copy(focus = v); change { DeviceLink.setFocus(v) } }
                HubSetting.Style -> { device = d.copy(style = v); change { DeviceLink.setStyle(v) } }
                HubSetting.Bypass -> { device = d.copy(bypass = on); change { DeviceLink.setFlag(AynKeys.BYPASS, on) } }
                HubSetting.Vibrate -> { device = d.copy(vibrate = on); change { DeviceLink.setFlag(AynKeys.VIBRATE, on) } }
                HubSetting.Landscape -> { device = d.copy(landscape = on); change { DeviceLink.setFlag(AynKeys.LANDSCAPE, on) } }
                HubSetting.Led -> { device = d.copy(led = on); change(settleMs = 400) { DeviceLink.setLed(on) } }
                HubSetting.Wifi -> { device = d.copy(wifi = on); change(settleMs = 800) { SystemControls.setWifi(on) } }
                HubSetting.Bluetooth -> { device = d.copy(bluetooth = on); change(settleMs = 800) { SystemControls.setBluetooth(on) } }
            }
            else -> Unit
        }
    }

    /** Runs a switch's change, then reads the device again (after [settleMs] for the ones Android applies late). */
    private fun change(settleMs: Long = 0, write: () -> Unit) {
        note = null
        worker.execute {
            runCatching(write).onFailure { Log.w(MonitorPrefs.TAG, "Panel switch failed", it) }
            if (settleMs > 0) Thread.sleep(settleMs)
        }
        refresh()
    }

    private fun clean() {
        if (!device.canWrite) { note = Tx.s(R.string.play_perf_needs_shizuku_toast); return }
        note = Tx.s(R.string.monitor_hub_cleaning)
        worker.execute {
            val r = DeviceLink.clean(app)
            val said = when {
                r.free == null -> Tx.s(R.string.play_perf_needs_shizuku_toast)
                r.closed == 0 -> Tx.s(R.string.monitor_hub_clean_none, r.free)
                else -> Tx.s(R.string.monitor_hub_cleaned, r.closed, r.free)
            }
            main.post { note = said }
        }
    }

    // ---- words ----

    fun sectionName(s: HubSection): String = Tx.s(
        when (s) {
            HubSection.Home -> R.string.monitor_hub_home
            HubSection.Controls -> R.string.monitor_hub_controls
        },
    )

    fun settingName(s: HubSetting): String = Tx.s(
        when (s) {
            HubSetting.Refresh -> R.string.monitor_hub_refresh
            HubSetting.Focus -> R.string.monitor_hub_focus
            HubSetting.Style -> R.string.monitor_hub_style
            HubSetting.Bypass -> R.string.monitor_hub_bypass
            HubSetting.Vibrate -> R.string.monitor_hub_vibration
            HubSetting.Led -> R.string.monitor_hub_led
            HubSetting.Landscape -> R.string.monitor_hub_landscape
            HubSetting.Wifi -> R.string.panels_quick_wifi
            HubSetting.Bluetooth -> R.string.panels_quick_bluetooth
        },
    )

    fun quickName(q: HubQuick): String = settingOf(q)?.let(::settingName) ?: Tx.s(R.string.monitor_hub_q_clean)

    fun screensName(mode: Int): String = Tx.s(
        when (mode) { 1 -> R.string.monitor_hub_screens_top; 2 -> R.string.monitor_hub_screens_bottom; else -> R.string.monitor_hub_screens_both },
    )

    /** For screenshots: a made-up device and highlight, without asking the device. */
    fun preview(d: DeviceState, s: HubSection, at: Spot, gameNow: Pair<String, String>? = null, withController: Boolean = true) {
        device = d
        looked = true
        section = s
        game = gameNow
        controller = withController
        spot = at
    }

    fun shutdown() = worker.shutdownNow()
}
