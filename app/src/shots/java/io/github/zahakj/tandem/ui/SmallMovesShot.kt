package io.github.zahakj.tandem.ui

import androidx.compose.ui.semantics.getOrNull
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.PlazaStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import android.graphics.Color as AColor

/** B closes what is on top, one thing a press, and the highlight goes back to the tile a folder was opened from. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class SmallMovesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }

    private fun open(before: () -> Unit = {}) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid")) }
        Places.closeAll(); StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null; IconGrid.menu = null
        IconGrid.moving = null; IconGrid.selecting = null; Toasts.message = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Nav.focusTick++
        Selection.current = Selected.Home
        before()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1); ToastCard() } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(6000)
    }

    private fun press(code: Int) {
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                rule.activity.dispatchKeyEvent(KeyEvent(now, now, action, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle()
    }

    private fun b() { ui { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle() }

    @Test fun backWithStartOverAFolder() {
        open()
        val home = Route.Home.key
        ui { FocusMemory.remember(home, "genres"); Nav.focusTick++ }; settle()
        assertEquals("genres", FocusMemory.holder(home))
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("the folder opened", Route.Genres, FolderPopup.route)
        ui { StartMenu.show() }; settle()
        b()
        assertFalse("B closes Start, on top", StartMenu.open)
        assertEquals("the folder stays", Route.Genres, FolderPopup.route)
        // A page inside Start goes back to its first page before that.
        ui { StartMenu.show() }; settle()
        ui { StartMenu.page = "new" }; settle()
        b()
        assertTrue(StartMenu.open); assertNull(StartMenu.page); assertEquals(Route.Genres, FolderPopup.route)
        b()
        assertFalse(StartMenu.open); assertEquals(Route.Genres, FolderPopup.route)
        b()
        assertNull("then the folder", FolderPopup.route)
        assertEquals("back on the tile it was opened from", "genres", FocusMemory.holder(home))
    }

    /** Everything Start opens over a folder: the first B is for what was opened, never for the folder under it. */
    @Test fun backWithSomethingOverAFolder() {
        open()
        var folder = ""
        ui { folder = io.github.zahakj.tandem.data.IconGridStore.createFolder("Sea games", Libraries.all.orEmpty().flatMap { it.games }.take(6).map { "game:${it.key}" }, null, IconGrid.home!!, 0) }; settle()
        val places = listOf<Triple<String, () -> Unit, () -> Boolean>>(
            Triple("journal", { JournalUi.show() }, { JournalUi.open }),
            Triple("achievements", { AchievementsUi.show() }, { AchievementsUi.open }), Triple("upnext", { PlayNextUi.show() }, { PlayNextUi.open }),
            Triple("search", { Nav.search = true }, { Nav.search }), Triple("apps", { Panels.openApps() }, { Panels.apps }),
            Triple("quick", { Panels.toggleQuick() }, { Panels.quick }), Triple("layout", { LayoutSwitch.show(LayoutSwitch.Kind.Home) }, { LayoutSwitch.open }),
        )
        for (inHome in listOf(false, true)) for ((name, show, up) in places) {
            ui { if (inHome) IconGrid.openFolder = folder else FolderPopup.open(Route.Genres) }; settle()
            ui(show); settle()
            assertTrue("$name opened", up())
            b()
            assertFalse("B left $name open over a folder (home folder: $inHome)", up())
            if (inHome) assertEquals("$name closed: the folder is open again", folder, IconGrid.openFolder) else assertEquals("$name closed: the folder is open again", Route.Genres, FolderPopup.route)
            ui { StartMenu.close(); Nav.closeOverlays(); FolderPopup.close(); IconGrid.openFolder = null }; settle()
        }
    }

    /** The frames B waits for (BackAfter), told of each one before the page is, as Android's are. */
    private val waiting = ArrayDeque<() -> Unit>()
    private var spent = 0L
    private val after = io.github.zahakj.tandem.BackAfter({ spent }) { waiting.addLast(it) }

    private fun frame() {
        spent += 16
        ui { val now = waiting.toList(); waiting.clear(); now.forEach { it() } }
        rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
    }

    private fun a(action: Int) = ui {
        val now = android.os.SystemClock.uptimeMillis()
        if (action == KeyEvent.ACTION_DOWN) after.down(1) else after.up(1)
        after.opening()
        rule.activity.dispatchKeyEvent(KeyEvent(now, now, action, KeyEvent.KEYCODE_DPAD_CENTER, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
    }

    private fun tap(b: io.github.zahakj.tandem.Button) = ui { after.answered(); io.github.zahakj.tandem.Buttons.press(b) }

    /** B as MainActivity has it: the places first, then what is on top. */
    private fun bNow() = ui {
        after.back {
            val code = KeyEvent.KEYCODE_BUTTON_B
            fun places(down: Boolean) = PlayNextUi.onKey(code, down, 0) || AchievementsUi.onKey(code, down, 0) || JournalUi.onKey(code, down, 0)
            if (!places(true)) rule.activity.onBackPressedDispatcher.onBackPressed()
            places(false)
        }
    }

    /** From the press that opens something B belongs to it, however soon it comes: it turns round, and all is as it was. */
    @Test fun backWhileOpening() {
        open()
        val home = Route.Home.key
        var folder = ""
        ui {
            folder = io.github.zahakj.tandem.data.IconGridStore.createFolder("Sea games", Libraries.all.orEmpty().flatMap { it.games }.take(6).map { "game:${it.key}" }, null, IconGrid.home!!, 0)
        }
        settle()
        val game = Libraries.byId("snes")!!.games.first()
        fun now(): List<Any?> = listOf(
            FolderPopup.route, IconGrid.openFolder, Nav.route, StartMenu.open, Nav.menuFor?.key, Nav.groupMenu, Nav.search, IconGrid.menu, GameEditor.isOpen,
            PlayNextUi.open, JournalUi.open, AchievementsUi.open, Panels.quick, Panels.apps, Panels.anyOpen, Confirm.request != null, LayoutSwitch.open, Layers.top != null,
        )
        val press = { a(KeyEvent.ACTION_DOWN); a(KeyEvent.ACTION_UP) }
        fun call(run: () -> Unit) = { ui { after.opening(); run() } }
        val Y = io.github.zahakj.tandem.Button.Y
        class Way(val name: String, val at: String?, val before: () -> Unit, val go: () -> Unit)
        val inSystem = { FolderPopup.open(Route.System("snes")) }
        val inOwn = { IconGrid.openFolder = folder }
        val ways = listOf(
            Way("A on a system", "s:snes", {}, press), Way("A on Genres", "genres", {}, press), Way("A on a folder", "folder:$folder", {}, press),
            Way("Y on a system", "s:gba", {}, { tap(Y) }), Way("Y on a folder", "folder:$folder", {}, { tap(Y) }),
            Way("Start", "s:gba", {}, { tap(io.github.zahakj.tandem.Button.Start) }), Way("Select", "s:gba", {}, { tap(io.github.zahakj.tandem.Button.Select) }),
            Way("search", "s:gba", {}, { tap(io.github.zahakj.tandem.Button.Search) }),
            Way("Y in a system", null, inSystem, { tap(Y) }), Way("Start in a system", null, inSystem, { tap(io.github.zahakj.tandem.Button.Start) }),
            Way("search in a system", null, inSystem, { tap(io.github.zahakj.tandem.Button.Search) }), Way("edit in a system", null, inSystem, call { GameEditor.edit(game) }),
            Way("Y in a folder", null, inOwn, { tap(Y) }), Way("Start in a folder", null, inOwn, { tap(io.github.zahakj.tandem.Button.Start) }),
            Way("A in Genres", null, { FolderPopup.open(Route.Genres) }, press),
            Way("Journal", "s:gba", {}, call { JournalUi.show() }), Way("Achievements", "s:gba", {}, call { AchievementsUi.show() }), Way("Play next", "s:gba", {}, call { PlayNextUi.show() }),
            Way("Start over the Journal", null, { JournalUi.show() }, { tap(io.github.zahakj.tandem.Button.Start) }),
            Way("Gallery", "s:gba", {}, call { BuiltInApps.byId("gallery")!!.open(rule.activity) }), Way("Settings", "s:gba", {}, call { Nav.goNow(Route.Settings) }),
            Way("All apps", "s:gba", {}, call { Panels.openApps() }), Way("quick panel", "s:gba", {}, call { Panels.toggleQuick() }),
        )
        val wrong = StringBuilder()
        // All of them, and what the home itself opens once more with one row of tiles.
        for ((rows, w) in ways.map { 2 to it } + ways.filter { it.at != null }.map { 1 to it }) for (ms in listOf(0, 50, 150, 300)) {
            if (Store.settings.look.gridRows != rows) { ui { Store.updateSettings { it.copy(look = it.look.copy(gridRows = rows)) } }; settle(1500) }
            ui { if (w.at != null) FocusMemory.remember(home, w.at); Nav.focusTick++ }; settle(600)
            ui(w.before); settle(1800)
            if (w.at != null && FocusMemory.holder(home) != w.at) wrong.append("\n${w.name} at $ms ($rows rows): not highlighted before (${FocusMemory.holder(home)})")
            val was = now()
            w.go()
            var opened = now() != was
            var t = 0
            while (t < ms) { frame(); if (now() != was) opened = true; t += 16 }
            bNow()
            repeat(12) { frame(); if (now() != was) opened = true }
            settle(1800)
            val then = now()
            if (then != was) wrong.append("\n${w.name} at $ms ($rows rows): $was -> $then")
            else if (w.at != null && FocusMemory.holder(home) != w.at) wrong.append("\n${w.name} at $ms ($rows rows): the highlight is on ${FocusMemory.holder(home)}")
            File(dir, "back-ways.txt").appendText("$rows ${w.name} $ms ${if (then == was) "ok" else "WRONG"} ${if (opened) "" else "(never seen open)"}\n")
            ui { StartMenu.close(); GameEditor.close(); Panels.close(); Nav.closeOverlays(); Places.closeAll(); FolderPopup.close(); IconGrid.openFolder = null; IconGrid.menu = null; while (Nav.back()) Unit }; settle(800)
        }
        // A quick thumb: B is down before A is let go.
        ui { FocusMemory.remember(home, "s:snes"); Nav.focusTick++ }; settle(800)
        a(KeyEvent.ACTION_DOWN); repeat(3) { frame() }; bNow(); repeat(2) { frame() }; a(KeyEvent.ACTION_UP); repeat(12) { frame() }; settle(1800)
        if (FolderPopup.route != null) wrong.append("\nB down before A is up: still open")
        File(dir, "back.txt").writeText(wrong.toString())
        assertEquals("", wrong.toString())
    }

    /** The same from every button of the top bar: B lands on the button again, not on a tile of the page. */
    @Test fun backToTheBar() {
        open()
        val home = Route.Home.key
        val wrong = StringBuilder()
        val bar = SystemBar.shownIds()
        assertTrue("$bar", bar.size > 3)
        for (i in bar.indices) for (ms in listOf(0, 50, 150, 300, 1500)) {
            ui { FocusMemory.remember(home, "s:snes"); Nav.focusTick++ }; settle(600)
            ui { TopBarFocus.returnTo = bar[i] }; settle(900)
            val at = Selection.current
            if ((at as? Selected.Bar)?.id != bar[i]) { wrong.append("\n${bar[i]} at $ms: not highlighted before ($at)"); File(dir, "back-bar.txt").appendText("${bar[i]} $ms before: $at held ${TopBarFocus.held} open ${Places.open} ${Nav.route}\n"); continue }
            a(KeyEvent.ACTION_DOWN); a(KeyEvent.ACTION_UP)
            var t = 0
            while (t < ms) { frame(); t += 16 }
            bNow()
            repeat(12) { frame() }
            settle(2500)
            val then = Selection.current
            val open = Nav.route != Route.Home || Places.open || Panels.anyOpen || Layers.top != null
            File(dir, "back-bar.txt").appendText("${bar[i]} $ms ${if (open) "OPEN" else (then as? Selected.Bar)?.id ?: "$then"} held ${TopBarFocus.held}\n")
            if (open || (then as? Selected.Bar)?.id != bar[i] || !TopBarFocus.held) wrong.append("\n${bar[i]} at $ms: open $open, on $then, in the bar ${TopBarFocus.held}")
            ui { StartMenu.close(); Panels.close(); Nav.closeOverlays(); Places.closeAll(); while (Nav.back()) Unit; TopBarFocus.returnTo = null }; settle(800)
        }
        assertEquals("", wrong.toString())
    }

    /** B so soon that the page asks for its highlight while the button is taking it back: the button keeps it. */
    @Test fun backWhileThePageAsks() {
        open()
        val wrong = StringBuilder()
        for (id in SystemBar.shownIds()) {
            // From the page, and from the button before it.
            if (id != "journal") { ui { TopBarFocus.returnTo = null; FocusMemory.remember(Route.Home.key, "s:snes"); Nav.focusTick++ }; settle(600) }
            ui { TopBarFocus.returnTo = id; Nav.focusTick++ }; settle(2500)
            val on = Selection.current
            if ((on as? Selected.Bar)?.id != id || !TopBarFocus.held) wrong.append("\n$id: on $on, in the bar ${TopBarFocus.held}")
        }
        assertEquals("", wrong.toString())
    }

    /** The first time, the Plaza asks for a Me before it: B at once is back on the home, with nothing made or turned on. */
    @Test fun thePlazaBeforeThereIsAMe() {
        open()
        val was = PlazaStore.data
        try {
            ui { PlazaStore.update { it.copy(made = false) } }; settle()
            // The app's own clock stands still in a test: moved on by hand, or a second page is a double press, and
            // whoever looks at Me for long has only just come.
            fun later() = android.os.SystemClock.setCurrentTimeMillis(android.os.SystemClock.uptimeMillis() + 2000)
            fun toTheButton() { later(); ui { TopBarFocus.returnTo = PlazaUi.ID; Nav.focusTick++ }; settle() }
            val me = Route.Tool(MeEditor.ROUTE_ID)
            toTheButton()
            a(KeyEvent.ACTION_DOWN); a(KeyEvent.ACTION_UP); repeat(12) { frame() }
            assertEquals("the button opens Me", me, Nav.route)
            bNow(); repeat(12) { frame() }; settle(2500)
            assertEquals("B while Me comes", Route.Home, Nav.route)
            assertFalse("made", PlazaStore.data.made)
            toTheButton()
            a(KeyEvent.ACTION_DOWN); a(KeyEvent.ACTION_UP); bNow(); repeat(12) { frame() }
            settle(2500)
            assertEquals("B at once", Route.Home, Nav.route)
            assertFalse("made", PlazaStore.data.made)
            // Me from its own row afterwards: Done goes back, not on into the Plaza that was turned down.
            later(); ui { MeEditor.open() }; settle(2500); later()
            assertEquals(me, Nav.route)
            bNow(); repeat(12) { frame() }; settle(2500)
            assertEquals("Done", Route.Home, Nav.route)
            assertTrue("made", PlazaStore.data.made)
            // And looked at from the Plaza's button, Done does go on into the Plaza.
            ui { PlazaStore.update { it.copy(made = false) } }; toTheButton()
            a(KeyEvent.ACTION_DOWN); a(KeyEvent.ACTION_UP); repeat(12) { frame() }; settle(2500); later()
            bNow(); repeat(12) { frame() }; settle(2500)
            assertEquals("Done, on into the Plaza", Route.Tool(PlazaUi.ID), Nav.route)
        } finally { ui { while (Nav.back()) Unit; PlazaStore.update { was } } }
    }

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "moves").apply { mkdirs() } }

    private fun save(name: String, b: Bitmap) = File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun shot(): Bitmap = SettingsClarityShot.picture(rule.activity)

    private fun light(b: Bitmap, x: Int, y: Int, w: Int, h: Int): Float {
        var sum = 0f; var n = 0
        for (py in y until y + h step 6) for (px in x until x + w step 6) { val c = b.getPixel(px, py); sum += maxOf(AColor.red(c), AColor.green(c), AColor.blue(c)); n++ }
        return sum / n
    }

    /** The bottom screen between two tiles, frame by frame: never darker than the darker of the two. */
    @Test fun betweenTwoTiles() {
        open()
        val tiles = IconGrid.menuData!!.first
        val from = tiles.item("genres")!!
        val to = tiles.item("s:snes")!!
        for ((name, a, b) in listOf(Triple("tile", from.selected, to.selected), Triple("back", to.selected, from.selected), Triple("quick", from.selected, to.selected))) {
            ui { Selection.current = a }; settle(2500)
            // The colour at the end edge of the bottom screen, under the status and over the hints.
            fun edge(p: Bitmap) = light(p, p.width - 60, 150, 50, 260)
            val before = edge(shot())
            val seen = StringBuilder("$name $before")
            var least = Float.MAX_VALUE
            ui { Selection.current = b }
            repeat(26) { i ->
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val p = shot(); val v = edge(p); least = minOf(least, v); seen.append(" ").append(v.toInt())
                if (i in 3..14 && i % 2 == 0) save("$name-$i", p)
                if (name == "quick" && i == 8) ui { Selection.current = a }
                p.recycle()
            }
            settle(2500)
            val after = edge(shot())
            File(dir, "$name.txt").writeText("$seen -> $after")
            assertTrue("dipped to dark: $seen -> $after", least > minOf(before, after) * 0.8f)
        }
    }

    /** A cover whose picture is still on its way: a plain card, not the system's colour. */
    @Test fun aCoverStillLoading() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().library()
        val never = object : kotlinx.coroutines.CoroutineDispatcher() { override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) = Unit }
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(ApplicationProvider.getApplicationContext<android.content.Context>()).dispatcher(never).build())
        val g = Libraries.all.orEmpty().flatMap { it.games }.first { it.title == "Comet Courier" }
        rule.mainClock.autoAdvance = false
        var ground = 0
        rule.setContent { TandemTheme { ground = Palette.CardHigh.toArgb(); Box(Modifier.size(300.dp)) { GameCover(g) } } }
        repeat(3) {
            settle(100)
            val c = shot().getPixel(150, 150)
            for (at in listOf(16, 8, 0)) assertEquals("the waiting card's colour", (ground shr at and 255).toFloat(), (c shr at and 255).toFloat(), 6f)
        }
    }

    private fun box(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }

    /** The zoom's note over an open system: inside its panel, clear of its buttons. */
    @Test fun theZoomNoteInAFolder() {
        open()
        ui { FolderPopup.open(Route.System("snes")) }; settle(2500)
        val sort = box(Store.settings.sort.label).single()
        save("note-before", shot())
        ui { Toasts.show("Games: 7 columns") }; settle(500)
        save("note", shot())
        val note = box("Games: 7 columns").single()
        assertFalse("over the buttons: $note $sort", note.inflate(20f).overlaps(sort))
        assertTrue("on the folder's header: $note $sort", kotlin.math.abs(note.center.y - sort.center.y) < 12f)
        // The folder closes under it: at the top corner, as anywhere else.
        ui { FolderPopup.back() }; settle(700)
        save("note-home", shot())
        assertTrue(box("Games: 7 columns").single().right > 900f)
    }

    /** Start's buttons: on the bottom screen, or at the panel's foot when there is only this one. */
    @Test fun startSaysItsButtons() {
        open()
        val word = io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.common_choose)
        ui { StartMenu.show() }; settle(2500)
        save("start-two", shot())
        assertTrue("on the bottom screen: ${box(word)}", box(word).isNotEmpty() && box(word).all { it.left > 960f })
        ui { StartMenu.close(); ScreenRoles.hasBottom = false }; settle()
        ui { StartMenu.show() }; settle(2500)
        save("start-one", shot())
        assertTrue("on the panel: ${box(word)}", box(word).any { it.right < 400f && it.top > 440f })
        ui { StartMenu.close(); ScreenRoles.hasBottom = true }
    }

    /** A folder's icon is there with its name, in the same frame. */
    @Test fun aFoldersIconComesWithItsName() {
        open()
        ui { FolderPopup.open(Route.Genres) }; settle(2500)
        ui { FolderPopup.open(Route.System("snes")) }
        var name: androidx.compose.ui.geometry.Rect? = null
        val title = Libraries.byId("snes")!!.platform.name
        for (i in 0 until 40) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); name = box(title).firstOrNull { it.left < 300f && it.top < 80f }; if (name != null) break }
        val at = name!!
        rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        // The icon ends 10 dp before the name, 38 dp wide.
        val d = 369f / 320f
        fun icon(b: Bitmap): Float { val c = b.getPixel((at.left - 29 * d).toInt(), at.center.y.toInt()); return maxOf(AColor.red(c), AColor.green(c), AColor.blue(c)).toFloat() }
        val first = shot(); save("icon-first", first)
        settle(2000)
        val last = shot(); save("icon-last", last)
        assertEquals("the icon was not there with its name", icon(last), icon(first), 45f)
    }

    /** A place comes over the home, and goes, without a dark frame between the two; from one place to another nothing of the home shows. */
    @Test fun aPlaceOverTheHome() {
        open()
        fun home(p: Bitmap) = light(p, 20, 60, 900, 420)
        fun run(name: String, go: () -> Unit): List<Float> {
            val seen = ArrayList<Float>()
            seen += home(shot())
            ui(go)
            repeat(30) { i ->
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val p = shot(); seen += home(p)
                if (i in 1..16 && i % 2 == 0) save("place-$name-$i", p)
                p.recycle()
            }
            settle(2500); seen += home(shot())
            File(dir, "place-$name.txt").writeText(seen.joinToString(" ") { it.toInt().toString() })
            return seen
        }
        val night = Palette.NightDeep.toArgb().let { maxOf(AColor.red(it), AColor.green(it), AColor.blue(it)).toFloat() }
        val open = run("in") { JournalUi.show() }
        val shut = run("out") { JournalUi.close() }
        for (v in listOf(open, shut)) assertTrue("through dark ($night): $v", v.min() > minOf(night + (minOf(v.first(), v.last()) - night) * 0.13f, minOf(v.first(), v.last()) - 1f))
    }

    /** The zoom's note on the icon grid stands where the name is: the zoom's buttons, the battery and the clock stay. */
    @Test fun theZoomNoteOnTheGrid() {
        open()
        ui { IconGrid.zoom(1) }; settle(500)
        save("note-grid", shot())
        val word = Toasts.message!!
        val note = box(word).single()
        assertTrue("clear of the bar and the readouts: $note", note.right < 340f)
        ui { IconGrid.zoom(-1) }; settle(500)
        save("note-grid-back", shot())
    }

    /** The grid left scrolled on a narrower screen opens with its wide card whole when the highlighted tile is in view with it. */
    @Test fun theCardIsWholeWhereItFits() {
        val word = { box(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.home_continue_last)).minOf { it.left } }
        open {
            ScrollMemory.put("home:icons:${Store.settings.look.gridScroll}", 0, 150)
            FocusMemory.remember(Route.Home.key, "s:snes")
        }
        save("card-whole", shot())
        assertTrue("the card is cut: ${word()}", word() > 30f)
        // A move along the row while both still fit leaves it there.
        val at = word()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("it moved for nothing", at, word(), 1f)
    }

    /** With a folder open none of the home's bar looks out over its edge. */
    @Test fun nothingOverAFolder() {
        open()
        ui { FolderPopup.open(Route.System("snes")) }; settle(2500)
        val p = shot(); save("folder-top", p)
        val bar = light(p, 330, 1, 300, 6)
        assertTrue("the bar looks out over the folder: $bar", bar < 40f)
    }

    /** A genre is called one once. */
    @Test fun aGenresCard() {
        open()
        ui { FolderPopup.open(Route.Genres) }; settle(3000)
        val s = Selection.current
        save("genre", shot())
        assertTrue("$s", s is Selected.Group)
        val word = io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.home_spot_genre)
        val line = (s as Selected.Group).subtitle
        assertTrue("$line", line.startsWith(word))
        assertTrue("the card says $line", box(line).any { it.left > 960f })
    }

    /** Start does the same in a folder of your own as in a system's or a genre's, and B leaves the folder open. */
    @Test fun startInAnyFolder() {
        open()
        var folder = ""
        ui { folder = io.github.zahakj.tandem.data.IconGridStore.createFolder("Sea games", Libraries.all.orEmpty().flatMap { it.games }.take(6).map { "game:${it.key}" }, null, IconGrid.home!!, 0) }; settle()
        val ways = listOf<Triple<String, () -> Unit, () -> Boolean>>(
            Triple("own", { IconGrid.openFolder = folder }, { IconGrid.openFolder == folder }),
            Triple("system", { FolderPopup.open(Route.System("snes")) }, { FolderPopup.route == Route.System("snes") }),
            Triple("genres", { FolderPopup.open(Route.Genres) }, { FolderPopup.route == Route.Genres }),
        )
        for ((name, go, there) in ways) {
            ui(go); settle(2500)
            // Its button hints are on the other screen, at the foot: the keys' own bright colours.
            val p = shot(); save("hints-in-$name", p)
            var bright = 0
            for (y in p.height - 60 until p.height - 4 step 2) for (x in 970 until p.width - 4 step 2) { val c = p.getPixel(x, y); if (AColor.green(c) > 190 && AColor.red(c) < 170) bright++ }
            assertTrue("hints in $name: $bright", bright > 40)
            ui { io.github.zahakj.tandem.Buttons.press(io.github.zahakj.tandem.Button.Start) }; settle()
            save("start-in-$name", shot())
            assertTrue("Start in $name", StartMenu.open)
            b()
            assertFalse("B in $name", StartMenu.open); assertTrue("$name stays", there())
            ui { FolderPopup.close(); IconGrid.openFolder = null }; settle()
        }
    }

    /** One row: what it says of a system stays while that system is open over it, so closing doesn't show a game's name first. */
    @Test fun theRowKeepsItsWords() {
        open()
        ui { Store.updateSettings { it.copy(look = it.look.copy(gridRows = 1)) } }; settle(1500)
        ui { FocusMemory.remember(Route.Home.key, "s:snes"); Nav.focusTick++ }; settle(1500)
        // On the home's own screen: the other one tells about the highlighted game meanwhile.
        fun facts() = rule.onAllNodes(androidx.compose.ui.test.hasText("games", substring = true), useUnmergedTree = true).fetchSemanticsNodes().filter { it.boundsInRoot.right <= 960f }
            .flatMap { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { t -> t.text } }.toSet()
        // The row's words follow the highlight when they have been worked out, beside the frames.
        val own = "${Libraries.byId("snes")!!.games.size} games"
        // The system's clock goes on too: it stands still while the frames do, and a highlight put down twice within its
        // 160 ms was taken for one passed in a quick run of presses, whose words wait for the clock (Selection.follow).
        for (i in 1..20) if (facts().none { own in it }) {
            android.os.SystemClock.setCurrentTimeMillis(android.os.SystemClock.uptimeMillis() + 300); settle(300)
        }
        val before = facts()
        assertTrue("$before", before.isNotEmpty() && before.all { own in it })
        ui { FolderPopup.open(Route.System("snes")) }; settle(2500)
        assertTrue("a game is highlighted: ${Selection.current}, ${IconGrid.spot?.key}", Selection.current is Selected.GameItem)
        assertTrue("$before, open: ${facts()}", facts().containsAll(before))
        ui { FolderPopup.close() }; settle(1500)
        assertEquals(before, facts())
    }

    /** Home closes a place and the folder it was opened over: nothing comes back by itself. */
    @Test fun homeOverAPlaceOverAFolder() {
        open()
        ui { FolderPopup.open(Route.Genres) }; settle()
        ui { JournalUi.show() }; settle()
        assertNull("under the Journal", FolderPopup.route)
        ui { FolderPopup.close(); Places.closeAll(); Nav.focusTick++ }; settle()
        assertNull("after Home", FolderPopup.route)
    }

    /** One row: a folder opens over it, and the other screen says the name of the game it tells about, all the while. */
    @Test fun aFolderOverTheRowNamesItsGame() {
        open()
        ui { Store.updateSettings { it.copy(look = it.look.copy(gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE)) } }; settle(1500)
        ui { FocusMemory.remember(Route.Home.key, "s:snes"); Nav.focusTick++ }; settle(1500)
        save("row-folder-0", shot())
        ui { FolderPopup.open(Route.System("snes")) }
        for (i in 1..12) {
            android.os.SystemClock.setCurrentTimeMillis(android.os.SystemClock.uptimeMillis() + 100); settle(100)
            save("row-folder-$i", shot())
        }
        settle(1500); save("row-folder-open", shot())
        val game = (Selection.current as Selected.GameItem).game
        val named = rule.onAllNodes(androidx.compose.ui.test.hasText(game.title) or androidx.compose.ui.test.hasContentDescription(game.title), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("${game.title} is named on the other screen", named.any { it.boundsInRoot.left >= 960f })
        ui { FolderPopup.close() }; settle(300); save("row-folder-closing", shot()); settle(1500); save("row-folder-closed", shot())
    }

    /** How big the icons are now is said until something opens. */
    @Test fun theZoomNoteGoes() {
        open()
        ui { IconGrid.zoom(1) }; settle(300)
        assertTrue(Toasts.message != null)
        ui { GameEditor.edit(Libraries.all.orEmpty().first().games.first()) }; settle(200)
        assertNull(Toasts.message)
        ui { GameEditor.close() }; settle()
        // Over a system's games: it ends where it stands, at once, and never turns up at the corner on the way.
        ui { FolderPopup.open(Route.System("snes")) }; settle(2500)
        ui { Toasts.show("Games: 7 columns", zoom = true) }; settle(500)
        val at = box("Games: 7 columns").single().left
        tap(io.github.zahakj.tandem.Button.Y)
        repeat(12) { i ->
            frame()
            for (r in box("Games: 7 columns")) { assertEquals("frame $i: it jumped", at, r.left, 1f); assertTrue("still there in frame $i", i < 6) }
        }
        ui { Nav.closeMenus() }; settle()
    }
}
