package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The bar's newest pictures, which the home shows too: never one of a game that is tucked away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BarGalleryTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val storage = Gallery.storage
    private val root = File(ctx.cacheDir, "bar-gallery")
    private lateinit var open: Game
    private lateinit var secret: Game
    private lateinit var library: List<PlatformLibrary>

    @Before fun start() {
        Store.init(ctx)
        Store.updateSettings { it.copy(showHidden = false) }
        val snes = Platforms.all(ctx).first { it.id == "snes" }
        open = Game(snes, File("/sdcard/ROMs/snes/Paper Lantern.sfc"), "Paper Lantern", null)
        secret = Game(snes, File("/sdcard/ROMs/snes/Night Bloom.sfc"), "Night Bloom", null)
        library = listOf(PlatformLibrary(snes, listOf(open, secret), ArtIndex(listOf("snes"), false, emptyList(), File(root, "art"))))
        Libraries.all = library
        val to = File(root, "ROMs/screenshots").apply { deleteRecursively(); mkdirs() }
        listOf("Paper Lantern 1", "holiday", "Night Bloom 1").forEachIndexed { i, n -> File(to, "$n.png").apply { writeText("x"); setLastModified(1_700_000_000_000L + i * 60_000L) } }
        // Nothing of the test before: an empty folder first.
        Gallery.storage = { File(root, "nothing") }
        val end = System.nanoTime() + 5_000_000_000L
        do { BarGallery.refresh(0); Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(50); Shadows.shadowOf(Looper.getMainLooper()).idle() } while (BarGallery.shots.isNotEmpty() && System.nanoTime() < end)
        repeat(10) { Thread.sleep(20); Shadows.shadowOf(Looper.getMainLooper()).idle() }
        assertEquals(emptyList<String>(), names())
        Gallery.storage = { root }
    }

    @After fun clean() {
        Gallery.storage = storage
        Store.updateSettings { it.copy(showHidden = false) }
        Store.remove(open.key); Store.remove(secret.key)
        Libraries.all = null
        root.deleteRecursively()
    }

    private fun names() = BarGallery.shots.map { it.file.nameWithoutExtension }

    /** Until the pictures are [want], or two seconds have gone; then they are as they are. */
    private fun await(want: List<String>) {
        val end = System.nanoTime() + 2_000_000_000L
        do { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) } while (names() != want && System.nanoTime() < end)
        assertEquals(want, names())
    }

    /** As after half a minute: what was looked at before doesn't count any more. */
    private fun lookNow(want: List<String>) { BarGallery.refresh(0); await(want) }

    private fun hide(on: Boolean) = Store.update(secret.key) { it.copy(hidden = on) }
    private fun reveal(on: Boolean) = Store.updateSettings { it.copy(showHidden = on) }

    private val all = listOf("Night Bloom 1", "holiday", "Paper Lantern 1")
    private val some = listOf("holiday", "Paper Lantern 1")

    @Test fun aGameTuckedAwayAfterTheScanIsGoneAtOnce() {
        lookNow(all)
        hide(true)
        assertEquals(some, names())
    }

    @Test fun revealedItComesAndTuckedAwayItGoes() {
        hide(true)
        lookNow(some)
        reveal(true); BarGallery.refresh()
        await(all)
        reveal(false)
        assertEquals("at once, before any scan", some, names())
    }

    /** Revealed while a scan is on its way: it looks again when that one has ended. */
    @Test fun aChangeDuringAScanIsLookedAtAfterIt() {
        hide(true)
        lookNow(some)
        val inside = CountDownLatch(1); val go = CountDownLatch(1); val matched = CountDownLatch(1)
        var first = true
        // Held at its start, and once more where the folders are read, so the change comes in the middle.
        Gallery.storage = { if (first) { first = false; inside.countDown(); go.await(2, TimeUnit.SECONDS); File(root, "nothing") } else { matched.countDown(); root } }
        BarGallery.refresh(0)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(inside.await(2, TimeUnit.SECONDS))
        reveal(true); BarGallery.refresh()
        go.countDown()
        await(all)
        assertTrue(matched.await(1, TimeUnit.SECONDS))
    }

    /** At a cold start the pictures are looked for before the games are known: none can be told apart, so none is shown. */
    @Test fun nothingUnmatchedBeforeTheLibrary() {
        hide(true)
        Libraries.all = null
        BarGallery.refresh(0)
        repeat(40) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10); assertEquals(emptyList<String>(), names()) }
        Libraries.all = library
        assertEquals("not by the scan from before either", emptyList<String>(), names())
        BarGallery.refresh()
        await(some)
    }
}
