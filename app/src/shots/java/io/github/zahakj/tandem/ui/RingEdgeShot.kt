package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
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
import kotlin.math.roundToInt

/**
 * The travelling ring (TravelRing.kt) at the ends of the icon grid: pushed by finger, the highlighted icon goes under the
 * bar or the dock and its ring goes with it, cut and faded as much, never drawn over them. Pictures in `ringedge/`. Only
 * with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class RingEdgeShot {
    /** How far outside a tile its ring may be: it grows with the tile, a larger one more. */
    private val outside = 6..60

    /** Pushes looked at once the icon is gone: a whole row's worth. */
    private val GONE = 20

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "ringedge").apply { mkdirs() } }
    private val home = Route.Home.key
    private var on = ""

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 50) { rule.mainClock.advanceTimeBy(50); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); rule.waitForIdle(); Thread.sleep(4) }
    }

    private fun picture(name: String? = null): Bitmap = SettingsClarityShot.picture(rule.activity).also { b ->
        if (name != null) File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The grid scrolling [way] with the [nth] game highlighted (or the very first tile), its icons large: more rows than the screen shows on either side of it. */
    private fun open(way: String, nth: Int?) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = "grid", gridScroll = way, gridAcross = 4, gridRows = 3, highlightTravel = true)) }
        assertTrue("the ring travels", TravelRing.wanted)
        Toasts.message = null
        val games = Libraries.all.orEmpty().flatMap { it.games }.map { "game:${it.key}" }
        IconGridStore.update { it.copy(added = games) }
        on = nth?.let { games[it] } ?: "s:${Libraries.all.orEmpty().first().platform.id}"
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.forget(home); FocusMemory.remember(home, on)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Themes.Driver()
                TandemTheme { Box(Modifier.fillMaxSize().background(Color.Black)) { Main(1) } }
            }
        }
        settle(5000)
    }

    /** The highlighted icon's whole box, seen or not; null when it is gone. */
    private fun whole(): Rect? = SwapFx.tiles[on]?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }

    /** What the grid lets through of it. */
    private fun seen(): Rect? = SwapFx.tiles[on]?.takeIf { it.isAttached }?.boundsInRoot()

    /** How bright the pixel [x], [y] is, 0 to 255. */
    private fun Bitmap.light(x: Int, y: Int): Int = getPixel(x.coerceIn(0, width - 1), y.coerceIn(0, height - 1)).let { ((it shr 16 and 255) + (it shr 8 and 255) + (it and 255)) / 3 }

    /** The ring above, below, left and right of the icon at [t]: the brightest pixel just outside each side's middle. */
    private fun Bitmap.ring(t: Rect): List<Int> {
        val x = t.center.x.roundToInt(); val y = t.center.y.roundToInt()
        return listOf(outside.maxOf { light(x, t.top.roundToInt() - it) }, outside.maxOf { light(x, t.bottom.roundToInt() + it) }, outside.maxOf { light(t.left.roundToInt() - it, y) }, outside.maxOf { light(t.right.roundToInt() + it, y) })
    }

    /** The finger pushes the grid by [step] px a frame and stays down; [each] looks after every push until the icon is gone, and a whole row past it (the grid keeps it just outside its edge, in the first column). */
    private fun push(step: Offset, each: (Int, Rect?) -> Unit) {
        val root = rule.onAllNodes(isRoot())[0]
        val from = Offset(960f, 540f)
        root.performTouchInput { down(from) }
        settle(50)
        var past = 0
        for (n in 1..60) {
            root.performTouchInput { moveBy(step) }
            settle(50)
            val t = whole()
            each(n, t)
            if (seen()?.let { it.width > 0f && it.height > 0f } != true) past++
            if (past == GONE) { root.performTouchInput { up() }; return }
        }
        error("the icon never left: ${whole()}")
    }

    /** What is drawn in [strip] stays as it was, but for the picture behind drifting on. */
    private fun same(say: String, was: Bitmap, now: Bitmap, strip: Rect) {
        var other = 0
        for (y in strip.top.roundToInt() until strip.bottom.roundToInt()) for (x in strip.left.roundToInt() until strip.right.roundToInt()) if (abs(was.light(x, y) - now.light(x, y)) > 60) other++
        assertEquals(say, 0, other)
    }

    /** Up under the bar ([up]) or down under the dock. */
    private fun under(up: Boolean, name: String) {
        open("vertical", nth = 16)
        val still = whole()!!
        val before = picture("$name-rest")
        assertTrue("whole at rest: ${before.ring(still)}", before.ring(still).all { it > 150 })
        var edge = Float.NaN
        assertTrue("not in the first column, where the grid keeps it once it is gone: $still", still.left > still.width)
        var half = false
        var gaps = 0
        push(Offset(0f, if (up) -24f else 24f)) { n, t ->
            val seen = seen()
            if (t != null && seen != null && seen.height > 0f && seen.height < t.height - 1f) edge = if (up) seen.top else seen.bottom
            if (edge.isNaN()) return@push
            val now = picture()
            // Beside the grid, as wide as the ring.
            val side = Rect(still.left - 30f, if (up) 0f else edge + 1f, still.right + 30f, if (up) edge - 1f else 1080f)
            same("$name $n: over what is beside the grid, icon at $t", before, now, side)
            // Gone: between two rows there is nothing at the edge, in no column.
            if (seen?.let { it.height > 0f } != true) {
                val rows = if (up) 2..12 else -12..-2
                fun lit(xs: IntRange) = xs.maxOf { x -> rows.maxOf { now.light(x, edge.roundToInt() + it) } }
                val strip = Rect(0f, edge + rows.first, 1920f, edge + rows.last)
                // Rows above are full, so its own column tells; the last one below isn't, so there the icons' places do.
                val gap = if (up) SwapFx.tiles.none { (key, at) -> key != on && at.isAttached && Rect(at.positionInRoot(), at.size.toSize()).overlaps(strip) }
                    else lit(still.left.roundToInt()..still.right.roundToInt()) < 12
                if (gap) {
                    gaps++
                    val all = lit(20..1900)
                    if (all >= 24) picture("$name-left")
                    assertTrue("$name $n: something left at the edge, $all", all < 24)
                }
            }
            if (t != null && !half && (if (up) t.center.y <= edge + 12f else t.center.y >= edge - 12f)) {
                half = true
                picture("$name-half")
                // Its sides run out towards the edge as the icon does.
                val y = (edge + if (up) 3 else -3).roundToInt()
                val far = (t.center.y + (if (up) 1 else -1) * t.height * 0.3f).roundToInt()
                val l = t.left.roundToInt()
                val near = outside.maxOf { now.light(l - it, y) }; val in_ = outside.maxOf { now.light(l - it, far) }
                assertTrue("$name: fades at the edge: $near there, $in_ inside", near < in_ / 2)
            }
        }
        assertTrue("seen half way", half)
        assertTrue("seen between two rows once gone", gaps > 0)
        picture("$name-gone")
    }

    @Test fun underTheBar() = under(up = true, name = "bar")
    @Test fun underTheDock() = under(up = false, name = "dock")

    /** The first row has its whole ring, up against the bar. */
    @Test fun firstRowIsWhole() {
        open("vertical", nth = null)
        val t = whole()!!
        val b = picture("first-row")
        assertTrue("whole: ${b.ring(t)}", b.ring(t).all { it > 150 })
    }

    /** Sideways it fades with its icon at the screen's edge. */
    @Test fun sideways() {
        open("horizontal", nth = 14)
        val rest = whole()!!
        assertTrue("whole at rest", picture("side-rest").ring(rest).all { it > 150 })
        var half = false
        push(Offset(-24f, 0f)) { _, t ->
            if (t != null && !half && t.center.x <= 10f) {
                half = true
                val b = picture("side-half")
                fun top(x: Int) = outside.maxOf { b.light(x, t.top.roundToInt() - it) }
                assertTrue("fades: ${top(3)} at the edge, ${top((t.right - t.width * 0.25f).roundToInt())} inside", top(3) < top((t.right - t.width * 0.25f).roundToInt()))
            }
        }
        assertTrue("seen half way", half)
    }

    /** Pages end at the screen's edge with no fade, and a page has its rings whole. */
    @Test fun pages() {
        open("paged", nth = 14)
        val t = whole()!!
        assertTrue("whole", picture("pages").ring(t).all { it > 150 })
    }
}
