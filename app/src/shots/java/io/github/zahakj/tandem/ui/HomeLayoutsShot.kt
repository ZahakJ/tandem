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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.CoverShape
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The made-up library's pictures, packed, by what they are drawn from. */
private val madeUp = HashMap<List<Any?>, ByteArray>()

/**
 * Every home layout on a made-up but realistic library (four systems, box art of every shape, key art, logos with
 * transparency, a see-through cover and a tiny one, stories, genres, play time), with the top bar and a bright theme
 * wallpaper behind, in English and Arabic, at the Thor's top screen. Only with `-Ptandem.shots[=folder]`; the docs'
 * layout pictures come from here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class HomeLayoutsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val art by lazy { File(dir, "art/home").apply { mkdirs() } }

    /**
     * The picture [name] in the made-up library, drawn once for all tests of a class and written anew for each: [how] is
     * all it is drawn from. Put in place whole, as another class may be reading it.
     */
    private fun png(name: String, vararg how: Any?, draw: () -> Bitmap): String {
        val bytes = madeUp.getOrPut(listOf(name, *how)) {
            java.io.ByteArrayOutputStream().also { val b = draw(); b.compress(Bitmap.CompressFormat.PNG, 100, it); b.recycle() }.toByteArray()
        }
        val f = File(art, "$name.png")
        val part = File.createTempFile("$name-", ".part", art).apply { writeBytes(bytes) }
        java.nio.file.Files.move(part.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        return f.path
    }

    /** A drawn picture: a gradient, soft shapes and (for covers) the title, at [alpha] (255 opaque). */
    internal fun picture(name: String, w: Int, h: Int, a: Int, b: Int, title: String?, alpha: Int = 255): String = png(name, w, h, a, b, title, alpha) {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP); this.alpha = alpha })
        // Something like key art: a glowing sun, three ridges of hills going darker towards the front, a figure.
        val p = Paint().apply { isAntiAlias = true }
        p.shader = android.graphics.RadialGradient(w * 0.7f, h * 0.32f, minOf(w, h) * 0.45f, android.graphics.Color.argb(220, 255, 240, 200), android.graphics.Color.argb(0, 255, 240, 200), Shader.TileMode.CLAMP)
        c.drawCircle(w * 0.7f, h * 0.32f, minOf(w, h) * 0.45f, p)
        p.shader = null
        for (k in 0..2) {
            val base = h * (0.55f + k * 0.13f)
            val path = android.graphics.Path().apply {
                moveTo(0f, h.toFloat()); lineTo(0f, base)
                var x = 0f
                var up = true
                while (x < w) { x += w * (0.12f + k * 0.04f); lineTo(x, base + (if (up) -1 else 1) * h * (0.08f - k * 0.015f)); up = !up }
                lineTo(w.toFloat(), h.toFloat()); close()
            }
            p.color = android.graphics.Color.argb(90 + k * 55, 10 + k * 5, 10, 30 + k * 10)
            c.drawPath(path, p)
        }
        p.color = android.graphics.Color.argb(230, 20, 16, 34)
        c.drawCircle(w * 0.36f, h * 0.6f, minOf(w, h) * 0.05f, p)
        c.drawRoundRect(w * 0.33f, h * 0.64f, w * 0.39f, h * 0.8f, 12f, 12f, p)
        if (title != null) c.drawRect(0f, 0f, w.toFloat(), h * 0.09f, Paint().apply { color = android.graphics.Color.argb(200, 20, 20, 28) })
        if (title != null) {
            val t = Paint().apply { color = android.graphics.Color.WHITE; textSize = w / 8f; isAntiAlias = true; isFakeBoldText = true; setShadowLayer(6f, 0f, 3f, android.graphics.Color.BLACK) }
            c.drawText(title, w * 0.07f, h * 0.24f, t)
        }
        bmp
    }

    /** A logo cut out on a transparent ground, as scrapers give them. */
    internal fun logo(name: String, title: String, color: Int, tall: Boolean = false): String {
        if (tall) return tallLogo(name, title)
        return png(name, title, color) { wideLogo(title) }
    }

    private fun wideLogo(title: String): Bitmap {
        val bmp = Bitmap.createBitmap(800, 160, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        // A logo: bold letters with a dark outline and a gold fill, as scraped wheel art looks.
        val t = Paint().apply { textSize = 118f; isAntiAlias = true; isFakeBoldText = true; textSkewX = -0.15f }
        // A long title in smaller letters, whole on the picture.
        t.textSize *= (770f / t.measureText(title)).coerceAtMost(1f)
        t.style = Paint.Style.STROKE; t.strokeWidth = 14f; t.color = android.graphics.Color.rgb(30, 18, 40)
        c.drawText(title, 10f, 128f, t)
        t.style = Paint.Style.FILL
        t.shader = LinearGradient(0f, 40f, 0f, 140f, android.graphics.Color.rgb(255, 236, 150), android.graphics.Color.rgb(230, 140, 40), Shader.TileMode.CLAMP)
        c.drawText(title, 10f, 128f, t)
        return bmp
    }

    /** A logo nearly as tall as it is wide: the title's words stacked, as some wheel art is. */
    private fun tallLogo(name: String, title: String): String = png(name, title, "tall") {
        val words = title.split(' ')
        val bmp = Bitmap.createBitmap(420, 130 * words.size + 40, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val t = Paint().apply { textSize = 118f; isAntiAlias = true; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        words.forEachIndexed { i, w ->
            val y = 128f + i * 130f
            t.shader = null; t.style = Paint.Style.STROKE; t.strokeWidth = 14f; t.color = android.graphics.Color.rgb(30, 18, 40)
            c.drawText(w, 210f, y, t)
            t.style = Paint.Style.FILL
            t.shader = LinearGradient(0f, y - 90f, 0f, y + 10f, android.graphics.Color.rgb(190, 240, 255), android.graphics.Color.rgb(90, 120, 230), Shader.TileMode.CLAMP)
            c.drawText(w, 210f, y, t)
        }
        bmp
    }

    /** A bright, busy theme wallpaper (a theme pack's kind). */
    private fun wallpaper(): String = png("wallpaper") {
        val w = 1920; val h = 1080
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFFFFD36E.toInt(), 0xFF7FD8FF.toInt(), Shader.TileMode.CLAMP) })
        val colors = intArrayOf(0xFFFF8FB3.toInt(), 0xFFFFFFFF.toInt(), 0xFFB8FF8F.toInt(), 0xFF6E7BFF.toInt())
        var s = 11
        repeat(70) { i ->
            s = (s * 1103515245 + 12345) and 0x7fffffff
            val x = (s % 1920).toFloat()
            s = (s * 1103515245 + 12345) and 0x7fffffff
            val y = (s % 1080).toFloat()
            c.drawCircle(x, y, 30f + (i % 7) * 18f, Paint().apply { color = colors[i % colors.size]; alpha = 170; isAntiAlias = true })
        }
        bmp
    }

    private class Spec(val sys: String, val title: String, val year: Int, val dev: String, val genres: List<String>, val shape: String, val a: Int, val b: Int)

    private val specs = listOf(
        Spec("snes", "Comet Courier", 1994, "Kite Works", listOf("Platform", "Action"), "box", 0xFFEF8D5B.toInt(), 0xFF3A1B55.toInt()),
        Spec("snes", "Lantern Bay", 1995, "Harbor Lights", listOf("Role-playing", "Adventure"), "box", 0xFF2E9BD6.toInt(), 0xFF0E2A44.toInt()),
        Spec("snes", "Puddle Patrol", 1993, "Moonlit Games", listOf("Puzzle"), "square", 0xFF5BC8EF.toInt(), 0xFF1B3A55.toInt()),
        Spec("snes", "Star Kite Racing", 1996, "Pixel Harbor", listOf("Racing", "Sports"), "box", 0xFFEFC85B.toInt(), 0xFF2A1B55.toInt()),
        Spec("snes", "Owl Night", 1992, "Fern Soft", listOf("Action"), "tiny", 0xFF9B7BEF.toInt(), 0xFF12304A.toInt()),
        Spec("snes", "Glass Garden", 1997, "Moss & Co", listOf("Simulation"), "clear", 0xFF7BEFB5.toInt(), 0xFF153A2A.toInt()),
        Spec("snes", "Rocket Rally", 1994, "Kite Works", listOf("Racing"), "box", 0xFFEF5B7B.toInt(), 0xFF301040.toInt()),
        Spec("gba", "Tiny Tactics", 2003, "Fern Soft", listOf("Strategy", "Role-playing"), "square", 0xFF5BEF8D.toInt(), 0xFF103A30.toInt()),
        Spec("gba", "Sky Relay", 2004, "Pixel Harbor", listOf("Action", "Platform"), "box", 0xFF8D5BEF.toInt(), 0xFF22104A.toInt()),
        Spec("gba", "Drift Island", 2002, "Moonlit Games", listOf("Adventure"), "wide", 0xFF5B9BEF.toInt(), 0xFF10224A.toInt()),
        Spec("gba", "Pocket Orchard", 2005, "Moss & Co", listOf("Simulation", "Life"), "box", 0xFFC8EF5B.toInt(), 0xFF2A3A10.toInt()),
        Spec("ps2", "Midnight Harbour", 2004, "Harbor Lights", listOf("Action", "Adventure", "Stealth"), "box", 0xFF3B4BEF.toInt(), 0xFF0A0A2A.toInt()),
        Spec("ps2", "Velvet Speedway", 2003, "Kite Works", listOf("Racing"), "box", 0xFFEF3B5B.toInt(), 0xFF2A0A1A.toInt()),
        Spec("ps2", "Echo Shrine", 2005, "Fern Soft", listOf("Role-playing", "Fantasy"), "box", 0xFFB55BEF.toInt(), 0xFF200A3A.toInt()),
        Spec("ps2", "Paper Lantern", 2006, "Moonlit Games", listOf("Puzzle", "Adventure"), "clear", 0xFFEFB55B.toInt(), 0xFF3A200A.toInt()),
        Spec("switch", "Meadow Makers", 2019, "Moss & Co", listOf("Simulation", "Life"), "case", 0xFF8DEF5B.toInt(), 0xFF1A3A10.toInt()),
        Spec("switch", "Thunder Pass", 2021, "Pixel Harbor", listOf("Action", "Platform"), "square", 0xFFEFD35B.toInt(), 0xFF3A2A0A.toInt()),
        Spec("switch", "Coral Quest", 2020, "Harbor Lights", listOf("Adventure", "Role-playing"), "case", 0xFF5BEFD3.toInt(), 0xFF0A3A2A.toInt()),
        Spec("switch", "Night Bloom", 2022, "Fern Soft", listOf("Action", "Role-playing", "Open world"), "case", 0xFFEF5BB5.toInt(), 0xFF3A0A2A.toInt()),
    )

    private val story = "A small courier with a big map sets out across floating islands, delivering letters, mending bridges and " +
        "learning why the lighthouses went dark. Every island has its own weather, its own songs and a secret or two for the patient."

    private lateinit var wall: String

    /** Set (to the language's tag): every story a long one, to see how a clipped story scrolls and opens. */
    private var longTag: String? = null

    /** The text size the shot is drawn at (Android's font scale; 1 is the default). */
    private var fontScale = 1f

    internal fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        wall = wallpaper()
        val now = System.currentTimeMillis()
        val games = HashMap<String, MutableList<Game>>()
        val updates = HashMap<String, (GameMeta) -> GameMeta>()
        specs.forEachIndexed { i, s ->
            val p = Platforms.all(ctx).first { it.id == s.sys }
            val g = Game(p, File("/sdcard/ROMs/${s.sys}/${s.title}.bin"), s.title, null)
            games.getOrPut(s.sys) { mutableListOf() } += g
            val slug = s.title.replace(' ', '-')
            val box = when (s.shape) {
                "square" -> picture("$slug-box", 512, 512, s.a, s.b, s.title)
                "wide" -> picture("$slug-box", 900, 600, s.a, s.b, s.title)
                "tiny" -> picture("$slug-box", 96, 128, s.a, s.b, null)
                "clear" -> picture("$slug-box", 600, 840, s.a, s.b, s.title, alpha = 110)
                "case" -> picture("$slug-box", 396, 644, s.a, s.b, s.title)
                else -> picture("$slug-box", 600, 840, s.a, s.b, s.title)
            }
            val hero = picture("$slug-hero", 1280, 720, s.a, s.b, null)
            val logo = logo("$slug-logo", s.title, android.graphics.Color.WHITE, tall = s.title == "Owl Night")
            updates[g.key] = { m: GameMeta ->
                m.copy(
                    box = box, hero = hero, logo = logo.takeIf { i % 3 != 2 }, description = (longTag?.let { if (it == "ar") LONG_AR else LONG_EN } ?: story).takeIf { i % 4 != 3 },
                    genres = s.genres, developer = s.dev, year = s.year, players = if (i % 2 == 0) "1-2" else "1",
                    playSeconds = if (i % 3 == 0) (3600L * (i + 1)) else 0, lastPlayed = if (i % 3 == 0) now - i * 86_400_000L else 0,
                    playCount = if (i % 3 == 0) i + 2 else 0, favorite = i % 5 == 1,
                )
            }
        }
        Store.updateAll(updates)
        val roms = File(dir, "art/home/roms").apply { mkdirs() }
        Libraries.all = listOf("switch", "snes", "gba", "ps2").map { id ->
            val p = Platforms.all(ctx).first { it.id == id }
            PlatformLibrary(p, games.getValue(id), ArtIndex(listOf(id), false, listOf(roms), roms))
        }
    }

    /** The pictures being read now, for whoever set up the [loader]. */
    internal val loading = java.util.concurrent.atomic.AtomicInteger()

    internal fun loader(on: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.IO) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(ctx).dispatcher(on).components { add(NoFadeHome) }.eventListener(object : coil.EventListener {
                override fun onStart(request: coil.request.ImageRequest) { loading.incrementAndGet() }
                override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) { loading.decrementAndGet() }
                override fun onCancel(request: coil.request.ImageRequest) { loading.decrementAndGet() }
                override fun onError(request: coil.request.ImageRequest, result: coil.request.ErrorResult) { loading.decrementAndGet() }
            }).build(),
        )
    }

    private fun settle(ms: Long = 3500) {
        var quiet = 0
        var spent = 0L
        while (spent < 30_000) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            io.github.zahakj.tandem.rest(120)
            spent += 370
            quiet = if (loading.get() == 0) quiet + 1 else 0
            if (spent >= ms && quiet >= 3) break
        }
    }

    /** Coral Quest (Switch) open in Peanuts+ since 42 minutes ago, as RunningGames would find it. */
    private fun runCoral(): io.github.zahakj.tandem.Game {
        val g = Libraries.all.orEmpty().flatMap { it.games }.first { it.title == "Coral Quest" }
        Store.updateAll(mapOf(g.key to { m: GameMeta -> m.copy(lastPlayed = System.currentTimeMillis() - 60_000, playSeconds = 3600L * 14) }))
        val r = io.github.zahakj.tandem.RunningGame("dev.nxnative.android.peanuts.plus", "Peanuts Native", g, System.currentTimeMillis() - 42 * 60_000L - 13_000L)
        val f = io.github.zahakj.tandem.RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(io.github.zahakj.tandem.RunningGames) as androidx.compose.runtime.MutableState<List<io.github.zahakj.tandem.RunningGame>>).value = listOf(r)
        val see = io.github.zahakj.tandem.RunningGames::class.java.getDeclaredField("canSee\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (see.get(io.github.zahakj.tandem.RunningGames) as androidx.compose.runtime.MutableState<Boolean>).value = true
        return g
    }

    private fun shoot(tag: String, name: String, wallpaper: Boolean = true, setup: () -> Unit = {}, after: (() -> Unit)? = null, content: @androidx.compose.runtime.Composable (List<PlatformLibrary>) -> Unit = { HomeScreen(it) }, change: (Look) -> Look) {
        library()
        loader()
        Lang.choose(tag)
        // Rows, their view and a tile still picked up are the test before's: each starts with none of them.
        IconGrid.moving = null
        val fresh = Look()
        Store.updateSettings { s -> s.copy(look = change(s.look.copy(wallTop = if (wallpaper) "file:$wall" else "theme", gridRows = fresh.gridRows, gridScroll = fresh.gridScroll, oneRow = fresh.oneRow))) }
        Nav.route = Route.Home
        Panels.switcher = false; ConsoleWorld.reset(); FocusMemory.forget(Route.Home.key); RunningClose.cancel(); StoryReader.close()
        setup()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, fontScale)) {
                TandemTheme {
                    // The window under everything is the theme's night, as on the device (Robolectric's is white).
                    Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) {
                        Wallpaper(ScreenSlot.Top, Palette.Night)
                        val libs = Libraries.all.orEmpty()
                        val grid = Store.settings.look.homeLayout == "grid"
                        Box(Modifier.fillMaxSize().padding(top = if (grid) androidx.compose.ui.unit.Dp(0f) else TopBarHeight)) { content(libs) }
                        if (!grid) TopBar()
                        if (Panels.switcher) GameSwitcher()
                        StoryReaderHost()
                        LaunchOverlay()
                    }
                }
            }
        }
        settle()
        // The switcher asks Shizuku afresh when it opens, which finds nothing here: the game again, as found.
        after?.let { it(); settle(1500) }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        // Robolectric's offscreen layers let a fade mask (DstIn) erase the window under them as well, which a device
        // never does; the PNG would show those parts see-through. Flattened onto the theme's night, as the window is.
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        val layer = SettingsClarityShot.picture(rule.activity)
        Canvas(bmp).drawBitmap(layer, 0f, 0f, null)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * A home with a shape of cover chosen: every game has its box front, and all but each fourth a square cover too, filed as
     * a scrape files them.
     */
    private fun chosen(layout: String, shape: CoverShape, name: String = layout, tag: String = "en", content: @androidx.compose.runtime.Composable (List<PlatformLibrary>) -> Unit = { HomeScreen(it) }, change: (Look) -> Look = { it }) {
        try {
            shoot(tag, "chosen-$name-${shape.name.lowercase()}-$tag", content = content, setup = {
                val roms = File(dir, "art/chosen").apply { mkdirs() }
                fun file(s: Spec, kind: String, from: String) =
                    File(from).copyTo(File(roms, "downloaded_media/${s.sys}/$kind/${s.title}.png"), overwrite = true)
                val updates = HashMap<String, (GameMeta) -> GameMeta>()
                specs.forEachIndexed { i, s ->
                    val wide = s.sys == "snes"
                    file(s, "box2dfront", if (wide) picture("front-$i", 840, 600, s.a, s.b, s.title) else picture("front-$i", 396, 644, s.a, s.b, s.title))
                    if (i % 4 != 3) file(s, "icon", picture("icon-$i", 512, 512, s.a, s.b, s.title))
                    updates[Libraries.games.first { it.title == s.title }.key] = { m: GameMeta -> m.copy(box = null, lastPlayed = if (s.sys == "switch" || i % 4 == 0) System.currentTimeMillis() - i * 3_600_000L else 0) }
                }
                Store.updateAll(updates)
                Libraries.all = Libraries.all!!.map { PlatformLibrary(it.platform, it.games, ArtIndex(listOf(it.platform.id), false, listOf(roms), roms)) }
                ScrapeConfig.update { it.copy(coverShape = shape) }
            }) { change(it.copy(homeLayout = layout)) }
        } finally { ScrapeConfig.update { it.copy(coverShape = CoverShape.Box) } }
    }
    @androidx.compose.runtime.Composable private fun switchShelf(libs: List<PlatformLibrary>) {
        // Coral Quest, which has a square cover, is the one pulled out.
        androidx.compose.runtime.remember { FocusMemory.remember("shot-shelf", libs.flatMap { it.games }.first { it.title == "Coral Quest" }.key) }
        GameShelfView("shot-shelf", emptyList(), libs.first { it.platform.id == "switch" }.games, false)
    }
    /** The highlight down in the dock: the caption and the art behind still belong to the cover in the middle. */
    private fun carouselDock(tag: String) {
        var middle = ""
        fun at(key: String) { rule.runOnIdle { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }; settle(1500) }
        shoot(tag, "carousel-dock-$tag", setup = { CarouselMode.reel = "all" }, after = {
            middle = "g:" + Libraries.games.first { it.title == "Midnight Harbour" }.key
            at(middle)
            at("app:*")
        }) { it.copy(homeLayout = "carousel") }
        val on = io.github.zahakj.tandem.Selection.current
        org.junit.Assert.assertTrue("the highlight is not in the dock: $on", on is io.github.zahakj.tandem.Selected.App)
        // Its facts, which only the caption says.
        rule.onNodeWithText("Harbor Lights", substring = true, useUnmergedTree = true).assertExists()
        // The dock's tile keeps the highlight, also for what it opens; Up is the cover still in the middle.
        org.junit.Assert.assertEquals("on the dock's tile", "app:*", FocusMemory.get(Route.Home.key))
        press(android.view.KeyEvent.KEYCODE_DPAD_UP)
        org.junit.Assert.assertEquals("up from the dock", middle, FocusMemory.get(Route.Home.key))
        org.junit.Assert.assertEquals("up from the dock", "Midnight Harbour", litGame())
        wideDock {
            org.junit.Assert.assertEquals("up from the far end of a wide dock", middle, FocusMemory.get(Route.Home.key))
            org.junit.Assert.assertEquals("up from the far end of a wide dock", "Midnight Harbour", litGame())
        }
        CarouselMode.reel = null
    }
    private fun litGame() = (io.github.zahakj.tandem.Selection.current as? io.github.zahakj.tandem.Selected.GameItem)?.game?.title
    private fun press(code: Int) {
        rule.runOnUiThread { for (what in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) rule.activity.dispatchKeyEvent(android.view.KeyEvent(what, code)) }
        settle(1500)
    }
    /** From a game, down to a dock as wide as it gets, along to All apps at its far end, which stands under other games, and up: then [check]. */
    private fun wideDock(check: () -> Unit) {
        val home = io.github.zahakj.tandem.data.HomeStore
        val before = home.settings.dock
        val apps = listOf("handbook", "gallery", "journal", "notes", "themes", "achievements", "files").map { "tandem:$it" }
        rule.runOnIdle { home.updateSettings { it.copy(dock = apps) } }; settle(2500)
        try {
            val forward = if (Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) android.view.KeyEvent.KEYCODE_DPAD_LEFT else android.view.KeyEvent.KEYCODE_DPAD_RIGHT
            press(android.view.KeyEvent.KEYCODE_DPAD_DOWN)
            org.junit.Assert.assertTrue("down is the dock: ${FocusMemory.get(Route.Home.key)}", FocusMemory.get(Route.Home.key).orEmpty().startsWith("app:"))
            repeat(apps.size) { if (FocusMemory.get(Route.Home.key) != "app:*") press(forward) }
            org.junit.Assert.assertEquals("along the dock", "app:*", FocusMemory.get(Route.Home.key))
            // The game keeps its place over the dock, but its buttons are not its own then: A opens the dock's tile.
            val play = rule.activity.getString(io.github.zahakj.tandem.R.string.screens_hint_play)
            org.junit.Assert.assertEquals("$play while the dock has the highlight", 0, rule.onAllNodes(androidx.compose.ui.test.hasText(play), useUnmergedTree = true).fetchSemanticsNodes().count { n -> generateSequence(n.layoutInfo) { it.parentInfo }.all { it.isPlaced } })
            press(android.view.KeyEvent.KEYCODE_DPAD_UP)
            check()
        } finally { home.updateSettings { it.copy(dock = before) } }
    }
    /** Stage: up from the dock is the game left there. */
    @Test fun stageDock() {
        shoot("en", "stage-dock-en") { it.copy(homeLayout = "stage") }
        press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
        val game = litGame()
        org.junit.Assert.assertNotNull("a game has the highlight: ${io.github.zahakj.tandem.Selection.current}", game)
        wideDock {
            org.junit.Assert.assertEquals("up from the dock", game, litGame())
            org.junit.Assert.assertEquals("the stage itself, not its strip", StageMode.STAGE, FocusMemory.get(Route.Home.key))
        }
    }
    @Test fun carouselDock() = carouselDock("en")
    @Test fun carouselDockArabic() = carouselDock("ar")

    @Test fun chosenCarouselBox() = chosen("carousel", CoverShape.Box)
    @Test fun chosenCarouselSquare() = chosen("carousel", CoverShape.Square)
    @Test fun chosenCarouselSquareArabic() = chosen("carousel", CoverShape.Square, tag = "ar")
    @Test fun chosenCarouselTall() = chosen("carousel", CoverShape.Tall)
    @Test fun chosenSpotlightBox() = chosen("spotlight", CoverShape.Box)
    @Test fun chosenSpotlightSquare() = chosen("spotlight", CoverShape.Square)
    @Test fun chosenStageBox() = chosen("stage", CoverShape.Box)
    @Test fun chosenStageSquare() = chosen("stage", CoverShape.Square)
    @Test fun chosenStageTall() = chosen("stage", CoverShape.Tall)
    @Test fun chosenOrbitBox() = chosen("orbit", CoverShape.Box)
    @Test fun chosenOrbitSquare() = chosen("orbit", CoverShape.Square)
    @Test fun chosenShelvesBox() = chosen("shelves", CoverShape.Box)
    @Test fun chosenShelvesSquare() = chosen("shelves", CoverShape.Square)
    @Test fun chosenShelvesTall() = chosen("shelves", CoverShape.Tall)
    @Test fun chosenShelfBox() = chosen("shelves", CoverShape.Box, "shelf", content = { switchShelf(it) })
    @Test fun chosenShelfSquare() = chosen("shelves", CoverShape.Square, "shelf", content = { switchShelf(it) })

    private fun both(layout: String, extra: (Look) -> Look = { it }) {
        shoot("en", "home-$layout-en") { extra(it.copy(homeLayout = layout)) }
    }

    @Test fun stage() = both("stage")
    @Test fun stageArabic() = shoot("ar", "home-stage-ar") { it.copy(homeLayout = "stage") }
    @Test fun stageLarge() = shoot("en", "home-stage-large-en") { it.copy(homeLayout = "stage", stageCovers = "l") }
    @Test fun spotlight() = both("spotlight")
    @Test fun spotlightArabic() = shoot("ar", "home-spotlight-ar") { it.copy(homeLayout = "spotlight") }
    @Test fun console() = both("console")
    // A system's world: Console opened on the Switch.
    @Test fun consoleWorld() = shoot("en", "home-console-world-en") { ConsoleWorld.enter("switch"); it.copy(homeLayout = "console") }
    @Test fun consoleWorldArabic() = shoot("ar", "home-console-world-ar") { ConsoleWorld.enter("snes"); it.copy(homeLayout = "console") }
    @Test fun consoleArabic() = shoot("ar", "home-console-ar") { it.copy(homeLayout = "console") }
    // A game running: Console on its card (as after coming back), on Systems (where a launch from there returns), in its
    // system's world, the switcher, and the bottom screen beside it.
    @Test fun consoleRunning() = shoot("en", "home-console-running-en", setup = { FocusMemory.remember(Route.Home.key, "c:" + runCoral().key) }) { it.copy(homeLayout = "console") }
    @Test fun consoleRunningArabic() = shoot("ar", "home-console-running-ar", setup = { FocusMemory.remember(Route.Home.key, "c:" + runCoral().key) }) { it.copy(homeLayout = "console") }
    @Test fun consoleRunningSystems() = shoot("en", "home-console-running-systems-en", setup = { runCoral(); FocusMemory.remember(Route.Home.key, "s:snes") }) { it.copy(homeLayout = "console") }
    @Test fun consoleRunningWorld() = shoot("en", "home-console-running-world-en", setup = { runCoral(); ConsoleWorld.enter("switch") }) { it.copy(homeLayout = "console") }
    @Test fun consoleRunningWorldArabic() = shoot("ar", "home-console-running-world-ar", setup = { runCoral(); ConsoleWorld.enter("switch") }) { it.copy(homeLayout = "console") }
    @Test fun consoleRunningSwitcher() = shoot("en", "home-console-running-switcher-en", setup = { runCoral(); FocusMemory.remember(Route.Home.key, "s:snes"); Panels.switcher = true }, after = { runCoral() }) { it.copy(homeLayout = "console") }
    // Y pressed once on the running card: the hero's Close turns into its question.
    @Test fun consoleRunningArmed() = shoot("en", "home-console-running-armed-en", setup = { FocusMemory.remember(Route.Home.key, "c:" + runCoral().key) }, after = { RunningClose.press(ApplicationProvider.getApplicationContext(), io.github.zahakj.tandem.RunningGames.list.first()) }) { it.copy(homeLayout = "console") }
    @Test fun consoleRunningArmedArabic() = shoot("ar", "home-console-running-armed-ar", setup = { FocusMemory.remember(Route.Home.key, "c:" + runCoral().key) }, after = { RunningClose.press(ApplicationProvider.getApplicationContext(), io.github.zahakj.tandem.RunningGames.list.first()) }) { it.copy(homeLayout = "console") }
    /**
     * A running game closed on the icon grid, step by step: the question with its time running out, the card answering the
     * press, then going while the tiles glide over. No tile covers more than a third of its way in one frame.
     */
    private fun gridClosing(tag: String) = shoot(tag, "close-$tag-9-after", setup = {
        // The card is there for the running game alone, so it goes with it.
        io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(continueCard = false) }
        runCoral(); FocusMemory.remember(Route.Home.key, HomeExtras.RESUME)
    }, after = {
        val games = io.github.zahakj.tandem.RunningGames
        val r = games.list.first()
        fun snap(name: String) = File(dir, "close-$tag-$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
        snap("0-running")
        rule.runOnIdle { RunningClose.press(ApplicationProvider.getApplicationContext(), r) }
        rule.mainClock.advanceTimeBy(300); snap("1-asked")
        rule.mainClock.advanceTimeBy(1700); snap("2-half")
        rule.mainClock.advanceTimeBy(1500); snap("3-nearly")
        rule.runOnIdle { RunningClose.cancel(); RunningClose.leaves(r.pkg) }
        rule.mainClock.advanceTimeBy(100); snap("4-pressed")
        rule.mainClock.advanceTimeBy(500); snap("5-closing")
        fun places() = SwapFx.tiles.filterValues { it.isAttached }.mapValues { it.value.positionInRoot().x }
        var before = places()
        val start = before
        val steps = HashMap<String, Float>()
        rule.runOnIdle { games.ended(r.pkg); RunningClose.left(r.pkg, true); Nav.focusTick++ }
        for (f in 1..90) {
            rule.mainClock.advanceTimeByFrame()
            val now = places()
            for ((k, x) in now) before[k]?.let { steps[k] = maxOf(steps[k] ?: 0f, kotlin.math.abs(x - it)) }
            before = now
            if (f == 6) snap("6-going"); if (f == 14) snap("7-gliding"); if (f == 22) snap("8-landing")
        }
        val moved = start.filter { (k, x) -> before[k]?.let { kotlin.math.abs(it - x) > 40f } == true }
        org.junit.Assert.assertTrue("no tile moved over", moved.isNotEmpty())
        for ((k, x) in moved) {
            val way = kotlin.math.abs(before.getValue(k) - x)
            org.junit.Assert.assertTrue("$k jumps ${steps[k]} of $way", steps.getValue(k) < way / 3f)
        }
    }) { it.copy(homeLayout = "grid") }
    @Test fun gridClosing() = gridClosing("en")
    /** A game opened: its art leaves from its own card, in that card's shape, and keeps it all the way. */
    @Test fun launching() = shoot("en", "launch-en-4-after", after = {
        fun snap(name: String) = File(dir, "launch-en-$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
        snap("0-before")
        val card = ActionMenu.origin!!.size
        org.junit.Assert.assertTrue("a square card shows nothing here: $card", card.height > card.width * 1.15f)
        val g = (io.github.zahakj.tandem.Selection.current as io.github.zahakj.tandem.Selected.GameItem).game
        val plan = io.github.zahakj.tandem.Launcher.Plan(g, io.github.zahakj.tandem.LaunchSpec("Player", "a.player/.Main", null, "data", emptyMap()), android.content.Intent(), null, false)
        rule.runOnIdle { LaunchFx.play(rule.activity, plan) }
        for ((i, ms) in listOf(48L, 96L, 160L).withIndex()) { rule.mainClock.advanceTimeBy(ms); snap("${i + 1}") }
    }) { it.copy(homeLayout = "carousel") }

    /** A tile picked up on one row: its glow is whole, and no other tile moves up or down for it. */
    private fun gridLift(name: String, view: io.github.zahakj.tandem.data.OneRow?) = shoot("en", name, after = {
        // Each tile's middle: in a row of its own way all tiles take one size while one is moved, the chosen one too.
        fun middles() = SwapFx.tiles.filterValues { it.isAttached }.mapValues { (_, c) -> c.localToRoot(androidx.compose.ui.geometry.Offset(c.size.width / 2f, c.size.height / 2f)).y }
        File(dir, "$name-before.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val before = middles()
        val keys = IconGrid.home!!.slots.toList()
        val key = keys[1]
        rule.runOnIdle { startMove(key, null, keys, announce = false) }
        rule.mainClock.advanceTimeBy(900)
        org.junit.Assert.assertEquals(key, IconGrid.moving?.key)
        val beside = middles().filter { (k, _) -> k != key && k in before }
        org.junit.Assert.assertTrue("no tile beside it", beside.isNotEmpty())
        for ((k, y) in beside) org.junit.Assert.assertEquals("$k moved up or down", before.getValue(k), y, 1f)
    }) { it.copy(homeLayout = "grid", gridScroll = "horizontal", gridRows = 1, oneRow = view) }
    @Test fun gridLifted() = gridLift("grid-lifted-en", null)
    @Test fun gridLiftedShowcase() = gridLift("grid-lifted-showcase-en", io.github.zahakj.tandem.data.OneRow.SHOWCASE)
    @Test fun gridClosingArabic() = gridClosing("ar")
    /** The guide's picture: the default theme. */
    @Test fun docsConsoleRunning() = shoot("en", "docs-console-running-en", wallpaper = false, setup = { FocusMemory.remember(Route.Home.key, "c:" + runCoral().key) }) { it.copy(homeLayout = "console") }
    @Test fun consoleRunningBottom() = bottom("en", "bottom-running-en") { g -> io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.GameItem(g) }
    @Test fun consoleRunningBottomArabic() = bottom("ar", "bottom-running-ar") { g -> io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.GameItem(g) }
    @Test fun consoleRunningBottomSystem() = bottom("en", "bottom-running-system-en") { _ -> io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.System(Libraries.all.orEmpty().first { it.platform.id == "snes" }) }

    /** The bottom screen (468 × 538 dp) beside a Console with Coral Quest running, after [select]. */
    private fun bottom(tag: String, name: String, run: Boolean = true, select: (io.github.zahakj.tandem.Game) -> Unit) {
        library(); loader(); Lang.choose(tag)
        Store.updateSettings { s -> s.copy(look = s.look.copy(wallTop = "file:$wall", homeLayout = "console")) }
        Nav.route = Route.Home
        RunningClose.cancel()
        val g = if (run) runCoral() else Libraries.all.orEmpty().flatMap { it.games }.first { it.title == "Comet Courier" }
        select(g)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, fontScale)) {
                // At the window's left whatever the language, where the picture is cut from.
                TandemTheme { Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.AbsoluteAlignment.TopLeft) {
                    Box(Modifier.size(androidx.compose.ui.unit.Dp(468f), androidx.compose.ui.unit.Dp(538f)).background(Palette.Night.copy(alpha = 1f))) {
                        CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Bottom) {
                            Wallpaper(ScreenSlot.Bottom, Palette.Night)
                            BottomContent()
                        }
                    }
                } }
            }
        }
        settle()
        val view = rule.activity.window.decorView
        val w = (468 * 369f / 160f).toInt(); val h = (538 * 369f / 160f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        val layer = SettingsClarityShot.picture(rule.activity)
        Canvas(bmp).drawBitmap(layer, 0f, 0f, null)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // A game's details on the bottom screen (every layout but the icon grid shows these): the logo's size, for a wide
    // logo and a nearly square one.
    private fun pick(title: String): (io.github.zahakj.tandem.Game) -> Unit = { _ ->
        io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.GameItem(Libraries.all.orEmpty().flatMap { it.games }.first { it.title == title })
    }
    @Test fun bottomGame() = bottom("en", "bottom-game-en", run = false, select = pick("Comet Courier"))
    @Test fun bottomGameArabic() = bottom("ar", "bottom-game-ar", run = false, select = pick("Comet Courier"))
    @Test fun bottomGameTallLogo() = bottom("en", "bottom-game-tall-logo-en", run = false, select = pick("Owl Night"))

    // A very long story wherever one is shown: clipped, fading where there is more, with Read more beside it.
    private fun long(tag: String, name: String, setup: () -> Unit = {}, change: (Look) -> Look) {
        longTag = tag
        try { shoot(tag, name, setup = setup, change = change) } finally { longTag = null }
    }
    private fun longBottom(tag: String, name: String) {
        longTag = tag
        try { bottom(tag, name, run = false, select = pick("Comet Courier")) } finally { longTag = null }
    }
    @Test fun longConsole() = long("en", "long-console-en") { it.copy(homeLayout = "console") }
    @Test fun longConsoleArabic() = long("ar", "long-console-ar") { it.copy(homeLayout = "console") }
    @Test fun longStage() = long("en", "long-stage-en") { it.copy(homeLayout = "stage") }
    @Test fun longStageArabic() = long("ar", "long-stage-ar") { it.copy(homeLayout = "stage") }
    @Test fun longSpotlight() = long("en", "long-spotlight-en") { it.copy(homeLayout = "spotlight") }
    @Test fun longSpotlightArabic() = long("ar", "long-spotlight-ar") { it.copy(homeLayout = "spotlight") }
    @Test fun longCarouselBack() = long("en", "long-carousel-back-en") { CarouselMode.turned = true; it.copy(homeLayout = "carousel") }
    @Test fun longCarouselBackArabic() = long("ar", "long-carousel-back-ar") { CarouselMode.turned = true; it.copy(homeLayout = "carousel") }
    @Test fun longLibrary() = long("en", "long-library-en") { it.copy(homeLayout = "list") }
    @Test fun longLibraryArabic() = long("ar", "long-library-ar") { it.copy(homeLayout = "list") }
    @Test fun longBottom() = longBottom("en", "long-bottom-en")
    @Test fun longBottomArabic() = longBottom("ar", "long-bottom-ar")
    // The same at a large text size, where the Read more hint has to stay in its pill.
    private fun large(run: () -> Unit) { fontScale = 1.3f; try { run() } finally { fontScale = 1f } }
    @Test fun longConsoleLarge() = large { long("en", "long-console-large-en") { it.copy(homeLayout = "console") } }
    @Test fun longConsoleLargeArabic() = large { long("ar", "long-console-large-ar") { it.copy(homeLayout = "console") } }
    @Test fun longBottomLarge() = large { longBottom("en", "long-bottom-large-en") }
    // The whole story in the reader, opened over the Console (R3, or a tap on the story).
    private fun reader(): () -> Unit = { StoryReader.open(Libraries.all.orEmpty().flatMap { it.games }.first { it.title == "Comet Courier" }) }
    @Test fun longReader() = long("en", "long-reader-en", setup = reader()) { it.copy(homeLayout = "console") }
    @Test fun longReaderArabic() = long("ar", "long-reader-ar", setup = reader()) { it.copy(homeLayout = "console") }

    @Test fun carousel() = both("carousel")
    // The box turned round to its back.
    @Test fun carouselBack() = shoot("en", "home-carousel-back-en") { CarouselMode.turned = true; it.copy(homeLayout = "carousel") }
    @Test fun carouselBackArabic() = shoot("ar", "home-carousel-back-ar") { CarouselMode.turned = true; it.copy(homeLayout = "carousel") }
    @Test fun list() = both("list")
    @Test fun shelves() = both("shelves")
    @Test fun orbit() = both("orbit")
    @Test fun grid() = both("grid")
    /** The guide's pictures: the default Pastel Night theme, no busy wallpaper. */
    @Test fun docsConsole() = shoot("en", "docs-console-en", wallpaper = false) { it.copy(homeLayout = "console") }
    @Test fun docsConsoleArabic() = shoot("ar", "docs-console-ar", wallpaper = false) { it.copy(homeLayout = "console") }
    @Test fun docsSpotlight() = shoot("en", "docs-spotlight-en", wallpaper = false) { it.copy(homeLayout = "spotlight") }
    @Test fun docsStage() = shoot("en", "docs-stage-en", wallpaper = false) { it.copy(homeLayout = "stage") }

    @Test fun systemGrid() {
        library(); loader(); Lang.choose("en")
        Store.updateSettings { s -> s.copy(look = s.look.copy(wallTop = "file:$wall", homeLayout = "shelves", gameView = "grid")) }
        Nav.route = Route.System("snes")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, fontScale)) {
                TandemTheme {
                    // The window under everything is the theme's night, as on the device (Robolectric's is white).
                    Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) {
                        Wallpaper(ScreenSlot.Top, Palette.Night)
                        Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen(Route.System("snes")) }
                        TopBar()
                    }
                }
            }
        }
        settle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        // Robolectric's offscreen layers let a fade mask (DstIn) erase the window under them as well, which a device
        // never does; the PNG would show those parts see-through. Flattened onto the theme's night, as the window is.
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        val layer = SettingsClarityShot.picture(rule.activity)
        Canvas(bmp).drawBitmap(layer, 0f, 0f, null)
        File(dir, "games-grid-en.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** Every picture without Coil's cross-fade (Robolectric holds its clock still; see CoversShot). */
private object NoFadeHome : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}

