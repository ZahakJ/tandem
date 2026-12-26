package io.github.zahakj.tandem.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.ui.ArtPick
import io.github.zahakj.tandem.ui.Images
import io.github.zahakj.tandem.ui.sizedRequest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** A picture chosen for a game or for one screen, and what each screen draws after it. Made-up game, drawn colours. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenPicksTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val sw by lazy { Platforms.all(ctx).first { it.id == "switch" } }
    private val g by lazy { Game(sw, File(Library.romsDir, "switch/Kite Bay.nup"), "Kite Bay", null) }
    private val lib by lazy { PlatformLibrary(sw, listOf(g), ArtIndex(listOf("switch"), false, listOf(Library.romsDir), Library.romsDir)) }

    @Before fun start() { Store.init(ctx); clean() }
    @After fun clean() { Store.remove(g.key); Library.romsDir.deleteRecursively(); FileChecks.clear() }

    /** Drawn once a colour and let go of at once: hundreds of whole decodes would fill the machine. */
    private val drawn = HashMap<Pair<Int, Int>, ByteArray>()
    private fun picture(color: Int, height: Int = 1080): ByteArray = drawn.getOrPut(color to height) {
        ByteArrayOutputStream().also { out ->
            Bitmap.createBitmap(1920, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color); compress(Bitmap.CompressFormat.PNG, 100, out); recycle() }
        }.toByteArray()
    }

    private fun hero(color: Int) { runBlocking { Scraper.useLocal(g, MediaKind.Hero, picture(color)) }; shadowOf(android.os.Looper.getMainLooper()).idle() }

    private fun colour(f: File?): String {
        val b = BitmapFactory.decodeFile((f ?: return "none").path, BitmapFactory.Options().apply { inSampleSize = 16 }) ?: return "broken"
        val c = b.getPixel(b.width / 2, b.height / 2)
        b.recycle()
        return when { Color.red(c) > 200 -> "red"; Color.green(c) > 200 -> "green"; Color.blue(c) > 200 -> "blue"; else -> "other" }
    }

    /** What the top and the bottom screen draw behind the game. */
    private fun screens(): String {
        val bottom = ArtPick.choose(lib.screenBackdrops(g, bottom = true), 1240, 1080, strict = true)?.file
        return colour(lib.keyArt(g)) + " " + colour(bottom)
    }

    @Test fun aNewHeroLeavesThePictureChosenForAScreen() {
        hero(Color.RED)
        ScreenArt.pin(g, setOf(ArtScreen.Bottom), g.meta.hero)
        assertEquals("red red", screens())
        hero(Color.GREEN)
        assertEquals("green red", screens())
    }

    @Test fun aPictureSavedOverAnotherIsAskedForAgain() {
        hero(Color.RED)
        val f = File(g.meta.hero!!)
        val before = sizedRequest(ctx, f, 480)
        assertEquals(before, sizedRequest(ctx, f, 480))
        hero(Color.GREEN)
        assertEquals("the same path, a new picture", f.path, g.meta.hero)
        // Coil loads again only for a request that isn't equal to the last.
        assertNotEquals(before, sizedRequest(ctx, f, 480))
    }

    // --- every order --------------------------------------------------------------------------------------------

    private val table = ArrayList<String>()

    /** One thing the player does, and how it is taken back. */
    private inner class Step(val name: String, val act: () -> (() -> Unit), val then: (Triple<String?, String?, String?>) -> Triple<String?, String?, String?>)

    private fun added(color: Int): File =
        File(ScreenArt.userDir(g).apply { mkdirs() }, "Kite Bay__${++made}.png").apply { writeBytes(picture(color)); FileChecks.forget(path) }
    private var made = 1000

    private fun pickHero(name: String, color: Int) = Step("hero $name", {
        val used = runBlocking { Scraper.useLocal(g, MediaKind.Hero, picture(color)) }!!
        idle()
        val back = { used.undo!!(); idle() }
        back
    }) { (_, t, b) -> Triple(name, t, b) }

    private fun pickScreen(s: ArtScreen, name: String, color: Int) = Step("${s.name.lowercase()} $name", {
        val before = ScreenArt.pinOf(g.meta, s)
        ScreenArt.pin(g, setOf(s), added(color).path)
        val back = { ScreenArt.pin(g, setOf(s), before) }
        back
    }) { (h, t, b) -> if (s == ArtScreen.Top) Triple(h, name, b) else Triple(h, t, name) }

    /** The hero's own picture chosen for both screens. */
    private fun heroOnBoth() = Step("hero's picture on both", {
        val m = g.meta
        if (m.hero != null) ScreenArt.pin(g, ArtScreen.entries.toSet(), m.hero)
        val back = { ScreenArt.pin(g, setOf(ArtScreen.Top), m.topArt); ScreenArt.pin(g, setOf(ArtScreen.Bottom), m.bottomArt) }
        back
    }) { (h, t, b) -> if (h == null) Triple(null, t, b) else Triple(h, h, h) }

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    /** As at the next start: the details read from the disk, nothing remembered of any file. */
    private fun restart() { Store.flush(); Store.reload(); FileChecks.clear() }

    private fun told(s: Triple<String?, String?, String?>) = "${s.second ?: s.first ?: "none"} ${s.third ?: s.first ?: "none"}"

    private fun orders(steps: List<Step>): List<List<Step>> =
        if (steps.size <= 1) listOf(steps) else steps.flatMap { a -> orders(steps - a).map { listOf(a) + it } }

    /** Every order, with Undo and a restart after each step: a screen shows its own pick, else the hero. */
    @Test fun everyOrder() {
        val sets = listOf(
            listOf(pickHero("red", Color.RED), pickScreen(ArtScreen.Top, "green", Color.GREEN), pickScreen(ArtScreen.Bottom, "blue", Color.BLUE)),
            listOf(pickHero("red", Color.RED), heroOnBoth(), pickHero("green", Color.GREEN)),
            listOf(pickHero("red", Color.RED), heroOnBoth(), pickHero("green", Color.GREEN), pickScreen(ArtScreen.Bottom, "blue", Color.BLUE)),
        )
        for (order in sets.flatMap { orders(it) }) {
            clean()
            var state = Triple<String?, String?, String?>(null, null, null)
            for (step in order) {
                val at = order.joinToString(", ") { it.name } + " @ " + step.name
                val was = screens()
                val undo = step.act()
                val next = step.then(state)
                val done = screens()
                assertEquals(at, told(next), done)
                undo()
                assertEquals("$at, undone", told(state), screens())
                step.act()
                restart()
                assertEquals("$at, restarted", told(next), screens())
                table += "%-62s %-30s %-12s -> %-12s undo %-12s restart %s".format(order.joinToString(", ") { it.name }, step.name, was, done, told(state), screens())
                state = next
            }
        }
        println(table.joinToString("\n"))
        System.getProperty("tandem.shots")?.let { File(it, "screen-picks").apply { mkdirs() }.resolve("orders.txt").writeText(table.joinToString("\n")) }
    }

    @Test fun everyKindKeepsItsPin() {
        for (k in listOf(MediaKind.Hero, MediaKind.Box, MediaKind.Title, MediaKind.Gameplay, MediaKind.Logo)) {
            clean()
            runBlocking { Scraper.useLocal(g, k, picture(Color.RED)) }
            ScreenArt.pin(g, setOf(ArtScreen.Bottom), k.get(g.meta))
            runBlocking { Scraper.useLocal(g, k, picture(Color.GREEN)) }
            assertEquals(k.name, "red", colour(g.meta.bottomArt?.let(::File)))
            assertEquals(k.name, "green", colour(k.get(g.meta)?.let(::File)))
            // The copy says what it is, not that the player brought it.
            val kept = ScreenArt.options(g).first { it.file.path == g.meta.bottomArt }
            assertEquals(ScreenArt.kindOf(k.dir, 16f / 9f), kept.kind)
            // Back to automatic: the same.
            Scraper.resetArt(g, k)
            assertEquals(k.name, "red", colour(g.meta.bottomArt?.let(::File)))
        }
    }

    @Test fun aFrameStaysWithItsPicture() {
        val frame = ArtFrame(zoom = 2f, x = 0.2f, y = 0.3f)
        hero(Color.RED)
        ScreenArt.pin(g, setOf(ArtScreen.Bottom), g.meta.hero)
        val path = g.meta.hero!!
        Store.update(g.key) { ScreenArt.framed(ScreenArt.framed(it, ArtScreen.Bottom, path, frame), ArtScreen.Top, path, frame) }
        val used = runBlocking { Scraper.useLocal(g, MediaKind.Hero, picture(Color.GREEN)) }!!
        assertEquals(frame, ScreenArt.framesOf(g.meta, ArtScreen.Bottom)[g.meta.bottomArt])
        assertEquals("the new picture has none", null, ScreenArt.framesOf(g.meta, ArtScreen.Top)[path])
        used.undo!!()
        assertEquals(frame, ScreenArt.framesOf(g.meta, ArtScreen.Top)[path])
        assertEquals("red red", screens())
    }

    @Test fun aPickThatCannotKeepThePinIsNotMade() {
        hero(Color.RED)
        ScreenArt.pin(g, setOf(ArtScreen.Bottom), g.meta.hero)
        // Nowhere to keep the copy.
        File(Library.romsDir, "tandem/art").apply { deleteRecursively(); parentFile!!.mkdirs(); writeText("in the way") }
        assertEquals(null, runBlocking { runCatching { Scraper.useLocal(g, MediaKind.Hero, picture(Color.GREEN)) }.getOrThrow() })
        assertEquals("red red", screens())
    }

    @Test fun keptCopiesGoOnceNoScreenShowsThem() {
        hero(Color.RED)
        ScreenArt.pin(g, setOf(ArtScreen.Bottom), g.meta.hero)
        hero(Color.GREEN)
        val kept = File(g.meta.bottomArt!!)
        val mine = added(Color.BLUE).apply { setLastModified(1000) }
        kept.setLastModified(1000)
        Scraper.clearDownloaded()
        assertEquals("pinned: it stays", "green red", screens())
        ScreenArt.pin(g, setOf(ArtScreen.Bottom), null)
        Scraper.clearDownloaded()
        assertEquals("Undo may want it back", true, kept.isFile)
        kept.setLastModified(1000)
        Scraper.clearDownloaded()
        assertEquals(false, kept.isFile)
        assertEquals("the player's own stays", true, mine.isFile)
        assertEquals("green green", screens())
    }

    @Test fun oneFromTheSourcesForAScreenLeavesTheHero() {
        hero(Color.RED)
        val f = Media.saveForScreen(g, picture(Color.GREEN), "SteamGridDb")!!
        ScreenArt.pin(g, setOf(ArtScreen.Bottom), f.path)
        assertEquals("red green", screens())
        val o = ScreenArt.options(g).first { it.file == f }
        assertEquals(ArtKind.Hero, o.kind)
        assertEquals(ArtOrigin.Source("SteamGridDb"), o.origin)
    }

    /** A hero a scrape brought is one of the candidates still; one the player chose is what a screen without a pick shows. */
    @Test fun aChosenHeroIsWhatAScreenWithoutAPickShows() {
        val shot = Media.save(g, MediaKind.Gameplay, picture(Color.BLUE))!!
        Store.update(g.key) { it.copy(screenshot = shot.path) }
        val banner = picture(Color.RED, 620)
        val scraped = Media.save(g, MediaKind.Hero, banner)!!
        Store.update(g.key) { it.copy(hero = scraped.path) }
        assertEquals("the screenshot fills the bottom screen better", "red blue", screens())
        runBlocking { Scraper.useLocal(g, MediaKind.Hero, banner) }
        assertEquals("red red", screens())
    }
}
