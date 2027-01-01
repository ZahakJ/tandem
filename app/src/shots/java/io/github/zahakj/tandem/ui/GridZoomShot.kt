package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * L1 and R1 on the icon grid: the whole scale at rest, press by press, and each step a frame at a time, on both
 * screens. Pictures in `gridzoom/`; only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3200dp-h1080dp-land-mdpi")
class GridZoomShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "gridzoom").apply { mkdirs() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) { frame(); if (it % 6 == 0) io.github.zahakj.tandem.rest(8) }
    }

    private fun frame() {
        rule.mainClock.advanceTimeBy(16)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        rule.waitForIdle()
    }

    /** The grid's screen now: the first, or the second with the screens swapped. */
    private fun screen(low: Boolean): Bitmap {
        val b = SettingsClarityShot.picture(rule.activity)
        return (if (low) Bitmap.createBitmap(b, 1920, 0, 1280, 960) else Bitmap.createBitmap(b, 0, 0, 1920, 1080)).also { b.recycle() }
    }

    private fun sheet(name: String, cells: List<Bitmap>, across: Int, w: Int) {
        val h = w * cells[0].height / cells[0].width
        val out = Bitmap.createBitmap(w * across, h * ((cells.size + across - 1) / across), Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        cells.forEachIndexed { i, b -> c.drawBitmap(Bitmap.createScaledBitmap(b, w, h, true), (i % across) * w.toFloat(), (i / across) * h.toFloat(), null) }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** L1 or R1, as the buttons bring it. */
    private fun shoulder(by: Int) = Buttons.press(if (by > 0) Button.R1 else Button.L1)

    /** The grid's own arrangement for one test, from the games' keys. */
    private var arrange: ((IconGridConfig, List<String>) -> IconGridConfig)? = null

    private fun open(low: Boolean, on: Int = 9, lang: String = "en", look: (Look) -> Look) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = look(it.look.copy(homeLayout = "grid", gridRows = 0, oneRow = OneRow.SHOWCASE, swapScreens = low))) }
        Toasts.message = null
        val games = Libraries.all.orEmpty().flatMap { it.games }
        IconGridStore.update { c -> IconGridConfig(added = games.map { "game:${it.key}" }).let { arrange?.invoke(it, games.map { g -> "game:${g.key}" }) ?: it } }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.remember(Route.Home.key, if (on < 0) HomeExtras.RESUME else "game:${games[on].key}")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(if (low) 2f else 369f / 160f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 1920.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { if (low) BottomContent() else Main(1) } } }
                    }
                    Box(with(d) { Modifier.width(1280.toDp()).then(Modifier.fillMaxHeight(960f / 1080f)) }.clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { if (low) Main(1) else BottomContent() } }
                    }
                }
            }
        }
        settle(4000)
        screen(low).recycle(); settle(500)
    }

    /** What is there, then after each press, at rest. */
    private fun scale(name: String, low: Boolean, presses: List<Int>, look: (Look) -> Look = { it }) {
        open(low, look = look)
        val cells = arrayListOf(screen(low))
        for (by in presses) { rule.runOnUiThread { IconGrid.zoom(by) }; settle(1200); cells += screen(low) }
        sheet(name, cells, 4, 480)
    }

    /** One the grid has let go keeps its last place in it, though nothing of it is drawn. */
    private fun placed(c: androidx.compose.ui.layout.LayoutCoordinates): Boolean =
        c.isAttached && (c.javaClass.methods.first { it.name == "getLayoutNode" }.invoke(c) as androidx.compose.ui.layout.LayoutInfo).isPlaced

    /** Every tile's box as drawn now, by key. */
    private fun drawn(): Map<String, Rect> = SwapFx.tiles.filterValues(::placed).mapValues { (_, c) ->
        Rect(c.localToRoot(Offset.Zero), c.localToRoot(Offset(c.size.width.toFloat(), c.size.height.toFloat())))
    }

    /**
     * [presses] (a step and how many frames after the last it comes), then every frame till all is at rest, in one picture. Fails
     * when a tile on the screen is gone the next frame, comes up from nowhere, or leaps: its speed may change only little by
     * little, by a part of all the way it goes (a spring's own start is an eighth of it).
     */
    private fun strip(name: String, low: Boolean, presses: List<Pair<Int, Int>>, frames: Int = 40, checked: Boolean = true, step: (Int) -> Unit = ::shoulder) {
        val w = if (low) 1280f else 1920f
        val left = if (low) 1920f else 0f
        val tall = if (low) 960f else 1080f
        // Under the last line in view. An up-and-down grid ends over the dock: the next line, laid out ahead or not, starts under that and nothing of it is drawn.
        val foot = if (Store.settings.look.gridScroll == "vertical") 175f else 90f
        val cells = ArrayList<Bitmap>()
        val due = HashMap<Int, Int>()
        var at = 0
        for ((by, after) in presses) { at += after; due[at] = by }
        val on = FocusMemory.get(Route.Home.key)
        var was = drawn()
        var speed = emptyMap<String, Offset>()
        val log = StringBuilder()
        val wrong = ArrayList<String>()
        val leaps = ArrayList<Triple<Int, String, Float>>()
        val ways = HashMap<String, Rect>()
        for (f in 0 until at + frames) {
            due[f]?.let { rule.runOnUiThread { step(it) } }
            frame()
            val now = drawn()
            fun seen(r: Rect) = r.right > left + 8 && r.left < left + w - 8 && r.width > 4 && r.bottom > 90f && r.top < tall - foot
            for ((k, r) in was) if (seen(r) && k !in now) wrong += "frame $f: $k gone from $r"
            for ((k, r) in now) if (seen(r) && k !in was) wrong += "frame $f: $k comes up at $r"
            val v = now.mapNotNull { (k, r) -> was[k]?.let { k to r.center - it.center } }.toMap()
            // One made a frame ago, out of sight, has no speed to compare with yet: it was on its way before it was there. It may come in as fast as the others go.
            val fast = v.filterKeys { it in speed }.values.maxOfOrNull { it.getDistance() } ?: 0f
            for ((k, d) in v) if (seen(now[k]!!) && (f == 0 || k in speed || seen(was[k]!!) || d.getDistance() > fast * 1.1f + 8f)) {
                val jerk = (d - (speed[k] ?: Offset.Zero)).getDistance()
                if (jerk > 20f) leaps += Triple(f, k, jerk)
            }
            for ((k, r) in now) ways[k] = ways[k]?.let { Rect(minOf(it.left, r.center.x), minOf(it.top, r.center.y), maxOf(it.right, r.center.x), maxOf(it.bottom, r.center.y)) } ?: Rect(r.center, r.center)
            log.appendLine("$f ${if (f in due) "press ${due[f]} " else ""}$on ${now[on]} moving ${v.count { it.value.getDistance() > 1f }}")
            speed = v; was = now
            if (f < 12 || f % 4 == 0 || f in at + 30..at + 35) cells += screen(low)
        }
        for ((f, k, by) in leaps) ways[k]!!.let { Offset(it.width, it.height).getDistance() }.let { way -> if (by > 24f + 0.16f * way) wrong += "frame $f: $k leaps by $by of $way" }
        sheet(name, cells, 4, 480)
        File(dir, "$name.txt").writeText(log.toString() + wrong.joinToString("\n", "\n"))
        if (checked) org.junit.Assert.assertTrue("$name: ${wrong.size}: ${wrong.take(6)}", wrong.isEmpty())
    }

    private fun steps(name: String, low: Boolean = false, presses: List<Pair<Int, Int>>, on: Int = 9, lang: String = "en", look: (Look) -> Look = { it }) {
        open(low, on, lang, look); strip(name, low, presses)
    }

    @Test fun threeToFour() = steps("three-four", presses = listOf(1 to 0))
    @Test fun fourToThree() = steps("four-three", presses = listOf(-1 to 0)) { it.copy(gridRows = 4) }
    @Test fun threeToFourLow() = steps("three-four-low", low = true, presses = listOf(1 to 0))
    @Test fun twoToOne() = steps("two-one", presses = listOf(-1 to 0)) { it.copy(gridRows = 2) }
    @Test fun oneToTwo() = steps("one-two", presses = listOf(1 to 0)) { it.copy(gridRows = 1) }
    @Test fun twoToOneLow() = steps("two-one-low", low = true, presses = listOf(-1 to 0)) { it.copy(gridRows = 2) }
    @Test fun oneToTwoLow() = steps("one-two-low", low = true, presses = listOf(1 to 0)) { it.copy(gridRows = 1) }
    @Test fun oneToTwoClassic() = steps("one-two-classic", low = true, presses = listOf(1 to 0)) { it.copy(gridRows = 1, oneRow = null) }
    @Test fun quick() = steps("quick", presses = listOf(1 to 0, 1 to 5, -1 to 4, -1 to 3, -1 to 6)) { it.copy(gridRows = 3) }
    @Test fun turnRound() = steps("turn-round", presses = listOf(-1 to 0, 1 to 6)) { it.copy(gridRows = 4) }
    @Test fun held() { open(false) { it.copy(gridRows = 5) }; strip("held", false, listOf(-1 to 0, -1 to 15, -1 to 15, -1 to 15)) { Buttons.press(Button.L1, repeat = true) } }
    @Test fun pages() = steps("pages", presses = listOf(-1 to 0)) { it.copy(gridScroll = "paged", gridRows = 3) }
    @Test fun upAndDown() = steps("up-down", presses = listOf(-1 to 0)) { it.copy(gridScroll = "vertical", gridAcross = 7) }
    @Test fun upAndDownMore() = steps("up-down-more", presses = listOf(1 to 0)) { it.copy(gridScroll = "vertical", gridAcross = 5) }
    @Test fun rightToLeft() = steps("rtl", presses = listOf(-1 to 0), lang = "ar") { it.copy(gridRows = 3) }
    /** The Continue page, another shape after each step; at five rows its words are whole. */
    @Test fun cardLow() = steps("card-low", low = true, presses = listOf(1 to 0, 1 to 30, -1 to 34, -1 to 8), on = -1) { it.copy(gridRows = 3, gridRowsBelow = 3) }
    @Test fun cardUpAndDown() = steps("card-up-down", presses = listOf(-1 to 0), on = -1) { it.copy(gridScroll = "vertical", gridAcross = 7) }

    /** A press in any of the frames in which the tiles come to rest from the one before moves them all the way too. */
    @Test fun pressAtRest() {
        open(low = false) { it.copy(gridRows = 3) }
        for (gap in 28..36) {
            rule.runOnUiThread { shoulder(1) }; repeat(gap) { frame() }
            rule.runOnUiThread { shoulder(-1) }; settle(900)
            val a = drawn(); repeat(6) { frame() }
            val rows = a.filterKeys { it.startsWith("game:") || it.startsWith("s:") }.values.filter { it.left > 8 && it.right < 1912 }.map { it.center.y }.sorted()
                // The highlighted tile sits a hair off its row: within a few pixels is one row.
                .fold(ArrayList<Float>()) { l, y -> if (l.isEmpty() || y - l.last() > 16f) l += y; l }
            org.junit.Assert.assertEquals("pressed after $gap frames: rows at $rows", 3, rows.size)
            org.junit.Assert.assertEquals(a, drawn())
        }
    }

    /** A console of four cells and one of two, and empty spots kept between the tiles. */
    @Test fun wideTiles() {
        arrange = { c, games ->
            c.copy(
                spans = mapOf("s:snes" to GridSpan(2, 2), games[3] to GridSpan(1, 1)), lanes = 3,
                order = listOf("s:snes", "", "s:switch", "", "", "s:gba") + games.take(8).flatMapIndexed { i, g -> if (i % 3 == 1) listOf(g, "") else listOf(g) },
            )
        }
        try {
            steps("wide-more", presses = listOf(1 to 0), on = 2) { it.copy(gridRows = 3) }
        } finally { arrange = null }
    }
    @Test fun fromAnEmptySpot() {
        arrange = { c, games -> c.copy(lanes = 3, order = listOf(games[0], games[1], games[2], games[3], "", games[4], games[5], games[6], games[7])) }
        try {
            open(false) { it.copy(gridRows = 3) }
            rule.runOnUiThread { FocusMemory.remember(Route.Home.key, IconGrid.home!!.slots.let { s -> gapKey(s.indexOf("")) }); Nav.focusTick++ }
            settle(600)
            strip("empty-spot", false, listOf(1 to 0))
        } finally { arrange = null }
    }

    @Test fun folder() {
        arrange = { c, games -> c.copy(folders = listOf(HomeFolder("f1", "Favourites", games)), added = c.added + "folder:f1") }
        try {
            open(false) { it }
            rule.runOnUiThread { FocusMemory.remember(IconGrid.folderRoute("f1"), "game:" + Libraries.all.orEmpty().flatMap { it.games }[9].key); IconGrid.openFolder = "f1" }
            settle(1500)
            strip("folder", false, listOf(-1 to 0, -1 to 20, 1 to 20), checked = false)
        } finally { arrange = null }
    }

    @Test fun gamesOfACollection() {
        open(false) { it }
        rule.runOnUiThread { FolderPopup.open(Route.Collection("unplayed")) }
        settle(1500)
        strip("games", false, listOf(-1 to 0, -1 to 20, 1 to 20), checked = false)
    }

    /** Past the last step: a small give, and all as it was. */
    @Test fun end() = steps("end", presses = listOf(1 to 0)) { it.copy(gridRows = 5) }

    @Test fun names() = steps("names", presses = listOf(1 to 0)) { it.copy(gridRows = 3, gridLabels = true) }

    @Test fun scaleTop() = scale("scale-top", false, listOf(1, 1, 1, -1, -1, -1, -1, -1, 1, 1, 1))
    @Test fun scaleBottom() = scale("scale-bottom", true, listOf(1, 1, 1, -1, -1, -1, -1, -1, 1, 1, 1))
    @Test fun scaleVertical() = scale("scale-vertical", false, listOf(1, 1, 1, 1, -1, -1, -1)) { it.copy(gridScroll = "vertical") }
}
