package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.ControllerHomeService
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.access.OneYes
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.Gesture
import io.github.zahakj.tandem.monitor.KeyCapture
import io.github.zahakj.tandem.monitor.KeyNames
import io.github.zahakj.tandem.monitor.Maker
import io.github.zahakj.tandem.monitor.MiddleMode
import io.github.zahakj.tandem.monitor.MonitorDevice
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorPrefs
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.PanelChoice
import io.github.zahakj.tandem.monitor.PanelChoices
import io.github.zahakj.tandem.monitor.Shortcut
import io.github.zahakj.tandem.monitor.ShortcutSource
import io.github.zahakj.tandem.monitor.Shortcuts

/**
 * Tandem Monitor's rows. Settings › Playing › Monitor panel: whose panel answers the button (Tandem's, the maker's, both, or
 * none; monitor/PanelChoice.kt), which button that is, how it is pressed, and where Tandem's opens. Settings › Two screens ›
 * Tandem Monitor: its size and which of its cards show, and a row that opens the panel's page (monitor/MonitorPrefs.kt;
 * the monitor's own process reads them each time it shows).
 */
@Composable
fun monitorSettings(): SettingSection {
    val ctx = LocalContext.current
    val s = MonitorLink.settings
    val kind = MonitorKeyPick.kind ?: remember { MonitorDevice.kind(ctx) }
    val sc = Shortcuts.resolve(s, kind)
    // Re-checked when coming back from Android's Accessibility settings.
    val resumes = settingsResumes()
    val access = MonitorKeyPick.access ?: remember(resumes, OneYes.changed) { ControllerHomeService.enabled(ctx) }
    // AYN's panel stored as off now: read again on each return and after Restore.
    var aynCheck by remember { mutableStateOf(0) }
    val aynOffNow = remember(resumes, aynCheck, s) { kind == DeviceKind.Thor && io.github.zahakj.tandem.monitor.AynPanel.enabled(ctx) == false }
    fun set(change: (MonitorSettings) -> MonitorSettings) {
        MonitorLink.update(ctx, change)
        // The button needs the monitor's process up from now on.
        if (Shortcuts.needsService(MonitorLink.settings, kind)) MonitorLink.connect(ctx)
    }
    /** What was just chosen works at once: with device access Tandem switches on what it needs. */
    fun ready() { if (MonitorKeyPick.kind == null) OneYesAsk.chosen(ctx, *panelNeeds(kind)) }
    fun card(label: Int, help: Int, icon: Glyph, on: Boolean, keywords: String, en: String, change: (MonitorSettings, Boolean) -> MonitorSettings) =
        toggle(Tx.s(label), icon, Palette.Sky, Tx.s(help), on, en = en) { v -> set { change(it, v) } }.copy(keywords = keywords)

    val maker = MonitorKeyPick.maker ?: if (MonitorKeyPick.kind == null) remember { MonitorDevice.maker(ctx) } else Maker.Ayn.takeIf { kind == DeviceKind.Thor }
    val choice = PanelChoices.of(s, kind, maker)
    // Retroid's own button can be Tandem's only while Tandem can close Retroid's panel again, which takes Shizuku (RetroidPanel.kt).
    val shell = kind == DeviceKind.Thor || MonitorKeyPick.access != null || remember(resumes) { Shell.ready() }
    val own = Shortcuts.ownButton(s, kind) && shell
    /** The next button pressed gets [to]: any button, or the handheld's own monitor button. */
    fun pick(to: PanelChoice) {
        val one = kind != DeviceKind.Thor && !ScreenRoles.gamesHaveSecond
        val menu = one && to == PanelChoice.Tandem && PanelChoices.pickedOnOne(MonitorLink.settings, to, null).oneMenu
        MonitorKeyPick.open(menu) { key ->
            set { PanelChoices.menuGivesUp(if (one) PanelChoices.pickedOnOne(it, to, key) else PanelChoices.picked(it, to, key), key) }
            ready()
        }
    }
    fun choose(to: PanelChoice) { PanelChoices.choose(s, to, kind, own)?.let { new -> set { PanelChoices.choose(it, to, kind, own) ?: new }; ready() } ?: pick(to) }

    val shortcutRows = buildList {
        val offered = PanelChoices.offered(maker, own || choice == PanelChoice.Both)
        add(
            choice(
                Tx.s(R.string.monitor_panel), Glyph.Monitor, Palette.Sky, (if (!shell && sc.source == ShortcutSource.Device) Tx.s(R.string.controls_deck_no_shizuku) else panelLine(choice, sc, kind, maker)) ?: Tx.s(R.string.monitor_panel_help),
                offered.map { it.id to panelName(it, maker) }, choice.id,
                details = offered.mapNotNull { c -> panelLine(c, sc, kind, maker, PanelChoices.button(s, c, kind, own))?.let { c.id to it } }.toMap(), en = "Monitor panel",
            ) { id -> PanelChoice.of(id)?.let(::choose) }
                .copy(keywords = "middle button ayn retroid panel assistant monitor fps performance overlay shortcut open companion hotkey game assistant ${Tx.s(R.string.monitor_open_device)} ${Tx.s(R.string.monitor_middle_words)} ${Tx.s(R.string.monitor_button_words)}"),
        )
        val tandem = choice == PanelChoice.Tandem || choice == PanelChoice.Both
        // The handheld's own button or a picked one. The maker's panel has no other button, so both are always on its own.
        if (choice == PanelChoice.Tandem && (own || sc.source == ShortcutSource.Device)) {
            add(
                choice(
                    Tx.s(R.string.monitor_button), Glyph.HomeButton, Palette.Sky, Tx.s(R.string.monitor_open_with_help),
                    listOf(
                        ShortcutSource.Device.id to ownButtonName(kind),
                        ShortcutSource.Key.id to Tx.s(if (s.shortcutKey == null) R.string.monitor_open_pick else R.string.monitor_open_key),
                    ),
                    sc.source.id, en = "Open the Monitor with",
                ) { id ->
                    // Your button without one yet: the next press picks it, and only then is it chosen.
                    if (id == ShortcutSource.Key.id && s.shortcutKey == null) pick(choice)
                    else { set { PanelChoices.on(it, choice, ShortcutSource.of(id) ?: ShortcutSource.Device) }; ready() }
                }.copy(keywords = "shortcut open monitor companion panel button key middle retroid overlay hotkey"),
            )
        }
        if (tandem) {
            val name = sc.key?.let(::keyLabel) ?: Tx.s(R.string.monitor_key_none)
            val overlay = MonitorKeyPick.access != null || android.provider.Settings.canDrawOverlays(ctx)
            // Without Tandem's accessibility service a picked button does nothing in games, and without the permission to
            // draw over apps nothing opens over one: the row says which and opens Android's screen for it.
            if (sc.source == ShortcutSource.Key && !access) add(
                SettingRow(
                    Tx.s(R.string.monitor_key), OneYesAsk.said(*panelNeeds(kind)) ?: Tx.s(R.string.monitor_key_no_access, name), Palette.Peach, Glyph.Key,
                    Tx.s(R.string.monitor_access_help), opens = true,
                    keywords = "pick choose button key shortcut monitor capture accessibility service permission", en = "Monitor button",
                ) { OneYesAsk.go(ctx, *panelNeeds(kind), page = { openAccessibility(ctx) }) },
            ) else if (!overlay && kind != DeviceKind.Thor || sc.source == ShortcutSource.Key && !overlay) add(
                SettingRow(
                    if (sc.source == ShortcutSource.Key) Tx.s(R.string.monitor_key) else ownButtonName(kind), OneYesAsk.said(OneYes.Need.Overlay) ?: Tx.s(R.string.monitor_overlay_off), Palette.Peach, Glyph.Key,
                    Tx.s(R.string.monitor_overlay_help), opens = true,
                    keywords = "pick choose button key shortcut monitor companion panel draw over apps overlay display over other apps permission", en = "Monitor button",
                ) { OneYesAsk.go(ctx, OneYes.Need.Overlay, page = { openOverlaySettings(ctx) }) },
            ) else if (sc.source == ShortcutSource.Key) add(
                SettingRow(
                    Tx.s(R.string.monitor_key), name, Palette.Sky, Glyph.Buttons,
                    Tx.s(R.string.monitor_key_help), action = Tx.s(R.string.monitor_key_pick),
                    keywords = "pick choose button key shortcut monitor capture accessibility", en = "Monitor button",
                ) { pick(choice) },
            )
        }
        if (sc.source == ShortcutSource.Key && choice == PanelChoice.Tandem) {
            add(
                choice(
                    Tx.s(R.string.monitor_gesture), Glyph.HoldButton, Palette.Sky, Tx.s(R.string.monitor_gesture_help),
                    Gesture.entries.map { it.id to gestureLabel(it) }, sc.gesture.id, en = "Monitor gesture",
                ) { id -> set { it.copy(shortcutGesture = id) } }.copy(keywords = "press double tap hold long press gesture monitor button"),
            )
        }
        if (tandem) {
            add(
                choice(
                    Tx.s(R.string.monitor_screen), Glyph.OpenOn, Palette.Sky, Tx.s(R.string.monitor_screen_help),
                    listOf(MonitorSettings.SCREEN_BOTTOM to Tx.s(R.string.monitor_hub_focus_bottom), MonitorSettings.SCREEN_TOP to Tx.s(R.string.monitor_hub_focus_top)),
                    if (s.onTop) MonitorSettings.SCREEN_TOP else MonitorSettings.SCREEN_BOTTOM, en = "Monitor screen",
                ) { id -> set { it.copy(screen = id) } }.copy(keywords = "monitor panel screen top bottom where display"),
            )
        }
        // What it opens during a game with a companion: the companion (the Monitor one step inside it) or the Monitor.
        // The companion lives on the bottom screen only.
        // On one screen the first is the menu over the game (InGameMenu.kt).
        val menu = kind != DeviceKind.Thor && !ScreenRoles.gamesHaveSecond
        if (tandem && menu) {
            add(
                choice(
                    Tx.s(R.string.monitor_opens_first), Glyph.Menu, Palette.Sky, Tx.s(R.string.monitor_opens_help),
                    listOf(MonitorSettings.OPENS_MENU to Tx.s(R.string.screens_menu), MonitorSettings.OPENS_MONITOR to Tx.s(R.string.screens_panel_monitor)),
                    if (s.oneMenu) MonitorSettings.OPENS_MENU else MonitorSettings.OPENS_MONITOR, en = "Middle button opens",
                ) { id -> set { it.copy(oneOpens = id) } }.copy(keywords = "button opens in game menu monitor first default ${Tx.s(R.string.monitor_opens_words)}"),
            )
        } else if (tandem && !s.onTop) {
            add(
                choice(
                    Tx.s(R.string.monitor_opens_first), Glyph.Layers, Palette.Sky,
                    Tx.s(R.string.monitor_opens_help),
                    listOf(MonitorSettings.OPENS_COMPANION to Tx.s(R.string.screens_tab_companion), MonitorSettings.OPENS_MONITOR to Tx.s(R.string.screens_panel_monitor)),
                    if (s.opensMonitor) MonitorSettings.OPENS_MONITOR else MonitorSettings.OPENS_COMPANION, en = "Middle button opens",
                ) { id -> set { it.copy(opens = id) } }.copy(keywords = "middle button opens companion monitor first default home ${Tx.s(R.string.monitor_opens_words)}"),
            )
        }
        // With two screens: the menu over the game too, on a button of its own (InGameMenu.kt).
        if (!menu && ScreenRoles.gamesHaveSecond) {
            fun pickMenu() = MonitorKeyPick.open(menu = true, taken = { Shortcuts.panelHas(MonitorLink.settings, kind, it, MonitorPrefs.learnedKey(ctx)) }) { key -> if (key != null) { set { it.copy(menu = true, menuKey = key) }; ready() } }
            add(
                toggle(Tx.s(R.string.monitor_menu), Glyph.Menu, Palette.Sky, Tx.s(R.string.monitor_menu_help), s.menu, en = "Menu over the game") { v ->
                    if (v && s.menuKey == null) pickMenu() else { set { it.copy(menu = v) }; if (v) ready() }
                }.copy(keywords = "in game menu overlay top screen pause screenshot clip achievements resume home"),
            )
            if (s.menu) {
                val name = s.menuKey?.let(::keyLabel) ?: Tx.s(R.string.monitor_key_none)
                val overlay = MonitorKeyPick.access != null || android.provider.Settings.canDrawOverlays(ctx)
                add(
                    if (!access) SettingRow(
                        Tx.s(R.string.monitor_menu_key), OneYesAsk.said(*panelNeeds(kind)) ?: Tx.s(R.string.monitor_key_no_access, name), Palette.Peach, Glyph.Key, Tx.s(R.string.monitor_access_help),
                        opens = true, keywords = "menu button accessibility", en = "Menu button",
                    ) { OneYesAsk.go(ctx, *panelNeeds(kind), page = { openAccessibility(ctx) }) }
                    else if (!overlay) SettingRow(
                        Tx.s(R.string.monitor_menu_key), OneYesAsk.said(OneYes.Need.Overlay) ?: Tx.s(R.string.monitor_overlay_off), Palette.Peach, Glyph.Key, Tx.s(R.string.monitor_overlay_help),
                        opens = true, keywords = "menu button overlay draw over apps", en = "Menu button",
                    ) { OneYesAsk.go(ctx, OneYes.Need.Overlay, page = { openOverlaySettings(ctx) }) }
                    else SettingRow(
                        Tx.s(R.string.monitor_menu_key), name, Palette.Sky, Glyph.Buttons, Tx.s(R.string.monitor_menu_key_help), action = Tx.s(R.string.monitor_key_pick),
                        keywords = "pick choose menu button key shortcut", en = "Menu button",
                    ) { pickMenu() },
                )
                add(
                    choice(
                        Tx.s(R.string.monitor_menu_gesture), Glyph.HoldButton, Palette.Sky, Tx.s(R.string.monitor_menu_gesture_help),
                        Gesture.entries.map { it.id to gestureLabel(it) }, Shortcuts.menu(s).gesture.id, en = "Menu gesture",
                    ) { id -> set { it.copy(menuGesture = id) } }.copy(keywords = "press double tap hold gesture menu button"),
                )
            }
        }
        if (kind == DeviceKind.Thor && sc.source == ShortcutSource.Device) {
            // Away from Home the button stays AYN's unless the player keeps it for Tandem (issue #73).
            add(
                toggle(Tx.s(R.string.monitor_middle_away), Glyph.Lock, Palette.Sky, Tx.s(R.string.monitor_middle_away_help), s.middleAway, en = "Also when Tandem isn't Home") { v ->
                    set { it.copy(middleAway = v) }
                }.copy(keywords = "middle button ayn panel assistant launcher home default not home stock ${Tx.s(R.string.monitor_middle_away_words)}"),
            )
            // AYN's panel is switched off only with this (AynPanel.decide). It changes AYN's app, which outlives Tandem,
            // so turning it on asks first and says to turn it off before uninstalling.
            add(
                toggle(Tx.s(R.string.monitor_ayn_off), Glyph.EyeOff, Palette.Peach, Tx.s(R.string.monitor_ayn_off_help), s.aynOff, en = "Switch off AYN's panel") { v ->
                    if (!v) set { it.copy(aynOff = false) }
                    else Confirm.ask({ Tx.s(R.string.monitor_ayn_off_ask) }, { Tx.s(R.string.monitor_ayn_off_ask_detail) }, { Tx.s(R.string.monitor_ayn_off_yes) }) { set { it.copy(aynOff = true) } }
                }.copy(keywords = "ayn panel assistant switch off disable hide flash flicker middle button uninstall"),
            )
        }
        // AYN's panel found switched off (by an older build, or with no Shizuku when it should have come back): one press
        // brings it back, and the agreement to keep it off goes with it.
        if (kind == DeviceKind.Thor && aynOffNow && !s.aynOff) {
            add(
                SettingRow(
                    Tx.s(R.string.monitor_ayn_restore), Tx.s(R.string.monitor_ayn_restore_value), Palette.Peach, Glyph.Restore,
                    Tx.s(R.string.monitor_ayn_restore_help), action = Tx.s(R.string.monitor_ayn_restore_action),
                    keywords = "ayn panel assistant restore enable back switch on middle button broken missing", en = "Restore AYN's panel",
                ) {
                    set { it.copy(aynOff = false) }
                    val a = ctx.applicationContext
                    Thread({ io.github.zahakj.tandem.monitor.AynPanel.set(a, true); Handler(Looper.getMainLooper()).post { aynCheck++ } }, "tandem-ayn-back").start()
                },
            )
        }
    }
    val buttonPage = SettingRow(
        SettingsCategories.title("controls/middle"), panelName(choice, maker), Palette.Sky, Glyph.HomeButton,
        SettingsCategories.help("controls/middle"), opens = true, en = "Monitor panel settings",
    ) { Nav.go(SettingsCategories.route("controls/middle")) }
    return SettingSection(Tx.s(R.string.monitor_title), en = "Tandem Monitor", rows = shortcutRows + brightnessRows() + listOf(
        buttonPage,
        toggle(Tx.s(R.string.monitor_size), Glyph.Gauge, Palette.Sky, Tx.s(R.string.monitor_size_help), s.fpsPill, en = "Frame rate while playing") { v -> set { it.copy(fpsPill = v) } }
            .copy(keywords = "monitor overlay mini small pill corner readout fps frame rate"),
        card(R.string.monitor_show_graph, R.string.monitor_show_graph_help, Glyph.Chart, s.graph, "frame time graph judder stutter", en = "Frame-time graph") { m, v -> m.copy(graph = v) },
        card(R.string.monitor_show_gpu, R.string.monitor_show_gpu_help, Glyph.Gauge, s.gpu, "gpu busy clock mhz adreno", en = "GPU card") { m, v -> m.copy(gpu = v) },
        card(R.string.monitor_show_cpu, R.string.monitor_show_cpu_help, Glyph.Bolt, s.cpu, "cpu cores load clock ghz", en = "CPU card") { m, v -> m.copy(cpu = v) },
        card(R.string.monitor_show_temps, R.string.monitor_show_temps_help, Glyph.Fan, s.temps, "temperature heat thermal throttling fan", en = "Heat card") { m, v -> m.copy(temps = v) },
        card(R.string.monitor_show_power, R.string.monitor_show_power_help, Glyph.Battery, s.power, "power watts battery drain", en = "Power card") { m, v -> m.copy(power = v) },
        card(R.string.monitor_show_memory, R.string.monitor_show_memory_help, Glyph.Memory, s.memory, "memory ram swap pressure", en = "Memory card") { m, v -> m.copy(memory = v) },
        toggle(Tx.s(R.string.monitor_show_debug), Glyph.Bug, Palette.Sky, Tx.s(R.string.monitor_show_debug_help), s.debug, en = "Monitor's own cost") { v -> set { it.copy(debug = v) } }
            .copy(keywords = "debug cost cpu self check middle button broadcast"),
    ))
}

