package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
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
import kotlin.math.abs

/** Small things seen for a few frames only: a logo loaded again, a lifted cartridge, a folder landing on its tile, the details behind it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class SmallLeftoversShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "small").apply { mkdirs() } }

    private fun settle(ms: Int, by: Long = 50) = repeat((ms / by).toInt()) { rule.mainClock.advanceTimeBy(by); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(by)); rule.waitForIdle() }
    private fun shot(): Bitmap = SettingsClarityShot.picture(rule.activity)
    private fun save(b: Bitmap, name: String) = File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun light(c: Int) = (c shr 16 and 255) + (c shr 8 and 255) + (c and 255)

    private fun start(layout: String = "grid") {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = layout, gridScroll = "vertical", gridAcross = 8)) }
        Toasts.message = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
    }

    private fun home() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Themes.Driver()
                TandemTheme { Box(Modifier.fillMaxSize().background(Color.Black)) { Main(1) } }
            }
        }
        settle(5000)
    }

    /** A logo is as wide whatever size its picture was read at before: small, large, or its own. */
    @Test fun logoKeepsItsSize() {
        start()
        val game = Libraries.all.orEmpty().flatMap { it.games }.first { it.title == "Comet Courier" }
        val file = checkNotNull(Libraries.of(game)?.logo(game))
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cache = checkNotNull(coil.Coil.imageLoader(ctx).memoryCache)
        var on by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { Box(Modifier.fillMaxSize().background(Color.Black)) { if (on) AnimatedLogo(game, 368.dp, 110.dp, sway = false) } }
        val wide = LinkedHashMap<String, String>()
        for (px in listOf(0, 400, 640, 900, 1400, 0)) {
            on = false; settle(300); cache.clear()
            if (px > 0) { val job = coil.Coil.imageLoader(ctx).enqueue(sizedRequest(ctx, file, px)).job; for (i in 0 until 200) { if (job.isCompleted) break; settle(50); Thread.sleep(10) }; assertTrue("read at $px", job.isCompleted) }
            val held = cache[Images.sizedKey(file.path)]?.bitmap?.let { "${it.width}x${it.height}" }
            on = true
            repeat(20) { settle(200); Thread.sleep(20) }
            val b = shot()
            // The edges to a tenth of a pixel, by how much of the last column and row is covered.
            fun column(x: Int) = (0 until 200).sumOf { light(b.getPixel(x, it)) }
            fun row(y: Int) = (0 until 500).sumOf { light(b.getPixel(it, y)) }
            val cols = (0 until 500).map(::column); val rows = (0 until 200).map(::row)
            fun ends(l: List<Int>) = "%d..%d".format(l.indexOfFirst { it > 300 }, l.indexOfLast { it > 300 })
            wide["$px ($held), ${wide.size}"] = ends(cols) + " x " + ends(rows)
            save(b, "logo-${wide.size}-$px")
        }
        File(dir, "logo.txt").writeText(wide.entries.joinToString("\n"))
        assertEquals("one size: $wide", 1, wide.values.toSet().size)
    }

    /** The lifted cartridge has its shadow from the first picture of the case, before the drawn pictures of it are ready. */
    @Test fun cartridgeShadowAtOnce() {
        start("shelves")
        Store.updateSettings { it.copy(look = it.look.withView("grid")) }
        home()
        rule.runOnUiThread { Nav.goNow(Route.System("snes")) }
        settle(3000)
        fun under(name: String): Int {
            val b = shot(); save(b, name)
            // Just under the first cartridge, in its middle.
            return (374 until 390).sumOf { y -> (200 until 240).sumOf { x -> light(b.getPixel(x, y)) } } / 640
        }
        // Nothing gets made in the background until the gate opens.
        val gate = java.util.concurrent.CountDownLatch(1)
        val blockers = List(maxOf(64, Runtime.getRuntime().availableProcessors())) { Runnable { gate.await() } }
        blockers.forEach { kotlinx.coroutines.Dispatchers.IO.dispatch(kotlin.coroutines.EmptyCoroutineContext, it) }
        val before: Int
        try {
            Store.updateSettings { it.copy(look = it.look.withView("case")) }
            settle(2000)
            before = under("case-not-ready")
        } finally { gate.countDown() }
        repeat(20) { settle(200); Thread.sleep(30) }
        val after = under("case-ready")
        assertTrue("the shadow at once: $before, later $after", abs(before - after) <= 12)
    }

    /** A folder closing onto its highlighted tile lands on it as it is drawn, so its last picture is the tile. */
    @Test fun folderLandsOnItsTile() {
        start()
        val route = Route.Collection(io.github.zahakj.tandem.ThisWeek.ID)
        home()
        val tile = checkNotNull(SmartFolders.tileKey(route) ?: homeTileKey(route))
        FocusMemory.remember(Route.Home.key, tile); rule.runOnUiThread { Nav.focusTick++ }
        settle(1500)
        fun key(action: Int) = rule.runOnUiThread { val now = android.os.SystemClock.uptimeMillis(); rule.activity.dispatchKeyEvent(KeyEvent(now, now, action, KeyEvent.KEYCODE_BUTTON_A, 0)) }
        key(KeyEvent.ACTION_DOWN); settle(48, 16); key(KeyEvent.ACTION_UP)
        assertTrue("opened", FolderPopup.route != null)
        settle(2500)
        rule.runOnUiThread { FolderPopup.back() }
        val frames = List(40) { settle(16, 16); shot() }
        val r = checkNotNull(SwapFx.tiles[tile]).boundsInWindow()
        fun apart(a: Bitmap, b: Bitmap): Int {
            var n = 0
            for (y in r.top.toInt() until r.bottom.toInt() step 2) for (x in r.left.toInt() until r.right.toInt() step 2) if (abs(light(a.getPixel(x, y)) - light(b.getPixel(x, y))) > 60) n++
            return n * 1000 / ((r.width * r.height / 4).toInt())
        }
        val left = frames.map { apart(it, frames.last()) }
        val landed = left.indexOfLast { it > 0 }
        frames.forEachIndexed { i, b -> if (i in landed - 5..landed + 1) save(Bitmap.createBitmap(b, (r.left - 40).toInt(), (r.top - 40).toInt(), (r.width + 80).toInt(), (r.height + 80).toInt()), "land-%02d".format(i)) }
        // Per thousand of the tile that still changes when the copy goes away.
        val words = left.joinToString(" ")
        File(dir, "land.txt").writeText(words)
        assertTrue("the last step is no jump: $words", landed >= 0 && left[landed] <= 40)
    }

    /** A popup closed right after its game was highlighted: the details are the page's own again with the page, not once a skim has rested. */
    @Test fun detailsComeBackWithThePage() {
        start()
        val (a, b) = Libraries.all.orEmpty().flatMap { it.games }.take(2).map { Selected.GameItem(it) }
        Selection.current = a
        var shown: Selected? = null
        rule.setContent { shown = skimSettled { Selection.current } }
        settle(1000)
        assertEquals(a, shown)
        rule.runOnUiThread { Selection.popup("folder", true) }
        settle(64, 16)
        rule.runOnUiThread { Selection.current = b }
        settle(64, 16)
        assertEquals("the popup's game", b, shown)
        rule.runOnUiThread { Selection.popup("folder", false) }
        settle(32, 16)
        assertEquals("the page's own", a, shown)
    }
}