private const val LONG_EN = "A small courier with a big map sets out across floating islands, delivering letters, mending bridges and " +
    "learning why the lighthouses went dark. Every island has its own weather, its own songs and a secret or two for the patient. " +
    "The wind carries you between them on a kite you build yourself, piece by piece, from whatever the islanders can spare: a sail " +
    "from a baker's apron, a frame from a fisherman's oars, a tail of ribbons from every birthday you were invited to. Along the way " +
    "you meet a lighthouse keeper who has forgotten her own name, a choir of frogs that only sings in the rain, and a cartographer " +
    "who swears the last island is drawn on the back of the moon. Letters change hands, old quarrels mend, and the lights come " +
    "back on one by one, until the whole archipelago can see the way home again. The end of the story."

private const val LONG_AR = "ساعي بريد صغير يحمل خريطة كبيرة ينطلق عبر جزر طافية، يوصل الرسائل ويصلح الجسور ويكتشف لماذا انطفأت " +
    "المنارات. لكل جزيرة طقسها وأغانيها، وسرّ أو اثنان لمن يصبر. تحملك الريح بينها على طائرة ورقية تبنيها بنفسك، قطعة قطعة، مما " +
    "يستطيع أهل الجزر الاستغناء عنه: شراع من مريلة خبّاز، وإطار من مجدافَي صياد، وذيل من شرائط كل عيد ميلاد دُعيت إليه. وفي الطريق " +
    "تلتقي حارسة منارة نسيت اسمها، وجوقة ضفادع لا تغني إلا تحت المطر، ورسّام خرائط يقسم أن الجزيرة الأخيرة مرسومة على ظهر القمر. " +
    "تنتقل الرسائل من يد إلى يد، وتلتئم خصومات قديمة، وتعود الأنوار واحدًا تلو الآخر، حتى يرى الأرخبيل كله طريق العودة من جديد. " +
    "نهاية الحكاية."