/** What the chosen panel and menu buttons need of Android: to show over games, and to hear a picked button. */
internal fun panelNeeds(kind: DeviceKind): Array<OneYes.Need> = panelNeeds(MonitorLink.settings, kind)

/** Plain. */
internal fun panelNeeds(s: MonitorSettings, kind: DeviceKind): Array<OneYes.Need> = buildList {
    val sc = Shortcuts.resolve(s, kind)
    if (sc.source == ShortcutSource.Key && sc.key != null || s.menu && s.menuKey != null) add(OneYes.Need.Keys)
    if (isNotEmpty() || sc.source == ShortcutSource.Device && !(kind == DeviceKind.Thor && Shortcuts.middle(s, kind) == MiddleMode.Ayn)) add(OneYes.Need.Overlay)
}.toTypedArray()

/** Android's "Display over other apps" screen for Tandem, else Android's app settings. */
private fun openOverlaySettings(ctx: Context) {
    val tries = listOf(io.github.zahakj.tandem.monitor.MonitorLink.overlaySettings(ctx), Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    for (i in tries) if (runCatching { ctx.startActivity(i) }.isSuccess) break
}

/**
 * Android's Accessibility settings, where Tandem's key service is switched on. While it is off, a question first says
 * what the service sees; once it is on, there is nothing left to agree to.
 */
internal fun openAccessibility(ctx: Context) {
    if (ControllerHomeService.enabled(ctx)) { showAccessibility(ctx); return }
    Confirm.ask(
        { Tx.s(R.string.controls_service_ask) }, { Tx.s(R.string.controls_service_ask_detail, Tx.s(R.string.controller_home_label)) }, { Tx.s(R.string.controls_open) },
    ) { showAccessibility(ctx) }
}

internal fun showAccessibility(ctx: Context) {
    io.github.zahakj.tandem.A11yHeal.openingSettings(ctx)
    val tries = listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    for (i in tries) if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) break
}

