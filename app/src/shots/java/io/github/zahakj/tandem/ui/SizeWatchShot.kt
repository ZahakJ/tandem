package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.BugReport
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.SizeNotes
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.util.zip.ZipFile

/** Something on the home drawn at another size than it has is noticed, written down and put right (SizeWatch.kt, issue #99). Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class SizeWatchShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "sizewatch").apply { mkdirs() } }
    private val file get() = File(ctx.noBackupFilesDir, "sizes.txt")
    private val clock = GridWidgets.key("clock-a")

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) {
            rule.mainClock.advanceTimeBy(16)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            rule.waitForIdle()
            if (it % 6 == 0) Thread.sleep(4)
        }
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }

    private fun notes(): List<String> { io.github.zahakj.tandem.rest(200); return SizeNotes(file).read() }

    private fun picture(name: String) = File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    private fun reset() {
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        Places.closeAll(); StartMenu.close(); Nav.closeOverlays(); FolderPopup.close()
        IconGrid.openFolder = null; IconGrid.menu = null; IconGrid.moving = null; GridDrag.landing = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Toasts.message = null
    }

    @Before fun fresh() {
        SettingsClarityShot.start(ctx)
        // The file is the process's, whichever test began it.
        SizeWatch::class.java.getDeclaredField("notes").apply { isAccessible = true }.set(SizeWatch, null)
        SizeWatch.init(ctx)
        file.delete()
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true) }
        ui { reset() }
        rule.mainClock.autoAdvance = false
    }

    @After fun away() = ui { reset() }

    // ---- One thing by itself, its layer wrong on purpose ----

    private class Part(val seen: SizeWatch.Seen) { var layer: MutableState<Float>? = null }

    /** [anew]: built anew as the grid's cells are. */
    private fun parts(vararg names: String, anew: Boolean = false): List<Part> {
        val all = names.map { Part(SizeWatch.Seen(it, SizeWatch.WIDGET + "clock").apply { grid = SizeWatch.Grid() }) }
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                Column { for (p in all) androidx.compose.runtime.key(if (anew) SizeWatch.turn(p.seen.key) else 0) {
                    val s = remember { mutableStateOf(1f) }
                    p.layer = s
                    Box(Modifier.size(100.dp, 50.dp).graphicsLayer { scaleX = s.value; scaleY = s.value }.sized(p.seen))
                } }
            }
        }
        settle(100)
        return all
    }

    @Test fun aWrongLayerIsFoundAndWritten() {
        val (bad, good) = parts("a-bad", "a-good")
        ui { bad.layer!!.value = 1.3f; SizeWatch.after("test step") }
        settle(900); assertEquals("not at once", emptyList<String>(), notes())
        settle(3000)
        val said = notes().single()
        assertTrue(said, "widget clock 1x1: drawn 1.30 of its size, 260x130 for 200x100 px" in said)
        assertTrue(said, "built anew; a second later: still 1.30" in said)
        assertTrue(said, "test step" in said)
        assertTrue(said, Regex("""layers from the inside: 1\.30 at 0 .*, 1\.00 at \d""").containsMatchIn(said))
        assertEquals(1f, good.layer!!.value); assertEquals("the right one is left alone", 0, SizeWatch.turn("a-good"))
        // One that stays is written and built once.
        ui { SizeWatch.after("test step") }; settle(4000)
        assertEquals(1, notes().size); assertEquals(1, SizeWatch.turn("a-bad"))
    }

    @Test fun oneBuiltAnewIsRightAgain() {
        val (bad) = parts("f-bad", anew = true)
        ui { bad.layer!!.value = 1.3f; SizeWatch.after("test step") }
        settle(1400); assertEquals("not before it is sure", 1.3f, bad.layer!!.value)
        settle(500); assertEquals("right within two seconds", 1f, bad.layer!!.value)
        settle(1500)
        val said = notes().single()
        assertTrue(said, "drawn 1.30 of its size" in said && "built anew; a second later: its own size" in said)
        // Wrong once more, it is put right once more.
        ui { bad.layer!!.value = 1.3f; SizeWatch.after("test step") }; settle(3500)
        assertEquals(1f, bad.layer!!.value); assertTrue(notes().last(), notes().size == 2 && "built anew before: 1" in notes().last())
    }

    /** Something opens in the second before the last look, and all is drawn smaller behind it: nothing is given up for that. */
    @Test fun theLastLookWaitsToo() {
        val (bad) = parts("g-bad", anew = true)
        ui { bad.layer!!.value = 1.3f; SizeWatch.after("test step") }
        settle(1900); assertEquals(1f, bad.layer!!.value)
        ui { IconGrid.menu = TileMenuTarget("g-bad", null); bad.layer!!.value = 0.86f }
        settle(1500); assertEquals("it waits", emptyList<String>(), notes())
        ui { IconGrid.menu = null; bad.layer!!.value = 1f }; settle(1500)
        assertTrue(notes().single(), Regex("""built anew; [23] seconds later: its own size""").containsMatchIn(notes().single()))
        // Open for longer than it waits: written without a last look, and not given up either.
        ui { bad.layer!!.value = 1.3f; SizeWatch.after("test step") }; settle(1900)
        ui { GridDrag.landing = GridDrag.Landing("g-bad", null, 1f); bad.layer!!.value = 0.86f }
        settle(7000); assertTrue(notes().last(), notes().size == 2 && "later: not looked at" in notes().last())
        ui { GridDrag.landing = null; bad.layer!!.value = 1.3f; SizeWatch.after("test step") }; settle(3500)
        assertEquals("still put right", 1f, bad.layer!!.value); assertEquals(3, SizeWatch.turn("g-bad"))
    }

    @Test fun theHighlightedOneAndOneThatComesBackByItselfAreLeft() {
        val (lit, late) = parts("b-lit", "b-late")
        ui { lit.seen.lit = true; lit.layer!!.value = 1.3f; late.layer!!.value = 1.3f; SizeWatch.after("test step") }
        settle(1400); ui { late.layer!!.value = 1f }
        settle(4000)
        assertEquals(emptyList<String>(), notes())
    }

    /** The highlight walks on and on, and the one it just left is still large at every look: the looks stop all the same. */
    @Test fun looksEndWhileTheHighlightWalks() {
        val all = parts("d-0", "d-1", "d-2", "d-3", "d-4", "d-5", "d-6", "d-7", "d-8", "d-9")
        ui { SizeWatch.after("test step") }
        val from = SizeWatch.looks
        for (i in 0 until 10) { ui { all.forEachIndexed { n, p -> p.seen.lit = n == i; p.layer!!.value = if (n == i || n == i - 1) 1.3f else 1f } }; settle(500) }
        assertTrue("${SizeWatch.looks - from} looks", SizeWatch.looks - from in 2..5)
        ui { all.forEach { it.seen.lit = false; it.layer!!.value = 1f } }
        settle(3000)
        assertEquals(emptyList<String>(), notes())
    }

    /** A widget's kind from somebody else's file is never written. */
    @Test fun aKindThatIsNotOursIsNotNamed() {
        val seen = SizeWatch.Seen("e-made", SizeWatch.WIDGET + "coral quest").apply { grid = SizeWatch.Grid() }
        rule.setContent { Box(Modifier.size(100.dp, 50.dp).graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.sized(seen)) }
        settle(100)
        ui { SizeWatch.after("test step") }; settle(4000)
        val said = notes().single() + rule.runOnUiThread<String> { SizeWatch.now() }
        assertTrue(said, "\nwidget 1x1: drawn 1.30" in said && "coral" !in said)
    }

    @Test fun nothingIsAskedWhileOneIsInHandOrOnItsWay() {
        val (bad) = parts("c-bad")
        ui { bad.layer!!.value = 1.3f; GridDrag.landing = GridDrag.Landing("c-bad", null, 1f); SizeWatch.after("test step") }
        settle(7000)
        val looks = SizeWatch.looks
        settle(7000)
        assertEquals("it gives up", looks, SizeWatch.looks)
        ui { GridDrag.landing = null; IconGrid.menu = TileMenuTarget("c-bad", null); SizeWatch.after("test step") }
        settle(4000)
        assertEquals(emptyList<String>(), notes())
    }

    // ---- The home ----

    private fun home(one: Boolean = false, both: Boolean = false) {
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "grid", gridScroll = "horizontal", gridRows = if (one) 1 else 3, focusScale = 1.3f)) }
        // In one row there is room for the clock and a few tiles beside it.
        val three = if (one) listOf("clock") else listOf("clock", "storage", "memory")
        WidgetStore.updateWidgets { three.map { Widget("$it-a", it, place = WidgetPlace.Grid) } }
        val keys = three.map { GridWidgets.key("$it-a") }
        IconGridStore.update { IconGridConfig(order = if (one) keys else keys + listOf("", "", ""), lanes = 3, added = keys, spans = keys.associateWith { GridSpan(2, 1) }) }
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.3f, 1f), LocalLibraryGuest provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Themes.Driver()
                    if (!both) SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    else Column {
                        val below = Store.settings.look.swapScreens
                        Box(Modifier.weight(1f)) { SwapStage(ScreenSlot.Top) { TandemTheme { if (below) BottomContent() else Main(1) } } }
                        Box(Modifier.weight(1f)) { SwapStage(ScreenSlot.Bottom) { TandemTheme { if (below) Main(1) else BottomContent() } } }
                    }
                }
            }
        }
        settle(5000)
    }

    private fun go(key: String) { ui { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }; settle(1200) }

    /** [tiles]: at least so many are on show at first; one row may have no room for any beside the clock. */
    private fun quiet(rows: List<Int>, tiles: Int = 4) {
        val there = SizeWatch.there
        assertTrue("the clock is there", there.any { it.key == clock && it.card != null })
        assertTrue("tiles too: ${there.map { it.kind }}", there.count { it.kind == "tile" } >= tiles)
        assertTrue("and the dock", there.any { it.kind == "dock" })
        val built = there.sumOf { SizeWatch.turn(it.key) }
        go(clock)
        assertTrue("highlighted", there.first { it.key == clock }.lit)
        ui { SizeWatch.after("test step") }; settle(3500)
        go("app:*")
        for (r in rows) { ui { Store.updateSettings { it.copy(look = it.look.copy(gridRows = r)) } }; settle(4500) }
        ui { StartMenu.show() }; settle(1500); ui { StartMenu.close() }; settle(3500)
        val said = SizeWatch.now()
        assertTrue(said, Regex("""widget clock 2x1: (0\.9[89]|1\.0[01]), """).containsMatchIn(said))
        assertEquals("nothing is off", emptyList<String>(), notes())
        assertEquals("and nothing built anew", built, SizeWatch.there.sumOf { SizeWatch.turn(it.key) })
        val looks = SizeWatch.looks
        settle(6000)
        assertEquals("nothing runs at rest", looks, SizeWatch.looks)
    }

    @Test fun anOrdinaryHomeIsRight() { home(); quiet(listOf(2, 4, 3)); picture("home") }

    /** Behind the Studio the whole home is drawn smaller: that is no fault of its tiles. */
    @Test fun theStudioLeavesAHealthyHomeAlone() {
        home(); go("app:*")
        val built = SizeWatch.there.sumOf { SizeWatch.turn(it.key) }
        fun clockAt() = Regex("""widget clock 2x1: ([0-9.]+), """).find(SizeWatch.now())!!.groupValues[1].toFloat()
        repeat(2) {
            ui { StartMenu.show() }; settle(1500)
            ui { StartMenu.close(); Studio.show() }; settle(6000)
            picture("studio"); assertTrue("the home rests smaller: ${clockAt()}", clockAt() < 0.93f)
            // Closed, and looked at while it comes forward.
            ui { Studio.close(); if (Studio.leaving) Studio.leaveWith(1); SizeWatch.after("test step") }; settle(6000)
            assertTrue("closed", !Studio.open); assertEquals(1f, clockAt(), 0.02f)
        }
        assertEquals("no note", emptyList<String>(), notes())
        assertEquals("nothing built anew", built, SizeWatch.there.sumOf { SizeWatch.turn(it.key) })
    }

    @Test fun oneRowToo() { home(one = true); picture("one-row-first"); quiet(listOf(3, 1), tiles = 0); picture("one-row") }

    @Test fun aClockLeftLargeByTheRowsIsWrittenAndPutRight() {
        home()
        go("app:*")
        val seen = SizeWatch.there.first { it.key == clock }
        val row = seen.grid!!.row!!
        // As if the row's own size had never been let go of.
        ui {
            RowGlide::class.java.getDeclaredField("was").apply { isAccessible = true }.set(row, mapOf(clock to (1.3f to 1f)))
            RowGlide::class.java.getDeclaredField("gone\$delegate").apply { isAccessible = true }.get(row).let { it as androidx.compose.runtime.MutableFloatState }.floatValue = 1f
            SizeWatch.after("test step")
        }
        // The layer reads it when it is drawn again; the zoom's own state would do that.
        ui { Store.updateSettings { it.copy(look = it.look.copy(gridRows = 2)) } }; settle(300)
        ui { Store.updateSettings { it.copy(look = it.look.copy(gridRows = 3)) } }; settle(900)
        picture("clock-large"); assertTrue("it is large", "widget clock 2x1: 1.30" in SizeWatch.now())
        settle(5600); picture("clock-right")
        val said = notes().single()
        assertTrue(said, "widget clock 2x1: drawn 1.30 of its size" in said)
        assertTrue(said, "left behind 1.30 (held 1.30, 1.00 of it still there, nothing easing it)" in said && "grown 0.00" in said)
        assertTrue(said, "built anew; a second later: its own size" in said)
        assertTrue(said, "1 of 1, horizontal" in said && "last highlighted: dock 1x1, " in said && "px a dp" in said)
        assertTrue(said, "rows changed" in said)
        // Not again and again.
        ui { SizeWatch.after("test step") }; settle(4500)
        assertEquals(1, notes().size)
        go(clock); assertTrue("it takes the highlight as before", SizeWatch.there.first { it.key == clock }.lit); go("app:*")

        // The report has it, with the sizes now, and names nothing of the player's.
        val zip = BugReport.write(ctx, rule.runOnUiThread<String> { SizeWatch.now() })
        val part = ZipFile(zip).use { z -> z.getInputStream(z.getEntry("sizes.txt")).reader().readText() }
        File(dir, "sizes.txt").writeText(part)
        assertTrue(part, part.startsWith("Sizes now:") && "widget clock 2x1: 1.00" in part && said.lineSequence().first() in part)
        for (g in Libraries.games) for (name in listOf(g.title, g.fileTitle, g.key)) assertTrue("$name in $part", !part.contains(name, ignoreCase = true))
        assertTrue(part, Store.settings.look.theme !in part && "/" !in part && "com." !in part)
    }

    /** The same home as the library goes to the lower screen and back, its rows there being others. */
    @Config(qualifiers = "w1920dp-h2160dp-port-mdpi")
    @Test fun swappedScreensToo() {
        home(both = true)
        go("app:*")
        for (below in listOf(true, false, true)) {
            ui { Store.updateSettings { it.copy(look = it.look.copy(swapScreens = below)) } }; settle(6000)
            val at = SizeWatch.there.first { it.key == clock }.grid!!.slot
            assertEquals(if (below) ScreenSlot.Bottom else ScreenSlot.Top, at)
            val said = SizeWatch.now()
            assertTrue(said, Regex("""widget clock 2x1: (0\.9[89]|1\.0[01]), """).containsMatchIn(said))
        }
        picture("swapped")
        assertEquals("nothing is off", emptyList<String>(), notes())
    }
}
