package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.MetaField
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A game's edit screen (GameEdit.kt) at the Thor's top screen (1920×1080 px at 369 dpi): a game just added with no
 * art (Art, Find art highlighted), a game with all its pictures in each section, one picture's page, and the short
 * Y menu. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class GameEditShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    /** A drawn picture: a gradient with soft circles and a few words, or (for a logo) words on a see-through ground. */
    private fun art(name: String, w: Int, h: Int, a: Int, b: Int, logo: Boolean = false): String {
        val f = File(dir, "art/gedit_$name.png")
        f.parentFile!!.mkdirs()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (!logo) {
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
            val p = Paint().apply { color = android.graphics.Color.argb(70, 255, 255, 255); isAntiAlias = true }
            c.drawCircle(w * 0.7f, h * 0.3f, w * 0.25f, p)
            c.drawCircle(w * 0.2f, h * 0.8f, w * 0.18f, p)
        }
        val t = Paint().apply { color = if (logo) a else android.graphics.Color.WHITE; textSize = if (logo) h * 0.42f else w / 9f; isAntiAlias = true; isFakeBoldText = true }
        if (logo) {
            val o = Paint(t).apply { color = android.graphics.Color.WHITE; style = Paint.Style.STROKE; strokeWidth = h * 0.05f }
            c.drawText("STAR DRIFT", w * 0.04f, h * 0.66f, o)
            c.drawText("STAR DRIFT", w * 0.04f, h * 0.66f, t)
        } else c.drawText(name.replace('_', ' '), w * 0.07f, h * 0.22f, t)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    private lateinit var raiders: Game
    private lateinit var full: Game
    private lateinit var banner: String
    private lateinit var two: Game

    private fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        val pfs = Platforms.all(ctx)
        val sw = pfs.first { it.id == "switch" }
        val snes = pfs.first { it.id == "snes" }
        raiders = Game(sw, File("/sdcard/ROMs/switch/Puddle Patrol.nsp"), "Puddle Patrol", null)
        // A Switch 2 game (its title ID starts 04) with only a square store icon: its box shows on a made-up Switch 2 case.
        two = Game(sw, File("/sdcard/ROMs/switch/Sky Relay/Sky Relay.nup"), "Sky Relay", null, titleId = "0400AA0011220000")
        full = Game(snes, File("/sdcard/ROMs/snes/Star Drift.sfc"), "Star Drift", null)
        val video = File(dir, "art/gedit_video.mp4").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(16)) }
        val box = art("Star_Drift", 600, 600, 0xFF5B8DEF.toInt(), 0xFF1B2A55.toInt())
        val hero = art("hero", 1280, 720, 0xFFEF8D5B.toInt(), 0xFF3A1B55.toInt())
        val logo = art("logo", 800, 260, 0xFFFFD45B.toInt(), 0, logo = true)
        val title = art("title_screen", 960, 720, 0xFF5BEFB0.toInt(), 0xFF123A3A.toInt())
        val shot = art("gameplay", 960, 720, 0xFFB05BEF.toInt(), 0xFF22123A.toInt())
        // A big banner pinned to the bottom screen (the art picker's "Pinned").
        banner = art("banner", 2560, 827, 0xFF5BC8EF.toInt(), 0xFF2A1B55.toInt())
        val skyBox = art("Sky_Relay", 1024, 1024, 0xFFEF5B6B.toInt(), 0xFF2A1240.toInt())
        val skyHero = art("sky_hero", 1920, 620, 0xFF5BEFC8.toInt(), 0xFF12304A.toInt())
        val skyShot = art("sky_shot", 1920, 1080, 0xFFEFC85B.toInt(), 0xFF3A2A12.toInt())
        Store.updateAll(mapOf(
            raiders.key to { m: GameMeta -> m.copy(firstSeen = System.currentTimeMillis()) },
            two.key to { m: GameMeta -> m.copy(box = skyBox, hero = skyHero, screenshot = skyShot) },
            full.key to { m: GameMeta ->
                m.copy(
                    box = box, hero = hero, logo = logo, titleScreen = title, screenshot = shot, video = video.path, bottomArt = banner,
                    year = 1994, genres = listOf("Shooter", "Action"), developer = "Pixel Harbor", publisher = "Moonlit Games", players = "1-2",
                    rating = 0.84f, description = "A made-up game for the screenshots: a ship, a long night and a thousand stars.",
                    lockedFields = setOf(io.github.zahakj.tandem.data.MediaKind.Box.field, MetaField.TITLE), favorite = true, playSeconds = 12 * 3600, playCount = 9,
                    lastPlayed = System.currentTimeMillis() - 86_400_000L, status = "playing",
                )
            },
        ))
        Libraries.all = listOf(
            PlatformLibrary(sw, listOf(raiders, two), ArtIndex(emptyList(), true, emptyList())),
            PlatformLibrary(snes, listOf(full), ArtIndex(emptyList(), true, emptyList())),
        )
    }

    private fun settle(ms: Long = 5000) {
        // Coil decodes the art on its own threads, and the pictures are looked up off the main thread: let both finish.
        repeat((ms / 250).toInt()) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(200)
        }
    }

    private fun save(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(tag: String, name: String, open: () -> Unit, menu: Boolean = false, lift: Boolean = false) {
        library()
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        open()
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    Box(Modifier.fillMaxSize()) {
                        when {
                            lift -> LiftMenu()
                            menu -> GameMenu()
                            else -> GameEditorOverlays()
                        }
                    }
                }
            }
        }
        settle(8000)
        save(name)
    }

    private fun edit(g: () -> Game, section: GameEditSection? = null, page: String? = null): () -> Unit = {
        GameEditor.close()
        GameEditor.edit(g())
        if (section != null) GameEditor.section = section
        GameEditor.page = page
    }

    @Test fun noArt() = shoot("en", "gedit-noart-en", edit({ raiders }))
    @Test fun noArtArabic() = shoot("ar", "gedit-noart-ar", edit({ raiders }))
    @Test fun noArtJapanese() = shoot("ja", "gedit-noart-ja", edit({ raiders }))
    @Test fun noArtFrench() = shoot("fr", "gedit-noart-fr", edit({ raiders }))
    @Test fun fullArt() = shoot("en", "gedit-full-art-en", edit({ full }, GameEditSection.Art))
    @Test fun fullDetails() = shoot("en", "gedit-full-details-en", edit({ full }, GameEditSection.Details))
    @Test fun fullPlay() = shoot("en", "gedit-full-play-en", edit({ full }, GameEditSection.Play))
    @Test fun fullOrganize() = shoot("en", "gedit-full-organize-en", edit({ full }, GameEditSection.Organize))
    @Test fun fullDanger() = shoot("en", "gedit-full-danger-en", edit({ full }, GameEditSection.Danger))
    @Test fun heroPage() = shoot("en", "gedit-full-hero-page-en", edit({ full }, GameEditSection.Art, "slot:Hero"))
    /** Find art came back empty (LaunchBox alone asked, the online sources not set up): the card says so and the next steps show. */
    private fun nothingFound(arabic: Boolean = false, details: Boolean = false): () -> Unit = {
        edit({ raiders })()
        FindArt.results[raiders.key] = FindArt.Result(listOf("LaunchBox"), emptySet(), details, emptyList(), "Puddle Patrol", offline = false, cancelled = false)
    }
    @Test fun nothingFoundEnglish() = shoot("en", "gedit-find-nothing-en", nothingFound())
    @Test fun nothingFoundArabic() = shoot("ar", "gedit-find-nothing-ar", nothingFound(true))
    @Test fun nothingFoundFrench() = shoot("fr", "gedit-find-nothing-fr", nothingFound())
    @Test fun foundSome() = shoot("en", "gedit-find-found-en", {
        edit({ full }, GameEditSection.Art)()
        FindArt.results[full.key] = FindArt.Result(listOf("LaunchBox", "SteamGridDB"), setOf(io.github.zahakj.tandem.data.MediaKind.Box, io.github.zahakj.tandem.data.MediaKind.Hero), true, emptyList(), "Star Drift", offline = false, cancelled = false)
    })
    @Test fun noArtBoxPage() = shoot("en", "gedit-noart-box-page-en", edit({ raiders }, GameEditSection.Art, "slot:Box"))
    @Test fun yMenu() = shoot("en", "gedit-ymenu-en", { GameEditor.close(); Nav.openMenu(raiders) }, menu = true)

    // The art picker: every picture, both screens previewed, Auto for the top and a banner pinned to the bottom.
    @Test fun screenArt() = shoot("en", "gedit-screenart-en", edit({ full }, GameEditSection.Art, ScreenArtUi.PAGE))
    @Test fun screenArtArabic() = shoot("ar", "gedit-screenart-ar", edit({ full }, GameEditSection.Art, ScreenArtUi.PAGE))
    @Test fun screenArtFrench() = shoot("fr", "gedit-screenart-fr", edit({ full }, GameEditSection.Art, ScreenArtUi.PAGE))
    @Test fun screenArtJapanese() = shoot("ja", "gedit-screenart-ja", edit({ full }, GameEditSection.Art, ScreenArtUi.PAGE))
    /** A picture chosen: where to use it, with both screens showing it. */
    @Test fun screenArtPick() = shoot("en", "gedit-screenart-pick-en", {
        edit({ full }, GameEditSection.Art, ScreenArtUi.PICK)()
        ScreenArtUi.chosen = io.github.zahakj.tandem.data.ArtOption(
            File(full.meta.hero!!), io.github.zahakj.tandem.data.ArtKind.Hero, 1280, 720, io.github.zahakj.tandem.data.ArtOrigin.Source("SteamGridDb"),
        )
    })

    /**
     * A Switch 2 game with a small 1920 x 620 banner, a 16:9 screenshot and a square icon: Auto puts the screenshot on
     * the bottom screen (the banner would show as a thin band), and the icon shows on a Switch 2 case.
     */
    @Test fun screenArtSwitch2() = shoot("en", "gedit-screenart-switch2-en", edit({ two }, GameEditSection.Art, ScreenArtUi.PAGE))

    /** Y on a game's home-grid tile: Play, Favourite, the emulator (when there is a choice), Screen backgrounds, Edit. */
    @Test fun liftMenu() = shoot("en", "gedit-lift-en", { GameEditor.close() }, lift = true)
    @Test fun liftMenuArabic() = shoot("ar", "gedit-lift-ar", { GameEditor.close() }, lift = true)

    @androidx.compose.runtime.Composable
    private fun LiftMenu() {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val g = full
        val item = GridItem(
            "game:${g.key}", TileKind.Game, g.title, g.platform.name, g.platform.name, SystemColors.of(g.platform.id), TileArt.GameBox(g), listOf(g),
            io.github.zahakj.tandem.Selected.GameItem(g), default = false, open = {}, game = g,
        )
        ActionMenuHost(true, onClose = {}) { liftSpec(TileMenuTarget(item.key, null), item, ctx) }
    }
}