internal fun gestureLabel(g: Gesture): String = Tx.s(
    when (g) {
        Gesture.Press -> R.string.monitor_gesture_press
        Gesture.Double -> R.string.monitor_gesture_double
        Gesture.Hold -> R.string.monitor_gesture_hold
    },
)

/** A key's name as the player knows it: the letter printed on the button, a word for the system keys, else "Key F12". */
internal fun keyLabel(code: Int): String = KeyNames.printed(code) ?: when (code) {
    KeyEvent.KEYCODE_BACK -> Tx.s(R.string.monitor_key_back)
    KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_BUTTON_MODE -> "Home" // tx-ok: a button name, the same in every language
    KeyEvent.KEYCODE_MENU -> Tx.s(R.string.monitor_key_menu)
    KeyEvent.KEYCODE_VOLUME_UP -> Tx.s(R.string.monitor_key_volume_up)
    KeyEvent.KEYCODE_VOLUME_DOWN -> Tx.s(R.string.monitor_key_volume_down)
    else -> Tx.s(R.string.monitor_key_code, KeyNames.raw(runCatching { KeyEvent.keyCodeToString(code) }.getOrNull(), code))
}

/** A panel's name: "Tandem's panel", "AYN's panel", "Both", "Off". */
internal fun panelName(c: PanelChoice, maker: Maker?): String = when (c) {
    PanelChoice.Tandem -> Tx.s(R.string.monitor_middle_monitor)
    PanelChoice.Maker -> if (maker == Maker.Ayn) Tx.s(R.string.monitor_middle_ayn) else Tx.s(R.string.monitor_panel_of, maker?.label.orEmpty())
    PanelChoice.Both -> Tx.s(R.string.monitor_panel_both)
    PanelChoice.Off -> Tx.s(R.string.common_off)
}

