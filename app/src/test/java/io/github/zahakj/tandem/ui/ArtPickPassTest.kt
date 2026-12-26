package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.Alignment
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The pass that finds every game's picture ahead of time: one at a time for a screen, and no picture read twice. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ArtPickPassTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val gba by lazy { Platforms.all(ctx).first { it.id == "gba" } }
    private val dir by lazy { File(ctx.cacheDir, "boxes").apply { mkdirs() } }
    private val games by lazy { (1..60).map { Game(gba, File(Library.romsDir, "gba/Owl Lane $it.gba"), "Owl Lane $it", null) } }
    private fun box(g: Game) = File(dir, g.title + ".png")

    /** Plain but for stripes near its top, or near its bottom. */
    private fun draw(f: File, top: Boolean) {
        val b = Bitmap.createBitmap(300, 420, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        val c = Canvas(b); val p = Paint().apply { color = Color.WHITE }
        for (y in 0 until 80 step 16) { val at = (if (top) 0 else 340) + y.toFloat(); c.drawRect(0f, at, 300f, at + 8, p) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    @Before fun start() {
        Store.init(ctx)
        games.forEach { g -> draw(box(g), top = true); Store.update(g.key) { it.copy(box = box(g).path) } }
        Libraries.all = listOf(PlatformLibrary(gba, games, ArtIndex(listOf("gba"), true, emptyList())))
    }
    @After fun clean() { games.forEach { Store.remove(it.key) }; Libraries.all = null; dir.deleteRecursively() }

    private fun ready(g: Game, w: Int, h: Int) = ArtPick.cached(Libraries.of(g)!!.screenBackdrops(g, bottom = false), w, h)

    @Test fun aNewSizeTakesThePlaceOfTheOneUnderWay() = runBlocking {
        val first = ArtPick.warmAll(1920, 1088)!!
        assertEquals("asked again: the same pass", first, ArtPick.warmAll(1920, 1088))
        val second = ArtPick.warmAll(1600, 640)!!
        assertTrue("the first gives way", first.isCancelled)
        withTimeout(60_000) { second.join() }
        assertNull("the size passed over cost nothing", ready(games.last(), 1920, 1088))
        assertNotNull(ready(games.last(), 1600, 640))
        assertNull("through: not again", ArtPick.warmAll(1600, 640))
        // The size that gave way still gets its pass once it is back.
        withTimeout(60_000) { ArtPick.warmAll(1920, 1088)!!.join() }
        assertNotNull(ready(games.last(), 1920, 1088))
    }

    @Test fun anotherShapeReadsNoPictureAgain() {
        val f = File(dir, "one.png")
        draw(f, top = true)
        val wide = ArtPick.cropAlignment(f, 1.8f)
        assertNotEquals("cropped to the stripes", Alignment.Center, wide)
        // Another picture under the same name and time: only reading it again would show that.
        val time = f.lastModified(); draw(f, top = false); f.setLastModified(time)
        assertEquals("the crop of the picture as it was read", wide, ArtPick.cropAlignment(f, 1.79f))
        val square = ArtPick.cropAlignment(f, 1f)
        ArtPick.forget(f.path)
        assertNotEquals("a new picture is read", square, ArtPick.cropAlignment(f, 1f))
    }
}
