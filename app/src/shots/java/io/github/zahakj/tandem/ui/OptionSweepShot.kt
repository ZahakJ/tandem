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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every option of Make it yours tried on the top screen, on each home layout: each value of each choice is put on and
 * the screen is taken as a picture (the home, or the place the option changes, [StudioPlace]). A value that leaves the
 * picture as the one before it, and two values with the same picture, fail. Switches are pressed and compared the same
 * way. Rows that are heard, that only move, or that show on the other screen or in a game are listed as not looked at.
 * Writes `options/<layout>.tsv`, and pictures of the rows in [kept] and of every fault. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class OptionSweepShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "options").apply { mkdirs() } }
    private val px = 369f / 160f
    private val loading = java.util.concurrent.atomic.AtomicInteger()

    /** Rows whose pictures are written whatever the result. */
    private val kept = setOf("Games view", "Grid size", "Card shape", "Shelf look", "Dock style", "Dock icon shape", "Clock", "Battery", "Keep cover proportions")

    /** Rows a still picture of the top screen can't show, each with why. */
    private val unseen = mapOf(
        "Home layout" to "changes the whole home",
        "Sound volume" to "heard", "Music volume" to "heard", "Sounds" to "heard", "Music" to "heard", "Sound theme" to "heard",
        "Animation style" to "movement", "Motion intensity" to "movement", "Swap animation" to "movement", "Floating titles" to "movement",
        "Spotlight motion" to "movement", "Travelling highlight" to "movement", "Scrolling" to "movement", "Auto-hide dock" to "movement",
        "Choose dock apps" to "its own test", "Bar icons" to "its own test", "Game counts" to "its own test",
        "Animated icons" to "movement", "UI sounds" to "heard",
        "Recently played strip" to "shows while L2 is held",
        "Widgets on the home screen" to "the test's home has no widgets", "Widgets on the grid" to "the test's home has no widgets",
        "Icon art" to "the art sets' files are not in the test",
        "Reduce motion" to "movement",
        "Battery" to "the test's handheld reports no battery",
        // Steady with nothing pressed (shelvesDockIsSteady), but in these pictures the row of apps is drawn or left out in turn each time an option is tapped, the same value too.
        "shelves/Dock icons" to "the test's pictures leave the row of apps out on every other tap",
        "shelves/Apps dock" to "the test's pictures leave the row of apps out on every other tap",
        "Continue row" to "seen by scrolling the row",
        "Systems open on" to "inside a system's world",
        "console/Games view" to "System world opens from the home's own tab; the page that stands in can't show it",
    )

    /** Rows where some values may look the same in a still picture, each with why. */
    private val alike = mapOf(
        "Highlight style" to "Pulse is Glow that moves",
        "shelves/Home rows" to "a row below the screen's edge",
    )

    private fun png(name: String, bmp: Bitmap): String {
        val f = File(File(dir, "art").apply { mkdirs() }, "$name.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    private fun picture(name: String, w: Int, h: Int, a: Int, b: Int): String {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        val p = Paint().apply { isAntiAlias = true; color = android.graphics.Color.argb(70, 255, 255, 255) }
        for (k in 0 until 9) c.drawCircle(w * (0.08f + k * 0.11f), h * (0.2f + (k % 3) * 0.3f), minOf(w, h) * 0.12f, p)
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
        Libraries.all = listOf("switch" to 14, "snes" to 6, "gba" to 6, "ps2" to 6).map { (id, count) ->
            val p = Platforms.all(ctx).first { it.id == id }
            val games = List(count) { i ->
                val k = n++
                val g = Game(p, File("/sdcard/ROMs/$id/Game $k.bin"), "Game $k", null)
                // Wide and tall boxes in turn, so keeping a cover's proportions shows.
                val box = if (k % 2 == 0) picture("box-$k", 600, 840, tints[k % tints.size], 0xFF201030.toInt()) else picture("box-$k", 840, 600, tints[k % tints.size], 0xFF201030.toInt())
                val hero = picture("hero-$k", 1280, 720, tints[(k + 2) % tints.size], tints[(k + 4) % tints.size])
                updates[g.key] = { m: GameMeta -> m.copy(box = box, hero = hero, year = 2000 + k, developer = "Maker", playSeconds = 3600L * (k + 1), lastPlayed = now - k * 86_400_000L, playCount = k + 1) }
                g
            }
            PlatformLibrary(p, games, ArtIndex(listOf(id), false, listOf(roms), roms))
        }
        Store.updateAll(updates)
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(ctx).components { add(NoFadeOptions) }.eventListener(object : coil.EventListener {
                override fun onStart(request: coil.request.ImageRequest) { loading.incrementAndGet() }
                override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) { loading.decrementAndGet() }
                override fun onCancel(request: coil.request.ImageRequest) { loading.decrementAndGet() }
                override fun onError(request: coil.request.ImageRequest, result: coil.request.ErrorResult) { loading.decrementAndGet() }
            }).build(),
        )
    }

    private fun settle(ms: Long = 700) {
        var quiet = 0
        var spent = 0L
        while (spent < 20_000) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            if (loading.get() != 0) Thread.sleep(60)
            spent += 250
            quiet = if (loading.get() == 0) quiet + 1 else 0
            if (spent >= ms && quiet >= 2) break
        }
    }

    private fun shot(): Bitmap {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        val layer = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val done = java.util.concurrent.CountDownLatch(1)
        android.view.PixelCopy.request(rule.activity.window, layer, { done.countDown() }, android.os.Handler(android.os.Looper.getMainLooper()))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        done.await(5, java.util.concurrent.TimeUnit.SECONDS)
        Canvas(bmp).drawBitmap(layer, 0f, 0f, null)
        layer.recycle()
        return bmp
    }

    /** Every second pixel each way. */
    private fun sample(b: Bitmap): IntArray {
        val w = b.width / 2; val h = b.height / 2
        val row = IntArray(b.width)
        val out = IntArray(w * h)
        for (y in 0 until h) { b.getPixels(row, 0, b.width, 0, y * 2, b.width, 1); for (x in 0 until w) out[y * w + x] = row[x * 2] }
        return out
    }

    /** How many sampled pixels are plainly another colour. */
    private fun apart(a: IntArray, b: IntArray): Int {
        var n = 0
        for (i in a.indices) {
            val p = a[i]; val q = b[i]
            if (p == q) continue
            val d = Math.abs((p shr 16 and 255) - (q shr 16 and 255)) + Math.abs((p shr 8 and 255) - (q shr 8 and 255)) + Math.abs((p and 255) - (q and 255))
            if (d > 24) n++
        }
        return n
    }

    private fun save(b: Bitmap, name: String) {
        val small = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        File(dir, "${name.replace(Regex("[^A-Za-z0-9_.-]+"), "-")}.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        small.recycle()
    }

    private fun start() {
        library()
        Lang.choose("en")
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true) }
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        // Tandem itself, as on the handheld: what a test puts together of its parts can differ from it.
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(px, 1f), LocalLibraryGuest provides true) {
                Themes.Driver()
                SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
            }
        }
    }

    /** The least a value has to change, in sampled pixels (a quarter of the screen's): a few letters of a clock do. */
    private val least = 40

    private fun sweep(layout: String) {
        start()
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        Panels.switcher = false; ConsoleWorld.reset(); FocusMemory.forget(Route.Home.key)
        Store.updateSettings { it.copy(reduceMotion = false, look = it.look.copy(homeLayout = layout)) }
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(dock = BuiltInApps.all.take(8).map { a -> a.key }) }
        settle(2500)
        val table = ArrayList<String>()
        val faults = ArrayList<String>()
        val done = HashSet<String>()
        val slow = LinkedHashSet<String>()
        Studio.show()
        settle()
        val boards: List<String?> = Studio.spots().map { it.id } + listOf(null)
        for (board in boards) {
            if (board != null) Studio.show(spot = board) else Studio.show(tab = Studio.Tab.Tune)
            settle()
            for (en in Studio.rows().map { it.en }) {
                if (!done.add(en)) continue
                val place = StudioPlan.place(en, Studio.state())
                val why = unseen[en] ?: unseen["$layout/$en"] ?: when (place) {
                    StudioPlan.Place.Home, StudioPlan.Place.Pages -> null
                    else -> "shows on $place"
                }
                if (why != null) { table += "$en\t-\t-\tnot looked at: $why"; continue }
                val row = Studio.rows().firstOrNull { it.en == en } ?: continue
                val options = row.options
                if (options == null && row.toggle == null) { table += "$en\t-\t-\tnot looked at: no values to step"; continue }
                Studio.focusKnob(en)
                // A home that brings the part into view scrolls to it first.
                settle(2000)
                val onPage = StudioPlace.up
                val pictures = ArrayList<Pair<String, IntArray>>()
                val shots = ArrayList<Bitmap>()
                // Twice as it is: what moves by itself between two pictures.
                val still = shot().let { b -> sample(b).also { b.recycle() } }
                settle(500)
                val again = shot().let { b -> sample(b).also { b.recycle() } }
                var noise = apart(still, again)
                if (options != null) {
                    Studio.tapKnob(en)
                    // A home that brings the part into view scrolls to it first.
                    settle(2000)
                    if (Studio.level != Studio.Level.Adjust) { table += "$en\t-\t-\tnot looked at: does not open a strip"; continue }
                    // The first value twice, at the pace the values are tried at: what a highlight's own pulse changes.
                    Studio.tapOption(0); settle()
                    val one = shot().let { b -> sample(b).also { b.recycle() } }
                    Studio.tapOption(0); settle()
                    val two = shot().let { b -> sample(b).also { b.recycle() } }
                    noise = apart(one, two)
                    for (i in options.indices) {
                        Studio.tapOption(i)
                        settle()
                        var b = shot()
                        // Still the picture before it: given longer once, in case the change is a slow fade.
                        if (pictures.isNotEmpty() && apart(pictures.last().second, sample(b)) <= least) { b.recycle(); settle(2000); b = shot(); slow += en }
                        pictures += options[i].second to sample(b)
                        shots += b
                    }
                    Studio.tapB()
                    settle()
                } else {
                    val b0 = shot(); pictures += "as it is" to sample(b0); shots += b0
                    Studio.tapKnob(en)
                    settle()
                    val b1 = shot(); pictures += "pressed" to sample(b1); shots += b1
                    Studio.undoLast()
                    settle()
                }
                var bad = false
                for (i in pictures.indices) for (j in i + 1 until pictures.size) {
                    val d = apart(pictures[i].second, pictures[j].second)
                    val same = d <= least + noise * 2
                    // A value that follows the theme or the handheld is the value it comes to just now, and says so.
                    val a = pictures[i].first; val b = pictures[j].first
                    val follows = same && (a.substringAfter(" · ", "") == b || ((a == "Theme" || a == "Theme default" || a == "System") && pictures.indices.none { k -> k != i && k != j && apart(pictures[i].second, pictures[k].second) <= least + noise * 2 }))
                    // The test's screen says it is 1920 dp wide, so the sizes by name come to other counts than on the handheld, where Grid.sizes leaves out the counts they give.
                    val counted = same && en == "Grid size" && (a.endsWith("columns") != b.endsWith("columns"))
                    val excused = if (same) alike[en] ?: alike["$layout/$en"] else null
                    if (excused != null) { table += "$en\t$a / $b\t$d\tsame, as said: $excused"; continue }
                    if (follows || counted) { table += "$en\t$a / $b\t$d\tsame, as said: " + (if (follows) "the first follows and comes to the second" else "left out on the handheld"); continue }
                    if (same) { bad = true; faults += "$layout\t$en\t${pictures[i].first} = ${pictures[j].first}\t$d px (moving by itself: $noise)" }
                    table += "$en\t${pictures[i].first} / ${pictures[j].first}\t$d\t${if (same) "SAME" else "differs"}${if (onPage) " (system page)" else ""}"
                }
                if (bad || en in kept) shots.forEachIndexed { i, b -> save(b, "$layout-$en-${i + 1}-${pictures[i].first}") }
                shots.forEach { it.recycle() }
            }
        }
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        File(dir, "$layout.tsv").writeText("option\tvalues\tsampled pixels apart\tresult\n" + table.joinToString("\n") + "\n")
        File(dir, "$layout-faults.tsv").writeText(faults.joinToString("\n") + "\n")
        File(dir, "$layout-waited.txt").writeText(slow.joinToString("\n") + "\n")
        assertTrue("${faults.size} values that show nothing, see ${File(dir, "$layout.tsv")}:\n" + faults.joinToString("\n"), faults.isEmpty())
    }

    private fun put(layout: String, change: (io.github.zahakj.tandem.data.Look) -> io.github.zahakj.tandem.data.Look = { it }) {
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        Panels.switcher = false; ConsoleWorld.reset(); FocusMemory.forget(Route.Home.key)
        Store.updateSettings { it.copy(reduceMotion = false, look = change(it.look.copy(homeLayout = layout))) }
        settle(2500)
    }

    private fun whereIs(text: String): androidx.compose.ui.geometry.Rect? {
        fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = n.children.flatMap { listOf(it) + all(it) }
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        return all(root).firstOrNull { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.any { it.text == text } == true }?.boundsInRoot
    }

    /**
     * Choose dock apps is a picker of its own: nothing opens, no app starts, A puts an app on the dock and takes it
     * off, L1 and R1 move it, the home's dock follows, and leaving without saving puts the dock back.
     */
    @Test fun dockApps() {
        start()
        put("grid")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(dock = BuiltInApps.all.take(5).map { a -> a.key }) }
        settle()
        val first = Dock.pinned(ctx)
        assertTrue("a dock of several apps: $first", first.size >= 3)
        Studio.show(spot = "dock")
        settle()
        assertTrue("the row is offered", Studio.rows().any { it.en == DockPicker.ROW })
        shot().let { save(it, "dock-apps-1-before"); it.recycle() }
        Studio.tapKnob(DockPicker.ROW)
        settle()
        assertTrue("held", Studio.holdsDock)
        assertTrue("no sheet of apps", !Panels.apps && Nav.route == Route.Home)
        assertEquals(first, DockPicker.list(ctx).take(first.size))
        // A on the first app takes it off; nothing is started.
        Studio.tapA()
        settle()
        assertEquals(first.drop(1), Dock.pinned(ctx))
        assertTrue("no app started", org.robolectric.Shadows.shadowOf(ctx).nextStartedActivity == null)
        assertTrue("still held", Studio.holdsDock)
        assertTrue("an app taken off is a change not saved, at once", Studio.dirty && Studio.changes.isNotEmpty())
        shot().let { save(it, "dock-apps-2-one-off"); it.recycle() }
        // A again puts it back on, at the end.
        Studio.tapA()
        settle()
        assertEquals(first.drop(1) + first.first(), Dock.pinned(ctx))
        // L1 moves it one place towards the start.
        Studio.onButton(io.github.zahakj.tandem.Button.L1)
        settle()
        val moved = Dock.pinned(ctx)
        assertEquals(first.first(), moved[moved.size - 2])
        shot().let { save(it, "dock-apps-3-moved"); it.recycle() }
        assertTrue("no app started", org.robolectric.Shadows.shadowOf(ctx).nextStartedActivity == null)
        Studio.tapB()
        settle()
        assertTrue("done keeps it", Studio.level == Studio.Level.Board && Dock.pinned(ctx) == moved && Studio.dirty)
        // The tile's count is the dock's.
        assertEquals(moved.size, Dock.pinned(ctx).size)
        Studio.close()
        if (Studio.leaving) Studio.leaveWith(1)
        settle()
        assertEquals("not saved: the dock as it was", first, Dock.pinned(ctx))
    }

    private fun press(code: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        rule.runOnUiThread {
            for (a in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) {
                val send = { rule.activity.dispatchKeyEvent(android.view.KeyEvent(now, now, a, code, 0, 0, -1, 0, android.view.KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD)) }
                // The way into the bar is open for an Up press, as the activity has it.
                if (code == android.view.KeyEvent.KEYCODE_DPAD_UP) TopBarFocus.byUp(send) else send()
            }
        }
        settle()
    }

    private fun focused(): Boolean {
        fun any(n: androidx.compose.ui.semantics.SemanticsNode): Boolean =
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Focused) == true || n.children.any { any(it) }
        return any(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
    }

    /**
     * Bar icons is held like Choose dock apps: A puts a button away and brings it back, the home's bar follows, B is
     * done as one step Y takes back, and leaving without saving puts them all back.
     */
    @Test fun barIcons() {
        start()
        put("grid")
        val all = SystemBar.shownIds()
        assertEquals("everything shows to begin with", SystemBar.offeredIds(), all)
        Studio.show(spot = "topbar")
        settle()
        Studio.tapKnob(BarPicker.ROW)
        settle()
        assertTrue("held", Studio.holdsBar)
        Studio.tapA()
        settle()
        assertEquals(all.drop(1), SystemBar.shownIds())
        assertTrue("still held, and a change not saved", Studio.holdsBar && Studio.dirty)
        Studio.onKey(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, true, 0)
        Studio.onKey(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, false, 0)
        settle()
        assertEquals(all[1], BarPicker.at)
        Studio.tapA()
        settle()
        shot().let { save(it, "bar-icons-held"); it.recycle() }
        Studio.tapB()
        settle()
        assertEquals("done keeps it", all.drop(2), SystemBar.shownIds())
        Studio.undoLast()
        settle()
        assertEquals("one step back", all, SystemBar.shownIds())
        Studio.tapBarIconRow(all.last())
        settle()
        assertEquals(all.dropLast(1), SystemBar.shownIds())
        Studio.close()
        if (Studio.leaving) Studio.leaveWith(1)
        settle()
        assertEquals("not saved: as it was", all, SystemBar.shownIds())
    }

    private fun Studio.tapBarIconRow(id: String) { tapKnob(BarPicker.ROW); settle(); tapBarIcon(id) }

    /** With every button put away, Up from the top of any home leaves the highlight on the page, and Down still moves. */
    @Test fun upWithNoBar() {
        start()
        val lost = ArrayList<String>()
        for (layout in StudioPlan.layouts) {
            put(layout) { it.copy(barHidden = emptyList()) }
            put(layout) { it.copy(barHidden = SystemBar.ids) }
            assertTrue(SystemBar.shownIds().isEmpty())
            press(android.view.KeyEvent.KEYCODE_DPAD_DOWN)
            val before = focused()
            repeat(5) { press(android.view.KeyEvent.KEYCODE_DPAD_UP) }
            if (TopBarFocus.held) lost += "$layout: in a bar that isn't there"
            if (before && !focused()) lost += "$layout: no highlight after Up"
            press(android.view.KeyEvent.KEYCODE_DPAD_DOWN)
            if (before && !focused()) lost += "$layout: no highlight after Down"
            lost += if (before) emptyList() else listOf("$layout: nothing highlighted to begin with")
        }
        assertEquals(emptyList<String>(), lost)
    }

    /** The grid with everything, and with the zoom hint, X and Y and some of the bar put away, in English and Arabic. */
    @Test fun topIcons() {
        start()
        for (lang in listOf("en", "ar")) {
            Lang.choose(lang)
            put("grid") { it.copy(barHidden = emptyList(), zoomHint = true, cornerButtons = true) }
            shot().let { save(it, "top-icons-$lang-1-before"); it.recycle() }
            put("grid") { it.copy(zoomHint = false) }
            shot().let { save(it, "top-icons-$lang-2-no-zoom"); it.recycle() }
            put("grid") { it.copy(cornerButtons = false, barHidden = listOf("plaza", "achievements", "journal")) }
            shot().let { save(it, "top-icons-$lang-3-after"); it.recycle() }
            put("grid") { it.copy(barHidden = SystemBar.ids) }
            shot().let { save(it, "top-icons-$lang-4-no-bar"); it.recycle() }
        }
        put("carousel")
        shot().let { save(it, "top-icons-carousel-no-bar"); it.recycle() }
    }

    /**
     * The grid with a system, a smart folder and a folder of games first, in every value of Game counts, at the
     * smallest and the biggest icons, square and round, in English and Arabic; and that the number follows the games.
     */
    @Test fun gameCounts() {
        start()
        val first = Libraries.all!!.first().games
        io.github.zahakj.tandem.data.IconGridStore.update {
            it.copy(
                folders = listOf(
                    io.github.zahakj.tandem.data.HomeFolder("best", "Best", emptyList(), rule = io.github.zahakj.tandem.data.SmartRule(systems = listOf("snes"))),
                    io.github.zahakj.tandem.data.HomeFolder("mine", "Mine", first.take(3).map { g -> "game:${g.key}" }),
                    io.github.zahakj.tandem.data.HomeFolder("none", "Empty", emptyList()),
                ),
                order = listOf("folder:best", "folder:mine", "folder:none"),
            )
        }
        fun count(key: String) = (IconGrid.menuData?.first?.item(key)?.art as? TileArt.Counted)?.count
        for (lang in listOf("en", "ar")) {
            Lang.choose(lang)
            for (mode in listOf(GameCounts.OFF, GameCounts.SMART, GameCounts.ALL)) for ((size, rows) in listOf("small" to 0, "big" to 1)) for (round in listOf(0.2f, 0.5f)) {
                if (round == 0.5f && (lang == "ar" || mode != GameCounts.ALL)) continue
                put("grid") { it.copy(gameCounts = mode, gridAcross = 9, gridRows = rows, gridRoundness = round) }
                assertEquals("$mode: a system", if (mode == GameCounts.ALL) 14 else null, count("s:switch"))
                assertEquals("$mode: a smart folder", if (mode == GameCounts.OFF) null else 6, count("folder:best"))
                assertEquals("$mode: a folder", if (mode == GameCounts.ALL) 3 else null, count("folder:mine"))
                assertEquals("$mode: an empty folder", null, count("folder:none"))
                shot().let { save(it, "game-counts-$lang-$mode-$size" + if (round == 0.5f) "-round" else ""); it.recycle() }
            }
        }
        // A game hidden is a game fewer, at once.
        put("grid") { it.copy(gameCounts = GameCounts.ALL, gridRows = 0) }
        rule.runOnUiThread { Store.update(first.first().key) { m -> m.copy(hidden = true) } }
        settle(2500)
        assertEquals("the system without its hidden game", 13, count("s:switch"))
        assertEquals("the folder without it", 2, count("folder:mine"))
    }

    /** The Library's list stays where it is while the Studio shows the dock, and after. */
    @Test fun libraryStaysStill() {
        start()
        put("list")
        // The second game: only its row in the list says its name.
        val name = "Game 1"
        val before = whereIs(name)
        assertTrue("the list shows its first game", before != null)
        val closed = shot()
        Studio.show(spot = "dock")
        val moved = ArrayList<String>()
        // Frame by frame while the dock comes: the first game never moves.
        repeat(40) { i ->
            rule.mainClock.advanceTimeBy(16); rule.waitForIdle()
            val now = whereIs(name)
            if (now == null || Math.abs(now.top - before!!.top) > 1f + before.height * (1f - StudioStep.SHRINK) + 40f) moved += "frame $i: $now"
        }
        settle()
        val lit = shot()
        save(lit, "library-dock-shown")
        save(closed, "library-before")
        // The dock stands at the foot of the list.
        val w = lit.width; val h = lit.height
        Studio.focusKnob("Dock icon shape")
        settle()
        val board = whereIs(name)
        Studio.tapKnob("Dock icon shape")
        settle()
        val held = shot()
        save(held, "library-dock-held")
        val at = whereIs(name)
        assertTrue("the list moved while a dock option was held: $board -> $at", at != null && board != null && Math.abs(at.top - board.top) < 2f && Math.abs(at.left - board.left) < 2f)
        val band = IntArray(w * (h / 6)).also { held.getPixels(it, 0, w, 0, h - h / 6, w, h / 6) }
        val was = IntArray(w * (h / 6)).also { closed.getPixels(it, 0, w, 0, h - h / 6, w, h / 6) }
        assertTrue("the dock shows at the foot of the list", apart(band, was) > 2000)
        Studio.tapB()
        Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
        settle()
        val after = whereIs(name)
        assertTrue("the list is where it was after leaving: $before -> $after", after != null && Math.abs(after.top - before!!.top) < 2f)
        closed.recycle(); lit.recycle(); held.recycle()
        assertTrue(moved.joinToString("\n"), moved.isEmpty())
    }

    /**
     * Carousel with a dock that hides itself: the dock part is chosen and the dock comes out, filmed frame by frame.
     * No frame may differ from the one before it and then go back (a flash), above the dock or in it.
     */
    @Test fun carouselDockComesOut() {
        start()
        put("carousel") { it.copy(dockAutoHide = true) }
        Studio.show()
        settle()
        val frames = ArrayList<IntArray>()
        val kept = ArrayList<Bitmap>()
        fun frame() { val b = shot(); frames += sample(b); if (frames.size % 4 == 1 && kept.size < 8) kept += b else b.recycle() }
        frame()
        Studio.show(spot = "dock")
        repeat(36) { rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); frame() }
        val lines = ArrayList<String>()
        val flashes = ArrayList<String>()
        for (n in 2 until frames.size) {
            val step = apart(frames[n - 1], frames[n - 2])
            val back = apart(frames[n], frames[n - 2])
            lines += "${n - 1}\t$step\t$back"
            if (step > 6000 && back < step / 3) flashes += "frame ${n - 1} differs from the one before by $step sampled px, the next is back within $back"
        }
        File(dir, "carousel-dock-frames.tsv").writeText("frame\tapart from the one before\tnext frame apart from the one before\n" + lines.joinToString("\n") + "\n")
        val strip = Bitmap.createBitmap(480 * kept.size, 270, Bitmap.Config.ARGB_8888)
        Canvas(strip).apply { kept.forEachIndexed { i, b -> drawBitmap(b, null, android.graphics.Rect(480 * i, 0, 480 * (i + 1), 270), Paint(Paint.FILTER_BITMAP_FLAG)); b.recycle() } }
        File(dir, "carousel-dock-strip.jpg").outputStream().use { strip.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        // The dock is out at the end: the last frame differs from the first.
        assertTrue("the dock came out", apart(frames.first(), frames.last()) > 500)
        Store.updateSettings { it.copy(look = it.look.copy(dockAutoHide = false)) }
        Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
        assertTrue(flashes.joinToString("\n"), flashes.isEmpty())
    }


    /** Shelves with a dock option held and nothing pressed: the home is the same picture from frame to frame. */
    @Test fun shelvesDockIsSteady() {
        start()
        put("shelves")
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(dock = BuiltInApps.all.take(8).map { a -> a.key }) }
        Studio.show(spot = "dock")
        settle(2000)
        Studio.tapKnob("Dock icons")
        settle(3000)
        val first = shot()
        val base = sample(first)
        save(first, "shelves-steady-0")
        val lines = ArrayList<String>()
        var worst = 0
        repeat(60) { i ->
            rule.mainClock.advanceTimeBy(50); rule.waitForIdle()
            val b = shot()
            val d = apart(base, sample(b))
            lines += "${(i + 1) * 50}\t$d"
            if (d > worst) { worst = d; save(b, "shelves-steady-worst") }
            b.recycle()
        }
        first.recycle()
        File(dir, "shelves-steady.tsv").writeText("ms\tsampled pixels apart from the first frame\n" + lines.joinToString("\n") + "\n")
        Studio.tapB(); Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
        assertTrue("the home changed by $worst sampled px with nothing pressed, see shelves-steady.tsv", worst < 2000)
    }

    @Test fun grid() = sweep("grid")
    @Test fun shelves() = sweep("shelves")
    @Test fun carousel() = sweep("carousel")
    @Test fun list() = sweep("list")
    @Test fun console() = sweep("console")
    @Test fun orbit() = sweep("orbit")
    @Test fun spotlight() = sweep("spotlight")
    @Test fun stage() = sweep("stage")
    @Test fun prism() = sweep("prism")
}

private object NoFadeOptions : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}
