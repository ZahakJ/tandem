package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OwnPlace
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Bar icons by pad and by finger, frame by frame; and Tandem's own apps on every home, with their Y menu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class BarPickerShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "one-place").apply { mkdirs() }
    private var wide = 0
    private var tall = 0

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(6) }
    }
    /** No draft stays open behind a test: the next one's stores would keep nothing, and leaving it would bring this one's back. */
    @org.junit.After fun noDraftLeft() {
        Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
        io.github.zahakj.tandem.data.Draft.discard(); io.github.zahakj.tandem.data.Draft.end()
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        val cut = Bitmap.createBitmap(b, 0, 0, wide, tall)
        File(dir, "$name.jpg").apply { parentFile!!.mkdirs() }.outputStream().use { cut.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (cut !== b) cut.recycle()
        b.recycle()
    }

    /** Two screens, or one of [w] by [h] px. */
    private fun open(lang: String = "en", layout: String = "grid", w: Int = 0, h: Int = 0, dense: Float = 369f / 320f, font: Float = 1f) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        WallClock.now = { java.util.GregorianCalendar(2026, java.util.Calendar.DECEMBER, 20, 19, 41).timeInMillis }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = io.github.zahakj.tandem.data.Look(homeLayout = layout)) }
        HomeStore.updateSettings { it.copy(dock = null, showDock = true) }
        IconGridStore.update { io.github.zahakj.tandem.data.IconGridConfig(own = 9) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); IconGrid.openFolder = null; TextEntry.request = null; Panels.closeAppMenu()
        while (Nav.back()) Unit
        Nav.route = Route.Home
        ScreenRoles.hasBottom = w == 0
        wide = if (w == 0) 1580 else w; tall = if (w == 0) 540 else h
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(dense, font), LocalLibraryGuest provides true) {
                val d = LocalDensity.current
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size(with(d) { (if (w == 0) 960 else w).toDp() }, with(d) { tall.toDp() }).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1); ToastCard() } } }
                    }
                    if (w == 0) Box(Modifier.size(with(d) { 620.toDp() }, with(d) { tall.toDp() }).clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(6000)
    }

    private fun hold() {
        ui { Studio.show(spot = "topbar") }; settle(2000)
        ui { Studio.tapKnob(BarPicker.ROW) }; settle(2000)
        assertTrue("held", Studio.holdsBar)
    }

    private fun down(code: Int, repeat: Int = 0) = ui { Studio.onKey(code, true, repeat) }
    private fun up(code: Int) = ui { Studio.onKey(code, false, 0) }
    private fun key(code: Int) { down(code); up(code); settle(900) }

    /** None of Tandem's own apps goes about with the gear of Settings, and Start, where every one of them is, has them all. */
    @Test fun everyAppHasItsOwnIcon() {
        val ids = io.github.zahakj.tandem.data.OwnPlaces.ALL
        assertEquals("a glyph each", ids.size, ids.map(SystemBar::glyph).distinct().size)
        assertEquals("a colour each", ids.size, ids.map(SystemBar::tone).distinct().size)
        // System has its own row in Start.
        assertEquals(ids.toSet() - "system", (SystemBar.ids + SystemBar.tools).toSet())
    }

    /** Pad: along the bar, a held direction, down to the shelf, put back up. Finger: from the shelf to the bar and off again. */
    @Test fun film() {
        open()
        hold()
        // From the first icon: the board remembers where the highlight was.
        repeat(8) { key(KeyEvent.KEYCODE_DPAD_UP); key(KeyEvent.KEYCODE_DPAD_LEFT) }
        assertEquals(SystemBar.shownIds().first(), BarPicker.at)
        save("two-screens-held")
        var n = 0
        fun frames(count: Int) = repeat(count) {
            rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); Snapshot.sendApplyNotifications()
            save("film/%04d".format(n++))
        }
        val before = SystemBar.shownIds()
        frames(6)
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        frames(1)
        assertEquals("the highlight answers in the next frame", before[1], BarPicker.at)
        up(KeyEvent.KEYCODE_DPAD_RIGHT); frames(12)
        ui { Studio.tapA() }; frames(14)
        assertTrue("in the hand", BarPicker.held)
        // Held down: a repeat every three frames.
        for (r in 0..3) { down(KeyEvent.KEYCODE_DPAD_RIGHT, r); frames(3) }
        up(KeyEvent.KEYCODE_DPAD_RIGHT); frames(24)
        assertEquals("the home waits until it is put down", before, SystemBar.shownIds())
        ui { Studio.tapA() }; frames(26)
        assertEquals(before[1], SystemBar.shownIds().last())
        ui { Studio.tapA() }; frames(8)
        down(KeyEvent.KEYCODE_DPAD_DOWN); up(KeyEvent.KEYCODE_DPAD_DOWN); frames(26)
        save("two-screens-carried")
        ui { Studio.tapA() }; frames(24)
        assertEquals("taken off: only in Start", setOf(OwnPlace.Start), OwnApps.places(before[1]))
        // From the shelf it rises into the bar.
        ui { Studio.tapA() }; frames(26)
        ui { Studio.tapB() }; frames(24)
        assertEquals("put back", setOf(OwnPlace.Start), OwnApps.places(before[1]))
        assertTrue("B only let go of it", Studio.holdsBar)
        // A finger.
        val from = BarPicker.fit!!.spots.getValue("themes"); val to = BarPicker.fit!!.spots.getValue(SystemBar.shownIds()[1])
        val d = 369f / 320f
        val by = Offset((to.x - from.x) * d, (to.y - from.y) * d)
        val board = Offset(from.x * d, from.y * d)
        rule.onNodeWithTag("bar-board", useUnmergedTree = true).performTouchInput { down(board) }
        frames(2)
        var at = Offset.Zero
        for (i in 1..20) {
            val next = Offset(by.x * i / 20, by.y * i / 20)
            val step = next - at; at = next
            rule.onNodeWithTag("bar-board", useUnmergedTree = true).performTouchInput { moveBy(step) }
            frames(1)
        }
        assertEquals("the icon it was put on, not the one beside", "themes", BarPicker.at)
        frames(10)
        assertTrue("the finger carries it", BarPicker.finger != null && BarPicker.board.place("themes") == OwnPlace.Bar)
        rule.onNodeWithTag("bar-board", useUnmergedTree = true).performTouchInput { up() }
        frames(30)
        assertTrue("in the bar", "themes" in SystemBar.shownIds())
        assertTrue("a draft until saved", Studio.dirty)
        ui { Studio.tapB() }; settle()
        ui { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }; settle()
        assertEquals("not saved: as it was", before, SystemBar.shownIds())
    }

    private fun one(name: String, lang: String, w: Int, h: Int, dense: Float, font: Float = 1f) {
        open(lang, "grid", w, h, dense, font)
        HomeStore.updateSettings { it.copy(dock = listOf("tandem:handbook", "tandem:settings")) }
        hold()
        save("one-$name-$lang")
        // To Settings in the dock, and up into the bar with it.
        ui { BarPicker.tap("settings") }; settle(1200)
        assertTrue("Settings went from the dock to the bar", OwnApps.places("settings") == setOf(OwnPlace.Bar))
        ui { Studio.tapA() }; settle(900); key(KeyEvent.KEYCODE_DPAD_DOWN)
        save("one-$name-$lang-carried")
    }

    @Test fun oneScreen() = one("wide", "en", 1280, 720, 2f)
    @Test fun oneScreenArabic() = one("wide", "ar", 1280, 720, 2f)
    @Test fun oneScreenLarge() = one("wide-large", "fr", 1280, 720, 2f, 1.3f)
    @Test fun fourToThree() = one("4x3", "en", 640, 480, 1f)
    @Test fun small() = one("480", "ja", 854, 480, 1.33f)

    /** On every home Play next is there, takes the highlight, and Y › Place takes it to the dock or the bar, and back. */
    private fun homes(name: String, w: Int, h: Int, dense: Float) {
        open("en", "grid", w, h, dense)
        val wrong = ArrayList<String>()
        for (layout in StudioPlan.layouts) {
            ui {
                Store.updateSettings { it.copy(look = io.github.zahakj.tandem.data.Look(homeLayout = layout)) }
                HomeStore.updateSettings { it.copy(dock = null) }
                IconGridStore.update { io.github.zahakj.tandem.data.IconGridConfig(own = 9, order = listOf("tandem:upnext")) }
                FocusMemory.remember(Route.Home.key, "tandem:upnext")
                if (layout == "carousel") CarouselMode.reel = "apps"
                Nav.focusTick++
            }
            settle(3000)
            save("home-$name-$layout")
            val spot = if (layout == "list") OwnPlace.Bar else OwnPlace.Home
            if (OwnApps.places("upnext") != setOf(spot)) wrong += "$layout: ${OwnApps.places("upnext")}"
            for (id in OwnApps.bar()) if (OwnApps.places(id).size != 1) wrong += "$layout: $id stands twice"
            val ctx = rule.activity
            val menu = OwnApps.placeAction(ctx, "upnext")
            for (c in menu.choices.orEmpty()) {
                ui { c.pick() }; settle(700)
                val now = OwnApps.placeAction(ctx, "upnext").choices.orEmpty().filter { it.selected }.map { it.label }
                if (now != listOf(c.label)) wrong += "$layout: ${c.label} chosen, it is in $now"
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun homesOnTwoScreens() = homes("two", 0, 0, 369f / 320f)
    @Test fun homesOnOneScreen() = homes("one", 1280, 720, 2f)

    private fun press(code: Int) {
        val t = android.os.SystemClock.uptimeMillis()
        val up = code == KeyEvent.KEYCODE_DPAD_UP
        // Along the bar the way in stays open: under the test's clock its gate is asked again between one icon letting go and
        // the next having it, which a handheld doesn't do (walked there from end to end, both ways).
        val along = TopBarFocus.held && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)
        ui { TopBarFocus.up(up || along); for (act in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) rule.activity.window.decorView.dispatchKeyEvent(KeyEvent(t, t, act, code, 0)) }
        settle(100); ui { TopBarFocus.up(false) }
        settle(500)
    }

    /** Y on an icon in the bar and on a tile: the menu with its places. */
    @Test fun menus() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        open()
        // By the buttons, as a player gets there: up to the bar, along all of it and back to Journal; then what Y does there (MainActivity).
        val bar = SystemBar.shownIds().map { "tandem:$it" }
        val said = ArrayList<String>()
        fun step(code: Int) { press(code); said += "${KeyEvent.keyCodeToString(code).substringAfterLast('_')}: ${Panels.focusedApp}, ${io.github.zahakj.tandem.Selection.current}, held ${TopBarFocus.held}, page ${FocusMemory.get(Route.Home.key)}\n" }
        for (i in 1..4) if (!TopBarFocus.held) step(KeyEvent.KEYCODE_DPAD_UP)
        for (i in bar) if (Panels.focusedApp != bar.first()) step(KeyEvent.KEYCODE_DPAD_LEFT)
        val at = arrayListOf(Panels.focusedApp)
        for (i in 1 until bar.size) { step(KeyEvent.KEYCODE_DPAD_RIGHT); at += Panels.focusedApp }
        save("bar-end")
        File(dir, "bar-walk.txt").writeText(said.joinToString(""))
        assertEquals("$said", bar, at)
        for (i in bar) if (Panels.focusedApp != "tandem:journal") step(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("$said", "tandem:journal", Panels.focusedApp)
        ui { TopBarFocus.returnTo = "journal"; Panels.openAppMenu("tandem:journal") }; settle(2500)
        save("menu-bar")
        // To the home from there: the menu closes, and the highlight is on the app where it stands now.
        fun go(to: OwnPlace) { ui { OwnApps.placeAction(rule.activity, "journal").choices!!.first { it.label == OwnApps.name(to) }.pick() }; settle(3500) }
        go(OwnPlace.Home); save("menu-to-home")
        assertEquals(null, Panels.appMenu)
        assertEquals("tandem:journal", FocusMemory.get(Route.Home.key))
        ui { IconGrid.openMenu("tandem:journal", null) }; settle(2500)
        go(OwnPlace.Bar); save("menu-to-bar")
        assertEquals(null, IconGrid.menu)
        assertTrue("the highlight is in the bar", TopBarFocus.held && Panels.focusedApp == "tandem:journal")
        ui { FocusMemory.remember(Route.Home.key, "tandem:upnext"); Nav.focusTick++ }; settle()
        ui { IconGrid.openMenu("tandem:upnext", null) }; settle(2500)
        save("menu-tile")
        assertFalse(OwnApps.placeAction(rule.activity, "upnext").choices.isNullOrEmpty())
    }

    /** Move right and left from the menu of an icon in the bar and in the dock: what is lifted stays that icon and goes along with it. */
    @Test fun movedAlong() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        open()
        val ctx = rule.activity
        fun lifted(): Bitmap {
            val r = ActionMenu.lifted!!
            val b = SettingsClarityShot.picture(ctx)
            // Its middle: the edge has the blurred screen beside it.
            val side = (r.width * 0.5f).toInt()
            return Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (r.center.x - side / 2).toInt(), (r.center.y - side / 2).toInt(), side, side), 24, 24, true).also { b.recycle() }
        }
        fun apart(a: Bitmap, b: Bitmap): Int {
            var sum = 0
            for (y in 0 until 24) for (x in 0 until 24) for (s in intArrayOf(0, 8, 16)) sum += kotlin.math.abs((a.getPixel(x, y) shr s and 255) - (b.getPixel(x, y) shr s and 255))
            return sum / (24 * 24 * 3)
        }
        fun along(where: String, id: String, by: Int) {
            val was = lifted(); val x = ActionMenu.lifted!!.center.x
            ui { assertTrue("$where: it can go along", OwnApps.along(ctx, id, by)) }
            var n = 0
            repeat(16) { rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); Snapshot.sendApplyNotifications(); save("$where/%s%02d".format(if (by > 0) "right" else "left", n++))
                val d = apart(was, lifted()); assertTrue("$where: another icon in frame $n of the way ($d apart)", d < 14) }
            settle(800)
            save("menu-$where-" + if (by > 0) "right" else "left")
            assertTrue("$where: it went along, from $x to ${ActionMenu.lifted!!.center.x}", (ActionMenu.lifted!!.center.x - x) * by > 20f)
            val d = apart(was, lifted())
            assertTrue("$where: still the same icon lifted ($d apart)", d < 14)
        }
        val id = SystemBar.shownIds()[1]
        ui { TopBarFocus.returnTo = id }
        for (i in 1..4) if (!TopBarFocus.held) press(KeyEvent.KEYCODE_DPAD_UP)
        for (i in 0..9) if (Panels.focusedApp != "tandem:${SystemBar.shownIds().first()}") press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("tandem:$id", Panels.focusedApp)
        ui { TopBarFocus.returnTo = id; Panels.openAppMenu("tandem:$id") }; settle(2500)
        save("menu-bar-start")
        along("bar", id, 1); along("bar", id, -1)
        // All the way along with Move right: it stays under the highlight. Opened again there, it isn't offered.
        val rows = "appmenu:tandem:$id:main"
        ui { Panels.closeAppMenu() }; settle()
        ui { TopBarFocus.returnTo = id; Panels.openAppMenu("tandem:$id") }; settle(2500)
        for (i in 0..5) if (FocusMemory.holder(rows) != "right") press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("right", FocusMemory.holder(rows))
        repeat(9) { ui { OwnApps.along(ctx, id, 1) } }; settle(2000)
        assertEquals(id, SystemBar.shownIds().last())
        assertEquals("the highlight stays", "right", FocusMemory.holder(rows))
        ui { Panels.closeAppMenu() }; settle(1500)
        ui { TopBarFocus.returnTo = id; Panels.openAppMenu("tandem:$id") }; settle(2500)
        save("menu-bar-end")
        assertEquals(listOf("left"), OwnApps.moveActions(ctx, id, MoveWays()).map { it.id })
        ui { Panels.closeAppMenu() }; settle()
        val (a, b) = SystemBar.shownIds().filter { it != "settings" }.take(2)
        ui { OwnApps.move(ctx, a, OwnPlace.Dock); OwnApps.move(ctx, b, OwnPlace.Dock) }; settle()
        ui { FocusMemory.remember(Route.Home.key, "app:tandem:$a"); TopBarFocus.returnTo = null; Nav.focusTick++ }; settle(2500)
        assertEquals("the dock has the highlight", "tandem:$a", Panels.focusedApp)
        ui { Panels.openAppMenu("tandem:$a") }; settle(2500)
        save("menu-dock-start")
        along("dock", a, 1); along("dock", a, -1)
    }
}
