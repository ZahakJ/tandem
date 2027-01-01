package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Every home on both screens, for where it says its buttons ([HomeHints]). Pictures in `homehints/`. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w2740dp-h936dp-land-mdpi")
class HomeHintsShot {
    @get:Rule(order = 0) val awake = io.github.zahakj.tandem.MainAwake()
    @get:Rule(order = 1) val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "homehints").apply { mkdirs() } }
    private val layouts = listOf("grid", "carousel", "console", "shelves", "stage", "list", "orbit", "spotlight", "prism")
    /** Those that say their buttons themselves without being asked. */
    private val own = setOf("grid", "carousel", "stage", "spotlight")
    private val wrong = ArrayList<String>()
    private val font = androidx.compose.runtime.mutableFloatStateOf(1f)

    @After fun back() { if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }; ScreenRoles.hasBottom = true; ScreenRoles.bottomShowing = false; Lang.choose("en") }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun save(name: String) {
        rule.waitForIdle()
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private fun open(swap: Boolean = false, second: Boolean = true) {
        SettingsClarityShot.start(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); IconGrid.openFolder = null; IconGrid.menu = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        ScreenRoles.hasBottom = second
        ScreenRoles.bottomShowing = swap
        look { it.copy(swapScreens = swap) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, font.floatValue), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black), Arrangement.Absolute.Left) {
                    Box(Modifier.width(832.dp).fillMaxHeight().clipToBounds()) { Themes.Driver(); SwapStage(ScreenSlot.Top) { TandemTheme { if (swap) BottomContent() else Box(Modifier.fillMaxSize()) { Main(1) } } } }
                    if (second) Box(Modifier.width(538.dp).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swap) Box(Modifier.fillMaxSize()) { Main(1) } else BottomContent() } } }
                }
            }
        }
        // As if it were the first home seen: nothing of another test's is still highlighted.
        rule.runOnUiThread {
            PictureStage.home(rule.activity, "en"); FocusMemory.forget(Route.Home.key)
            ScreenRoles.hasBottom = second; ScreenRoles.bottomShowing = swap
            look { it.copy(swapScreens = swap) }
        }
        settle(5000)
    }

    private fun look(f: (Look) -> Look) = Store.updateSettings { it.copy(look = f(it.look)) }

    private fun home(layout: String, at: String?, zoom: String? = null, more: (Look) -> Look = { it }) {
        rule.runOnUiThread { look { more(it.copy(homeLayout = layout, hintsAt = at, zoomHintAt = zoom)) }; Nav.focusTick++ }
        settle(4000)
    }

    /** How often the button is said on the top screen and on the bottom one. */
    private fun said(b: String): Pair<Int, Int> {
        // (The zoom hint with its word has no tag: the row its word is in.)
        val at = rule.onAllNodes(hasText(b) and (hasAnyAncestor(hasTestTag("button-hint")) or hasAnyAncestor(hasTestTag("bare-hint")) or hasAnyAncestor(androidx.compose.ui.test.hasAnyChild(hasText("Zoom")))), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 0 }.distinct()
        return at.count { it.left < 1664 } to at.count { it.left >= 1664 }
    }

    /** Where the hints that say [words] stand. */
    private fun closes(words: String) = rule.onAllNodes(hasText(words, substring = true) and hasAnyAncestor(hasTestTag("button-hint")), useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 0 }.distinct()

    /** Pressed once, the question stands in [times] places, its badge as high as any. */
    private fun asked(name: String, times: Int) {
        val at = closes("Again to close")
        if (at.size != times) wrong += "$name: asked at $at"
        val badge = rule.onAllNodes(hasText("Y") and hasAnyAncestor(hasTestTag("button-hint")), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.boundsInRoot.width > 0 }.map { it.boundsInRoot.height }
        if (badge.any { it < 28f }) wrong += "$name: a badge only $badge high"
    }

    /**
     * The game that runs, once it is highlighted. A game closed just before is still being taken down on another thread,
     * and looks at what runs when it is done: said again until that is over.
     */
    private fun highlighted(name: String): io.github.zahakj.tandem.RunningGame? {
        repeat(6) {
            running("Comet Courier"); settle(900)
            (Selection.current as? Selected.GameItem)?.game?.let(::runningOf)?.let { return it }
            Thread.sleep(300)
        }
        wrong += "$name: the running game isn't highlighted: ${Selection.current}, ${io.github.zahakj.tandem.RunningGames.list.size} running, menu ${Nav.overlayOpen}"
        return null
    }

    /**
     * The Y button itself, as the pad sends it: once and the question stands in [times] places, twice and the game is closed.
     * The home looks every few seconds at what runs, and finds nothing here: each step begins with the game said again,
     * and is taken once more where that look came in the middle of it.
     */
    private fun asksThenCloses(name: String, r: io.github.zahakj.tandem.RunningGame, times: Int, asking: () -> Unit = {}) {
        fun step(what: () -> Unit) {
            val before = wrong.size
            for (go in 1..4) {
                rule.runOnUiThread { RunningClose.cancel(); if (Nav.menuFor != null) Nav.closeMenus(); say(listOf(r)) }; settle(300)
                what()
                if (io.github.zahakj.tandem.RunningGames.list.any { it.pkg == r.pkg } || go == 4) return
                while (wrong.size > before) wrong.removeAt(wrong.lastIndex)
            }
        }
        fun y() { rule.runOnUiThread { Buttons.press(Button.Y) }; settle(400) }
        step {
            y()
            if (!RunningClose.armed(r.pkg)) wrong += "$name: Y doesn't ask"
            asked(name, times); asking()
            save(name)
        }
        // (Afresh: taking the picture may have used up the time to answer.)
        step {
            y(); if (!RunningClose.armed(r.pkg)) wrong += "$name: Y doesn't ask again"
            y(); if (RunningClose.armed(r.pkg) || Nav.overlayOpen) wrong += "$name: Y twice doesn't close, menu ${Nav.overlayOpen}"
        }
        // Until the close is over, whichever way it went.
        repeat(40) { if (RunningClose.leaving != null) { Thread.sleep(100); settle(100) } }
    }

    /** Every strip of hints there is has something on it. */
    private fun noBareStrip(name: String) {
        val bare = rule.onAllNodes(hasTestTag("hint-pill"), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && it.boundsInRoot.width in 1f..70f }
        if (bare.isNotEmpty()) wrong += "$name: a bare strip at ${bare.map { it.boundsInRoot }}"
    }

    private fun check(name: String, vararg want: Pair<String, Pair<Int, Int>>) {
        for ((b, w) in want) said(b).let { if (it != w) wrong += "$name: $b is said $it (top, bottom), not $w" }
        noBareStrip(name)
        save(name)
    }

    private fun done() = assertEquals("", wrong.joinToString("\n"))

    private val top = 1 to 0
    private val low = 0 to 1
    private val none = 0 to 0

    /** Nothing chosen: the four homes that always had their buttons say them, the others leave them to the bottom screen. */
    @Test fun neverChosen() {
        open()
        for (l in layouts) {
            home(l, null)
            val at = if (l in own) top else low
            // (Prism's tabs have no X of their own to say.)
            // (The grid has Y beside its dock and on the card of the game last played.)
            when (l) { "prism" -> check(l, "Y" to at); "grid" -> check(l, "X" to top, "Y" to (2 to 0), "L1" to low, "R1" to low); else -> check(l, "X" to at, "Y" to at) }
        }
        done()
    }

    @Test fun chosen() {
        open()
        for (l in layouts) { home(l, "top"); check("top-$l", "X" to top, "Y" to if (l == "grid") 2 to 0 else top) }
        for (l in layouts) { home(l, "bottom"); if (l == "prism") check("bottom-$l", "Y" to low) else check("bottom-$l", "X" to low, "Y" to low) }
        for (l in layouts) { home(l, "off", "off"); check("off-$l", "A" to none, "X" to none, "Y" to none) }
        home("grid", "top", "top"); check("zoom-top", "L1" to top, "X" to top)
        home("grid", "bottom", "top"); check("zoom-top-hints-bottom", "L1" to top, "X" to low)
        home("grid", "off", "bottom"); check("zoom-bottom-hints-off", "L1" to low, "X" to none)
        done()
    }

    /** One row of icons, X and Y beside its dock; and what was saved before there was a choice. */
    @Test fun oneRowAndOldSettings() {
        open()
        val row = { it: Look -> it.copy(gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE) }
        home("grid", null, more = row); check("row", "X" to top, "Y" to top, "L1" to low)
        home("grid", "bottom", more = row); check("row-bottom", "X" to low, "Y" to low)
        home("grid", "off", "off", row); check("row-off", "X" to none, "Y" to none, "L1" to none)
        home("grid", null) { it.copy(gridRows = 3, cornerButtons = false, zoomHint = false) }; check("old-hidden", "X" to low, "Y" to low, "L1" to none)
        home("shelves", null) { it.copy(cornerButtons = true, zoomHint = true, cornerHints = true) }; check("old-corner", "X" to top, "Y" to top)
        look { it.copy(cornerHints = false) }
        rule.runOnUiThread { Lang.choose("ar") }
        home("grid", null); check("ar-grid", "X" to top, "Y" to (2 to 0))
        home("shelves", "top"); check("ar-top-shelves", "X" to top, "Y" to top)
        done()
    }

    /** Every stand-in is a player of its own: a close that ends late takes no other's game away. */
    private var stand = 0

    private fun running(vararg titles: String) {
        val games = titles.map { t -> io.github.zahakj.tandem.Libraries.all.orEmpty().flatMap { it.games }.first { it.title == t } }
        rule.runOnUiThread { say(games.map { g -> io.github.zahakj.tandem.RunningGame("one.player${stand++}", "Player", g, System.currentTimeMillis() - 600_000) }) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun say(running: List<io.github.zahakj.tandem.RunningGame>) {
        val f = io.github.zahakj.tandem.RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        (f.get(io.github.zahakj.tandem.RunningGames) as androidx.compose.runtime.MutableState<List<io.github.zahakj.tandem.RunningGame>>).value = running
    }

    /** A game that runs: Y closes it, said in one place, and that is where it asks again; said nowhere, a toast asks. */
    @Test fun aGameThatRuns() {
        open()
        for (at in listOf(null, "top", "bottom", "off")) for (l in listOf("grid", "carousel", "stage", "spotlight", "shelves", "console", "orbit")) {
            running("Comet Courier")
            if (l == "grid") FocusMemory.remember(Route.Home.key, HomeExtras.RESUME)
            if (l == "orbit") FocusMemory.remember(Route.Home.key, Orbit.CONTINUE)
            home(l, at)
            // Tandem looks for itself what runs, and finds nothing here: said again for the picture.
            val on = highlighted("runs-$at-$l")
            if (on != null) {
                if (RunningClose.asksInHint(on.pkg) != (at != "off")) wrong += "runs-$at-$l: asked in a hint: ${RunningClose.asksInHint(on.pkg)}"
                val close = closes("Close")
                val above = at == "top" || at == null && l in own
                // (A card of the game that isn't highlighted may say Close too, beside it on the same screen.)
                if (if (at == "off") close.isNotEmpty() else close.isEmpty() || close.any { it.left < 1664 != above }) wrong += "runs-$at-$l: Close is said at $close"
                asksThenCloses("runs-$at-$l", on, if (at == "off") 0 else 1)
            }
            rule.runOnUiThread { RunningClose.cancel() }
        }
        // The game highlighted elsewhere while its own card is there too, not highlighted: the bottom row or the corner strip asks, not the card.
        for ((name, layout, go) in listOf<Triple<String, String, () -> Unit>>(
            Triple("strip", "grid") { HomeExtras.toggleRecent() },
            Triple("list", "list") { FocusMemory.remember(Route.Home.key, "lib:" + io.github.zahakj.tandem.Libraries.all.orEmpty().flatMap { it.games }.first { it.title == "Comet Courier" }.key); Nav.focusTick++ },
        )) {
            running("Comet Courier")
            home(layout, "top")
            rule.runOnUiThread(go); settle(1500)
            val on = highlighted("runs-$name")
            if (on != null) {
                asksThenCloses("runs-$name", on, 1) {
                    if (RunningClose.onHome(on.pkg) || !RunningClose.asksInHint(on.pkg)) wrong += "runs-$name: a card that isn't highlighted asks (${RunningClose.onHome(on.pkg)}), the row asks (${RunningClose.asksInHint(on.pkg)})"
                    if (said("Y").let { it.second != 1 && layout == "grid" }) wrong += "runs-$name: Y is said ${said("Y")}"
                }
            }
            rule.runOnUiThread { RunningClose.cancel(); HomeExtras.recentOpen = false }
        }
        // Where Y is the menu, the hint says the menu: the game's own tile on the grid, and a system's page.
        val game = io.github.zahakj.tandem.Libraries.all.orEmpty().flatMap { it.games }.first { it.title == "Comet Courier" }
        val tile = "game:${game.key}"
        io.github.zahakj.tandem.data.IconGridStore.update { it.copy(added = it.added + tile) }
        for (name in listOf("tile", "page")) {
            running(game.title)
            home("grid", "bottom")
            rule.runOnUiThread {
                if (name == "tile") { FocusMemory.remember(Route.Home.key, tile); Nav.focusTick++ }
                else { val to = Route.System(game.platform.id); FocusMemory.remember(to.key, game.key); Nav.goNow(to) }
            }
            settle(2500); highlighted("runs-$name")
            if ((Selection.current as? Selected.GameItem)?.game?.key != game.key) wrong += "runs-$name: ${Selection.current} is highlighted, not the running game"
            if (RunningClose.byY(game) != null) wrong += "runs-$name: Y would close it"
            if (closes("Close").isNotEmpty()) wrong += "runs-$name: Close is said at ${closes("Close")}"
            if (said("Y").second != 1) wrong += "runs-$name: Y is said ${said("Y")}"
            save("runs-$name")
        }
        rule.runOnUiThread { while (Nav.back()) Unit; Nav.route = Route.Home }
        io.github.zahakj.tandem.data.IconGridStore.update { it.copy(added = it.added - tile) }
        running()
        done()
    }

    /** The screens swapped: what a home has of its own stays with it, now on the bottom screen. */
    @Test fun swapped() {
        open(swap = true)
        home("grid", null); check("swapped-grid", "X" to low, "Y" to (0 to 2))
        home("carousel", null); check("swapped-carousel", "X" to low, "Y" to low)
        home("shelves", null); check("swapped-shelves", "X" to top, "Y" to top)
        home("grid", "top"); check("swapped-top-grid", "X" to top, "Y" to top)
        home("grid", "off", "off"); check("swapped-off-grid", "X" to none, "Y" to none, "L1" to none)
        done()
    }

    /**
     * The icon grid with either screen as its home: whatever is chosen for the buttons and for the zoom, each is said once,
     * on the screen of that name, and nowhere when off. (The card of the game last played has a Y of its own.)
     */
    private fun everyPlace(swap: Boolean) {
        open(swap = swap)
        val home = if (swap) "bottom" else "top"
        fun at(place: String) = when (place) { "top" -> top; "bottom" -> low; else -> none }
        for (hints in listOf(null, "top", "bottom", "off")) for (zoom in listOf(null, "top", "bottom", "off")) {
            home("grid", hints, zoom)
            val x = at(hints ?: home)
            val z = at(zoom ?: "bottom")
            check("every-$home-$hints-$zoom", "X" to x, "Y" to if ((hints ?: home) == home) x.first * 2 to x.second * 2 else x, "L1" to z, "R1" to z)
        }
        // One row has no header, and the hint may say its word.
        val row = { it: Look -> it.copy(gridRows = 1, gridRowsBelow = 1, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE) }
        for (zoom in listOf("top", "bottom", "off")) { home("grid", null, zoom, row); check("every-$home-row-$zoom", "L1" to at(zoom), "R1" to at(zoom), "X" to at(home)) }
        for (zoom in listOf("top", "bottom")) { home("grid", null, zoom) { it.copy(gridRows = 3, gridRowsBelow = 3, hintStyle = "words") }; check("every-$home-words-$zoom", "R1" to at(zoom)) }
        rule.runOnUiThread { Lang.choose("ar"); look { it.copy(hintStyle = "icons") } }
        home("grid", null); check("every-$home-ar", "L1" to low, "R1" to low)
        done()
    }

    @Test fun everyPlaceHomeAbove() = everyPlace(false)
    @Test fun everyPlaceHomeBelow() = everyPlace(true)

    /** The other homes on the bottom screen: their buttons too stand on the screen of the chosen name. */
    @Test fun swappedChosen() {
        open(swap = true)
        for (l in layouts - "grid") {
            home(l, "bottom"); check("swapped-bottom-$l", "X" to low, "Y" to low)
            home(l, "top"); if (l == "prism") check("swapped-top-$l", "Y" to top) else check("swapped-top-$l", "X" to top, "Y" to top)
            home(l, "off", "off"); check("swapped-off-$l", "X" to none, "Y" to none)
        }
        done()
    }

    /** The zoom hint below reads over any wallpaper, sign and word, and goes with the header from three rows to one and back. */
    @Test fun zoomBelow() {
        open(swap = true)
        val walls = mapOf("busy" to { x: Int, y: Int -> if ((x / 24 + y / 24) % 2 == 0) 0xFFE8E0A0.toInt() else 0xFF5060C0.toInt() }, "bright" to { _: Int, _: Int -> 0xFFF6F4EE.toInt() }, "middle" to { _: Int, _: Int -> 0xFF8A8A8A.toInt() })
        for ((name, ink) in walls) for (style in listOf("icons", "words")) {
            val f = File(rule.activity.filesDir, "wall-$name.png")
            val b = android.graphics.Bitmap.createBitmap(1240, 1080, android.graphics.Bitmap.Config.ARGB_8888)
            b.setPixels(IntArray(1240 * 1080) { ink(it % 1240, it / 1240) }, 0, 1240, 0, 0, 1240, 1080)
            f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            home("grid", null) { it.copy(wallBottom = "file:$f", wallDim = 0f, hintStyle = style) }; check("wall-$name-$style", "L1" to low)
        }
        // The largest text: the badges stay round and the ground keeps off the screen's edge.
        for (size in listOf(1.3f, 2f)) for (style in listOf("icons", "words")) for (rows in listOf(3, 1)) {
            rule.runOnUiThread { font.floatValue = size }
            home("grid", null) { it.copy(wallBottom = "theme", hintStyle = style, gridRows = rows, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE) }
            check("large-$size-$style-$rows", "L1" to low)
        }
        rule.runOnUiThread { font.floatValue = 1f }
        home("grid", null) { it.copy(wallBottom = "theme", hintStyle = "icons", gridRows = 3) }
        for ((way, rows) in listOf("one" to 1, "three" to 3)) {
            rule.runOnUiThread { look { it.copy(gridRows = rows, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE) } }
            Snapshot.sendApplyNotifications()
            val tops = (0 until 24).map { i ->
                save("film-$way-${"%02d".format(i)}"); rule.mainClock.advanceTimeBy(32)
                rule.onAllNodes(hasText("L1") and hasAnyAncestor(hasTestTag("bare-hint")), useUnmergedTree = true).fetchSemanticsNodes().filter { it.boundsInRoot.left >= 1664 }.map { it.boundsInRoot.top }.singleOrNull()
            }
            if (null in tops || tops.distinct().size < 4) wrong += "to $way: the hint stands at $tops"
        }
        done()
    }

    /** A message stands where the zoom hint below is: the hint goes for it, and comes back once it has left. */
    @Test fun zoomUnderMessage() {
        open(swap = true)
        /** The place of the hint, as it looks now. */
        fun place(at: androidx.compose.ui.geometry.Rect, name: String): IntArray {
            save(name)
            val b = android.graphics.BitmapFactory.decodeFile(File(dir, "$name.png").path)
            val w = at.width.toInt(); val h = at.height.toInt()
            return IntArray(w * h).also { b.getPixels(it, 0, w, at.left.toInt(), at.top.toInt(), w, h); b.recycle() }
        }
        fun IntArray.unlike(o: IntArray) = indices.count { i -> listOf(16, 8, 0).any { s -> kotlin.math.abs((this[i] shr s and 255) - (o[i] shr s and 255)) > 12 } }
        for (zoom in listOf(true, false)) {
            fun message() { rule.runOnUiThread { Toasts.show("Icons: smaller", ms = 60_000, zoom = zoom) }; settle(800) }
            home("grid", null, "bottom") { it.copy(wallBottom = "theme", gridRows = 2) }
            val at = rule.onAllNodes(hasText("L1") and hasAnyAncestor(hasTestTag("bare-hint")), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.single { it.left >= 1664 }
            val before = place(at, "message-$zoom-before")
            message(); val with = place(at, "message-$zoom")
            rule.runOnUiThread { Toasts.message = null }; settle(1500)
            val after = place(at, "message-$zoom-after")
            home("grid", null, "off") { it.copy(wallBottom = "theme", gridRows = 2) }
            message(); val without = place(at, "message-$zoom-off")
            rule.runOnUiThread { Toasts.message = null }; settle(1500)
            if (with.unlike(without) > 0) wrong += "message (zoom $zoom): the hint still shows, ${with.unlike(without)} px of ${with.size}"
            if (before.unlike(with) < with.size / 10) wrong += "message (zoom $zoom): the hint was not there before it"
            if (after.unlike(before) > 0) wrong += "message (zoom $zoom): the hint is not back as it was"
        }
        done()
    }

    /** One screen: there or not. */
    @Test fun oneScreen() {
        open(second = false)
        for (l in listOf("grid", "carousel", "shelves", "spotlight", "stage")) {
            if (l == "grid") for (zoom in listOf(null, "top", "bottom", "off")) { home(l, null, zoom); check("one-zoom-$zoom", "L1" to if (zoom == "off") none else top) }
            home(l, null); if (said("Y").first != if (l == "grid") 2 else 1) wrong += "$l: Y is said ${said("Y")}"; save("one-$l")
            home(l, "off", "off"); check("one-off-$l", "X" to none, "Y" to none)
        }
        home("grid", null) { it.copy(gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE) }; save("one-row")
        home("grid", "off", "off"); check("one-off-row", "X" to none, "Y" to none, "L1" to none)
        // A running game in the Recently played strip: Y asks there too.
        running("Comet Courier"); home("grid", null)
        rule.runOnUiThread { HomeExtras.toggleRecent() }; settle(1500)
        highlighted("one-strip")?.let { on ->
            rule.runOnUiThread { say(listOf(on)); Buttons.press(Button.Y) }; settle(400)
            if (!RunningClose.armed(on.pkg)) wrong += "one-strip: Y doesn't ask"
        }
        save("one-strip")
        rule.runOnUiThread { RunningClose.cancel(); HomeExtras.recentOpen = false }; running()
        done()
    }

    /** The two settings, with their pictures. */
    @Test fun theSettings() {
        open()
        for ((lang, key) in listOf("en" to "Button hints", "en" to "Zoom hint", "ar" to "Button hints", "fr" to "Zoom hint")) {
            rule.runOnUiThread { Lang.choose(lang); while (Nav.back()) Unit; Nav.route = Route.Home }
            settle(800)
            val at = if (key == "Zoom hint") "bottom" else "top"
            rule.runOnUiThread { look { it.copy(homeLayout = "grid", hintsAt = null, zoomHintAt = null) }; openSetting("controls", rowKey("Buttons", key)) }
            settle(3000)
            save("settings-$lang-$key-$at")
        }
        rule.runOnUiThread { Lang.choose("en"); while (Nav.back()) Unit; Nav.route = Route.Home; Studio.show("topbar") }
        settle(3000)
        save("studio")
    }
}
