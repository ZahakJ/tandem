package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameFinder
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.data.ScanCache
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.Region
import io.github.zahakj.tandem.data.RunState
import io.github.zahakj.tandem.data.ScrapeMode
import io.github.zahakj.tandem.data.ScrapeOptions
import io.github.zahakj.tandem.data.ScrapeRun
import io.github.zahakj.tandem.data.ScrapeScope
import io.github.zahakj.tandem.data.ScrapeSource
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.FakePc
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.nio.file.Files
import java.time.Duration

/**
 * A whole scrape of one system in a large library, its page open, against a made-up server on this computer: some games
 * are there twice, as .iso and as .chd, and share one picture file. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ScrapeTwinsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun over() {
        @Suppress("UNCHECKED_CAST")
        (Scraper::class.java.getDeclaredField("run\$delegate").apply { isAccessible = true }.get(Scraper) as MutableState<ScrapeRun?>).value = null
        Libraries.all = null
    }

    private fun system(id: String, vararg ext: String) = Platform(id, id, id, listOf(id), ext.toSet(), emptySet(), listOf(id), emptyList())

    private fun picture(): ByteArray = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(300, 420, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3355AA.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, out)
    }.toByteArray()

    /** 152 games, every fifth of them in two formats. */
    private fun games(dir: File, p: Platform): List<Game> {
        val names = (1..152).filter { it % 5 != 0 }.flatMap { n -> val name = "Made Up Game %03d (USA)".format(n); if (n % 5 == 4) listOf("$name.iso", "$name.chd") else listOf("$name.iso") }
        val root = File(dir, "ps2").apply { mkdirs() }
        names.forEach { File(root, it).writeText("x") }
        return GameFinder(listOf(p)) { ScanCache.list(it, false) }.walk(root, p, null, 0, null).sortedBy { it.file.name }
    }

    @Test fun twoFormatsOfOneGameAndTheirOnePicture() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(app); Media.init(app); Scraper.init(app)
        val dir = Files.createTempDirectory("twins").toFile()
        val ps2 = system("ps2", "iso", "chd")
        val mine = games(dir, ps2)
        assertTrue("two formats are two games", mine.groupBy { it.stem }.values.any { it.size == 2 })
        val snes = system("snes", "sfc")
        val rest = List(17_000 - mine.size) { Game(snes, File(dir, "snes/Another Made Up Game $it.sfc"), "Another Made Up Game $it", null) }
        Libraries.all = listOf(PlatformLibrary(ps2, mine, ArtIndex(ps2.artIds, true, emptyList(), dir)), PlatformLibrary(snes, rest, ArtIndex(snes.artIds, true, emptyList(), dir)))

        val good = picture()
        val page = mine.map { it.stem }.distinct().joinToString("\n") { """<a href="${java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20")}.png">x</a>""" }.toByteArray()
        val server = FakePc { a ->
            val n = Regex("Game%20(\\d+)").find(a.path)?.groupValues?.get(1)?.toInt()
            when {
                n == null -> FakePc.Say(200, page)
                n % 31 == 1 -> FakePc.Say(200, ByteArray(0))
                n % 31 == 2 -> FakePc.Say(200, good.copyOf(good.size / 2))
                n % 31 == 3 -> FakePc.Say(200, good, cut = 40)
                n % 31 == 5 -> FakePc.Say(200, ByteArray(5_000) { it.toByte() })
                n % 31 == 6 -> FakePc.Say(200, ByteArray(0), headers = mapOf("Content-Length" to "900000000"), cut = 0)
                n % 31 == 7 -> FakePc.Say(503)
                n % 31 == 8 -> { Thread.sleep(400); FakePc.Say(200, good) }
                else -> FakePc.Say(200, good)
            }
        }
        // Every address the scrape asks is answered here.
        URL.setURLStreamHandlerFactory { scheme ->
            if (scheme != "https") null else object : URLStreamHandler() {
                override fun openConnection(u: URL): URLConnection = URL("http://127.0.0.1:${server.port}${u.file}").openConnection()
            }
        }
        server.use {
            rule.mainClock.autoAdvance = false
            rule.setContent { CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) { TandemTheme { Box(Modifier.fillMaxSize()) { ScrapeScreen() } } } }
            val options = ScrapeOptions(setOf(MediaKind.Box), false, ScrapeMode.Missing, Region.entries.first(), listOf("en"), sources = listOf(ScrapeSource.Libretro))
            assertTrue(Scraper.start(ScrapeScope.System("ps2"), options))
            val run = Scraper.run!!
            assertEquals(mine.size, run.total)
            val until = System.currentTimeMillis() + 120_000
            while (!run.finished && System.currentTimeMillis() < until) {
                Thread.sleep(20)
                shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
                rule.mainClock.advanceTimeBy(100)
                rule.waitForIdle()
            }
            assertEquals(RunState.Done, run.state)
            assertEquals(mine.size, run.done)
            assertTrue("pictures were found: ${run.withArt}", run.withArt > 80)
        }
    }

    /** What the page was handed in such a run, by itself. */
    @Test fun theListOfNewPicturesWithOnePictureTwice() {
        Store.init(ApplicationProvider.getApplicationContext())
        val options = ScrapeOptions(setOf(MediaKind.Box), false, ScrapeMode.Missing, Region.entries.first(), listOf("en"))
        val run = ScrapeRun(ScrapeScope.All, options, 3)
        val one = File("/ROMs/downloaded_media/ps2/icon/Made Up Game.jpg")
        run.recent = listOf(io.github.zahakj.tandem.data.Found("ps2/Made Up Game.chd", "Made Up Game", one), io.github.zahakj.tandem.data.Found("ps2/Made Up Game.iso", "Made Up Game", one))
        @Suppress("UNCHECKED_CAST")
        (Scraper::class.java.getDeclaredField("run\$delegate").apply { isAccessible = true }.get(Scraper) as MutableState<ScrapeRun?>).value = run
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) { TandemTheme { Box(Modifier.fillMaxSize()) { ScrapeScreen() } } } }
        repeat(4) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
    }
}
