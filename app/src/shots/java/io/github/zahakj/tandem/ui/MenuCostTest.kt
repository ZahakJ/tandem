package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.MenuGame
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.MenuState
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.Pad
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The menu beside a running game: soon there, and still once nobody has touched it for a while. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w831dp-h467dp-land-xhdpi")
class MenuCostTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    // The minute may not turn over while a picture is compared with the one before it.
    @org.junit.Before fun oneMoment() { WallClock.now = { 1_767_300_000_000L } }
    @org.junit.After fun timeGoesOn() { WallClock.now = System::currentTimeMillis }

    private fun start(look: String, still: Boolean = false): MenuState {
        Store.init(rule.activity)
        Store.updateSettings { it.copy(reduceMotion = still, look = it.look.copy(overGame = OverGame(look))) }
        val state = MenuState(MenuItem.entries.toList(), across = look == OverGame.BAR)
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme(bare = true) { Box(Modifier0.fill) { InGameMenuSheet(state, MenuGame("x", "Harbor Lights", "snes", 1L), true, {}, {}) { inGameMenuWidth(it, 831.dp, 1f) } } } }
        return state
    }
    private object Modifier0 { val fill = androidx.compose.ui.Modifier.fillMaxSize() }

    private val page by lazy { Bitmap.createBitmap(rule.activity.window.decorView.width, rule.activity.window.decorView.height, Bitmap.Config.ARGB_8888) }
    private fun look(): IntArray {
        page.eraseColor(0); rule.activity.window.decorView.draw(Canvas(page))
        return IntArray(page.width * page.height).also { page.getPixels(it, 0, page.width, 0, 0, page.width, page.height) }
    }
    private fun pass(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }

    private val node = android.graphics.RenderNode("menu")

    /**
     * Milliseconds of one frame on this machine while moving along the rows, the middle of many: the app's own work
     * (composing, measuring and recording, as on a handheld), and then painting all of it without a graphics chip.
     */
    private fun frame(state: MenuState): Pair<Double, Double> {
        pass(2000)
        val on = if (state.across) Pad.Right else Pad.Down; val back = if (state.across) Pad.Left else Pad.Up
        val all = ArrayList<Long>(); val paint = ArrayList<Long>()
        fun List<Long>.middle() = drop(size / 3).sorted().let { it[it.size / 2] } / 1e6
        val v = rule.activity.window.decorView; node.setPosition(0, 0, v.width, v.height)
        repeat(6) { turn -> repeat(8) { rule.runOnUiThread { state.move(if (turn % 2 == 0) on else back) }; repeat(4) {
            val t = System.nanoTime(); pass(16)
            rule.runOnUiThread { val c = node.beginRecording(); v.draw(c); node.endRecording() }
            val u = System.nanoTime(); all += u - t
            v.draw(Canvas(page)); paint += System.nanoTime() - u
        } } }
        return all.middle() to paint.middle()
    }

    private fun seen(look: String) {
        val s = start(look)
        pass(160)
        val open = look()
        assertTrue("$look: it is there 160 ms after the press", open.count { it ushr 24 > 200 } > open.size * 0.15)
        frame(s)
        // Nothing moves half a minute after the last press: the game has the frames to itself.
        pass(45_000)
        val rest = look(); var moved = ""
        repeat(20) { n ->
            pass(250); val now = look()
            if (moved.isEmpty() && !now.contentEquals(rest)) {
                val at = now.indices.filter { now[it] != rest[it] }
                moved = "after ${n + 1} looks, x ${at.minOf { it % page.width }}..${at.maxOf { it % page.width }}, y ${at.first() / page.width}..${at.last() / page.width} of ${page.width} x ${page.height}"
            }
        }
        assertTrue("$look: still drawing at rest, $moved", moved.isEmpty())
    }

    @Test fun side() = seen(OverGame.SIDE)
    @Test fun card() = seen(OverGame.CARD)
    @Test fun bar() = seen(OverGame.BAR)
    @Test fun plain() = seen(OverGame.PLAIN)

    /** The work of a frame and the memory held, each look beside the plain one in the same run. */
    @Test fun noDearerThanThePlainOne() {
        Store.init(rule.activity)
        Store.updateSettings { it.copy(reduceMotion = false, look = it.look.copy(overGame = OverGame(OverGame.PLAIN))) }
        val at = androidx.compose.runtime.mutableStateOf<MenuState?>(null)
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme(bare = true) { Box(Modifier0.fill) { at.value?.let { s -> androidx.compose.runtime.key(s) { InGameMenuSheet(s, MenuGame("x", "Harbor Lights", "snes", 1L), true, {}, {}) { inGameMenuWidth(it, 831.dp, 1f) } } } } } }
        fun held(): Long { repeat(3) { System.gc(); Thread.sleep(40) }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } }
        val best = HashMap<String, Double>(); val paint = HashMap<String, Double>(); val memory = HashMap<String, Long>()
        for (turn in 0..2) for (look in OverGame.LOOKS) {
            val s = MenuState(MenuItem.entries.toList(), across = look == OverGame.BAR)
            rule.runOnUiThread { at.value = null }; pass(200); val before = held()
            rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(overGame = OverGame(look))) }; at.value = s }
            val (ms, drawn) = frame(s); paint[look] = minOf(paint[look] ?: Double.MAX_VALUE, drawn)
            best[look] = minOf(best[look] ?: Double.MAX_VALUE, ms); if (turn > 0) memory[look] = minOf(memory[look] ?: Long.MAX_VALUE, held() - before)
        }
        val said = OverGame.LOOKS.joinToString { "$it %.2f ms work, %.2f ms paint, %d KB".format(best[it], paint[it], memory[it]!! / 1024) }
        println("MENU COST $said")
        val plain = best[OverGame.PLAIN]!!
        System.getProperty("tandem.shots")?.let { java.io.File(it, "ingame-menu/cost.txt").apply { parentFile.mkdirs() }.writeText(said) }
        // Half a millisecond more at most, of a frame of 8.3: a shared machine measures its own noise below that (0.18 ms once). The handheld itself is measured by hand.
        for (look in OverGame.LOOKS) assertTrue("$look: $said", best[look]!! <= plain + 0.5)
    }

    /** With motion off Pip is there from the first frame, and a step draws its end at once. */
    @Test fun stillMeansStill() {
        val s = start(OverGame.SIDE, still = true); pass(400)
        val a = look(); pass(3000); assertTrue("a still Pip", look().contentEquals(a))
        rule.runOnUiThread { s.move(Pad.Down) }; pass(64)
        val b = look(); assertFalse(b.contentEquals(a)); pass(2000); assertTrue("one step, one picture", look().contentEquals(b))
    }

}
