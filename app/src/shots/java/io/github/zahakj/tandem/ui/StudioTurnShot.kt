package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** L1 and R1 through Make it yours, on two screens: what was made stays made, and the pages glide (studio-turn/). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class StudioTurnShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "studio-turn").apply { mkdirs() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100)); rule.waitForIdle(); Thread.sleep(6) }
    }
    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }
    private fun frame() { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }

    private fun open() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = io.github.zahakj.tandem.data.Look(homeLayout = "grid")) }
        Places.closeAll(); ChoicePicker.close(); StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close()
        IconGrid.openFolder = null; IconGrid.menu = null; Nav.menuFor = null; Nav.groupMenu = false; Nav.search = false
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(4000)
        ui { Studio.show(tab = Studio.Tab.Discover) }; settle(5000)
    }

    /** The pieces of the page on show, by what they are themselves: one made anew is another piece. */
    private fun pieces(): Set<Int> = listOf("deck-stage", "deck-thumb", "deck-knob", "deck-rail", "studio-tools", "tool-change-list")
        .flatMap { rule.onAllNodesWithTag(it, useUnmergedTree = true).fetchSemanticsNodes() }.mapTo(HashSet()) { it.id }
    private fun topPages() = listOf("playnext", "journal", "achievements").sumOf { rule.onAllNodesWithTag(it, useUnmergedTree = true).fetchSemanticsNodes().size }

    /** A second time through the tabs nothing in them is made again; held, no tool's page is made on the way. */
    @Test(timeout = 240_000) fun nothingMadeTwice() {
        open()
        val all = Studio.Tab.entries
        val first = HashMap<Studio.Tab, Set<Int>>()
        repeat(all.size) { first[Studio.tab] = pieces(); ui { Buttons.press(Button.R1) }; settle(1200) }
        assertEquals(Studio.Tab.Discover, Studio.tab)
        assertTrue("every page has pieces to ask of: ${first.mapValues { it.value.size }}", all.all { first[it].orEmpty().isNotEmpty() })
        val anew = ArrayList<String>()
        repeat(all.size) { (pieces() - first[Studio.tab].orEmpty()).let { if (it.isNotEmpty()) anew += "${Studio.tab}: ${it.size}" }; ui { Buttons.press(Button.R1) }; settle(1200) }
        assertTrue("made again: $anew", anew.isEmpty())

        // Held: a page every quarter of a second, always the one the last press asked for.
        var pages = 0
        for (n in 1..9) {
            ui { Buttons.press(Button.R1, repeat = true) }
            assertEquals(all[n % all.size], Studio.tab)
            repeat(15) { frame(); pages = maxOf(pages, topPages()) }
        }
        assertEquals("a tool's page over the home while only passing", 0, pages)
        settle(1200)
        assertEquals("a tool's page where it rests", if (Studio.tab == Studio.Tab.Tools) 1 else 0, topPages())
    }

    /** While nothing is pressed the other pages are made, so the first turn to them makes nothing; another look lets them go. */
    @Test(timeout = 240_000) fun madeAhead() {
        open()
        fun kept() = rule.onAllNodesWithTag("kept-pane", useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals("the five others, at rest", 5, kept())
        ui { Store.updateSettings { it.copy(look = it.look.copy(gridRows = 2)) } }; settle(100)
        assertEquals("nobody makes them again with every change", 0, kept())
        settle(4000)
        assertEquals("at rest again", 5, kept())
    }

    /** Every turn, and turns before the last is over, as a film: no frame is a jump. */
    @Test(timeout = 240_000) fun glides() {
        open()
        repeat(6) { ui { Buttons.press(Button.R1) }; settle(900) }
        val w = 620; val h = 540
        // Under the tabs' line and over the buttons, which change at once.
        fun page(b: Bitmap) = IntArray(w * 400).also { b.getPixels(it, 0, w, 960, 70, w, 400) }
        fun apart(a: IntArray, b: IntArray) = a.indices.sumOf { i -> (Math.abs((a[i] shr 16 and 255) - (b[i] shr 16 and 255)) + Math.abs((a[i] shr 8 and 255) - (b[i] shr 8 and 255)) + Math.abs((a[i] and 255) - (b[i] and 255))).toLong() } / (a.size * 3f)
        val presses = mapOf(1 to Button.R1, 31 to Button.R1, 61 to Button.R1, 91 to Button.R1, 121 to Button.L1, 126 to Button.R1, 130 to Button.R1, 134 to Button.R1)
        val cw = 310; val ch = cw * h / w; val across = 16
        val frames = ArrayList<IntArray>(); val kept = ArrayList<Bitmap>()
        for (i in 0 until 165) {
            presses[i]?.let { b -> ui { Buttons.press(b) } }
            frame()
            val b = SettingsClarityShot.picture(rule.activity)
            frames += page(b)
            if (presses.keys.any { i - it in 0..15 }) { val low = Bitmap.createBitmap(b, 960, 0, w, h); kept += Bitmap.createScaledBitmap(low, cw, ch, true); low.recycle() }
            b.recycle()
        }
        val sheet = Bitmap.createBitmap(across * (cw + 4), (kept.size + across - 1) / across * (ch + 4), Bitmap.Config.ARGB_8888); val to = android.graphics.Canvas(sheet)
        kept.forEachIndexed { i, b -> to.drawBitmap(b, (i % across * (cw + 4)).toFloat(), (i / across * (ch + 4)).toFloat(), null); b.recycle() }
        File(dir, "glides.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
        val said = ArrayList<String>(); val wrong = ArrayList<String>()
        for (p in listOf(1, 31, 61, 91)) {
            val whole = apart(frames[p - 1], frames[p + 28])
            val steps = (p..p + 28).map { apart(frames[it - 1], frames[it]) / whole }
            said += "turn at $p: " + steps.joinToString(" ") { "%.0f".format(it * 100) }
            val moving = steps.count { it > 0.02f }
            if (moving < 6) wrong += "the turn at $p is there in $moving frames"
        }
        File(dir, "glides.txt").writeText((said + wrong).joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        assertEquals("the last press counts", Studio.Tab.Discover, Studio.tab)
    }
}
