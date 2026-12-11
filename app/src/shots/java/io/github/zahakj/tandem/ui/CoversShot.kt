package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Switch and Switch 2 covers in every view: a Switch game and a Switch 2 game that only have a square store icon, and
 * a Switch 2 game with a real tall box scan. Every block is filled with real art, nothing drawn round it (CoverRule). The cover gallery
 * shows them at the shapes each view uses (grid tiles of each card shape, the icon grid, a list row, the Spotlight
 * rail, the carousel); the shelf, the case view, the Y card and the art picker are the real screens. Made-up titles
 * and art. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class CoversShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    /** A drawn picture in [folder]: a gradient with soft circles and the name. */
    private fun art(folder: String, name: String, w: Int, h: Int, a: Int, b: Int): String {
        val f = File(dir, "art/covers/$folder/$name.png")
        f.parentFile!!.mkdirs()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        val p = Paint().apply { color = android.graphics.Color.argb(70, 255, 255, 255); isAntiAlias = true }
        c.drawCircle(w * 0.7f, h * 0.35f, w * 0.25f, p)
        c.drawCircle(w * 0.25f, h * 0.75f, w * 0.18f, p)
        val t = Paint().apply { color = android.graphics.Color.WHITE; textSize = w / 8f; isAntiAlias = true; isFakeBoldText = true }
        c.drawText(name, w * 0.07f, h * 0.55f, t)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    private lateinit var one: Game
    private lateinit var two: Game
    private lateinit var boxed: Game
    /** A Switch game with a real box scan a little off the case's shape (0.63, as scraped scans often are). */
    private lateinit var scanned: Game
    /** A Switch 2 Peanuts package with no box picked: its art only named after its title, its box front a square icon. */
    private lateinit var nup: Game

    /** [from] laid into the ROMs folder's art for the Switch, as a scrape names it after the game's title. */
    private fun media(roms: File, kind: String, title: String, from: String) =
        File(from).copyTo(File(roms, "downloaded_media/switch/$kind/$title.png"), overwrite = true)

    private fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        Store.updateSettings { it.copy(look = it.look.copy(cardShape = "rounded")) }
        val sw = Platforms.all(ctx).first { it.id == "switch" }
        // A Switch dump named with its title ID (0100…), a Switch 2 package (04…), and a Switch 2 game with a real box.
        one = Game(sw, File("/sdcard/ROMs/switch/Puddle Patrol [0100ABCD12340000][v0].nsp"), "Puddle Patrol", null)
        two = Game(sw, File("/sdcard/ROMs/switch/Sky Relay/Sky Relay.nup"), "Sky Relay", null, titleId = "0400AA0011220000")
        boxed = Game(sw, File("/sdcard/ROMs/switch/Comet Rally [0400BB0022330000].xci"), "Comet Rally", null)
        scanned = Game(sw, File("/sdcard/ROMs/switch/Lantern Bay [0100EEFF56780000][v0].nsp"), "Lantern Bay", null)
        val oneIcon = art("icon", "Puddle", 512, 512, 0xFF5BC8EF.toInt(), 0xFF1B3A55.toInt())
        val twoIcon = art("icon", "Sky Relay", 512, 512, 0xFFEF8D5B.toInt(), 0xFF3A1B55.toInt())
        // A real Switch box front, 99 × 161 mm, with the band printed on it (Switch 2: black, red words).
        val front = File(art("box2dfront", "Comet Rally", 396, 644, 0xFF7B5BEF.toInt(), 0xFF12304A.toInt())).also { f ->
            val bmp = android.graphics.BitmapFactory.decodeFile(f.path).copy(Bitmap.Config.ARGB_8888, true)
            val c = Canvas(bmp)
            c.drawRect(0f, 0f, 396f, 64f, Paint().apply { color = 0xFF15161A.toInt() })
            c.drawText("NINTENDO SWITCH 2", 70f, 42f, Paint().apply { color = 0xFFE60012.toInt(); textSize = 26f; isFakeBoldText = true; isAntiAlias = true })
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.path
        // A real Switch box scan, 410 × 650 (0.63, not quite 99 : 161): the red NINTENDO SWITCH corner printed on it.
        val scan = File(art("box2dfront", "Lantern Bay", 410, 650, 0xFF2E9BD6.toInt(), 0xFF0E2A44.toInt())).also { f ->
            val bmp = android.graphics.BitmapFactory.decodeFile(f.path).copy(Bitmap.Config.ARGB_8888, true)
            val c = Canvas(bmp)
            c.drawRect(0f, 0f, 92f, 78f, Paint().apply { color = 0xFFE60012.toInt() })
            val w = Paint().apply { color = android.graphics.Color.WHITE; textSize = 13f; isFakeBoldText = true; isAntiAlias = true }
            c.drawText("NINTENDO", 12f, 52f, w); c.drawText("SWITCH", 18f, 68f, w)
            c.drawRect(0f, 0f, 410f, 650f, Paint().apply { color = android.graphics.Color.YELLOW; style = Paint.Style.STROKE; strokeWidth = 6f })
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.path
        val hero = art("hero", "hero", 1280, 720, 0xFF5BEFC8.toInt(), 0xFF12304A.toInt())
        Store.updateAll(mapOf(
            one.key to { m: GameMeta -> m.copy(box = oneIcon, hero = hero, publisher = "Moonlit Games") },
            two.key to { m: GameMeta -> m.copy(box = twoIcon, hero = hero, publisher = "Pixel Harbor", favorite = true) },
            boxed.key to { m: GameMeta -> m.copy(box = front, hero = hero, publisher = "Kite Works") },
            scanned.key to { m: GameMeta -> m.copy(box = scan, hero = hero, publisher = "Harbor Lights") },
        ))
        // As on the owner's Thor: "Star Kite.nup" under ROMs/switch, with no details, and its art under its title in
        // box2dfront (a square store icon saved there), icon and hero.
        val roms = File(dir, "art/covers/roms").apply { deleteRecursively(); mkdirs() }
        nup = Game(sw, File(roms, "switch/Star Kite.nup"), "Star Kite", null, titleId = "0400CC0033440000")
        val square = art("icon", "Star Kite", 512, 512, 0xFFEFC85B.toInt(), 0xFF2A1B55.toInt())
        media(roms, "box2dfront", "Star Kite", square)
        media(roms, "icon", "Star Kite", square)
        media(roms, "hero", "Star Kite", hero)
        Libraries.all = listOf(PlatformLibrary(sw, listOf(one, two, boxed, nup, scanned), ArtIndex(listOf("switch"), false, listOf(roms), roms)))
    }

    /** Pictures Coil is loading now, and every failure (written beside the shots, so a blank tile is explained). */
    private val loading = java.util.concurrent.atomic.AtomicInteger()
    private val failures = java.util.Collections.synchronizedList(mutableListOf<String>())

    private fun loader() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(ctx)
                .components { add(NoFade) }
                .eventListener(object : coil.EventListener {
                override fun onStart(request: coil.request.ImageRequest) { loading.incrementAndGet() }
                override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) {
                    loading.decrementAndGet()
                }
                override fun onCancel(request: coil.request.ImageRequest) { loading.decrementAndGet() }
                override fun onError(request: coil.request.ImageRequest, result: coil.request.ErrorResult) {
                    loading.decrementAndGet()
                    failures += "${request.data} ${result.throwable}"
                }
            }).build(),
        )
    }

    /**
     * Until nothing is left to load: every game's packaging looked up and no picture still decoding, for a second
     * in a row (at least [ms], at most 40 s). The shot is then the same every run.
     */
    private fun settle(ms: Long = 3000) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        var quiet = 0
        var spent = 0L
        while (spent < 40_000) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(150)
            spent += 400
            var packed = true
            rule.runOnUiThread { packed = listOf(one, two, boxed, nup, scanned).all { ShelfPacks.of(ctx, it) != null } }
            quiet = if (packed && loading.get() == 0) quiet + 1 else 0
            if (spent >= ms && quiet >= 3) break
        }
    }

    private fun save(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(tag: String, name: String, before: () -> Unit = {}, after: () -> Unit = {}, content: @Composable () -> Unit) {
        library()
        loader()
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        before()
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night)) { content() } }
            }
        }
        settle()
        after()
        settle(1500)
        save(name)
        File(dir, "$name.failures.txt").apply { if (failures.isEmpty()) delete() else writeText(failures.joinToString("\n")) }
    }

    private fun item(g: Game) = GridItem(
        "game:${g.key}", TileKind.Game, g.title, g.platform.name, g.platform.name, SystemColors.of(g.platform.id), TileArt.GameBox(g), listOf(g),
        io.github.zahakj.tandem.Selected.GameItem(g), default = false, open = {}, game = g,
    )

    private fun sections() = listOf(ShelfSection("s", "Switch", SystemColors.of("switch"), listOf(scanned, one, nup, two, boxed, scanned, one, nup, two, boxed).mapIndexed { i, g ->
        val it = item(g)
        if (i < 5) it else GridItem("${it.key}#$i", it.kind, it.title, it.type, it.detail, it.color, it.art, it.games, it.selected, it.default, it.open, it.game)
    }, "home"))

    /** Each game at the shapes the views give it. */
    @Composable
    private fun Gallery(games: List<Game> = listOf(one, two, boxed)) {
        val ctx = LocalContext.current
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (g in games) Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                Text(g.title, Modifier.width(70.dp), color = Palette.Text, maxLines = 2)
                // Grid cards: rounded/square, portrait (the carousel's 150 × 214 too), landscape.
                Box(Modifier.size(100.dp).clip(RoundedCornerShape(14.dp))) { GameArt(g) }
                Box(Modifier.height(120.dp).aspectRatio(0.7f).clip(RoundedCornerShape(10.dp))) { GameArt(g) }
                Box(Modifier.height(80.dp).aspectRatio(1.6f).clip(RoundedCornerShape(10.dp))) { GameArt(g) }
                // The icon grid's tile.
                Box(Modifier.size(90.dp).clip(RoundedCornerShape(20.dp))) { TileArtView(TileArt.GameBox(g), 90.dp) }
                // A list row's thumbnail.
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) { GameArt(g) }
                // The Spotlight rail / carousel: the cover at its own shape.
                val (w, h) = SpotlightSteps.coverSize(CoverShapes.of(ctx, g), 110f, 120f)
                Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(8.dp))) { GameBoxArt(g, 120.dp) }
                // Shelves' Continue playing card: the case at the row's height.
                Box(Modifier.size(Grid.homeCard(g)).clip(RoundedCornerShape(10.dp))) { GameArt(g) }
            }
        }
    }

    @Test fun gallery() = shoot("en", "covers-gallery-en") { Gallery() }
    @Test fun galleryArabic() = shoot("ar", "covers-gallery-ar") { Gallery() }
    /** The Switch 2 package with only title-named art (a square icon as its box front) beside a Switch game. */
    @Test fun galleryNup() = shoot("en", "covers-gallery-nup-en") { Gallery(listOf(nup, one)) }
    /** A Switch game with a real box scan a little off the case's shape (0.63) beside one with a square icon. */
    @Test fun galleryScan() = shoot("en", "covers-gallery-scan-en") { Gallery(listOf(scanned, one)) }

    @Test fun shelf() = shoot("en", "covers-shelf-en") { BookshelfView("covers", sections(), null, {}, {}, {}) }
    @Test fun shelfArabic() = shoot("ar", "covers-shelf-ar") { BookshelfView("covers", sections(), null, {}, {}, {}) }

    /** The Shelf with the Switch 2 package pulled out: its spine beside the others, its front its art at the case's shape. */
    @Test fun shelfNupOpen() = shoot("en", "covers-shelf-nup-open-en", after = { pullOut(1) }) { BookshelfView("covers", sections(), null, {}, {}, {}) }
    /** The Shelf with the Switch game pulled out. */
    @Test fun shelfSwitchOpen() = shoot("en", "covers-shelf-switch-open-en", after = { pullOut(0) }) { BookshelfView("covers", sections(), null, {}, {}, {}) }
    @Test fun shelfNupOpenArabic() = shoot("ar", "covers-shelf-nup-open-ar", after = { pullOut(1) }) { BookshelfView("covers", sections(), null, {}, {}, {}) }

    /** Highlights the [i]th case on the shelf, so it swings round to show its front. */
    private fun pullOut(i: Int) {
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Focused))[i].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
    }

    /** A Switch system in the carousel (portrait cards, 150 × 214): every card filled with its best art. */
    @Test fun carousel() = shoot("en", "covers-carousel-en", before = { Store.updateSettings { it.copy(look = it.look.copy(cardShape = "portrait")) } }) {
        GameCarouselView("covers", emptyList(), listOf(one, scanned, nup, boxed, two))
    }
    /** The same, centred on the real scan. */
    @Test fun carouselScan() = shoot("en", "covers-carousel-scan-en", before = {
        Store.updateSettings { it.copy(look = it.look.copy(cardShape = "portrait")) }
        FocusMemory.remember("covers-scan", scanned.key)
    }) {
        GameCarouselView("covers-scan", emptyList(), listOf(one, nup, scanned, boxed, two))
    }

    @Test fun caseView() = shoot("en", "covers-case-en") { CartCaseView("covers", sections(), null, {}, {}, {}) }

    /** The Y card on the Switch 2 game. */
    @Test fun yCard() = shoot("en", "covers-ycard-en") {
        val ctx = LocalContext.current
        val it = item(two)
        ActionMenuHost(true, onClose = {}) { liftSpec(TileMenuTarget(it.key, null), it, ctx) }
    }
    @Test fun yCardArabic() = shoot("ar", "covers-ycard-ar") {
        val ctx = LocalContext.current
        val it = item(one)
        ActionMenuHost(true, onClose = {}) { liftSpec(TileMenuTarget(it.key, null), it, ctx) }
    }

    /** The bottom screen's page on the Switch 2 game: each picture as it is. */
    @Test fun artPicker() = shoot("en", "covers-artpicker-en", before = {
        GameEditor.close(); GameEditor.edit(two); GameEditor.section = GameEditSection.Art; GameEditor.page = ScreenArtUi.page(io.github.zahakj.tandem.data.ArtScreen.Bottom)
    }) { GameEditorOverlays() }
}

/**
 * Every picture without Coil's cross-fade. Its fade is timed by the system clock, which Robolectric holds still: a
 * picture decoded from the file (the first of its file in a shot, not a memory-cache hit) stayed at the fade's start
 * and the tile showed only what lies under it. On a device the fade runs its 160 ms.
 */
private object NoFade : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}
