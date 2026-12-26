package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.ScreenArt
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Pictures chosen for a game and for its screens, on both screens side by side. The game and its three pictures are
 * made up here: red hills, green hills, amber hills. Pictures: <shots>/screen-picks/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class ScreenPicksShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "screen-picks").apply { mkdirs() } }
    private lateinit var game: Game
    private var big = 1f
    private var swapped by mutableStateOf(false)

    private enum class Hills(val sky: Int, val low: Int, val hill: Int) {
        Red(0xFFD92B2B.toInt(), 0xFFF0603C.toInt(), 0xFF7A1010.toInt()),
        Green(0xFF1E9E46.toInt(), 0xFF6CCB5A.toInt(), 0xFF0E5226.toInt()),
        Amber(0xFFE0A000.toInt(), 0xFFF5CC4A.toInt(), 0xFF7A5200.toInt());

        /** One see-through corner, so it is kept as a PNG (the JPEG reader crashes Robolectric's Java here). */
        fun png(): ByteArray {
            val b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, 0f, 1080f, sky, low, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 1920f, 1080f, p)
            p.shader = null
            p.color = 0xFFFFF3D6.toInt(); c.drawCircle(960f, 360f, 130f, p)
            for ((i, y) in listOf(700f, 840f).withIndex()) {
                p.color = if (i == 0) hill else Color.rgb(Color.red(hill) * 3 / 5, Color.green(hill) * 3 / 5, Color.blue(hill) * 3 / 5)
                c.drawPath(Path().apply { moveTo(0f, 1080f); for (x in 0..1920 step 20) lineTo(x.toFloat(), y + 90f * kotlin.math.sin(x / (170f + 60 * i) + i)); lineTo(1920f, 1080f); close() }, p)
            }
            b.setPixel(0, 0, 0)
            return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it); b.recycle() }.toByteArray()
        }

        fun like(c: Int): Boolean {
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            return when (this) {
                Red -> r > 60 && r > g * 2.2f && r > b * 1.5f
                Green -> g > 45 && g > r * 1.3f && g > b * 1.45f
                Amber -> r > 70 && g > r * 0.55f && g < r * 0.95f && b < g * 0.6f
            }
        }
    }

    private fun settle(ms: Int = 2500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(15) }
    }

    private fun shot(name: String?): Bitmap {
        SettingsClarityShot.picture(rule.activity).recycle()
        settle(1500)
        val b = SettingsClarityShot.picture(rule.activity)
        if (name != null) File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }

    private fun hero(h: Hills) { val png = h.png(); runBlocking { Scraper.useLocal(game, MediaKind.Hero, png) }; org.robolectric.shadows.ShadowLooper.idleMainLooper(); settle() }

    /** [h] among the pictures added for the game, as Add from a file saves it. */
    private fun added(h: Hills): File = File(ScreenArt.userDir(game).apply { mkdirs() }, "${game.stem}__${1000 + h.ordinal}.png").apply { writeBytes(h.png()) }

    private fun start() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        // The app's own first, so what it forgets of a picture is forgotten here too.
        Images.install(ctx)
        HomeLayoutsShot().loader()
        Store.updateSettings { it.copy(gamePictures = false, welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "stage", kenBurns = false, wallTop = "theme", wallBottom = "theme")) }
        ExtrasStore.update { it.copy(continueCard = false) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Library.romsDir.deleteRecursively(); FileChecks.clear()
        val p = Platforms.all(ctx).first { it.id == "switch" }
        val f = File(Library.romsDir, "switch/Kite Bay.nup").apply { parentFile!!.mkdirs(); writeText("made up") }
        game = Game(p, f, "Kite Bay", null)
        Store.update(game.key) { it.copy(lastPlayed = System.currentTimeMillis() - 3_600_000, playSeconds = 7200, year = 2021, developer = "Kite Works", description = "Fly a kite over a small bay and find its forty hidden coves.") }
        Libraries.all = listOf(PlatformLibrary(p, listOf(game), ArtIndex(listOf("switch"), false, listOf(Library.romsDir), Library.romsDir)))
        Selection.current = Selected.GameItem(game)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, big), LocalLibraryGuest provides true) {
                val d = LocalDensity.current
                Themes.Driver()
                key(swapped) {
                    Row(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                        for (slot in ScreenSlot.entries) Box(Modifier.width(with(d) { (if (slot == ScreenSlot.Top) 960 else 620).toDp() }).fillMaxHeight().clipToBounds()) {
                            SwapStage(slot) { TandemTheme { if ((slot == ScreenSlot.Top) != swapped) Box(Modifier.fillMaxSize()) { Main(1) } else BottomContent() } }
                        }
                    }
                }
            }
        }
        settle(4000)
    }

    @After fun end() { GameEditor.close(); Store.remove(game.key); Library.romsDir.deleteRecursively(); FileChecks.clear() }

    /** A hero that is also the pick of both screens, then another hero: the home, the hero's page and the screen's page. */
    @Test fun anotherHero() {
        start()
        hero(Hills.Red)
        ScreenArt.pin(game, ArtScreen.entries.toSet(), game.meta.hero)
        settle(3000)
        shot("1-red-everywhere").recycle()
        hero(Hills.Green)
        shot("2-green-hero").recycle()
        rule.runOnUiThread { GameEditor.edit(game); GameEditor.section = GameEditSection.Art }
        settle(3000)
        shot("3-edit").recycle()
        rule.runOnUiThread { GameEditor.page = "slot:Hero" }
        settle(3000)
        shot("4-hero-page").recycle()
        rule.runOnUiThread { ScreenArtUi.openScreen(game, ArtScreen.Bottom) }
        settle(3000)
        shot("5-bottom-page").recycle()
        // Also use on the bottom screen: it follows the hero from now on.
        rule.runOnUiThread { ScreenArtUi.useHero(game, ArtScreen.Bottom, File(game.meta.hero!!), showingOf(game)); GameEditor.page = "slot:Hero" }
        settle(3000)
        shot("6-also-on-the-bottom").recycle()
        assertNull(game.meta.bottomArt)
        hero(Hills.Amber)
        settle(2000)
        val b = shot("7-next-hero")
        assertTrue(share(b, 960, 1580, Hills.Amber) > 0.2f)
        b.recycle()
    }

    /** The hero's page while the screens keep their own, in every language, the words large. */
    @Test fun heroPageInEveryLanguage() {
        big = 1.3f
        start()
        hero(Hills.Red)
        ScreenArt.pin(game, ArtScreen.entries.toSet(), game.meta.hero)
        hero(Hills.Green)
        for (lang in listOf("en", "es", "pt-BR", "fr", "ja", "zh-CN", "ar")) {
            Lang.choose(lang)
            rule.runOnUiThread { GameEditor.close(); GameEditor.edit(game); GameEditor.section = GameEditSection.Art; GameEditor.page = "slot:Hero" }
            settle(3000)
            shot("page-$lang").recycle()
        }
        Lang.choose("en")
    }

    private fun share(b: Bitmap, from: Int, to: Int, h: Hills): Float {
        var n = 0; var all = 0
        for (y in 10 until b.height step 6) for (x in from until to step 6) { all++; if (h.like(b.getPixel(x, y))) n++ }
        return n.toFloat() / all
    }

    /** Each layout, the library on either screen: the top screen is green and the bottom one red, whatever the hero (amber). */
    @Test fun everyLayoutDrawsEachScreensOwn() {
        start()
        hero(Hills.Amber)
        ScreenArt.pin(game, setOf(ArtScreen.Top), added(Hills.Green).path)
        ScreenArt.pin(game, setOf(ArtScreen.Bottom), added(Hills.Red).path)
        FileChecks.clear()
        val lines = ArrayList<String>()
        for (swap in listOf(false, true)) for (layout in listOf("grid", "carousel", "console", "spotlight", "stage", "prism", "details", "blur", "wall")) {
            val home = when (layout) { "details" -> "list"; "blur", "wall" -> "stage"; else -> layout }
            Store.updateSettings { s ->
                s.copy(look = s.look.copy(
                    homeLayout = home, spotlightBackdrop = if (layout == "blur") "blur" else "art", stageBackdrop = if (layout == "blur") "blur" else if (layout == "wall") "dim" else "art",
                    wallTop = if (layout == "wall") "hero" else "theme", wallBottom = if (layout == "wall") "hero" else "theme",
                ))
            }
            rule.runOnUiThread { swapped = swap; while (Nav.back()) Unit; Nav.route = Route.Home; Selection.current = Selected.GameItem(game) }
            settle(4000)
            rule.runOnUiThread { Selection.current = Selected.GameItem(game) }
            settle(1500)
            val name = "layout-$layout" + if (swap) "-swapped" else ""
            val b = shot(name)
            val top = Hills.entries.associateWith { share(b, 0, 960, it) }
            val bottom = Hills.entries.associateWith { share(b, 960, 1580, it) }
            b.recycle()
            assertTrue("$name: the bottom screen's own on the top one", top[Hills.Red]!! < 0.05f)
            assertTrue("$name: the top screen's own on the bottom one", bottom[Hills.Green]!! < 0.02f)
            if (!swap) assertTrue("$name: the bottom screen's own is missing", bottom[Hills.Red]!! > 0.4f) else assertTrue("$name: the top screen's own is missing", top[Hills.Green]!! > 0.4f)
            lines += "%-24s top %s   bottom %s".format(name, top, bottom)
        }
        File(dir, "layouts.txt").writeText(lines.joinToString("\n"))
        println(lines.joinToString("\n"))
    }
}
