package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** "Customize this…" from inside a system or a folder, in Tandem itself: there, in the Studio, and back. <shots>/return/. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class StudioReturnShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "return").apply { mkdirs() } }

    private class Case(val name: String, val home: String, val view: String = "grid", val open: (Route.System) -> Unit, val there: (Route.System) -> Boolean)
    private val cases = listOf(
        Case("page", "shelves", open = { Nav.goNow(it) }, there = { Nav.route == it }),
        Case("list", "shelves", "list", open = { Nav.goNow(it) }, there = { Nav.route == it }),
        Case("panel", "grid", open = { FolderPopup.open(it) }, there = { FolderPopup.route == it }),
        Case("world", "console", "world", open = { ConsoleWorld.enter(it.platformId) }, there = { ConsoleWorld.system == it.platformId }),
        Case("icons", "grid", open = { IconGrid.openFolder = "mine" }, there = { IconGrid.openFolder == "mine" }),
    )

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }
    private fun ui(f: () -> Unit) = rule.runOnUiThread(f)
    private fun save(name: String, w: Int) {
        val all = SettingsClarityShot.picture(rule.activity)
        val b = Bitmap.createBitmap(all, 0, 0, w, 540)
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @After fun after() { ScreenRoles.hasBottom = true }

    private lateinit var sys: Route.System
    private lateinit var game: io.github.zahakj.tandem.Game

    private fun start(top: Int, bottom: Int) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ScreenRoles.hasBottom = bottom > 0
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        // Never the system with the most games: that one is what was shown before.
        val lib = Libraries.all.orEmpty().filter { it.games.size > 2 }.minBy { it.games.size }
        sys = Route.System(lib.platform.id)
        game = lib.games.sortedBy { it.title }[2]
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, rowOffered = true) }
        IconGridStore.put(IconGridConfig(folders = listOf(HomeFolder("mine", "Mine", items = lib.games.map { "game:${it.key}" }))))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { top.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (bottom > 0) Box(Modifier.width(with(d) { bottom.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(3000)
    }

    private fun walk(top: Int, bottom: Int) {
        start(top, bottom)
        val wrong = ArrayList<String>()
        val w = top + bottom
        for (c in cases) for (way in listOf("calm", "quick", "moved")) {
            ui {
                FolderPopup.close(); IconGrid.openFolder = null; ConsoleWorld.reset(); while (Nav.back()) Unit; Nav.route = Route.Home
                Store.updateSettings { it.copy(look = it.look.copy(homeLayout = c.home, gameViews = mapOf(c.home to c.view), folderPopup = false, fullscreenFolders = false)) }
            }
            settle(1500)
            val route = when (c.name) { "world" -> Route.Home.key; "icons" -> IconGrid.folderRoute("mine"); else -> sys.key }
            val item = when (c.name) { "world" -> ConsoleWorld.ALL + game.key; "icons" -> "game:${game.key}"; else -> game.key }
            ui { c.open(sys); FocusMemory.remember(route, item); Nav.focusTick++ }
            settle(2500)
            val name = "$w-${c.name}-$way"
            fun here() = "${Nav.trail.map { it.key }} ${FolderPopup.trail.map { it.key }} ${IconGrid.openFolder} ${ConsoleWorld.system} on ${FocusMemory.get(route)}, said ${(Selection.current as? Selected.GameItem)?.game?.title}"
            fun on(what: String) {
                if (!c.there(sys)) wrong += "$name, $what: not there: ${here()}"
                if (Selection.unsaid || FocusMemory.get(route) != item || (Selection.current as? Selected.GameItem)?.game?.key != game.key) wrong += "$name, $what: not on ${game.title}: ${here()}"
            }
            on("first")
            if (way == "calm") save("$name-1-there", w)
            // What Y's last row does, from a game here.
            ui { if (c.name == "icons") Studio.show(spot = "games", here = true) else { Nav.openMenu(game); viewActions(targetOf(FolderPopup.route ?: Nav.route)).last().onClick() } }
            if (way == "quick") {
                // B twice, a frame apart, before anything has come in.
                repeat(2) { ui { Studio.tapB() }; rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            } else {
                settle(1800)
                if (Studio.spot != "games") wrong += "$name: on ${Studio.spot}"
                val at = StudioPlace.at()
                if (if (c.name == "icons") at?.folder != "mine" else at?.route != sys) wrong += "$name: shows ${at?.how} ${at?.route?.key} ${at?.folder}"
                save("$name-2-customize", w)
                if (way == "moved") { ui { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "carousel")) } }; settle(2000) }
                ui { Studio.tapB() }; settle(900)
                ui { Studio.tapB() }; settle(300)
                if (way == "moved") { if (!Studio.leaving) wrong += "$name: nothing asked"; ui { Studio.leaveWith(0) } }
            }
            settle(2500)
            save("$name-3-back", w)
            if (Studio.open) wrong += "$name: still open"
            if (way != "moved") on("back")
            else if (c.name == "icons") { if (Nav.trail != listOf<Route>(Route.Home) || IconGrid.openFolder != null) wrong += "$name: not the home: ${here()}" }
            else if (Nav.route != sys || (Selection.current as? Selected.GameItem)?.game?.key != game.key) wrong += "$name: not in the system, on the game: ${here()}"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /**
     * Every frame of a turn, drawn small onto a sheet as it comes and let go at once: never more than one frame and one sheet
     * in memory. Under each, what is told of on the other screen. <name>.txt has how light each screen is, frame by frame.
     */
    private inner class Film(val name: String, val top: Int, val bottom: Int) {
        private val cw = if (bottom > 0) 474 else 360
        private val ch = 540 * cw / (top + bottom) + 18
        private val across = if (bottom > 0) 4 else 5
        private val rows = if (bottom > 0) 12 else 10
        private val cells = across * rows
        private var sheets = 0
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 13f }
        private val dark = Paint().apply { color = android.graphics.Color.BLACK }
        private var sheet: Bitmap? = null
        private var n = 0
        private var ms = 0
        private val told = StringBuilder()
        private var before: IntArray? = null

        /** How far [b] is from the frame before, 0 to 255: what a frame left off the sheets was like. */
        private fun change(b: Bitmap): Int {
            val now = IntArray(45 * ((top + bottom) / 12)) { b.getPixel(it / 45 * 12 + 6, it % 45 * 12 + 6) }
            val was = before; before = now
            if (was == null) return 0
            var sum = 0L
            for (i in now.indices) for (s in intArrayOf(0, 8, 16)) sum += Math.abs((now[i] shr s and 255) - (was[i] shr s and 255))
            return (sum / (now.size * 3)).toInt()
        }

        private fun light(b: Bitmap, from: Int, to: Int): Int {
            var sum = 0L; var k = 0
            for (y in 6 until 540 step 12) for (x in from + 6 until to step 12) { val c = b.getPixel(x, y); sum += (c shr 16 and 255) + (c shr 8 and 255) + (c and 255); k++ }
            return (sum / (k * 3)).toInt()
        }

        fun run(what: String, frames: Int, press: (() -> Unit)? = null) {
            press?.let(::ui)
            repeat(frames) {
                if (press != null) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); Thread.sleep(6); ms += 16 }
                val b = SettingsClarityShot.picture(rule.activity)
                val moved = change(b)
                val said = when (val s = Selection.current) { is Selected.GameItem -> s.game.title; is Selected.System -> s.library.platform.id; else -> s.javaClass.simpleName }
                told.append("$what $ms moved $moved top ${light(b, 0, top)}${if (bottom > 0) " bottom ${light(b, top, top + bottom)}" else ""} $said\n")
                // Once it rests, every sixth is enough: the list says how still the others are.
                if (it >= 24 && it % 6 != 0 && moved < 3) { b.recycle(); return@repeat }
                val out = sheet ?: Bitmap.createBitmap(cw * across, ch * rows, Bitmap.Config.ARGB_8888).also { s -> sheet = s }
                val c = Canvas(out); val x = n % across * cw; val y = n / across * ch
                c.drawBitmap(b, android.graphics.Rect(0, 0, top + bottom, 540), android.graphics.Rect(x, y, x + cw - 4, y + ch - 20), paint)
                c.drawRect(x.toFloat(), y + ch - 20f, x + cw.toFloat(), y + ch.toFloat(), dark)
                c.drawText("$what $ms · $said", x + 2f, y + ch - 6f, paint)
                b.recycle(); n++
                if (n == cells) put()
            }
        }

        /** The sheet so far is written and let go. */
        fun put() {
            val s = sheet ?: return
            val cut = Bitmap.createBitmap(s, 0, 0, s.width, (n + across - 1) / across * ch)
            File(dir, "film-$name-${++sheets}.webp").outputStream().use { cut.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, it) }
            if (cut !== s) cut.recycle()
            s.recycle(); sheet = null; n = 0
        }

        fun end() { put(); File(dir, "film-$name.txt").writeText(told.toString()) }
    }

    /** "Customize this…" opening and closing again, every frame. In a folder of icons it is Grid look, on a free spot. */
    private fun film(top: Int, bottom: Int, which: String) {
        start(top, bottom)
        val c = cases.firstOrNull { it.name == which }
        val home = c?.home ?: "grid"
        // What an earlier test left open would be there already.
        ui { FolderPopup.close(); IconGrid.openFolder = null; ConsoleWorld.reset(); HomeExtras.recentOpen = false; while (Nav.back()) Unit; Nav.route = Route.Home }
        ui { Store.updateSettings { it.copy(reduceMotion = false, look = it.look.copy(homeLayout = home, gameViews = mapOf(home to (c?.view ?: "grid")), folderPopup = false, fullscreenFolders = false)) } }
        settle(2500)
        if (c == null) {
            ui { HomeExtras.toggleRecent() }; settle(1500)
            ui { FocusMemory.remember(Route.Home.key, HomeExtras.recentKey(io.github.zahakj.tandem.Collections.continuePlaying()[1])); Nav.focusTick++ }
        } else {
            val route = when (which) { "world" -> Route.Home.key; "icons" -> IconGrid.folderRoute("mine"); else -> sys.key }
            val item = when (which) { "world" -> ConsoleWorld.ALL + game.key; "icons" -> "game:${game.key}"; else -> game.key }
            ui { c.open(sys); FocusMemory.remember(route, item); Nav.focusTick++ }
        }
        settle(2500)
        val first = (Selection.current as Selected.GameItem).game
        assertTrue("$which: not there", c?.there?.invoke(sys) ?: HomeExtras.recentOpen)
        val film = Film("${top + bottom}-$which", top, bottom)
        film.run("there", 1)
        if (which != "icons") { ui { Nav.openMenu(first) }; settle(1200); film.run("menu", 1) }
        film.run("open", 62) {
            if (which == "icons") Studio.show(spot = StudioPlan.START, here = true) else viewActions(targetOf(FolderPopup.route ?: Nav.route)).last().onClick()
        }
        settle(1500)
        film.run("rest", 1)
        film.put()
        film.run("B", 15) { Studio.tapB() }
        settle(900)
        film.run("rest", 1)
        if (Studio.open) film.run("close", 62) { Studio.tapB() }
        settle(1500)
        film.run("back", 1)
        film.end()
        assertTrue("$which: still open", !Studio.open)
        assertTrue("$which: back on ${Selection.current}", (Selection.current as? Selected.GameItem)?.game?.key == first.key)
    }

    /** Columns counted from another page's width and put right later: no tile moves. Another size picked: they glide. */
    @Test(timeout = 60_000) fun aWidthPutRightMovesNothing() {
        val keys = List(12) { "k$it" }
        fun laid(lanes: Int, size: Float) = ZoomSpec(keys, lanes, true, size, 16, 14, size.toInt(), 10)
        var now by androidx.compose.runtime.mutableStateOf(laid(6, 116f) to "medium")
        lateinit var zoom: TileZoom
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            zoom = rememberTileZoom(state, now.first, 0, { 0 }, picked = now.second)
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                Modifier.fillMaxSize().zoomRoom(zoom, zoom.over, androidx.compose.foundation.gestures.Orientation.Vertical), state,
            ) { items(keys.size, { keys[it] }) { Box(zoom.glides(keys[it], sized = true).fillMaxSize().height(127.dp)) } }
        }
        settle(300)
        fun to(next: Pair<ZoomSpec, String>) { ui { now = next }; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        to(laid(4, 127f) to "medium")
        assertTrue("the tiles moved for a width put right", !zoom.gliding && zoom.spec!!.lanes == 4)
        to(laid(6, 84f) to "small")
        assertTrue("a size picked no longer glides", zoom.gliding)
    }

    @Test(timeout = 900_000) fun twoScreens() = walk(960, 620)
    @Test(timeout = 900_000) fun oneScreen() = walk(720, 0)

    @Test(timeout = 400_000) fun filmListTwo() = film(960, 620, "list")
    @Test(timeout = 400_000) fun filmListOne() = film(720, 0, "list")
    @Test(timeout = 400_000) fun filmPanelTwo() = film(960, 620, "panel")
    @Test(timeout = 400_000) fun filmPanelOne() = film(720, 0, "panel")
    @Test(timeout = 400_000) fun filmIconsTwo() = film(960, 620, "icons")
    @Test(timeout = 400_000) fun filmIconsOne() = film(720, 0, "icons")
    @Test(timeout = 400_000) fun filmWorldTwo() = film(960, 620, "world")
    @Test(timeout = 400_000) fun filmWorldOne() = film(720, 0, "world")
    @Test(timeout = 400_000) fun filmStripTwo() = film(960, 620, "strip")
    @Test(timeout = 400_000) fun filmStripOne() = film(720, 0, "strip")
}
