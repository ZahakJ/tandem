package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Bindings
import io.github.zahakj.tandem.Chords
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GroupTarget
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ControllerStore
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import kotlin.math.abs

/**
 * The short ways there, in Tandem itself on both screens (the bottom one beside the top one): a Y menu's list goes
 * round on a fresh press and stops at its ends on a held one, the left stick's click opens search wherever nothing
 * else has it, its hint fits the other screen in every language, and the Home button closes Play next, the Journal,
 * Achievements and Stats with whatever they had open. Pictures and the numbers in `reach/`. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class QuickReachShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "reach").apply { mkdirs() } }
    private val log = StringBuilder()

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }
    }

    private fun shot() = SettingsClarityShot.picture(rule.activity)

    private fun save(name: String) {
        val b = shot()
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }

    private fun games(): List<Game> = Libraries.all.orEmpty().flatMap { it.games }

    /** The screens the other way round: the home, and what opens over it, on the narrow one. */
    private var swapped = false

    private fun open(layout: String, tag: String = "en", more: () -> Unit = {}) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = layout, swapScreens = swapped)) }
        ControllerStore.setBindings(Bindings.defaults)
        Chords.reset()
        more()
        // Nothing left open by the test before.
        Places.closeAll(); ChoicePicker.close(); PlaySessions.close(); StatusSorter.close()
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; IconGrid.menu = null
        IconGrid.moving = null; IconGrid.selecting = null; TextEntry.request = null; TopBarFocus.returnTo = null; Toasts.message = null
        Nav.menuFor = null; Nav.groupMenu = false; Nav.search = false
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Nav.focusTick++
        Selection.current = Selected.Home
        Nav::class.java.getDeclaredField("lastGo").apply { isAccessible = true }.setLong(Nav, 0L)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { if (swapped) BottomContent() else Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swapped) Box(Modifier.fillMaxSize()) { Main(1) } else BottomContent() } }
                    }
                }
            }
        }
        settle(6000)
    }

    private fun layout(id: String) {
        ui { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = id)) }; Nav.focusTick++ }
        settle(3000)
    }

    private fun done(name: String) {
        File(dir, "$name.txt").writeText(log.toString())
        ui {
            ControllerStore.setBindings(Bindings.defaults); Chords.reset()
            Places.closeAll(); Nav.closeOverlays(); GameEditor.close(); IconGrid.menu = null; IconGrid.openFolder = null
        }
    }

    /** A key as the controller sends it; [repeat] above 0 is the button still held. */
    private fun press(code: Int, repeat: Int = 0, up: Boolean = true) {
        val on = rule.activity
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            on.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, repeat, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
            if (up) on.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle(500)
    }

    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    private val a = KeyEvent.KEYCODE_BUTTON_A

    private var clock = 1000L

    /** A controller button through the bindings (Chords.kt), as the activity feeds it: down at once, up [held] ms later. */
    private fun button(code: Int, held: Long = 40, release: Boolean = true) {
        ui { Chords.onKey(KeyEvent(clock, clock, KeyEvent.ACTION_DOWN, code, 0), code) }
        clock += held
        if (release) { ui { Chords.onKey(KeyEvent(clock - held, clock, KeyEvent.ACTION_UP, code, 0), code) }; clock += 200 }
        settle(600)
    }

    private fun letGo(code: Int) { ui { Chords.onKey(KeyEvent(clock, clock, KeyEvent.ACTION_UP, code, 0), code) }; clock += 200; settle(600) }

    private val l3 = KeyEvent.KEYCODE_BUTTON_THUMBL

    // --- The game menu goes round ------------------------------------------------------------------------------------

    /**
     * Y on a game: Up on Play is the last row and Up again Edit game, which opens on Art: Y, Up, Up, A. A held D-pad
     * stops at both ends.
     */
    @Test fun gameMenuGoesRound() {
        open("console")
        val g = games().first()
        val route = "menu:${g.key}:main"
        fun at() = FocusMemory.get(route)
        fun menu() { ui { GameEditor.close(); Selection.current = Selected.GameItem(g); Nav.openMenu(g) }; settle(2000) }
        menu()
        assertEquals("the menu opens on Play", "play", at())
        // As it was: Down, row by row.
        var downs = 0
        while (at() != "edit" && downs < 30) { press(down); downs++ }
        assertEquals("edit", at())
        save("menu-before")
        log.append("to Edit game with Down alone: Y, $downs x Down, A = ${downs + 2} presses\n")
        press(down); assertEquals("the last row", "studio", at())
        // Down on the last row is the first.
        press(down); assertEquals("play", at())
        // Now: Y, Up, Up, A.
        menu(); assertEquals("play", at())
        press(up); assertEquals("Up on the first row is the last", "studio", at())
        save("menu-up-once")
        press(up); assertEquals("edit", at())
        save("menu-after")
        press(a); settle(2500)
        assertEquals("Edit game opened", g.key, GameEditor.editing?.key)
        assertEquals("on Art", GameEditSection.Art, GameEditor.section)
        assertNull(Nav.menuFor)
        save("menu-edit-on-art")
        log.append("now: Y, Up, Up, A = 4 presses\n")
        assertTrue("it was a longer way before ($downs)", downs + 2 > 4)
        // Held: the highlight stops at each end.
        menu(); assertEquals("play", at())
        for (r in 1..6) { press(up, repeat = r, up = false); assertEquals("a held Up stays on the first row (repeat $r)", "play", at()) }
        press(up, repeat = 7)
        press(down)
        for (r in 1..40) press(down, repeat = r, up = false)
        assertEquals("a held Down runs to the last row and stays", "studio", at())
        press(down, repeat = 41)
        assertEquals("studio", at())
        // Let go and pressed again, it goes round.
        press(down); assertEquals("play", at())
        ui { Nav.closeMenus() }; settle()
        done("menu")
    }

    /** The same list in every other Y menu: a system's, its More page, and the icon grid's card. */
    @Test fun everyMenuGoesRound() {
        open("grid")
        val platform = Libraries.all.orEmpty().first().platform.id
        ui { Nav.openGroupMenu(GroupTarget.System(platform)) }; settle(2000)
        fun at(page: String) = FocusMemory.get("groupmenu:$page")
        val first = at("main")
        assertNotNull(first)
        press(up)
        val last = at("main")
        assertTrue("Up on the first row of a system's menu went nowhere", last != first)
        save("group-menu-last")
        press(down); assertEquals(first, at("main"))
        for (r in 1..4) { press(up, repeat = r, up = false); assertEquals(first, at("main")) }
        press(up, repeat = 5)
        // Its More group, Back row and all.
        press(up); assertEquals("more", at("main"))
        press(a); settle(1500)
        assertEquals("back", at("group:more"))
        press(up)
        val end = at("group:more")
        assertTrue("Up on Back went nowhere", end != "back")
        press(down); assertEquals("back", at("group:more"))
        log.append("system menu: $first .. $last, more: back .. $end\n")
        ui { Nav.closeMenus() }; settle()
        // The icon grid's card: Edit is its last row, so Y, Up, A.
        val g = games().first()
        val key = "game:${g.key}"
        val route = IconGrid.MENU_ROUTE + ":lift::" + key + ":main"
        ui { IconGrid.openMenu(key, null) }; settle(2000)
        assertNotNull("the card did not open", IconGrid.menu)
        assertEquals("open", FocusMemory.get(route))
        press(up); assertEquals("edit", FocusMemory.get(route))
        save("grid-card-edit")
        press(a); settle(2500)
        assertEquals(g.key, GameEditor.editing?.key)
        assertEquals(GameEditSection.Art, GameEditor.section)
        log.append("icon grid: Y, Up, A = 3 presses\n")
        done("menus")
    }

    /** Y on a big tile, frame by frame: it lifts, makes itself small enough for its card's rows, and goes back. */
    private fun bigLift(name: String) {
        open("grid")
        val key = "game:${games().first().key}"
        ui { io.github.zahakj.tandem.data.IconGridStore.update { c -> c.copy(order = listOf(key) + c.order.filter { it != key }, added = (c.added + key).distinct(), spans = c.spans + (key to io.github.zahakj.tandem.data.GridSpan(3, 2))) } }
        settle(2500)
        ui { FocusMemory.remember(Nav.route.key, key); Nav.focusTick++ }; settle(2000)
        fun film(part: String, n: Int) = repeat(n) { i -> save("lift-$name-$part-${"%02d".format(i)}"); rule.mainClock.advanceTimeBy(32); rule.waitForIdle() }
        film("a", 2)
        ui { IconGrid.openMenu(key, null) }; film("b", 22)
        assertNotNull("the card did not open", IconGrid.menu)
        ui { IconGrid.closeMenu() }; film("c", 18)
        done("lift-$name")
    }
    @Test fun bigLiftFilm() = bigLift("top")
    @Test fun bigLiftFilmSwapped() { swapped = true; bigLift("swapped") }

    // --- The left stick's click searches ----------------------------------------------------------------------------

    private fun noSearch(why: String) { assertFalse(why, Nav.search || SettingsSearch.open) }

    private fun searches(why: String) {
        assertTrue(why, Nav.search)
        ui { Nav.search = false; Nav.focusTick++ }; settle(800)
    }

    /** Up, pressed and not let go, until the bar has the highlight, as MainActivity hands it on; the presses it took, or -1. */
    private fun upIntoTheBar(): Int {
        for (n in 1..40) {
            ui { TopBarFocus.up(true) }; press(up, up = false); ui { TopBarFocus.up(false) }
            if (TopBarFocus.held) return n
        }
        return -1
    }

    /** Down in the top bar goes to the page on the press; held on, it goes on from there and never back into the bar. */
    private fun barDown(name: String) {
        val wrong = ArrayList<String>()
        // The icon grid has no top bar on the bottom screen (App.kt, isFullscreen).
        for (id in listOf("grid", "console", "spotlight", "carousel", "stage", "list", "shelves", "orbit") - setOfNotNull("grid".takeIf { swapped })) {
            layout(id)
            val ups = upIntoTheBar()
            // Spotlight's own Up moves its rail, and it goes in this way.
            if (ups < 0) { ui { TopBarFocus.enter() }; settle(600) }
            log.append("$name $id: Up x $ups; ")
            if (!TopBarFocus.held) { save("bar-down-$name-$id-not-in"); wrong += "$id: the highlight isn't in the bar, at ${FocusMemory.get(Nav.route.key)}"; continue }
            press(down, up = false)
            log.append("$name $id: in the bar after the press: ${TopBarFocus.held}, page at ${FocusMemory.get(Nav.route.key)}\n")
            assertFalse("$name $id: Down did nothing until it was let go", TopBarFocus.held)
            val at = FocusMemory.get(Nav.route.key)
            assertNotNull("$name $id: nothing on the page has the highlight", at)
            for (r in 1..3) press(down, repeat = r, up = false)
            assertFalse("$name $id: held on, it went back into the bar", TopBarFocus.held)
        }
        done("bar-down-$name")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun downLeavesTheBarAtOnce() { open("grid"); barDown("top") }

    @Test fun downLeavesTheBarAtOnceSwapped() { swapped = true; open("grid"); barDown("swapped") }

    @Test fun stickClickSearches() {
        open("grid")
        save("search-before")
        // On every home, the same.
        for (id in listOf("grid", "orbit", "console", "carousel", "stage", "list", "shelves", "spotlight")) {
            if (id != "grid") layout(id)
            noSearch("$id: search was open")
            button(l3)
            if (id == "grid") save("search-after")
            searches("$id: L3 did not open search")
        }
        // Inside a system's page too.
        ui { Nav.goNow(Route.System(Libraries.all.orEmpty().first().platform.id, null)) }; settle(2500)
        button(l3); searches("a system's page")
        ui { while (Nav.back()) Unit }; settle()
        layout("grid")
        val keys = IconGrid.home!!.slots.toList().filter { !isGapKey(it) }
        // A tile in hand, on its way and carried.
        ui { startMove(keys.first(), null, IconGrid.home!!.slots.toList(), announce = false) }; settle(800)
        assertNotNull(IconGrid.moving)
        button(l3); noSearch("moving a tile")
        ui { carryMove() }; settle(600)
        if (IconGrid.moving != null) { button(l3); noSearch("carrying a tile") }
        ui { cancelMoveNow() }; settle(800)
        // Tiles marked.
        ui { GridSelect.start(null, keys.first()) }; settle(600)
        assertTrue(GridSelect.on(null))
        button(l3); noSearch("marking tiles")
        ui { IconGrid.selecting = null }; settle(600)
        // A folder open.
        var folder = ""
        ui { folder = IconGridStore.createFolder("Sea games", games().take(6).map { "game:${it.key}" }, null, IconGrid.home!!, 0) }; settle(1500)
        ui { IconGrid.openFolder = folder }; settle(2500)
        button(l3); noSearch("in a folder")
        save("folder-ignores")
        ui { IconGrid.openFolder = null; Nav.focusTick++ }; settle(1500)
        // A menu, and one of the four places.
        ui { IconGrid.openMenu(keys.first { it.startsWith("game:") || it.startsWith("s:") }, null) }; settle(1500)
        button(l3); noSearch("under a Y menu")
        ui { IconGrid.menu = null; TileEditor.close(); GameEditor.close(); Nav.focusTick++ }; settle(1200)
        ui { PlayNextUi.show() }; settle(2000)
        button(l3); noSearch("on Play next")
        ui { Places.closeAll() }; settle(1500)
        // The Studio over the home, and the Start panel.
        ui { Studio.show(spot = StudioPlan.START) }; settle(2500)
        button(l3); noSearch("in the Studio")
        ui { Studio.close() }; settle(1500)
        ui { StartMenu.show() }; settle(1500)
        button(l3); noSearch("under the Start panel")
        ui { StartMenu.close(); Nav.focusTick++ }; settle(1500)
        // Free again.
        button(l3); searches("back on the grid")
        // Somebody's own button on L3 goes before it: Favourite there, from before this version.
        val g = games().first()
        ui { ControllerStore.setBindings(Bindings.resolve(mapOf("Favourite" to "L3"))); Chords.reset(); Selection.current = Selected.GameItem(g) }
        assertNull(ControllerStore.binding(io.github.zahakj.tandem.Command.Search))
        val was = Store.get(g.key).favorite
        button(l3)
        noSearch("L3 is Favourite's")
        assertEquals("Favourite ran", !was, Store.get(g.key).favorite)
        // A chord with L3: together it is the chord; L3 alone, let go, is still search.
        ui {
            val map = (Bindings.plan(Bindings.defaults, io.github.zahakj.tandem.Command.Favourite, io.github.zahakj.tandem.Binding.of(io.github.zahakj.tandem.Pad.L3, io.github.zahakj.tandem.Pad.R3)) as Bindings.Plan.Done).map
            ControllerStore.setBindings(map); Chords.reset(); Selection.current = Selected.GameItem(g)
        }
        val fav = Store.get(g.key).favorite
        button(l3, release = false)
        noSearch("L3 down, with a chord waiting on it")
        button(KeyEvent.KEYCODE_BUTTON_THUMBR)
        letGo(l3)
        noSearch("the chord")
        assertEquals("the chord ran", !fav, Store.get(g.key).favorite)
        button(l3)
        searches("L3 alone, let go")
        done("search")
    }

    /** A system opened from the icon grid, as a popup and filling the screen: its games are a list of games like any other. */
    @Test fun stickClickSearchesInASystemsPopup() {
        open("grid")
        val system = Libraries.all.orEmpty().first { it.games.isNotEmpty() }.platform.id
        for (how in listOf("popup", "fullscreen")) {
            ui { Store.updateSettings { it.copy(look = it.look.copy(gridFolders = how)) } }; settle(1200)
            ui { FolderPopup.open(Route.System(system)) }; settle(3000)
            assertNotNull("$how: the system did not open", FolderPopup.route)
            noSearch("$how: search was open")
            assertEquals("$how: the hint for it", 1, fits("popup-$how"))
            save("popup-$how")
            button(l3)
            save("popup-$how-search")
            searches("$how: L3 did not open search")
            // A held D-pad or the popup itself is not lost by it: closed, the system is still open under it.
            assertNotNull("$how: search closed the system", FolderPopup.route)
            ui { FolderPopup.close(); Nav.focusTick++ }; settle(1500)
        }
        done("popup")
    }

    // --- A tile's edit screen and the menu it opens ------------------------------------------------------------------

    private fun editor(tag: String) {
        swapped = true
        open("grid", tag)
        val id = Libraries.all.orEmpty().first { it.games.isNotEmpty() }.platform.id
        ui { TileEditor.open("s:$id", null) }; settle(2500)
        assertNotNull("the edit screen did not open", TileEditor.target)
        for (section in EditSection.entries) {
            ui { TileEditor.section = section; TileEditor.chosen = true }; settle(1500)
            save("edit-$tag-${section.name.lowercase()}")
        }
        // A system without a single cover offers its art on the first page, one with covers does not.
        ui { TileEditor.section = EditSection.Look }; settle(1200)
        val offered = rule.onAllNodes(androidx.compose.ui.test.hasText(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.menus_group_scrape)), useUnmergedTree = true).fetchSemanticsNodes().size
        log.append("$tag: no cover in $id: ${artless(id)}, offered $offered\n")
        assertEquals("the offer of art on the first page", if (artless(id)) 1 else 0, offered)
        ui { TileEditor.section = EditSection.Options }; settle(1200)
        // Sort and view: its menu has the screen, the edit screen is not drawn under or over it.
        ui { IconGrid.menu = null; Nav.openGroupMenu(GroupTarget.System(id)) }; settle(2500)
        assertTrue(Nav.groupMenu)
        assertEquals("the edit screen is still drawn with the menu over it", 0, rule.onAllNodesWithTag("tile-editor", useUnmergedTree = true).fetchSemanticsNodes().size)
        save("edit-$tag-menu")
        // Closed with B, the edit screen is back.
        ui { Nav.closeMenus() }; settle(2000)
        assertNotNull("back from the menu, the edit screen is gone", TileEditor.target)
        assertEquals(1, rule.onAllNodesWithTag("tile-editor", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals("back from the menu it is on another page", EditSection.Options, TileEditor.section)
        // Opened again, it starts on its first page.
        ui { TileEditor.close() }; settle(1500)
        ui { TileEditor.open("s:$id", null) }; settle(2500)
        assertEquals("opened again, it is on the page it was left on", EditSection.Look, TileEditor.section)
        // No row of the page in focus is cut by the row under it or by its own highlight.
        save("edit-$tag-again")
        if (tag != "en") { ui { TileEditor.close(); Store.updateSettings { it.copy(look = it.look.copy(swapScreens = false)) } }; settle(800); done("edit-$tag"); return }
        // Every entry of the menu that goes somewhere: the edit screen goes, so what opened is in front.
        fun leaves(name: String, go: () -> Unit, back: () -> Unit) {
            ui { if (TileEditor.target == null) TileEditor.open("s:$id", null) }; settle(2000)
            ui { Nav.openGroupMenu(GroupTarget.System(id)) }; settle(1500)
            ui { Nav::class.java.getDeclaredField("lastGo").apply { isAccessible = true }.setLong(Nav, -100_000L); Nav.closeMenus(); go() }; settle(3000)
            assertNull("$name: the edit screen stayed up", TileEditor.target)
            save("edit-leaves-$name")
            // On the art page the row keeps its name beside the system's.
            if (name == "scrape") rule.onAllNodesWithTag("pick-label", useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
                assertTrue("a row of the art page lost its name (${n.boundsInRoot})", n.boundsInRoot.width >= 90f)
            }
            ui { back() }; settle(2000)
        }
        leaves("scrape", { ScrapeUi.open(io.github.zahakj.tandem.data.ScrapeScope.System(id), now = true) }) { while (Nav.back()) Unit; Nav.route = Route.Home }
        leaves("open-page", { Nav.goNow(Route.System(id, null)) }) { while (Nav.back()) Unit; Nav.route = Route.Home }
        leaves("open-popup", { FolderPopup.open(Route.System(id)) }) { FolderPopup.close() }
        leaves("customize", { Studio.show(spot = StudioPlan.START) }) { Studio.close() }
        // Rescan stays on the home: the edit screen is still there.
        ui { TileEditor.open("s:$id", null) }; settle(2000)
        ui { Nav.openGroupMenu(GroupTarget.System(id)) }; settle(1200)
        ui { Nav.closeMenus() }; settle(1500)
        assertNotNull(TileEditor.target)
        ui { TileEditor.close(); Store.updateSettings { it.copy(look = it.look.copy(swapScreens = false)) } }; settle(800)
        done("edit-$tag")
    }

    @Test fun editorAndItsMenuEnglish() = editor("en")
    @Test fun editorAndItsMenuFrench() = editor("fr")
    @Test fun editorAndItsMenuArabic() = editor("ar")

    /** The Spotlight in a low strip, as it is over the card of art being fetched: hero and name side by side. */
    @Test fun lowSpotlight() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        val hero = File(dir, "low-hero.png")
        Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b); c.drawColor(0xFF2A4A7A.toInt())
            c.drawCircle(640f, 360f, 220f, android.graphics.Paint().apply { color = 0xFFFFC857.toInt() })
            hero.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
        }
        var tall by androidx.compose.runtime.mutableStateOf(false)
        HomeLayoutsShot().loader()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f)) {
                TandemTheme {
                    // (The root gives its child the whole window as the least size: the room is set inside it.)
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        Box(Modifier.width(832.dp).height(if (tall) 468.dp else 290.dp)) {
                            HeroSpot("Coral Station", "System", "24 games", Color(0xFF6C8CFF), hero)
                        }
                    }
                }
            }
        }
        settle(3000)
        save("low-spot")
        for (t in listOf("spot-low", "spot-low-hero", "spot-low-name")) log.append("$t: ${rule.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().size}\n")
        File(dir, "low.txt").writeText(log.toString())
        fun box(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.first()
        val all = box("spot-low"); val picture = box("spot-low-hero"); val name = box("spot-low-name")
        log.append("low: all $all, hero $picture, name $name\n")
        save("low-spot")
        val d = 369f / 320f
        assertTrue("the hero and the name overlap", picture.right <= name.left || name.right <= picture.left)
        assertTrue("the name is under the status pill's row", name.top >= all.top + 40f * d - 1f)
        assertTrue("the name is under the hints", name.bottom <= all.bottom - 44f * d + 1f)
        assertTrue("the hero is small", picture.height >= 240f * d)
        // With the whole screen it is the picture over everything, as before.
        tall = true; settle(2000)
        assertEquals(0, rule.onAllNodesWithTag("spot-low", useUnmergedTree = true).fetchSemanticsNodes().size)
        save("tall-spot")
        File(dir, "low.txt").writeText(log.toString())
    }

    /** A letter tile in less room than it was asked to fill: its name on one line, inside the tile, at every size. */
    @Test fun letterTileInLittleRoom() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        val sides = listOf(28, 44, 67, 100)
        val names = listOf("2600", "PS", "Switch", "Coral Station")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f)) {
                TandemTheme {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Color.Black)) {
                        for (n in names) androidx.compose.foundation.layout.Row {
                            for (side in sides) Box(Modifier.padding(6.dp).width(side.dp).height(side.dp).testTag("tile-room")) { Monogram(n, Color(0xFFD2453C), 120.dp) }
                        }
                    }
                }
            }
        }
        settle(2000)
        save("letter-tiles")
        val rooms = rule.onAllNodesWithTag("tile-room", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val inks = rule.onAllNodesWithTag("monogram", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(rooms.size, inks.size)
        inks.forEachIndexed { i, n ->
            val room = rooms[i]; val b = n.boundsInRoot
            val name = names[i / sides.size]
            assertTrue("$name in ${sides[i % sides.size]}: the letters leave the tile ($b in $room)", b.left >= room.left - 0.5f && b.right <= room.right + 0.5f && b.top >= room.top - 0.5f && b.bottom <= room.bottom + 0.5f)
            val lines = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.let { get -> mutableListOf<androidx.compose.ui.text.TextLayoutResult>().also { get(it) }.firstOrNull() }
            if (lines != null) {
                assertEquals("$name in ${sides[i % sides.size]}: lines", if (name == "Coral Station") 2 else 1, lines.lineCount)
                // (Its widest line against the room between the tile's edges.)
                val widest = (0 until lines.lineCount).maxOf { lines.getLineRight(it) - lines.getLineLeft(it) }
                assertTrue("$name in ${sides[i % sides.size]}: $widest wide in a tile of ${room.width}", widest <= room.width * 0.88f + 1f && !lines.multiParagraph.didExceedMaxLines)
            }
        }
    }

    // --- Words in one size --------------------------------------------------------------------------------------------

    private class Word(val said: String, val size: Float, val cut: Boolean)

    private fun below(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = listOf(n) + n.children.flatMap { below(it) }

    /** The texts marked [tag]: how large each is really drawn, and whether anything of it is missing. */
    private fun words(tag: String): List<Word> = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.mapNotNull { n ->
        val key = androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult
        // (Of a dock tile the name, the last text in it.)
        val text = below(n).lastOrNull { it.config.getOrNull(key) != null && it.layoutInfo.isPlaced && it.boundsInRoot.width > 0f } ?: return@mapNotNull null
        val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>().also { text.config[key].action!!(it) }.first()
        // Shrunk in its layer rather than set smaller. (The chosen tab is drawn a little larger: that is no shrinking.)
        val drawn = (text.boundsInRoot.width / text.size.width).coerceAtMost(1f)
        Word(l.layoutInput.text.text, l.layoutInput.style.fontSize.value * drawn, l.multiParagraph.didExceedMaxLines || (0 until l.lineCount).any { l.isLineEllipsized(it) })
    }

    private fun oneSize(where: String, tag: String, wrong: MutableList<String>) {
        val all = words(tag)
        log.append("$where: ${all.joinToString { "${it.said} ${it.size}${if (it.cut) " CUT" else ""}" }}\n")
        if (all.isEmpty()) { wrong += "$where: nothing there"; return }
        val size = all.maxOf { it.size }
        for (w in all) if (w.cut || w.size < size * 0.97f) wrong += "$where: \"${w.said}\" ${if (w.cut) "is cut" else "is ${w.size}, its neighbours are $size"}"
    }

    /** Tabs, dock names, the lines under an edit page's rows and those on the kinds of art: whole, and none smaller than its neighbours. */
    private fun oneSize(tag: String) {
        open("stage", tag)
        val wrong = ArrayList<String>()
        save("size-$tag-stage")
        oneSize("$tag tabs", "strip-chip", wrong); oneSize("$tag dock", DOCK_APP_TAG, wrong)
        // The last tab, which has the longest name.
        repeat(8) { button(KeyEvent.KEYCODE_BUTTON_R1) }; settle(1500)
        save("size-$tag-stage-last"); oneSize("$tag last tabs", "strip-chip", wrong)
        // Search has the screen: the bar is not there, and is back after it.
        if (tag == "en") {
            assertTrue("the bar is not there to begin with", StudioAnchors.barShown)
            ui { Nav.search = true }; settle(2000)
            save("size-search"); if (StudioAnchors.barShown) wrong += "search: the bar shows over its edge"
            ui { Nav.closeOverlays() }; settle(2000)
            assertTrue("the bar did not come back", StudioAnchors.barShown)
        }
        layout("grid")
        sizesOfPages(tag, wrong)
        done("size-$tag")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The same on the narrow screen, with the screens the other way round. */
    private fun oneSizeNarrow(tag: String) {
        swapped = true
        open("grid", tag)
        val wrong = ArrayList<String>()
        sizesOfPages("$tag-narrow", wrong)
        done("size-$tag-narrow")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private fun sizesOfPages(tag: String, wrong: MutableList<String>) {
        val id = Libraries.all.orEmpty().first { it.games.isNotEmpty() }.platform.id
        ui { TileEditor.open("s:$id", null) }; settle(3000)
        if (StudioAnchors.barShown) wrong += "$tag edit: the bar shows over its edge"
        for (s in EditSection.entries) {
            ui { TileEditor.section = s; TileEditor.chosen = true }; settle(1500)
            save("size-$tag-${s.name.lowercase()}")
            if (s == EditSection.Look) { oneSize("$tag look", "row-sub", wrong); oneSize("$tag logo", "logo-sample", wrong) } else if (words("row-sub").isNotEmpty()) oneSize("$tag ${s.name}", "row-sub", wrong)
        }
        ui { TileEditor.close(); Nav::class.java.getDeclaredField("lastGo").apply { isAccessible = true }.setLong(Nav, -100_000L); ScrapeUi.open(io.github.zahakj.tandem.data.ScrapeScope.System(id), now = true) }; settle(3000)
        save("size-$tag-scrape"); oneSize("$tag scrape", "art-detail", wrong)
        words("art-name").filter { it.cut }.forEach { wrong += "$tag scrape: \"${it.said}\" is cut" }
        ui { while (Nav.back()) Unit; Nav.route = Route.Home; Store.updateSettings { it.copy(look = it.look.copy(swapScreens = false)) } }; settle(800)
    }

    @Test fun oneSizeEnglish() = oneSize("en")
    @Test fun oneSizeFrench() = oneSize("fr")
    @Test fun oneSizeArabic() = oneSize("ar")
    @Test fun oneSizeSpanish() = oneSize("es")
    @Test fun oneSizePortuguese() = oneSize("pt-BR")
    @Test fun oneSizeJapanese() = oneSize("ja")
    @Test fun oneSizeChinese() = oneSize("zh-CN")
    @Test fun oneSizeNarrowEnglish() = oneSizeNarrow("en")
    @Test fun oneSizeNarrowFrench() = oneSizeNarrow("fr")
    @Test fun oneSizeNarrowArabic() = oneSizeNarrow("ar")
    @Test fun oneSizeNarrowSpanish() = oneSizeNarrow("es")
    @Test fun oneSizeNarrowPortuguese() = oneSizeNarrow("pt-BR")
    @Test fun oneSizeNarrowJapanese() = oneSizeNarrow("ja")
    @Test fun oneSizeNarrowChinese() = oneSizeNarrow("zh-CN")

    // --- Its hint ------------------------------------------------------------------------------------------------------

    /** Every hint pill is whole on its screen, and the search hint is inside one. How many search hints show. */
    private fun fits(name: String): Int {
        val pills = rule.onAllNodesWithTag("hint-pill", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f }
        val hints = rule.onAllNodesWithTag("search-hint", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f }
        log.append("$name: pills ${pills.map { "${it.left.toInt()}..${it.right.toInt()}" }}, search ${hints.map { "${it.left.toInt()}..${it.right.toInt()}" }}\n")
        for (p in pills) {
            val low = p.left >= 960f
            val l = if (low) 960f else 0f
            val r = if (low) 1580f else 960f
            assertTrue("$name: a hint pill runs off its screen (${p.left}..${p.right} of $l..$r)", p.left >= l + 8f && p.right <= r - 8f)
        }
        for (h in hints) assertTrue("$name: the search hint is outside its pill", pills.any { h.left >= it.left && h.right <= it.right && h.top >= it.top && h.bottom <= it.bottom })
        return hints.size
    }

    private fun hints(tag: String) {
        open("grid", tag)
        val g = games().first()
        fun style(words: Boolean) { ui { Store.updateSettings { it.copy(look = it.look.copy(hintStyle = if (words) "words" else "icons")) } }; settle(1200) }
        // Before: no button for search on this home but X, which swaps the screens.
        ui { ControllerStore.setBindings(Bindings.defaults + (io.github.zahakj.tandem.Command.Search to null)) }; settle(1200)
        assertEquals("no hint for a command with no button", 0, fits("grid-$tag-before"))
        save("hint-grid-$tag-before")
        ui { ControllerStore.setBindings(Bindings.defaults) }; settle(1200)
        assertEquals(1, fits("grid-$tag"))
        save("hint-grid-$tag-after")
        style(true)
        assertEquals(1, fits("grid-$tag-words"))
        save("hint-grid-$tag-words")
        style(false)
        // A game highlighted on the homes where X is the layout's own.
        for (id in listOf("carousel", "stage", "list", "spotlight", "console")) {
            layout(id)
            ui { Selection.current = Selected.GameItem(g) }; settle(1200)
            val n = fits("$id-$tag")
            style(true)
            fits("$id-$tag-words")
            save("hint-$id-$tag-words")
            style(false)
            save("hint-$id-$tag")
            log.append("$id: $n search hint(s)\n")
        }
        // X set to search everywhere: search is said once, on X.
        layout("grid")
        ui { Store.updateSettings { it.copy(look = it.look.copy(xButton = "search")) } }; settle(1500)
        assertEquals("X searches here: no second hint", 0, fits("grid-$tag-x-searches"))
        ui { Store.updateSettings { it.copy(look = it.look.copy(xButton = "swap-grid")) } }
        done("hints-$tag")
    }

    @Test fun hintEnglish() = hints("en")
    @Test fun hintArabic() = hints("ar")
    @Test fun hintSpanish() = hints("es")
    @Test fun hintFrench() = hints("fr")
    @Test fun hintJapanese() = hints("ja")
    @Test fun hintPortuguese() = hints("pt-BR")
    @Test fun hintChinese() = hints("zh-CN")

    // --- Home closes the four places ---------------------------------------------------------------------------------

    private fun played() {
        val hour = 3_600_000L
        val now = System.currentTimeMillis()
        HomeStore.editSessions { games().take(7).mapIndexed { i, g -> PlaySession(g.key, now - (7 - i) * 11 * hour, 1500L + i * 700) } }
    }

    /** The share of the picture that differs between [a] and [b], the top bar's clock left out. */
    private fun differs(a: Bitmap, b: Bitmap): Double {
        val w = a.width; val h = a.height
        val pa = IntArray(w * h); val pb = IntArray(w * h)
        a.getPixels(pa, 0, w, 0, 0, w, h); b.getPixels(pb, 0, w, 0, 0, w, h)
        var n = 0; var all = 0
        for (y in 30 until h) for (x in 0 until w) {
            val p = pa[y * w + x]; val q = pb[y * w + x]
            all++
            if (abs((p shr 16 and 255) - (q shr 16 and 255)) > 36 || abs((p shr 8 and 255) - (q shr 8 and 255)) > 36 || abs((p and 255) - (q and 255)) > 36) n++
        }
        return n.toDouble() / all
    }

    private fun home() = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)

    /**
     * Each place with something of its own open (its options, a session's editor, the accounts, a step in, the sorter):
     * the Home button closes the place and that with it in the press itself, and the home is back as it was.
     */
    @Test fun homeClosesThePlacesAtOnce() {
        // Achievements has options once there is something to list.
        open("grid") { played(); GameFeats.extra = MadeFeats.set(ApplicationProvider.getApplicationContext(), games().first(), 3, 9) }
        save("home-before")
        val wrong = ArrayList<String>()
        class Case(val name: String, val show: () -> Unit, val more: () -> Unit, val has: () -> Boolean)
        val cases = listOf(
            Case("play-next", { PlayNextUi.show() }, {}, { PlayNextUi.showing }),
            Case("play-next-options", { PlayNextUi.show() }, { PlayNextUi.openMenu() }, { ToolMenu.isOf(PlayNextUi.MENU) }),
            Case("journal", { JournalUi.show() }, {}, { JournalUi.showing }),
            Case("journal-more", { JournalUi.show() }, { JournalUi.more() }, { ToolMenu.isOf(JournalUi.MENU) }),
            Case("journal-session", { JournalUi.show() }, { PlaySessions.openMenu(HomeStore.sessions.last()) }, { PlaySessions.open }),
            Case("achievements", { AchievementsUi.show() }, {}, { AchievementsUi.showing }),
            Case("achievements-options", { AchievementsUi.show() }, { AchievementsUi.menu() }, { ToolMenu.isOf(AchievementsUi.MENU) }),
            Case("achievements-accounts", { AchievementsUi.show() }, { AchievementsUi.more() }, { AchievementAccounts.open }),
            Case("journal-list", { JournalUi.show() }, { JournalUi.stepIn(StatStep.Systems) }, { JournalUi.step != null }),
            Case("journal-sorter", { JournalUi.show() }, { JournalUi.stepIn(StatStep.Library); StatusSorter.open() }, { StatusSorter.queue != null }),
            // One place reached from another with the shoulders.
            Case("round-to-journal", { PlayNextUi.show() }, { PlayNextUi.close(); JournalUi.show() }, { JournalUi.showing && !PlayNextUi.open }),
        )
        for (c in cases) {
            // The home as it is now: the wallpaper drifts, so each case is held against its own.
            val before = shot()
            ui(c.show); settle(2000)
            assertTrue("${c.name} did not open", Places.open)
            ui(c.more); settle(1500)
            assertTrue("${c.name}: what it opens did not open", c.has())
            if (c.name in setOf("play-next-options", "journal-session", "achievements-accounts", "journal-sorter")) save("home-${c.name}-open")
            // The seconds the place was open, for the system's clock too: it stands still while the frames go on, and the
            // home's tile, highlighted again, was taken for one passed in a quick run of presses (Selection.follow).
            android.os.SystemClock.setCurrentTimeMillis(android.os.SystemClock.uptimeMillis() + 3500)
            ui { Host.onNewIntent(home()) }
            // In the press itself, before a frame is drawn.
            assertFalse("${c.name} is still open", Places.open)
            assertFalse(PlayNextUi.open || JournalUi.open || AchievementsUi.open)
            assertFalse(PlayNextUi.away || JournalUi.away || AchievementsUi.away)
            assertFalse(PlayNextUi.showing || JournalUi.showing || AchievementsUi.showing)
            assertNull("${c.name}: its options are still up", ChoicePicker.row)
            assertNull("${c.name}: its options are still up", ToolMenu.shown)
            assertFalse("${c.name}: the session editor is still up", PlaySessions.open)
            assertNull("${c.name}: the sorter is still up", StatusSorter.queue)
            assertFalse("${c.name}: the accounts are still up", AchievementAccounts.open)
            assertEquals(Route.Home, Nav.route)
            assertFalse(Nav.search)
            assertFalse("${c.name}: the other screen still has its options' words", Selection.current is Selected.Setting)
            // And nothing of it is left on either screen: frame by frame until the home is whole again.
            var frames = 0
            var left = 1.0
            while (frames < 60) {
                rule.mainClock.advanceTimeByFrame(); frames++
                val now = shot(); left = differs(before, now)
                if (frames == 20 && left >= 0.01) File(dir, "home-${c.name}-frame20.png").outputStream().use { now.compress(Bitmap.CompressFormat.PNG, 100, it) }
                now.recycle()
                if (left < 0.01) break
            }
            settle(1500)
            val after = shot()
            val end = differs(before, after)
            if (end >= 0.01 || c.name in setOf("journal-session", "journal-sorter")) File(dir, "home-${c.name}-closed.png").outputStream().use { after.compress(Bitmap.CompressFormat.PNG, 100, it) }
            after.recycle(); before.recycle()
            log.append("${c.name}: the home whole again after $frames frames (%.4f), settled %.4f\n".format(left, end))
            if (end >= 0.01) wrong += "${c.name}: something is left on the screens (%.4f of the picture)".format(end)
            if (frames > 45) wrong += "${c.name}: the home took $frames frames to come back"
            assertNull("${c.name}: a popup still has the buttons", Layers.top)
            assertFalse("${c.name}: something is still open over the home", Nav.overlayOpen)
            assertEquals(0f, ActionMenu.depth.floatValue, 0.001f)
            assertFalse(Places.open)
        }
        GameFeats.extra = emptyList()
        done("home")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
