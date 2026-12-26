package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.CoverSource
import io.github.zahakj.tandem.data.EsDe
import io.github.zahakj.tandem.data.EsDeKind
import io.github.zahakj.tandem.data.EsDePictures
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.ScreenArt
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Games whose pictures are all in ES-DE's own folder: the home without and with them (made-up games and art), and
 * what the library, the scrape and the art picker make of them. Pictures: <shots>/esde/. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class EsDeShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "esde").apply { mkdirs() } }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val top by lazy { File(ctx.cacheDir, "esde-top").apply { deleteRecursively(); mkdirs() } }
    private val media get() = File(top, "ES-DE/downloaded_media")
    private val roms get() = File(top, "Games")
    private val titles = listOf("Comet Courier", "Lantern Bay", "Glass Garden", "Star Kite Racing", "Owl Lane", "Signal Peak", "Marble Garden", "Paper Harbor")
    private val snes by lazy { Platforms.all(ctx).first { it.id == "snes" } }

    @After fun gone() { EsDe.storages = { emptyList() }; EsDe.find(false); EsDePictures.reset(); top.deleteRecursively() }

    private fun game(name: String) = Game(snes, File(roms, "snes/$name.sfc"), name.substringAfterLast('/'), null, root = roms)
    private fun put(kind: EsDeKind, name: String, text: String = "x") = File(media, "snes/${kind.dir}/$name.${kind.exts.first()}").apply { parentFile!!.mkdirs(); writeText(text) }

    private fun library(games: List<Game>): PlatformLibrary {
        Store.init(ctx); EsDe.storages = { listOf(top) }; FileChecks.clear()
        top.walk().filter { it.isDirectory }.forEach { it.setLastModified(System.currentTimeMillis() + ++tick * 5_000) }
        EsDe.find(false)
        val roots = listOf(roms)
        return PlatformLibrary(snes, games, ArtIndex(snes.artIds, false, roots, esde = { EsDe.of(snes, listOf(File(roms, "snes")), roots, false) }))
            .also { Libraries.all = listOf(it) }
    }
    private var tick = 0

    @Test fun everyKindHasItsUse() {
        val g = game("Comet Courier")
        val all = EsDeKind.entries.associateWith { put(it, "Comet Courier") }
        val l = library(listOf(g))
        assertEquals(listOf(Backdrop.Kind.Key, Backdrop.Kind.Title, Backdrop.Kind.Play, Backdrop.Kind.Box), l.backdrops(g).map { it.kind })
        assertEquals(all.filterKeys { it.picture }.values.toSet(), l.everyPicture(g).toSet())
        assertEquals("nothing twice", l.everyPicture(g).size, l.everyPicture(g).map { it.path }.distinct().size)
        assertEquals("the one cover", listOf(all[EsDeKind.Cover]), l.coverPictures(g).filter { it.second.boxLike }.map { it.first })
        assertEquals(all[EsDeKind.Video], videoSnapFor(g))
        assertEquals(all[EsDeKind.Manual], io.github.zahakj.tandem.Manuals.foundFor(g))
    }

    @Test fun whatThePlayerHasWins() {
        val g = game("Comet Courier")
        for (k in EsDeKind.entries) put(k, "Comet Courier")
        val mine = File(roms, "downloaded_media/snes/covers/Comet Courier.png").apply { parentFile!!.mkdirs(); writeText("mine") }
        val picked = File(top, "picked.png").apply { writeText("picked") }
        assertEquals(listOf(mine), library(listOf(g)).coverPictures(g).filter { it.second == CoverSource.Box }.map { it.first })
        Store.update(g.key) { it.copy(box = picked.path, hero = picked.path, lockedFields = setOf(MediaKind.Box.field)) }
        val l = library(listOf(g))
        assertEquals(picked, l.box(g)); assertEquals(picked, l.hero(g))
        // ES-DE gone: everything else is as it was, and the choice is still there.
        media.deleteRecursively(); EsDePictures.reset()
        val after = library(listOf(g))
        assertEquals(picked, after.box(g)); assertEquals(picked.path, Store.get(g.key).box)
        Store.remove(g.key)
    }

    @Test fun aScrapeCountsThem() {
        val g = game("Comet Courier"); val other = game("Owl Lane")
        put(EsDeKind.Cover, "Comet Courier"); put(EsDeKind.Fanart, "Comet Courier"); put(EsDeKind.Video, "Comet Courier"); put(EsDeKind.Mix, "Owl Lane"); put(EsDeKind.Logo, "Comet Courier", "")
        library(listOf(g, other))
        for (k in listOf(MediaKind.Box, MediaKind.Hero, MediaKind.Video)) assertTrue("$k", Media.has(g, k))
        for (k in listOf(MediaKind.Title, MediaKind.Gameplay, MediaKind.Logo, MediaKind.Front)) assertFalse("$k", Media.has(g, k))
        assertFalse("a mix isn't the box", Media.has(other, MediaKind.Box))
        // What a scrape or a choice saves goes to Tandem's own folder.
        for (k in MediaKind.entries) assertFalse(EsDe.holds(Media.dirFor(g, k).path))
        assertFalse(EsDe.holds(ScreenArt.userDir(g).path))
    }

    /** Broken, mislabelled and very big pictures: the ones that can be shown are, the rest are as good as absent. */
    @Test fun picturesThatAreNone() {
        fun real(name: String, w: Int, h: Int, format: Bitmap.CompressFormat, ext: String) = File(media, "snes/covers/$name.$ext").apply {
            parentFile!!.mkdirs(); val b = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565); outputStream().use { b.compress(format, 60, it) }; b.recycle()
        }
        real("Lantern Bay", 300, 420, Bitmap.CompressFormat.JPEG, "png")
        real("Glass Garden", 6000, 8000, Bitmap.CompressFormat.JPEG, "jpg")
        val cut = real("Owl Lane", 900, 1200, Bitmap.CompressFormat.JPEG, "jpg"); cut.writeBytes(cut.readBytes().let { it.copyOf(it.size / 2) })
        put(EsDeKind.Cover, "Signal Peak", "this is no picture")
        val gs = listOf("Lantern Bay", "Glass Garden", "Owl Lane", "Signal Peak").map(::game)
        library(gs)
        CoverArts.look(gs[0]).single().let { assertEquals(300, it.width) }
        CoverArts.look(gs[1]).single().let { assertEquals(6000, it.width) }
        assertEquals("cut off half way: its shape is known, and what there is of it shows", 900, CoverArts.look(gs[2]).single().width)
        assertTrue("no picture at all: the usual placeholder", CoverArts.look(gs[3]).isEmpty())
        ScreenArt.options(gs[1]).single().let { assertTrue(it.readable) }
    }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) }
    }

    private fun home(name: String, art: Boolean) {
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().loader()
        Lang.choose("en")
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "spotlight")) }
        val gs = titles.map(::game)
        Store.updateAll(gs.associate { g -> g.key to { _: GameMeta -> GameMeta(year = 1995, developer = "Kite Works", genres = listOf("Adventure"), players = "1", description = "A small courier with a big map sets out across floating islands, delivering letters and mending bridges.") } })
        if (art) titles.forEachIndexed { i, t ->
            val tint = ShotArt.Tint(listOf(0xFF3A1B55, 0xFF0E2A44, 0xFF153A2A, 0xFF2A1B55, 0xFF12304A, 0xFF274B3A, 0xFF1D5B4F, 0xFF55203C)[i].toInt(), listOf(0xFFFFB86B, 0xFF9BD8FF, 0xFF7BEFB5, 0xFFEFC85B, 0xFFB5A8FF, 0xFFFF9E6D, 0xFFF6E27F, 0xFFFFA0C5)[i].toInt())
            ShotArt.draw(File(media, "snes/covers/$t.png"), 600, 840, ShotArt.Kind.Box, tint, t.uppercase(), i + 3)
            ShotArt.draw(File(media, "snes/fanart/$t.png"), 1920, 1080, ShotArt.Kind.Key, tint, t.uppercase(), i + 3)
            ShotArt.draw(File(media, "snes/marquees/$t.png"), 900, 260, ShotArt.Kind.Logo, tint, t.uppercase(), i + 3)
        }
        library(gs)
        while (Nav.back()) Unit
        Nav.menuFor = null; Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Themes.Driver()
                    SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                }
            }
        }
        settle(9000)
        SettingsClarityShot.picture(rule.activity).let { b -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
        val l = Libraries.all!!.first()
        if (art) assertNotNull(l.box(l.games[0])) else assertNull(l.box(l.games[0]))
    }

    @Test fun without() = home("before", false)
    @Test fun with() = home("after", true)
}
