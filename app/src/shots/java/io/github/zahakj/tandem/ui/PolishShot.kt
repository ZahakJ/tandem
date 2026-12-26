package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Tandem on both screens at their full size (the bottom one beside the top one), for small things that have to sit right. To `polish/`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class PolishShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "polish").apply { mkdirs() } }
    private val top = Rect(0, 0, 1920, 1080)
    private val bottom = Rect(1920, 0, 3160, 1080)
    private val languages = listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) }
    }

    private fun cut(r: Rect): Bitmap {
        val whole = SettingsClarityShot.picture(rule.activity)
        return Bitmap.createBitmap(whole, r.left, r.top, r.width(), r.height()).also { whole.recycle() }
    }

    private fun save(name: String, b: Bitmap) { File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }

    /** [list] under one another, two pixels apart. */
    private fun stack(name: String, list: List<Bitmap>) {
        val out = Bitmap.createBitmap(list.maxOf { it.width }, list.sumOf { it.height + 2 }, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(android.graphics.Color.WHITE)
        var y = 0f
        for (b in list) { c.drawBitmap(b, 0f, y, null); y += b.height + 2; b.recycle() }
        save(name, out)
    }

    private fun open(layout: String, tag: String = "en", motion: String? = null) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Charge.sample = Charge(100, false)
        // Played twice today, for the lines beside the bar's names.
        val now = System.currentTimeMillis()
        io.github.zahakj.tandem.Libraries.games.take(2).forEachIndexed { i, g -> io.github.zahakj.tandem.data.HomeStore.addSession(g.key, now - 600_000L * (2 - i) + 400_000L, 90) }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout, systemBar = true, motion = motion ?: it.look.motion)) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null; Toasts.message = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 1920.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1); ToastCard() } } }
                    }
                    Box(Modifier.width(with(d) { 1240.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
    }

    private fun toast(layout: String, motion: AnimationStyle) {
        open(layout, motion = motion.id)
        val end = Rect(1000, 0, 1920, 150)
        val seen = ArrayList<Bitmap>()
        seen += cut(end)
        fun frames(n: Int, each: Int = 2) = repeat(n) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); if (it % each == each - 1) seen += cut(end) }
        Toasts.show("Changes saved.", action = Toasts.Action("Undo") {}); Snapshot.sendApplyNotifications()
        frames(36)
        stack("toast-$layout-in", seen); seen.clear()
        settle(1000)
        Toasts.act(); Snapshot.sendApplyNotifications()
        frames(30, each = 1)
        stack("toast-$layout-out", seen)
        // A second one on the heels of the first.
        seen.clear()
        Toasts.show("Changes saved.", action = Toasts.Action("Undo") {}); settle(800)
        Toasts.show("Playing is private now.", quiet = true); Snapshot.sendApplyNotifications()
        frames(16)
        stack("toast-$layout-next", seen)
        Toasts.message = null; Charge.sample = null
    }

    @Test fun toastGrid() = toast("grid", AnimationStyle.Minimal)
    @Test fun toastSpotlight() = toast("spotlight", AnimationStyle.Smooth)

    @Test fun chips() {
        open("list")
        save("chips-library", cut(Rect(0, 0, 1920, 420)))
        SearchState.filter = io.github.zahakj.tandem.data.SearchFilter(rating = 4f)
        settle(); save("chips-library-set", cut(Rect(0, 0, 1920, 420)))
        SearchState.filter = io.github.zahakj.tandem.data.SearchFilter()
        Nav.search = true; settle(); save("chips-search", cut(top)); Nav.search = false
    }

    /** The Coral theme over both screens, in the layouts and in Settings, its pictures up. */
    @Test fun coral() {
        BuiltInWallpapers.init(ApplicationProvider.getApplicationContext())
        assertTrue("no pictures", BuiltInThemes.Coral.wallpaperTop?.isFile == true && BuiltInThemes.Coral.wallpaperBottom?.isFile == true)
        open("grid"); applyTheme("coral"); settle(5000)
        assertTrue("wallpapers not on", Store.settings.look.wallTop == "theme" && Store.settings.look.wallBottom == "theme")
        fun both(name: String) { save("coral-$name", cut(Rect(0, 0, 3160, 1080))) }
        both("grid")
        for (l in listOf("spotlight", "carousel", "console", "list")) { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = l)) }; settle(4000); both(l) }
        Nav.route = Route.Settings; settle(3000); both("settings")
    }

    /** The marks on the bar's buttons (a count, two digits, a dot), at rest and with each button highlighted. */
    @Test fun barMarks() {
        barSample = mapOf(PlazaUi.ID to BarLive(badge = 3), "achievements" to BarLive(badge = 1), "gallery" to BarLive(badge = 12), ShopUi.ID to BarLive(dot = true), "settings" to BarLive(dot = true))
        try {
            for (layout in listOf("grid", "spotlight")) {
                if (layout == "grid") open(layout) else { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }; settle(4000) }
                for (tag in listOf("en", "ar")) {
                    Lang.choose(tag); settle(1200)
                    val seen = ArrayList<Bitmap>()
                    val strip = Rect(560, 0, 1360, 110)
                    seen += cut(strip)
                    for (id in listOf(PlazaUi.ID, "achievements", "gallery", "settings")) {
                        TopBarFocus.returnTo = id; Nav.focusTick++; settle(1500)
                        assertTrue("$id not highlighted in $layout", (Selection.current as? Selected.Bar)?.id == id)
                        seen += cut(strip)
                    }
                    stack("bar-marks-$layout-$tag", seen)
                }
                Lang.choose("en")
            }
        } finally { barSample = null }
    }

    @Test fun barLabel() {
        for (layout in listOf("grid", "spotlight")) {
            if (layout == "grid") open(layout) else { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }; settle(4000) }
            for (tag in languages) {
                Lang.choose(tag)
                val rows = ArrayList<Bitmap>()
                for (id in listOf("stats", "journal", "achievements", "gallery")) {
                    Selection.current = Selected.Bar(id)
                    val me = Any()
                    TopBarFocus.hold(me, true); settle(900)
                    rows += cut(Rect(0, 0, 1920, 90))
                    TopBarFocus.hold(me, false)
                }
                stack("bar-$layout-$tag", rows)
            }
        }
    }

    @Test fun keyboardThroughLanguages() {
        open("grid")
        Nav.goNow(Route.Systems); settle()
        Buttons.press(Button.X); settle()
        for (tag in languages) {
            Lang.choose(tag); settle()
            val both = SettingsClarityShot.picture(rule.activity)
            save("keyboard-$tag", both)
            // The hints keep their words, not their buttons alone.
            val cancel = rule.onAllNodesWithText(Tx.s(R.string.menus_keyboard_cancel), useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue("$tag: the hint for B has lost its word", cancel.any { it.boundsInRoot.width > 10f })
        }
        TextEntry.request = null
    }

    @Test fun prism() {
        open("prism")
        save("prism", cut(top))
    }

    /** The theme packs on the card, without a card. */
    @Suppress("UNCHECKED_CAST")
    private fun packsAre(list: List<ThemePack>) {
        val f = ThemePacks::class.java.getDeclaredField("packs\$delegate").apply { isAccessible = true }
        (f.get(ThemePacks) as androidx.compose.runtime.MutableState<List<ThemePack>>).value = list
    }

    /**
     * Make it yours, Discover: theme packs passed with quick presses, one after another. Each comes on in one fade, the
     * wallpaper with everything else; a press while one is still coming on never cuts it short.
     */
    @Test fun looksPassedQuickly() {
        open("grid", motion = AnimationStyle.Minimal.id)
        val grounds = listOf(0xFFB03020, 0xFF2060C0, 0xFF309040, 0xFFD0A020, 0xFF8040B0, 0xFF20A0A0)
        val themes = listOf("oled", "paper")
        val packs = grounds.mapIndexed { i, c ->
            val b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(c.toInt()) }
            save("quick-wall-$i", b)
            val spec = BuiltInThemes.list.first { it.id == themes[i % 2] }.copy(id = "quick$i", rawName = "Pack $i", wallpaperTop = File(dir, "quick-wall-$i.png"))
            ThemePack("quick$i", dir, PackFormat.Tandem, "Pack $i", "", "", "1", spec, PackArt(emptyList(), emptyList(), emptyList()), null, emptyList(), false)
        }
        Studio.show(tab = Studio.Tab.Discover); settle(2000)
        packsAre(packs); settle(500)
        fun press(code: Int) { Studio.onKey(code, true, 0); Snapshot.sendApplyNotifications() }
        fun let(code: Int) { Studio.onKey(code, false, 0); Snapshot.sendApplyNotifications() }
        val down = android.view.KeyEvent.KEYCODE_DPAD_DOWN
        val right = android.view.KeyEvent.KEYCODE_DPAD_RIGHT
        var tries = 0
        while (Studio.focusedCard()?.key != "theme:quick0" && tries++ < 6) { press(down); let(down) }
        assertTrue("the packs are not on Discover: ${Studio.focusedCard()?.key}", Studio.focusedCard()?.key == "theme:quick0")
        settle(3000)
        assertTrue("the first pack is not tried on: ${Studio.trying}", Studio.trying == "theme:quick0")

        val faults = ArrayList<String>()
        val table = StringBuilder("run\tframe\ttrying\twall\tstep\n")
        // Frames between presses: slower than the rest a look waits for, so each lands on one that is coming on.
        for ((run, gap) in listOf(12, 22, 26, 31).withIndex()) {
            val film = ArrayList<Bitmap>()
            var last: Int? = null
            var on = 0
            val key = if (run % 2 == 0) right else android.view.KeyEvent.KEYCODE_DPAD_LEFT
            for (f in 0 until gap * 4 + 110) {
                if (f % gap == 0 && f / gap < 4) press(key)
                if (f % gap == 4 && f / gap < 4) let(key)
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); Thread.sleep(6)
                val whole = SettingsClarityShot.picture(rule.activity)
                // A place with nothing but wallpaper on it.
                val now = whole.getPixel(1800, 700)
                val step = last?.let { was -> listOf(16, 8, 0).maxOf { Math.abs((now shr it and 255) - (was shr it and 255)) } } ?: 0
                table.append("$run\t$f\t${Studio.trying}\t${Integer.toHexString(now)}\t$step\n")
                if (step > 0) on++
                if (step > 45) faults += "presses $gap frames apart, frame $f: the wallpaper jumped by $step"
                last = now
                if (f % 3 == 0 && film.size < 78) film += Bitmap.createBitmap(whole, 0, 0, 1920, 1080).let { t -> Bitmap.createScaledBitmap(t, 320, 180, true).also { t.recycle() } }
                whole.recycle()
            }
            if (on < 8) faults += "presses $gap frames apart: no fade was seen"
            if (Studio.trying != Studio.focusedCard()?.key) faults += "presses $gap frames apart: ${Studio.trying} is on, the highlight is on ${Studio.focusedCard()?.key}"
            val sheet = Bitmap.createBitmap(320 * 6, 182 * ((film.size + 5) / 6), Bitmap.Config.ARGB_8888)
            Canvas(sheet).apply { film.forEachIndexed { i, b -> drawBitmap(b, 320f * (i % 6), 182f * (i / 6), null); b.recycle() } }
            save("looks-quick-$gap", sheet)
        }
        // Kept while the next is still waiting: it stays kept, and nothing is tried on afterwards.
        press(right); let(right); rule.mainClock.advanceTimeBy(100)
        Studio.tapA(); settle(1500)
        if (Studio.trying != null) faults += "a look kept at once is tried on again: ${Studio.trying}"
        File(dir, "looks-quick.tsv").writeText(table.toString())
        packsAre(emptyList()); Charge.sample = null
        assertTrue(faults.take(20).joinToString("\n"), faults.isEmpty())
    }

    @Test fun wifi() {
        open("grid")
        SettingsSearch.show()
        for (q in listOf("wifi", "wi-fi", "network", "bluetooth")) { SettingsSearch.query = q; settle(); save("find-$q", cut(top)) }
        SettingsSearch.close()
    }

    @Test fun memoryLooking() {
        open("grid")
        MemoryPage.still = true; MemoryPage.rows = null; MemoryPage.info = null
        SystemUi.tab = SystemUi.MEMORY
        Nav.goNow(Route.Tool("system")); Snapshot.sendApplyNotifications()
        val seen = ArrayList<Bitmap>()
        repeat(4) { rule.mainClock.advanceTimeBy(130); rule.waitForIdle(); seen += SettingsClarityShot.picture(rule.activity).let { b -> Bitmap.createScaledBitmap(b, 1580, 540, true).also { b.recycle() } } }
        stack("memory-looking", seen)
        MemoryPage.still = false
    }
}