/** The handheld's own button for a panel. */
internal fun ownButtonName(kind: DeviceKind): String = if (kind == DeviceKind.Thor) Tx.s(R.string.monitor_open_device) else Tx.s(R.string.monitor_own_button, Maker.Retroid.label)

/**
 * What to know about a choice, in a line: what each press opens with both, and on a Retroid what its own panel does while
 * Tandem's has a button ([source], the button it has or would have). Null when there is nothing to add.
 */
internal fun panelLine(c: PanelChoice, sc: Shortcut, kind: DeviceKind, maker: Maker?, source: ShortcutSource? = sc.source): String? {
    val theirs = maker?.label ?: return null
    val own = source == ShortcutSource.Device
    return when (c) {
        PanelChoice.Both -> when {
            kind == DeviceKind.Thor -> Tx.s(R.string.monitor_panel_press_hold, "Tandem", theirs) // tx-ok: names
            else -> Tx.s(R.string.monitor_panel_press_double, theirs, "Tandem") // tx-ok: names
        }
        PanelChoice.Tandem -> if (kind == DeviceKind.Thor) null else Tx.s(if (own) R.string.monitor_panel_flash else R.string.monitor_panel_keeps, theirs)
        else -> null
    }
}

/** What opens the monitor, in a few words (System › Monitor). */
internal fun shortcutLabel(sc: Shortcut, mode: MiddleMode, kind: DeviceKind): String = when (sc.source) {
    ShortcutSource.Device -> Tx.s(
        R.string.monitor_open_key_summary, ownButtonName(kind),
        if (kind == DeviceKind.Thor) middleLabel(mode) else gestureLabel(if (mode == MiddleMode.Split) Gesture.Double else Gesture.Press),
    )
    ShortcutSource.Key -> sc.key?.let { Tx.s(R.string.monitor_open_key_summary, keyLabel(it), gestureLabel(sc.gesture)) } ?: Tx.s(R.string.monitor_key_none)
    ShortcutSource.Off -> Tx.s(R.string.common_off)
}

