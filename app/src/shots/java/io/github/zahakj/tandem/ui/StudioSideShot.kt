package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Make it yours on one screen that is wide: the options stand in a panel beside the home, which is shown whole and in
 * its own proportions; squarer screens keep them under it. Each size is pictured both ways.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class StudioSideShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "studio-side").apply { mkdirs() } }

    /** A screen in pixels and how many of them make a dp. */
    private class Screen(val name: String, val w: Int, val h: Int, val dense: Float, val font: Float = 1f)
    private val full = Screen("1920x1080", 1920, 1080, 2.25f)
    private val hd = Screen("1280x720", 1280, 720, 2f)
    private val small = Screen("854x480", 854, 480, 1.33f)
    private val four3 = Screen("640x480", 640, 480, 1f)
    private val square = Screen("720x720", 720, 720, 1.33f)
    private val large = Screen("1280x720-large", 1280, 720, 2f, 1.3f)

    private fun settle(ms: Int = 1200) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(6) }
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }
    private fun all(n: SemanticsNode): List<SemanticsNode> = n.children.flatMap { listOf(it) + all(it) }
    private fun tag(n: SemanticsNode): String? = n.config.getOrNull(SemanticsProperties.TestTag)
    private fun nodes(): List<SemanticsNode> = all(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
    private fun whole(n: SemanticsNode): Rect {
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        return root.layoutInfo.coordinates.localBoundingBoxOf(n.layoutInfo.coordinates, clipBounds = false)
    }

    private fun save(s: Screen, name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        val cut = Bitmap.createBitmap(b, 0, 0, s.w, s.h)
        File(dir, "${s.name}-$name.png").outputStream().use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cut.recycle(); b.recycle()
    }

    private fun key(code: Int) {
        ui { Studio.onKey(code, true, 0) }; settle(200)
        ui { Studio.onKey(code, false, 0) }; settle(200)
    }

    private fun open(s: Screen, lang: String, layout: String = "grid") {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        // One minute for every picture, the guide's.
        WallClock.now = { java.util.GregorianCalendar(2026, java.util.Calendar.DECEMBER, 20, 19, 41).timeInMillis }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = io.github.zahakj.tandem.data.Look(homeLayout = layout)) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        ScreenRoles.hasBottom = false
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(s.dense, s.font), LocalLibraryGuest provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size((s.w / s.dense).dp, (s.h / s.dense).dp).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                }
            }
        }
        settle(5000)
    }

    /** Coral in focus on Themes, then Icon art held on Parts: pictured, and in a panel checked. */
    private fun pages(s: Screen, mode: String, side: Boolean?, rtl: Boolean = false) {
        ui { Studio.show(tab = Studio.Tab.Discover, card = "theme:paper") }; settle(3000)
        // One card back is Coral, whichever way the language reads.
        key(if (rtl) android.view.KeyEvent.KEYCODE_DPAD_RIGHT else android.view.KeyEvent.KEYCODE_DPAD_LEFT); settle(4500)
        save(s, "$mode-themes")
        if (side != null) assertEquals("${s.name}: the options beside the home", side, Studio.side)
        if (side == true) {
            assertNotNull("${s.name}: Coral is not tried on the home", Studio.trying)
            val ns = nodes()
            val panel = whole(ns.first { tag(it) == "studio-panel" })
            val home = whole(ns.first { tag(it) == StudioStep.HOME })
            val share = panel.width / s.w
            assertTrue("${s.name}: the panel has $share of the width", share in 0.34f..0.5f)
            // (Its bounds are those inside its own margin.)
            val edge = 12f * s.dense
            assertTrue("${s.name}: the panel is not as tall as the screen ($panel)", panel.top <= edge && panel.bottom >= s.h - edge)
            if (rtl) assertTrue("${s.name}: the panel is not at the left ($panel)", panel.left <= edge)
            else assertTrue("${s.name}: the panel is not at the right ($panel)", panel.right >= s.w - edge)
            // The home whole beside it, in the screen's own proportions, in the middle of the height.
            assertTrue("${s.name}: the home $home runs under the panel $panel", if (rtl) home.left >= panel.right - 1f else home.right <= panel.left + 1f)
            assertTrue("${s.name}: the home $home leaves the screen", home.left >= 0f && home.right <= s.w && home.top >= 0f && home.bottom <= s.h)
            assertEquals("${s.name}: the home's proportions", s.w.toFloat() / s.h, home.width / home.height, 0.01f)
            assertEquals("${s.name}: the home is not in the middle of the height", s.h / 2f, (home.top + home.bottom) / 2f, s.h * 0.04f)
            assertTrue("${s.name}: fewer than two lines of cards (${ns.count { tag(it) == "side-cell" }} cards)", ns.count { tag(it) == "side-cell" } >= 4)
            for (t in listOf("side-cell", "side-tab", "side-hints")) for (n in ns.filter { tag(it) == t }) {
                val b = whole(n)
                assertTrue("${s.name}: a $t $b runs out of the panel $panel", b.left >= panel.left - 0.5f && b.right <= panel.right + 0.5f)
            }
        }
        ui { Studio.tapB() }; settle(1500)
        ui { Studio.show(spot = "tiles", knob = "Icon art") }; settle(2000)
        if (side == true) save(s, "$mode-board")
        ui { Studio.tapKnob("Icon art") }; settle(3000)
        save(s, "$mode-icon-art")
        if (side == true) {
            // Down goes a line of two, Up comes back.
            val was = Studio.option
            key(android.view.KeyEvent.KEYCODE_DPAD_DOWN); settle(1500)
            assertEquals("${s.name}: Down a line", was + Studio.SIDE_COLUMNS, Studio.option)
            key(android.view.KeyEvent.KEYCODE_DPAD_UP); settle(1500)
            assertEquals("${s.name}: Up a line", was, Studio.option)
        }
        ui { Studio.tapB() }; settle(1500)
        ui { Studio.show(tab = Studio.Tab.Discover) }; settle(800)
    }

    private fun both(s: Screen, side: Boolean) {
        open(s, "en")
        ui { StudioFit.under = true }; settle(800)
        pages(s, "before", null)
        ui { StudioFit.under = false }; settle(2500)
        pages(s, "after", side)
    }

    @Test fun fullHd() = both(full, true)
    @Test fun hd() = both(hd, true)
    @Test fun small() = both(small, true)
    @Test fun fourToThree() = both(four3, false)
    @Test fun square() = both(square, false)

    @Test fun arabic() {
        open(hd, "ar")
        pages(hd, "ar", true, rtl = true)
    }

    /** Nothing of the panel runs out of it, and no cell is cut by the panel's foot. */
    private fun inside(s: Screen, where: String) {
        val ns = nodes()
        val panel = ns.firstOrNull { tag(it) == "studio-panel" }?.let(::whole) ?: return
        for (n in ns.filter { tag(it) in setOf("side-cell", "side-tab", "side-hints", "side-in-use") }) {
            val b = whole(n)
            assertTrue("${s.name} $where: ${tag(n)} $b runs out of the panel $panel", b.left >= panel.left - 0.5f && b.right <= panel.right + 0.5f && b.top >= panel.top - 0.5f && b.bottom <= panel.bottom + 0.5f)
        }
        val hints = ns.firstOrNull { tag(it) == "side-hints" }?.let(::whole)
        if (hints != null) for (n in ns.filter { tag(it) == "side-cell" }) assertTrue("${s.name} $where: a cell runs under the hints", whole(n).bottom <= hints.top + 0.5f)
    }

    /** No line of the panel ends in an ellipsis. */
    private fun whole(s: Screen, where: String) {
        val panel = nodes().firstOrNull { tag(it) == "studio-panel" } ?: return
        for (n in all(panel)) n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.let { get ->
            val out = ArrayList<androidx.compose.ui.text.TextLayoutResult>(); get.action?.invoke(out)
            out.firstOrNull()?.let { r -> assertTrue("${s.name} $where: cut short: ${r.layoutInput.text}", (0 until r.lineCount).none { r.isLineEllipsized(it) }) }
        }
    }

    /** The pickers with forms of their own, the colour wheel, every tab and the leave question, in the panel. */
    private fun others(s: Screen, lang: String) {
        val pre = "other-$lang"
        open(s, lang, "console")
        assertTrue("${s.name}: no panel", run { ui { Studio.show() }; settle(2500); Studio.side })
        for ((spot, knob) in listOf("dock" to DockPicker.ROW, "topbar" to BarPicker.ROW)) {
            ui { Studio.show(spot = spot, knob = knob) }; settle(2000)
            ui { Studio.tapKnob(knob) }; settle(2500)
            save(s, "$pre-$spot"); inside(s, spot)
            assertTrue("${s.name} $spot: no cells in the panel", nodes().any { tag(it) == "side-cell" || tag(it)?.startsWith("bar-icon:") == true })
            ui { Studio.tapB() }; settle(1200)
        }
        ui { Studio.show(spot = "tiles") }; settle(1500)
        ui { Studio.tapKnob(RowPicker.ROW) }; settle(2500)
        assertTrue("${s.name}: the home rows are not held", Studio.holdsRows)
        save(s, "$pre-rows"); inside(s, "rows")
        // Every row's name is there, whole.
        val names = nodes().filter { tag(it)?.startsWith("row-line:") == true }
        assertTrue("${s.name}: no rows listed", names.isNotEmpty())
        for (n in names) assertTrue("${s.name}: a row has no name", all(n).any { (it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: "").isNotBlank() && whole(it).width > 40f })
        ui { Studio.tapHomeRow(RowPicker.ADD) }; settle(1500)
        assertTrue("${s.name}: the page of rows to add is not open", RowPicker.page != RowPicker.Page.Rows)
        save(s, "$pre-rows-add"); inside(s, "rows add")
        ui { Studio.tapB() }; settle(900)
        ui { if (Studio.holdsRows) Studio.tapB() }; settle(1200)
        for (tab in Studio.Tab.entries) {
            ui { Studio.show(tab = tab) }; settle(2200); save(s, "$pre-" + tab.name.lowercase()); inside(s, tab.name); whole(s, tab.name)
            // Down walks to the last thing of the page and Up back to the first: nothing is out of reach.
            if (tab == Studio.Tab.Tune || tab == Studio.Tab.Share) {
                val n = Studio.rows().size
                repeat(n - 1) { key(android.view.KeyEvent.KEYCODE_DPAD_DOWN) }
                assertEquals("${s.name} ${tab.name}: Down to the last", n - 1, Studio.knob)
                inside(s, tab.name + " last")
                assertTrue("${s.name} ${tab.name}: the last knob is not in view", nodes().count { tag(it) == "side-cell" } > 0)
                repeat(n - 1) { key(android.view.KeyEvent.KEYCODE_DPAD_UP) }
                assertEquals("${s.name} ${tab.name}: Up to the first", 0, Studio.knob)
            }
            if (tab == Studio.Tab.Setups) {
                val n = StudioLooks.setups().size
                repeat(n) { key(android.view.KeyEvent.KEYCODE_DPAD_RIGHT) }
                key(android.view.KeyEvent.KEYCODE_DPAD_DOWN); settle(800); save(s, "$pre-setups-down"); inside(s, "setups down")
            }
        }
        // The first dial and the colour wheel, wherever they are.
        fun find(what: (SettingRow) -> Boolean): SettingRow? {
            for (p in Studio.spots().map { it.id }.plus(null as String?)) {
                ui { if (p != null) Studio.show(spot = p) else Studio.show(tab = Studio.Tab.Tune) }; settle(1200)
                Studio.rows().firstOrNull(what)?.let { return it }
            }
            return null
        }
        val dial = find { it.options == null && it.onLeft != null && it.onRight != null }
        assertTrue("${s.name}: no dial anywhere", dial != null)
        ui { Studio.tapKnob(dial!!.en) }; settle(2200); save(s, "$pre-dial"); inside(s, "dial")
        ui { Studio.tapB() }; settle(1200)
        val colour = find { it.en == "Accent color" }
        assertTrue("${s.name}: no Accent color", colour != null)
        ui { Studio.tapKnob("Accent color") }; settle(2000); save(s, "$pre-colours"); inside(s, "colours")
        // Down walks the swatches a line at a time.
        val o = Studio.option
        key(android.view.KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("${s.name}: Down in the swatches", o + Studio.SIDE_COLUMNS, Studio.option)
        ui { colour!!.pickerExtra!!.second() }; settle(2000)
        assertTrue("${s.name}: the wheel is not open", ColourPicker.open)
        save(s, "$pre-colour"); inside(s, "colour")
        // The whole wheel and its buttons are on the screen.
        val picker = nodes().first { tag(it) == "colour-panel" }
        val box = whole(picker)
        assertTrue("${s.name}: the colour picker $box runs off the screen", box.left >= 0f && box.top >= 0f && box.right <= s.w + 0.5f && box.bottom <= s.h + 0.5f)
        assertTrue("${s.name}: the colour picker is cut", picker.boundsInRoot.height >= box.height - 1f)
        ui { ColourPicker.cancel() }; settle(1000)
        ui { if (Studio.level == Studio.Level.Adjust) Studio.tapB() }; settle(1200)
        ui { Store.updateSettings { it.copy(look = it.look.copy(accent = "#FF8866")) } }; settle(800)
        ui { Studio.show(tab = Studio.Tab.Parts) }; settle(800)
        ui { Studio.close() }; settle(2500)
        save(s, "$pre-leave")
        assertTrue("${s.name}: no leave question", Studio.leaving)
        val answers = nodes().filter { tag(it) == "leave-answer" }
        assertEquals("${s.name}: three answers", 3, answers.size)
        val panel = whole(nodes().first { tag(it) == "studio-panel" })
        for (a in answers) { val b = whole(a); assertTrue("${s.name}: an answer $b runs out of the panel $panel", b.left >= panel.left && b.right <= panel.right && b.top >= panel.top && b.bottom <= panel.bottom) }
        for (n in nodes().filter { tag(it) == "leave-answer" }.flatMap { all(it) }) n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.let { get ->
            val out = ArrayList<androidx.compose.ui.text.TextLayoutResult>(); get.action?.invoke(out)
            out.firstOrNull()?.let { r -> assertTrue("${s.name}: an answer is cut: ${r.layoutInput.text}", r.lineCount == 1 && !r.isLineEllipsized(0)) }
        }
        key(android.view.KeyEvent.KEYCODE_DPAD_DOWN); assertEquals("${s.name}: Down to the second answer", 1, Studio.leaveAt)
        key(android.view.KeyEvent.KEYCODE_DPAD_DOWN); assertEquals(2, Studio.leaveAt)
        key(android.view.KeyEvent.KEYCODE_DPAD_UP); assertEquals(1, Studio.leaveAt)
        ui { Studio.leaveWith(1) }; settle(1500)
    }

    /** A finger does what the buttons do: a card, a tab, a knob, an option, an answer. */
    @Test fun touch() {
        open(hd, "en")
        ui { Studio.show(tab = Studio.Tab.Discover) }; settle(2500)
        assertTrue("no panel", Studio.side)
        fun tap(tag: String, i: Int) { rule.onAllNodesWithTag(tag, useUnmergedTree = true)[i].performClick(); settle(1500) }
        tap("side-cell", 1)
        assertTrue("a touch on the second card does not move the highlight there: ${Studio.cardAt}", Studio.cardAt.values.contains(1))
        tap("side-tab", 1)
        assertEquals("a touch on the second tab", Studio.Tab.Parts, Studio.tab)
        tap("side-tab", Studio.Tab.Tune.ordinal)
        assertEquals("a touch on the Fine-tune tab", Studio.Tab.Tune, Studio.tab)
        val rows = Studio.rows()
        tap("side-cell", 1)
        assertEquals("a touch on the second knob", rows[1].en, Studio.row()?.en)
        if (rows[1].options != null) {
            assertEquals("a touched knob opens", Studio.Level.Adjust, Studio.level)
            tap("side-cell", 1)
            assertEquals("a touch on the second option", 1, Studio.option)
            ui { Studio.tapB() }; settle(1200)
        }
        ui { Store.updateSettings { it.copy(look = it.look.copy(accent = "#FF8866")) } }; settle(800)
        ui { Studio.show(tab = Studio.Tab.Parts) }; settle(800)
        ui { Studio.close() }; settle(2500)
        assertTrue("no leave question", Studio.leaving)
        tap("leave-answer", 2)
        assertTrue("Keep Editing by touch leaves the Studio open", Studio.open && !Studio.leaving)
        ui { Studio.close() }; settle(2000)
        tap("leave-answer", 1)
        assertTrue("Do not save by touch closes", !Studio.open)
    }

    @Test fun theOthers() = others(hd, "en")
    @Test fun theOthersLargeText() = others(large, "en")
    @Test fun theOthersArabic() = others(hd, "ar")
    @Test fun theOthersArabicLargeText() = others(large, "ar")

    /** At the limit it is one or the other, by the room there is: never a panel the words do not fit. */
    @Test fun theLimit() {
        assertNull(StudioFit.side(640.dp, 480.dp, 1f))
        assertNull(StudioFit.side(540.dp, 540.dp, 1f))
        assertNull(StudioFit.side(480.dp, 854.dp, 1f))
        assertNotNull(StudioFit.side(720.dp, 480.dp, 1f))
        assertNotNull(StudioFit.side(640.dp, 400.dp, 1f))
        assertEquals(280f, StudioFit.side(640.dp, 360.dp, 1f)!!.value, 0.01f)
        assertEquals(384f, StudioFit.side(960.dp, 540.dp, 1f)!!.value, 0.01f)
        // Large text needs a wider panel; a screen too narrow for it and half a home keeps the deck under the home.
        assertEquals(322f, StudioFit.side(640.dp, 360.dp, 1.3f)!!.value, 0.01f)
        assertNull(StudioFit.side(560.dp, 360.dp, 1.3f))
        // Just under and just over the limit of the shape.
        assertNull(StudioFit.side(695.dp, 480.dp, 1f))
        assertNotNull(StudioFit.side(697.dp, 480.dp, 1f))
    }

    @After fun back() {
        StudioFit.under = false
        WallClock.now = { System.currentTimeMillis() }
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        ScreenRoles.hasBottom = true
        Lang.choose("en")
    }
}
