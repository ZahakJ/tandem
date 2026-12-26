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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.abs

/**
 * The number of rows changes, there and back, with the grid on the bottom screen: no frame of either screen is darker or
 * lighter than the one before it by more than a glide makes it, the highlight stays where it is, and the other screen
 * shows what it showed. Each step at rest, and the frames around a jump, go to `gridflash/`; only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3200dp-h1080dp-land-mdpi")
class GridFlashShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "gridflash").apply { mkdirs() } }

    private fun frame() {
        rule.mainClock.advanceTimeBy(16)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        rule.waitForIdle()
    }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) { frame(); if (it % 6 == 0) Thread.sleep(8) }
    }

    /** Both screens now, small. */
    private fun picture(): Bitmap {
        val b = SettingsClarityShot.picture(rule.activity)
        return Bitmap.createScaledBitmap(b, 800, 270, true).also { if (it !== b) b.recycle() }
    }

    /** The mean brightness, 0 to 255, of the first ([low] false) or the second screen of [b]. */
    private fun light(b: Bitmap, low: Boolean): Float {
        val (x, w, h) = if (low) Triple(480, 320, 240) else Triple(0, 480, 270)
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, x, 0, w, h)
        var sum = 0.0
        for (p in px) sum += 0.299 * (p shr 16 and 255) + 0.587 * (p shr 8 and 255) + 0.114 * (p and 255)
        return (sum / px.size).toFloat()
    }

    /** [arrange]: the grid from the games' keys. [on]: the key highlighted, once the grid is there. */
    private fun walk(name: String, arrange: (List<String>) -> IconGridConfig, on: (List<String>) -> String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings {
            it.copy(
                welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true,
                look = it.look.copy(homeLayout = "grid", gridRows = 4, gridRowsBelow = 4, swapScreens = true, motion = "bouncy"),
            )
        }
        Toasts.message = null
        val games = Libraries.all.orEmpty().flatMap { it.games }.map { "game:${it.key}" }
        IconGridStore.update { arrange(games) }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 1920.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { BottomContent() } } }
                    }
                    Box(with(d) { Modifier.width(1280.toDp()).then(Modifier.fillMaxHeight(960f / 1080f)) }.clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { Main(1) } }
                    }
                }
            }
        }
        settle(3000)
        val key = on(IconGrid.home!!.slots)
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }
        settle(2500)
        val wrong = ArrayList<String>()
        val shown = Selection.current
        val at = FocusMemory.get(Route.Home.key)
        if (at != key) wrong += "the highlight never got to $key: $at"
        var was = picture()
        val log = StringBuilder("$key, $shown\n")
        for ((n, by) in listOf(-1, -1, -1, 1, 1, 1).withIndex()) {
            rule.runOnUiThread { IconGrid.zoom(by) }
            for (f in 0 until 48) {
                frame()
                val now = picture()
                val low = light(now, low = true)
                val before = light(was, low = true)
                val other = light(now, low = false)
                val held = light(was, low = false)
                log.appendLine("$n $f $low $other ${FocusMemory.get(Route.Home.key)}")
                if (abs(low - before) > JUMP || abs(other - held) > STILL) {
                    val what = "step $n frame $f: the grid's screen $before to $low, the other $held to $other"
                    if (wrong.size < 4) for ((i, b) in listOf(was, now).withIndex()) File(dir, "$name-$n-$f-$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    wrong += what
                }
                was.recycle(); was = now
            }
            File(dir, "$name-rest-$n.png").outputStream().use { was.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // The focus itself, and whole on the screen: a highlight cut off at the edge, or on two spots, is lost.
            val lit = rule.onAllNodes(isFocused()).fetchSemanticsNodes().map { it.boundsInRoot }
            if (lit.size != 1 || lit[0].left < 1920f + 8 || lit[0].right > 3200f - 8 || lit[0].width < 40f) wrong += "step $n: the focus is at $lit"
            val now = FocusMemory.get(Route.Home.key)
            if (now == null || !PageFocus.has(Route.Home.key, now)) wrong += "step $n: $now is not there"
            if (Selection.current != shown) wrong += "step $n: the highlight moved from $shown to ${Selection.current}"
        }
        File(dir, "$name.txt").writeText(log.toString() + wrong.joinToString("\n", "\n"))
        assertTrue("$name: ${wrong.size}: ${wrong.take(6)}", wrong.isEmpty())
    }

    @Test fun aGame() = walk("game", { g -> IconGridConfig(added = g) }) { s -> s.filter { it.startsWith("game:") }[9] }
    @Test fun aSystem() = walk("system", { g -> IconGridConfig(added = g) }) { s -> s.first { it.startsWith("s:") } }

    /** Far past the last tile of a grid that is nearly empty. */
    @Test fun anEmptySpotFarOut() = walk("empty-far", { g -> IconGridConfig(lanes = 4, order = g.take(6), added = g.take(6)) }) { s -> gapKey(s.size + 13) }

    private companion object {
        /** What a glide changes from one frame to the next: tiles cross the edge, the card grows. */
        const val JUMP = 5f
        /** The other screen's own slow motion: its picture drifting, a star. */
        const val STILL = 1.5f
    }
}
