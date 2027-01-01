package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Make it yours opened on every home layout, with key art behind the home: the home's own parts step back, what is
 * behind them (wallpaper, a game's art, its fades) stays the whole screen. Fails when the picture has a straight edge
 * where the stepped-back home ends: art that shrank with it, or a card cut off there. Each layout is written closed
 * and open (`backdrop/<layout>-closed.png`, `-open.png`), and all of them side by side (`backdrop/all.png`).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class StudioBackdropShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "backdrop").apply { mkdirs() } }
    private val px = 369f / 160f
    private val loading = java.util.concurrent.atomic.AtomicInteger()

    private fun png(name: String, bmp: Bitmap): String {
        val f = File(File(dir, "art").apply { mkdirs() }, "$name.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    /** Busy, bright art: a slanted gradient with stripes and discs, so an edge in it shows against anything. */
    private fun picture(name: String, w: Int, h: Int, a: Int, b: Int): String {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        val p = Paint().apply { isAntiAlias = true }
        for (k in 0 until 9) {
            p.color = android.graphics.Color.argb(70, 255, 255, 255)
            c.drawCircle(w * (0.08f + k * 0.11f), h * (0.2f + (k % 3) * 0.3f), minOf(w, h) * 0.12f, p)
        }
        return png(name, bmp)
    }

    private fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        val now = System.currentTimeMillis()
        val tints = listOf(0xFFEF8D5B, 0xFF2E9BD6, 0xFF5BEF8D, 0xFFEF5B7B, 0xFFEFC85B, 0xFF9B7BEF).map { it.toInt() }
        val updates = HashMap<String, (GameMeta) -> GameMeta>()
        val roms = File(dir, "art/roms").apply { mkdirs() }
        var n = 0
        Libraries.all = listOf("switch", "snes", "gba", "ps2").map { id ->
            val p = Platforms.all(ctx).first { it.id == id }
            val games = List(8) { i ->
                val k = n++
                val g = Game(p, File("/sdcard/ROMs/$id/Game $k.bin"), "Game $k", null)
                val box = picture("box-$k", 600, 840, tints[k % tints.size], 0xFF201030.toInt())
                val hero = picture("hero-$k", 1280, 720, tints[(k + 2) % tints.size], tints[(k + 4) % tints.size])
                updates[g.key] = { m: GameMeta -> m.copy(box = box, hero = hero, year = 2000 + k, developer = "Maker", playSeconds = 3600L * (k + 1), lastPlayed = now - k * 86_400_000L, playCount = k + 1) }
                g
            }
            PlatformLibrary(p, games, ArtIndex(listOf(id), false, listOf(roms), roms))
        }
        Store.updateAll(updates)
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(ctx).components { add(NoFadeBackdrop) }.eventListener(object : coil.EventListener {
                override fun onStart(request: coil.request.ImageRequest) { loading.incrementAndGet() }
                override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) { loading.decrementAndGet() }
                override fun onCancel(request: coil.request.ImageRequest) { loading.decrementAndGet() }
                override fun onError(request: coil.request.ImageRequest, result: coil.request.ErrorResult) { loading.decrementAndGet() }
            }).build(),
        )
    }

    private fun settle(ms: Long = 2500) {
        var quiet = 0
        var spent = 0L
        while (spent < 30_000) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(100)
            spent += 350
            quiet = if (loading.get() == 0) quiet + 1 else 0
            if (spent >= ms && quiet >= 3) break
        }
    }

    /** The screen as drawn, on the theme's night (Robolectric's fade masks erase the window under them too). */
    private fun shot(): Bitmap {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        // A copy of the window as the device draws it: a software Canvas can't draw layers (shadows, the home's own).
        val layer = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val done = java.util.concurrent.CountDownLatch(1)
        android.view.PixelCopy.request(rule.activity.window, layer, { done.countDown() }, android.os.Handler(android.os.Looper.getMainLooper()))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        done.await(5, java.util.concurrent.TimeUnit.SECONDS)
        Canvas(bmp).drawBitmap(layer, 0f, 0f, null)
        layer.recycle()
        return bmp
    }

    private fun far(a: Int, b: Int): Boolean {
        val d = Math.abs((a shr 16 and 255) - (b shr 16 and 255)) + Math.abs((a shr 8 and 255) - (b shr 8 and 255)) + Math.abs((a and 255) - (b and 255))
        return d > 30
    }

    /**
     * The longest straight stretch, in px, along the line where the stepped-back home ends, over which the picture
     * jumps from one colour to another across that line. [side]: 0 left, 1 right, 2 bottom.
     */
    private fun edge(b: Bitmap, side: Int, v: Float = StudioStep.SHRINK, gap: Float = 8 * px): Int {
        val w = b.width; val h = b.height
        val left = (w / 2f - w * v / 2f).toInt(); val right = (w / 2f + w * v / 2f).toInt()
        val top = gap.toInt(); val bottom = (gap + h * v).toInt()
        var run = 0; var best = 0
        val reach = 4
        if (side == 2) for (x in left + 12 until right - 12) {
            // The line itself and one beside it, so a soft row of pixels between two colours still counts.
            val cut = far(b.getPixel(x, bottom - reach), b.getPixel(x, bottom + reach)) && !far(b.getPixel(x, bottom - reach), b.getPixel(x, bottom - reach * 3))
            run = if (cut) run + 1 else 0; best = maxOf(best, run)
        } else {
            val x = if (side == 0) left else right
            val into = if (side == 0) 1 else -1
            for (y in top + 12 until bottom - 12) {
                val cut = far(b.getPixel(x + into * reach, y), b.getPixel(x - into * reach, y)) && !far(b.getPixel(x + into * reach, y), b.getPixel(x + into * reach * 3, y))
                run = if (cut) run + 1 else 0; best = maxOf(best, run)
            }
        }
        return best
    }

    private fun start() {
        library()
        Lang.choose("en")
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(px, 1f)) {
                TandemTheme {
                    Themes.Driver()
                    Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) {
                        Wallpaper(ScreenSlot.Top, Palette.Night)
                        val grid = Store.settings.look.homeLayout == "grid"
                        Box(Modifier.fillMaxSize().studioShrink()) {
                            Box(Modifier.fillMaxSize().padding(top = if (grid) 0.dp else TopBarHeight)) { HomeScreen(Libraries.all.orEmpty()) }
                            if (!grid) TopBar()
                        }
                        StudioHost()
                    }
                }
            }
        }
    }

    private fun put(layout: String) {
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        Panels.switcher = false; ConsoleWorld.reset(); FocusMemory.forget(Route.Home.key)
        Store.updateSettings { it.copy(reduceMotion = false, look = it.look.copy(homeLayout = layout)) }
        settle()
    }

    private fun save(b: Bitmap, name: String) = File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun SemanticsNode.all(): List<SemanticsNode> = children.flatMap { listOf(it) + it.all() }
    private fun SemanticsNode.tag(): String? = config.getOrNull(SemanticsProperties.TestTag)

    /** Everything the Studio draws beside the home (the strip of parts, the tab that names a look), against every part of the home. */
    private fun touching(where: String, faults: MutableList<String>) {
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val all = root.all()
        val home = all.firstOrNull { it.tag() == StudioStep.HOME } ?: run { faults += "$where: no home"; return }
        // The home's own parts: what has a place of its own and nothing inside it (a button, a tile, a word).
        val parts = home.all().filter { it.children.isEmpty() && it.boundsInRoot.width > 1f && it.boundsInRoot.height > 1f }
        for (d in all.filter { it.tag() == StudioStep.BESIDE }) {
            val b = d.boundsInRoot
            if (b.width < 1f || b.height < 1f) continue
            for (n in parts) {
                val o = n.boundsInRoot.intersect(b)
                if (o.width > 1f && o.height > 1f) {
                    val said = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: "a part"
                    faults += "$where: \"$said\" at ${n.boundsInRoot} under what the Studio draws at $b"
                }
            }
        }
    }

    /** Every layout, every tab, every part picked, and a look tried on: nothing the Studio draws lies on the home. */
    @Test fun nothingBesideTheHomeTouchesIt() {
        start()
        val faults = ArrayList<String>()
        val edges = ArrayList<String>()
        for (layout in StudioPlan.layouts) {
            put(layout)
            for (tab in Studio.Tab.entries) {
                Studio.show(tab = tab)
                settle(900)
                touching("$layout ${tab.name}", faults)
                val b = shot()
                if (layout == "grid" || tab == Studio.Tab.Discover) save(b, "tab-$layout-${tab.name}")
                // Beside a board the home is a little smaller too: no straight edge there either.
                if (tab == Studio.Tab.Discover) for (side in 0..2) {
                    val run = edge(b, side, 1f - 20 * px / b.height, 0f)
                    if (run > 60) edges += "$layout ${tab.name}: a straight edge of $run px along the home's side $side"
                }
                b.recycle()
                if (tab == Studio.Tab.Parts) for (spot in Studio.spots()) {
                    Studio.show(spot = spot.id)
                    settle(900)
                    touching("$layout part ${spot.id}", faults)
                }
                if (tab == Studio.Tab.Discover) {
                    Studio.tryFocused()
                    settle(1200)
                    touching("$layout a look tried", faults)
                    if (layout == "grid") shot().let { save(it, "tab-grid-tried"); it.recycle() }
                }
            }
        }
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        File(dir, "touching.txt").writeText((faults.distinct() + edges).joinToString("\n"))
        assertTrue((faults.distinct() + edges).take(30).joinToString("\n"), faults.isEmpty() && edges.isEmpty())
    }

    /**
     * Closing is opening run backwards: the home comes forward frame by frame, the strip keeps clear of it all the way,
     * and when it is at its own size nothing of the Studio is left. Also when it is opened again part way, closed
     * twice, closed with a look put back, closed across a change of layout, and with movement off.
     */
    @Test fun closingIsOpeningBackwards() {
        start()
        put("grid")
        val now = StudioStep.of[ScreenSlot.Top.ordinal]
        val faults = ArrayList<String>()
        fun nodes() = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode().all()
        fun open(tab: Studio.Tab = Studio.Tab.Parts) { Studio.show(tab = tab); settle(900) }
        fun leave() { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        /** The home's scale after each of [n] frames; [at] acts before a frame. Every frame is checked for the strip on the home. */
        fun run(name: String, n: Int = 44, at: (Int) -> Unit = {}): List<Float> {
            val seen = arrayListOf(now.scale())
            for (i in 0 until n) {
                at(i)
                rule.mainClock.advanceTimeByFrame()
                rule.waitForIdle()
                seen += now.scale()
                if (now.moving) touching("$name, frame $i", faults)
                // The strip is there for as long as the home is stepped back for it, and no longer.
                val strip = nodes().any { it.tag() == StudioStep.BESIDE && it.boundsInRoot.height > 1f && it.config.getOrNull(SemanticsProperties.Text) == null }
                if (!Studio.open && now.pick() > 0.3f && !strip) faults += "$name, frame $i: the strip left before the home came forward (${now.pick()})"
            }
            return seen
        }
        fun smooth(name: String, seen: List<Float>) {
            val jump = seen.zipWithNext { a, b -> Math.abs(b - a) }.maxOrNull() ?: 0f
            if (jump > 0.03f) faults += "$name: the home jumped by $jump in one frame (${seen.joinToString(" ") { "%.3f".format(it) }})"
        }
        fun closed(name: String) {
            val all = nodes()
            if (now.moving || now.scale() != 1f || now.pick() != 0f) faults += "$name: the step back is still kept (moving ${now.moving}, scale ${now.scale()})"
            if (all.any { it.tag() == StudioStep.HOME }) faults += "$name: the home still has its layer"
            if (all.any { it.tag() == StudioStep.BESIDE }) faults += "$name: something of the Studio is still up"
        }

        // B on Parts.
        open()
        val strip = ArrayList<Bitmap>()
        var seen = run("close") { i -> if (i == 0) Studio.close(); if (i in 1..13 && i % 3 == 1) strip += shot() }
        strip += shot()
        if (seen.first() > StudioStep.SHRINK + 0.001f) faults += "close: the home was not stepped back to begin with (${seen.first()})"
        if (seen.zipWithNext().any { (a, b) -> b < a - 0.0001f }) faults += "close: the home went back and forth"
        if (seen.count { it > StudioStep.SHRINK + 0.002f && it < 0.998f } < 6) faults += "close: the home came forward in fewer than six frames"
        smooth("close", seen); closed("close")
        val film = Bitmap.createBitmap(480 * strip.size, 270, Bitmap.Config.ARGB_8888)
        Canvas(film).apply { strip.forEachIndexed { i, b -> drawBitmap(b, null, android.graphics.Rect(480 * i, 0, 480 * i + 480, 270), Paint(Paint.FILTER_BITMAP_FLAG)); b.recycle() } }
        save(film, "close-grid")

        // Opened again part way.
        open()
        seen = run("reopen") { i -> if (i == 0) Studio.close(); if (i == 5) Studio.show(tab = Studio.Tab.Parts) }
        smooth("reopen", seen)
        if (!Studio.open || Math.abs(seen.last() - StudioStep.SHRINK) > 0.001f) faults += "reopen: the home is not stepped back again (${seen.last()})"
        if (seen.any { it > 0.999f }) faults += "reopen: the home was at its own size in between"

        // B twice.
        seen = run("twice") { i -> if (i == 0) Studio.close(); if (i == 2) Studio.close() }
        smooth("twice", seen); closed("twice")

        // A look tried on is put back as it closes.
        open(Studio.Tab.Discover)
        Studio.tryFocused(); settle(1200)
        seen = run("look put back") { i -> if (i == 0) leave() }
        smooth("look put back", seen); closed("look put back")

        // Another layout comes on while it closes.
        open()
        seen = run("layout") { i -> if (i == 0) leave(); if (i == 3) Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "console")) } }
        smooth("layout", seen); closed("layout")
        put("carousel"); open()
        seen = run("carousel") { i -> if (i == 0) leave() }
        smooth("carousel", seen); closed("carousel")

        // From a board, where the home is only a little smaller.
        put("grid"); open(Studio.Tab.Setups)
        seen = run("board") { i -> if (i == 0) leave() }
        smooth("board", seen); closed("board")

        // From a part with no place on the home, where nothing is dimmed: nothing dims as the home comes forward.
        open(); Studio.show(spot = Studio.spots().last().id); settle(900)
        val lights = ArrayList<Int>()
        fun light(): Int { val b = shot(); var sum = 0L; var n = 0; for (y in b.height / 5 until b.height * 3 / 5 step 9) for (x in b.width / 5 until b.width * 4 / 5 step 9) { val c = b.getPixel(x, y); sum += (c shr 16 and 255) + (c shr 8 and 255) + (c and 255); n++ }; b.recycle(); return (sum / n).toInt() }
        lights += light()
        seen = run("no light", 30) { i -> if (i == 0) leave(); if (i > 0) lights += light() }
        smooth("no light", seen); closed("no light")
        if (lights.min() < minOf(lights.first(), lights.last()) - 12) faults += "no light: the home dimmed as it came forward (${lights.joinToString(" ")})"

        // Movement off: at one size or the other, never between, and the strip goes in the frame the home changes.
        Store.updateSettings { it.copy(reduceMotion = true) }
        settle(600); open()
        seen = run("still") { i -> if (i == 0) leave() }
        if (seen.any { it > StudioStep.SHRINK + 0.002f && it < 0.998f }) faults += "still: the home moved (${seen.joinToString(" ") { "%.3f".format(it) }})"
        closed("still")
        Store.updateSettings { it.copy(reduceMotion = false) }

        File(dir, "closing.txt").writeText(faults.distinct().joinToString("\n"))
        assertTrue(faults.distinct().take(30).joinToString("\n"), faults.isEmpty())
    }

    /**
     * Every way in by every way out ends on the home, with no page left behind it: opened from the home, from Settings,
     * from a page inside Settings and from the genres; left with nothing changed, with Don't save and with Save.
     */
    @Test fun leavingEndsOnTheHome() {
        start()
        put("grid")
        val faults = ArrayList<String>()
        val ins: List<Pair<String, () -> Unit>> = listOf(
            "home" to { },
            "Settings" to { Nav.goNow(Route.Settings) },
            "a Settings page" to { Nav.goNow(Route.Settings); Nav.goNow(Route.ThemePacks) },
            "the genres" to { Nav.goNow(Route.Genres) },
        )
        val outs = listOf("nothing changed", "Don't save", "Save")
        for ((from, go) in ins) for (out in outs) {
            val name = "$from, $out"
            go(); settle(600)
            Studio.show(); settle(900)
            if (Nav.route != Route.Home) faults += "$name: the Studio is not over the home"
            if (out != "nothing changed") {
                val scroll = if (Store.allSettings.look.gridScroll == "vertical") "paged" else "vertical"
                Store.updateSettings { it.copy(look = it.look.copy(gridScroll = scroll)) }
                settle(600)
            }
            Studio.close()
            if (out == "nothing changed" && Studio.leaving) faults += "$name: asked about changes with none made"
            if (out != "nothing changed" && !Studio.leaving) faults += "$name: did not ask about the change"
            if (Studio.leaving) Studio.leaveWith(if (out == "Save") 0 else 1)
            // B a second time changes nothing.
            Studio.close()
            settle(900)
            if (Studio.open) faults += "$name: still open"
            if (Nav.route != Route.Home) faults += "$name: ended on ${Nav.route.key}, not the home"
            if (StudioStep.of[ScreenSlot.Top.ordinal].moving) faults += "$name: the home is not at its own size"
            if (Nav.back()) { faults += "$name: B on the home led to ${Nav.route.key}"; while (Nav.back()) Unit; Nav.replace(Route.Home) }
            settle(300)
        }
        File(dir, "leaving.txt").writeText(faults.joinToString("\n"))
        assertTrue(faults.joinToString("\n"), faults.isEmpty())
    }

    @Test fun everyLayout() {
        start()
        val faults = ArrayList<String>()
        val rows = ArrayList<Bitmap>()
        for (layout in StudioPlan.layouts) {
            put(layout)
            val closed = shot()
            Studio.show()
            settle(1800)
            val open = shot()
            File(dir, "$layout-closed.png").outputStream().use { closed.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(dir, "$layout-open.png").outputStream().use { open.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val names = listOf("left", "right", "bottom")
            for (side in 0..2) {
                val run = edge(open, side)
                // A dock's or a card's own rounded end is short; art that ends, or a card cut off, runs on.
                if (run > 60) faults += "$layout: a straight edge of $run px along the home's $side (${names[side]}) side"
            }
            val both = Bitmap.createBitmap(1920, 540, Bitmap.Config.ARGB_8888)
            Canvas(both).apply {
                val p = Paint(Paint.FILTER_BITMAP_FLAG)
                drawBitmap(closed, null, android.graphics.Rect(0, 0, 960, 540), p)
                drawBitmap(open, null, android.graphics.Rect(960, 0, 1920, 540), p)
                drawText(layout, 16f, 36f, Paint().apply { color = android.graphics.Color.WHITE; textSize = 30f; isAntiAlias = true; setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK) })
            }
            rows += both
            closed.recycle(); open.recycle()
        }
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        val all = Bitmap.createBitmap(1920, 540 * rows.size, Bitmap.Config.ARGB_8888)
        Canvas(all).apply { rows.forEachIndexed { i, r -> drawBitmap(r, 0f, 540f * i, null) } }
        File(dir, "all.png").outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "edges.txt").writeText(faults.joinToString("\n"))
        assertTrue(faults.joinToString("\n"), faults.isEmpty())
    }
}

private object NoFadeBackdrop : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}
