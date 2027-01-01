package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import coil.imageLoader
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The Gallery's first opening: by the time the shelf of albums shows, its covers have been read, none stands grey. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-hdpi")
class GalleryCoversTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val tmp = TemporaryFolder()
    private val storage = Gallery.storage

    private var looked = 0

    @After fun back() { Gallery.storage = storage; GalleryUi.reset(); GalleryUi.shots = null }

    /** Too few piles for the shelf: it opens on the pictures at once, and reads nothing first. */
    @Test fun withoutAShelfNothingIsWaitedFor() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.init(ctx)
        val f = File(tmp.root, "ROMs/screenshots/Lone.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        f.setLastModified(1_760_000_000_000L)
        GalleryUi.reset()
        GalleryUi.shots = listOf(Shot(f, f.lastModified(), "Tandem", null))
        assertTrue(GalleryUi.albums.first.size < 3)
        // Blocks this thread: a picture asked for here would never come, and the wait would run out.
        val began = System.nanoTime()
        kotlinx.coroutines.runBlocking { GalleryUi.readCovers(ctx) }
        assertTrue("it waited", System.nanoTime() - began < 400_000_000L)
        assertEquals(null, ctx.imageLoader.memoryCache?.get(Images.sizedKey(f.path)))
    }

    @Test fun theShelfOpensWithItsCovers() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.init(ctx)
        for ((n, dir) in listOf("ROMs/screenshots", "RetroArch/screenshots", "DCIM/Screenshots").withIndex()) for (i in 0 until 4) {
            val f = File(tmp.root, "$dir/Game $n - $i.png").apply { parentFile!!.mkdirs() }
            f.outputStream().use { Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt() or (n * 90 shl 16) or (i * 60)) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f.setLastModified(System.currentTimeMillis() - (n * 4 + i) * 3_600_000L)
        }
        // A clip too, so there are piles enough for the shelf: All, This week, Screenshots, Clips. It can't be read here.
        File(tmp.root, "ROMs/screenshots/Clip.mp4").apply { writeBytes(ByteArray(64)); setLastModified(System.currentTimeMillis() - 40 * 86_400_000L) }
        Gallery.storage = { tmp.root }
        GalleryUi.reset(); GalleryUi.shots = null
        var grey: List<String>? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TandemTheme {
                androidx.compose.foundation.layout.Row {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { GalleryScreen() }
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { GalleryBottomView() }
                }
                // The composition the shelf first shows in.
                if (GalleryUi.landed && grey == null && GalleryUi.albums.first.isNotEmpty()) {
                    val cache = ctx.imageLoader.memoryCache!!
                    looked = GalleryUi.albums.first.count { it.cover != null }
                    grey = GalleryUi.albums.first.mapNotNull { it.cover?.file }.filter { it.extension == "png" && cache[Images.sizedKey(it.path)] == null }.map { it.name }
                }
            }
        }
        // The pictures are read off the main thread and handed over on it.
        var early = 0
        repeat(400) {
            if (!GalleryUi.landed) early += rule.onAllNodesWithTag("hint-pill", useUnmergedTree = true).fetchSemanticsNodes().size
            if (grey == null) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(15) }
        }
        assertTrue("the shelf never came", grey != null)
        assertEquals("a row of buttons before it is known where the Gallery opens", 0, early)
        assertTrue("$looked piles with a cover", looked >= 3 && GalleryUi.albumsOpen)
        assertEquals("covers not read yet as the shelf shows", emptyList<String>(), grey)
    }
}
