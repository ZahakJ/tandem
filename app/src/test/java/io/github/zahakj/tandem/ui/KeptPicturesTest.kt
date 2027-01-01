package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.inside.GamePictures
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** The pictures kept outside a screen, a big tile's and the Shelf's, are looked up again once the games' art is another. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeptPicturesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val roms get() = Library.romsDir
    private val p = Platform("c64", "c64", "c64", listOf("c64"), setOf("rom"), emptySet(), listOf("c64"), emptyList(), emptySet())
    private val kite by lazy { Game(p, File(roms, "c64/Kite.rom"), "Kite", null) }

    @Before fun set() { Store.init(ctx); SystemPrefs.init(ctx); Media.init(ctx); Store.remove(kite.key); roms.deleteRecursively(); roms.mkdirs(); FileChecks.clear() }
    @After fun unset() { Libraries.all = null; roms.deleteRecursively(); Store.remove(kite.key); FileChecks.clear() }

    private var tick = System.currentTimeMillis()
    private fun library() {
        tick += 5_000
        roms.walk().filter { it.isDirectory }.forEach { it.setLastModified(tick) }
        FileChecks.clear()
        Libraries.all = listOf(PlatformLibrary(p, listOf(kite), ArtIndex(p.artIds, false, listOf(roms))))
    }
    private fun art(kind: String) = File(roms, "downloaded_media/c64/$kind/Kite.png").apply { parentFile!!.mkdirs(); writeText("x") }

    @Test fun aBigTilesArt() = runBlocking {
        val hero = art("hero")
        library()
        val tile = GridItem("g:${kite.key}", TileKind.Game, "Kite", "", "", Color.Red, TileArt.GameBox(kite), listOf(kite), Selected.GameItem(kite), false, {}, game = kite)
        val first = BigArt.load(tile)
        assertEquals(hero, first.hero)
        assertSame("kept", first, BigArt.load(tile))
        hero.delete(); library(); GamePictures.shownAnew()
        assertSame("shown until it is looked up again", first, BigArt.get(tile))
        assertNull(BigArt.load(tile).hero)
        assertNull(BigArt.get(tile)!!.hero)
    }

    @Test fun aCoversShape() {
        fun sized(w: Int, h: Int) = art("icon").outputStream().use { android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        fun look(want: Float?): Float? {
            val by = System.currentTimeMillis() + 10_000
            while (CoverShapes.of(ctx, kite) != want && System.currentTimeMillis() < by) { Thread.sleep(10); ShadowLooper.idleMainLooper() }
            return CoverShapes.of(ctx, kite)
        }
        library()
        assertNull("no cover while it is off", CoverShapes.of(ctx, kite))
        Thread.sleep(300); ShadowLooper.idleMainLooper()
        sized(30, 30); library()
        CoverShapes.follow(ctx)
        assertEquals("on again: the square cover's own shape", 1f, look(1f))
        art("icon").delete(); library()
        CoverShapes.follow(ctx)
        assertEquals("kept until it is looked up again", 1f, CoverShapes.of(ctx, kite))
        assertNull(look(null))
    }

    @Test fun theShelfsCases() {
        fun look(done: (ShelfPacks.Pack?) -> Boolean): ShelfPacks.Pack? {
            val by = System.currentTimeMillis() + 10_000
            while (!done(ShelfPacks.of(ctx, kite)) && System.currentTimeMillis() < by) { Thread.sleep(10); ShadowLooper.idleMainLooper() }
            return ShelfPacks.of(ctx, kite)
        }
        val box = art("icon")
        library()
        assertEquals(box, look { it != null }?.art)
        box.delete(); library()
        ShelfPacks.follow(ctx, listOf(kite), -1)
        assertEquals("shown until it is looked up again", box, ShelfPacks.of(ctx, kite)?.art)
        assertNull(look { it?.art == null }?.art)
        ShelfPacks.follow(ctx, listOf(kite), 0)
    }
}