/**
 * Pick a button…: a popup that waits for the next key (monitor/KeyCapture, fed by the accessibility service and the
 * activity), so any button can be chosen, A and B included. Every button is caught while it waits, so it closes by
 * touch (Cancel, or outside it) or by itself after [WAIT_MS].
 */
object MonitorKeyPick {
    var showing by mutableStateOf(false)
        private set

    /** For the screenshots: the device and the accessibility switch as if on a handheld (null: the real ones). */
    internal var kind: DeviceKind? = null
    internal var access: Boolean? = null
    internal var maker: Maker? = null

    private val main = Handler(Looper.getMainLooper())

    /** Whether the handheld's own monitor button may be pressed too (it isn't a key, but a broadcast of the system's). */
    var own by mutableStateOf(false)
        private set

    /** The button will open the menu over the game, not the Monitor. */
    var menu by mutableStateOf(false)
        private set

    /**
     * [picked] gets the key's code, or null for the handheld's own monitor button. [menu]: it is for the menu over the
     * game. [taken]: a button that can't be had, as it opens the panel; the handheld's own isn't offered then.
     */
    fun open(menu: Boolean = false, taken: ((Int) -> Boolean)? = null, picked: (Int?) -> Unit) {
        this.menu = menu
        own = taken == null && (maker == Maker.Retroid || MonitorDevice.maker(Tx.context) == Maker.Retroid && Shell.ready())
        showing = true
        fun done(code: Int?) {
            if (!showing) return
            KeyCapture.stop()
            MonitorLink.ownPressed = null
            showing = false
            if (code != null && taken?.invoke(code) == true) { Sounds.error(); Toasts.show(Tx.s(R.string.monitor_menu_pick_taken, keyLabel(code))); return }
            picked(code)
            Sounds.select()
            Toasts.show(Tx.s(if (menu) R.string.monitor_menu_pick_done else R.string.monitor_pick_done, code?.let(::keyLabel) ?: ownButtonName(DeviceKind.Retroid)))
        }
        KeyCapture.start { code ->
            val at = android.os.SystemClock.uptimeMillis()
            // The middle button is learned from its first press: a moment for that.
            if (taken != null) main.postDelayed({ done(code) }, OWN_MS)
            else if (!own) main.post { done(code) }
            // Should the monitor button send a key as well, it is still the monitor button: its broadcast comes with the key.
            else main.postDelayed({ if (MonitorLink.ownAt < at - OWN_MS) done(code) }, OWN_MS)
        }
        if (own) MonitorLink.ownPressed = { main.post { done(null) } }
    }

    private const val OWN_MS = 250L

    fun close() {
        KeyCapture.stop()
        MonitorLink.ownPressed = null
        showing = false
        Nav.focusTick++
    }

    const val WAIT_MS = 15_000L
}

@Composable
fun MonitorKeyPickOverlay() {
    val open = MonitorKeyPick.showing
    // Every key goes to the capture while it waits; nothing behind moves.
    InterceptButtons(open) { true }
    LaunchedEffect(open) {
        if (open) { kotlinx.coroutines.delay(MonitorKeyPick.WAIT_MS); MonitorKeyPick.close() }
    }
    OverlayPanel(open, onClose = { MonitorKeyPick.close() }) {
        PanelSurface(Modifier.width(500.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pip(60.dp, mood = 1)
                Text(Tx.s(R.string.monitor_pick_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    Tx.s(if (MonitorKeyPick.own) R.string.monitor_pick_detail_own else if (MonitorKeyPick.menu) R.string.monitor_menu_pick_detail else R.string.monitor_pick_detail), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted,
                    textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.padding(top = 8.dp)) {
                    PillButton(Tx.s(R.string.monitor_pick_cancel), Palette.Mint, Modifier) { MonitorKeyPick.close() }
                }
            }
        }
    }
}
