package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.After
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

/** The highlight stepping over the icon grid, frame by frame: pressed once, and held. Pictures in `step/`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class HighlightStepShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "step").apply { mkdirs() } }
    private var since = 0L

    private fun settle(ms: Int, by: Long = 50) = repeat((ms / by).toInt()) { rule.mainClock.advanceTimeBy(by); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(by)); rule.waitForIdle() }

    private fun picture(name: String) = SettingsClarityShot.picture(rule.activity).let { b -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    private fun key(action: Int, repeat: Int = 0, code: Int = KeyEvent.KEYCODE_DPAD_RIGHT) = rule.runOnUiThread {
        val now = android.os.SystemClock.uptimeMillis()
        if (action == KeyEvent.ACTION_DOWN && repeat == 0) since = now
        Selection.holding(action == KeyEvent.ACTION_DOWN && repeat > 0)
        rule.activity.dispatchKeyEvent(KeyEvent(since, now, action, code, repeat))
    }

    /** Every tile that is grown now, with how much. */
    private fun grown(): List<String> = SizeWatch.now().lines().filter { it.trim().startsWith("tile") }

    private fun open(layout: String = "grid") {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = layout, gridScroll = "vertical", gridAcross = 8, highlightTravel = true)) }
        if (layout == "grid") assertTrue("the ring travels", TravelRing.wanted)
        Toasts.message = null
        val games = Libraries.all.orEmpty().flatMap { it.games }.map { "game:${it.key}" }
        IconGridStore.update { it.copy(added = games) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.forget(Route.Home.key); FocusMemory.remember(Route.Home.key, "s:${Libraries.all.orEmpty().first().platform.id}")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Themes.Driver()
                TandemTheme { Box(Modifier.fillMaxSize().background(Color.Black)) { Main(1) } }
            }
        }
        settle(5000)
    }

    @After fun letGo() = Selection.holding(false)

    /** Where the orbit's covers stand, every other point of it, light and dark. */
    private fun covers(): IntArray {
        val b = SettingsClarityShot.picture(rule.activity)
        val xs = (b.width * 0.36f).toInt() until (b.width * 0.64f).toInt() step 2
        val ys = (b.height * 0.16f).toInt() until (b.height * 0.46f).toInt() step 2
        return IntArray(xs.count() * ys.count()) { i -> b.getPixel(xs.first + i % xs.count() * 2, ys.first + i / xs.count() * 2).let { c -> (c shr 16 and 255) + (c shr 8 and 255) + (c and 255) } }.also { b.recycle() }
    }

    private fun apart(a: IntArray, b: IntArray): Double = a.indices.sumOf { kotlin.math.abs(a[it] - b[it]) }.toDouble() / a.size

    /** The covers over the orbit come in once, out of nothing: they never stand there whole for a frame, go, and come again. */
    @Test fun orbitCoversComeOnce() {
        open("orbit")
        val old = covers()
        key(KeyEvent.ACTION_DOWN); key(KeyEvent.ACTION_UP)
        val seen = (0 until 60).map { n -> settle(16, 16); if (n < 24) picture("orbit-%02d".format(n)); covers() }
        val whole = apart(old, seen.last())
        assertTrue("other covers came", whole > 8)
        val change = seen.indexOfFirst { apart(it, old) > whole * 0.1 }
        // From the first frame without the old ones: hardly anything there, and nearer to how they end with every frame.
        val left = seen.drop(change).map { apart(it, seen.last()) }
        val words = "changes at $change, still to come: " + left.joinToString(" ") { "%.0f".format(it) }
        val back = (1 until left.size).filter { left[it] > left[it - 1] + left.max() * 0.15 }
        assertTrue("they went again at $back, $words", back.isEmpty())
    }

    /**
     * Round the orbit and back, slowly and so fast that the next step comes while covers are still on their way: other
     * covers in other numbers each time. What one of them remembered was once handed to the next, which ended Tandem.
     */
    @Test fun orbitManySteps() {
        open("orbit")
        val seen = HashSet<String?>()
        for (wait in listOf(400, 96, 32, 16)) for (code in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT)) repeat(12) {
            key(KeyEvent.ACTION_DOWN, code = code); key(KeyEvent.ACTION_UP, code = code)
            settle(wait, 16)
            seen += FocusMemory.get(Orbit.ROUTE)
        }
        settle(1000)
        assertTrue("it stepped: $seen", seen.size > 3)
    }

    @Test fun pressedAndHeld() {
        open()
        assertEquals("one tile grown at rest: ${grown()}", 1, grown().size)
        val from = FocusMemory.get(Route.Home.key)
        key(KeyEvent.ACTION_DOWN); key(KeyEvent.ACTION_UP)
        for (n in 0 until 20) { settle(16, 16); picture("press-%02d".format(n)) }
        assertTrue("it moved on", FocusMemory.get(Route.Home.key) != from)
        assertTrue("grown where it is: ${grown()}", grown().size == 1 && "highlighted" in grown().single())

        // Held: every repeat moves it on, and no tile it passes grows; the one it left shrinks at once.
        key(KeyEvent.ACTION_DOWN)
        settle(400)
        val seen = HashSet<String?>()
        for (n in 1..4) {
            key(KeyEvent.ACTION_DOWN, n)
            seen += FocusMemory.get(Route.Home.key)
            for (f in 0 until 3) { settle(16, 16); picture("held-%02d".format((n - 1) * 3 + f)) }
            if (n > 2) assertEquals("passing $n: ${grown()}", 0, grown().size)
        }
        assertEquals("every repeat counts", 4, seen.size)
        // Let go, the one it stops on grows.
        key(KeyEvent.ACTION_UP)
        for (n in 0 until 12) { settle(16, 16); picture("rest-%02d".format(n)) }
        settle(300)
        assertTrue("the last one grows: ${grown()}", grown().size == 1 && "highlighted" in grown().single())
    }

    /**
     * A held on the item a layout draws itself, then let go, frame by frame (pictures in `own/`): it gives way under the
     * press. On games (a system in the orbit), which only a test may press: here nothing can start.
     */
    private fun ownItemGives(layout: String, view: String? = null, still: Boolean = false) {
        PrismMemory.remember("continue", null)
        open(layout)
        if (still) Store.updateSettings { it.copy(reduceMotion = true) }
        if (view != null) {
            Store.updateSettings { it.copy(look = it.look.withView(view)) }
            rule.runOnUiThread { Nav.goNow(Route.System("snes")) }
            settle(3000)
        }
        // The orbit's own are systems and collections: what one opens comes only as A is let go.
        fun onOwn() = Selection.current.let { it is io.github.zahakj.tandem.Selected.GameItem || layout == "orbit" && it is io.github.zahakj.tandem.Selected.System }
        for (code in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN)) if (!onOwn()) {
            key(KeyEvent.ACTION_DOWN, code = code); key(KeyEvent.ACTION_UP, code = code); settle(2000)
        }
        val on = Selection.current
        assertTrue("on an item of its own: $on", onOwn())
        // Until every picture has come.
        var last: Bitmap? = null
        for (i in 0 until 60) { settle(500); Thread.sleep(60); val b = SettingsClarityShot.picture(rule.activity); val same = last?.sameAs(b) == true; last = b; if (same && i > 5) break }
        val name = (view ?: layout) + if (still) "-still" else ""
        val out = File(dir.parentFile, "own/$name").apply { mkdirs() }
        var n = 0
        fun frame(): IntArray {
            settle(16, 16)
            val b = SettingsClarityShot.picture(rule.activity)
            val small = Bitmap.createScaledBitmap(b, 960, 540, true)
            File(out, "%03d.jpg".format(n++)).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            return IntArray(960 * 540).also { small.getPixels(it, 0, 960, 0, 0, 960, 540); small.recycle(); b.recycle() }
        }
        fun moved(a: IntArray, b: IntArray) = a.indices.count { i -> kotlin.math.abs((a[i] shr 8 and 255) - (b[i] shr 8 and 255)) > 24 }
        val rest = frame()
        // As long with nothing pressed: what moves by itself.
        val alone = (1..16).maxOf { moved(rest, frame()) }
        key(KeyEvent.ACTION_DOWN, code = KeyEvent.KEYCODE_BUTTON_A)
        val held = (1..16).map { moved(rest, frame()) }
        assertEquals("nothing opens while it is held", on, Selection.current)
        key(KeyEvent.ACTION_UP, code = KeyEvent.KEYCODE_BUTTON_A)
        val after = (1..30).map { moved(rest, frame()) }
        val words = "$name: by itself $alone, held $held, let go $after"
        File(out.parentFile, "$name.txt").writeText(words)
        if (still) assertTrue("nothing moves with Reduce motion, $words", held.max() <= alone + 200)
        else assertTrue("it gives way, $words", held.last() > alone * 2 + 300)
    }

    @Test fun ownItemStage() = ownItemGives("stage")
    @Test fun ownItemStageStill() = ownItemGives("stage", still = true)
    @Test fun ownItemSpotlight() = ownItemGives("spotlight")
    @Test fun ownItemOrbit() = ownItemGives("orbit")
    @Test fun ownItemPrism() = ownItemGives("prism")
    @Test fun ownItemShelf() = ownItemGives("shelves", "shelf")
    @Test fun ownItemCase() = ownItemGives("shelves", "case")

    /**
     * Reduce motion on, This week opened and closed again at once, sooner and later: the highlight is back on its tile
     * each time. It was on nothing, and the next press went to the last game played.
     */
    @Test fun stillFolderClosedEarly() {
        open()
        Store.updateSettings { it.copy(reduceMotion = true) }
        settle(500)
        val route = Route.Home.key
        val tile = checkNotNull(SmartFolders.tileKey(Route.Collection(io.github.zahakj.tandem.ThisWeek.ID)) ?: homeTileKey(Route.Collection(io.github.zahakj.tandem.ThisWeek.ID)))
        FocusMemory.remember(route, tile); rule.runOnUiThread { Nav.focusTick++ }
        settle(1500)
        assertEquals("on the tile", tile, FocusMemory.holder(route))
        val wrong = ArrayList<String>()
        // Again and again with nothing pressed in between: it was every second time.
        for (n in listOf(0, 0, 0, 1, 2, 3, 3, 4, 6, 6, 8, 12, 12, 18, 24)) {
            key(KeyEvent.ACTION_DOWN, code = KeyEvent.KEYCODE_BUTTON_A); settle(48, 16)
            key(KeyEvent.ACTION_UP, code = KeyEvent.KEYCODE_BUTTON_A)
            assertTrue("opened, $n", FolderPopup.route != null)
            settle(n * 16, 16)
            rule.runOnUiThread { FolderPopup.back() }
            val way = ArrayList<String>()
            repeat(90) { settle(16, 16); (FocusMemory.holder(route) ?: "none").let { h -> if (way.lastOrNull() != h) way += h } }
            if (FocusMemory.holder(route) != tile) wrong += "closed after $n frames: $way, remembered ${FocusMemory.get(route)}"
            if (wrong.isNotEmpty()) break
        }
        // On a device the folder is out of the way first, and Android gives the focus to the first thing that may have it
        // before the tile has asked. This clock hands out no focus of its own, so it is asked who might have it just then.
        key(KeyEvent.ACTION_DOWN, code = KeyEvent.KEYCODE_BUTTON_A); settle(48, 16); key(KeyEvent.ACTION_UP, code = KeyEvent.KEYCODE_BUTTON_A)
        settle(500, 16)
        rule.runOnUiThread {
            val layer = checkNotNull(Layers.top) { "no folder" }
            FolderPopup.back()
            Layers.pop(layer)
            assertTrue("the tile may", FocusMemory.mayTake(route, tile))
            if (FocusMemory.mayTake(route, "resume")) wrong += "the last game played may take the highlight from the tile"
        }
        settle(1500)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
