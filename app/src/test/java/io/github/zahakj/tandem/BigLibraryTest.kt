package io.github.zahakj.tandem

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.AppPrefs
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.ScanCache
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.WeekStore
import io.github.zahakj.tandem.ui.ArtPick
import io.github.zahakj.tandem.ui.CoverArts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** What a library of 16,000 games holds in memory, at rest and after pictures come in one by one (a scrape, the art page). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class BigLibraryTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val main = shadowOf(android.os.Looper.getMainLooper())
    private val out = StringBuilder()

    @Before fun start() {
        Lang.init(ctx); Lang.choose("en")
        Store.init(ctx); HomeStore.init(ctx); IconGridStore.init(ctx); OwnStore.init(ctx); AppPrefs.init(ctx); WeekStore.init(ctx); PlayNextStore.init(ctx)
        Media.init(ctx); ScanCache.init(ctx)
    }

    @After fun clean() {
        Libraries.games.forEach { Store.remove(it.key) }
        Libraries.all = null
        Library.romsDir.deleteRecursively()
    }

    private fun used(): Double { repeat(3) { System.gc(); Thread.sleep(80) }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } / 1048576.0 }
    private fun note(s: String) { println(s); out.appendLine(s); System.getProperty("tandem.shots")?.let { File(it, "big-library").apply { mkdirs() }.resolve("held.txt").writeText(out.toString()) } }

    private fun settle() {
        val queue = CoverArts::class.java.getDeclaredField("queue").apply { isAccessible = true }.get(CoverArts) as io.github.zahakj.tandem.ui.ReadQueue<*, *>
        var quiet = 0
        while (quiet < 10) { Thread.sleep(20); main.idle(); Snapshot.sendApplyNotifications(); quiet = if (queue.busy || queue.size > 0) 0 else quiet + 1 }
    }

    /** The library read again and shown, as FolderWatch has it done when a picture was saved. */
    private fun shown(keep: Boolean) {
        Libraries.all = Library.scan(Platforms.load(ctx), keep = keep)
        Collections.warm()
        Libraries.games.take(12).forEach { CoverArts.of(ctx, it) }
        settle()
    }

    private val order = arrayOf("data.Store.", "data.ScanCache.", "Libraries.", "ui.CoverArts.")

    @Test fun holds() {
        val platforms = Platforms.all(ctx)
        val pictures = mapOf("jpg" to Bitmap.CompressFormat.JPEG, "png" to Bitmap.CompressFormat.PNG).mapValues { (x, how) ->
            File(Library.romsDir.apply { mkdirs() }, "made.$x").also { f -> f.outputStream().use { Bitmap.createBitmap(if (x == "jpg") 480 else 150, if (x == "jpg") 200 else 210, Bitmap.Config.ARGB_8888).compress(how, 80, it) } }
        }
        val n = BigLibrary.write(platforms, picture = pictures)
        note("${n.values.sum()} games, ${n.size} systems; before: ${"%.1f".format(used())} MB")
        shown(keep = false)
        BigLibrary.details(Libraries.games.let { Libraries.all!! })
        Store.flush()
        Store.reload()
        note("the details' file: ${File(ctx.filesDir, "library.json").length() shr 20} MB")
        // Compose keeps a value's one before until it is set again: a start has none, here it is the details as they were made.
        Libraries.all!!.last().games.first().key.let { k -> repeat(2) { n -> Store.update(k) { it.copy(playCount = n) } } }
        Libraries.all = null
        shown(keep = false)
        note("AT REST, used ${"%.1f".format(used())} MB\n" + HeapMap.said(*order))
        kotlinx.coroutines.runBlocking { ArtPick.warmAll(1920, 1080)?.join(); ArtPick.warmAll(1240, 1080, strict = true)?.join() }
        note("AT REST, a picture for both screens found for every game: used ${"%.1f".format(used())} MB\n" + HeapMap.said(*order))
        // As after a start: the folders' lists come from the disk, and the scan after it finds nothing changed.
        @Suppress("UNCHECKED_CAST")
        val lists = ScanCache::class.java.getDeclaredField("listings").apply { isAccessible = true }.get(ScanCache) as MutableMap<String, ScanCache.Listing>
        for (k in lists.keys.toList()) lists.computeIfPresent(k) { _, l -> l.copy() }
        Libraries.all = Library.scan(platforms, quick = true)
        val started = Libraries.all!!
        assertTrue("nothing changed: every system stays", Library.scan(Platforms.load(ctx), keep = true).let { l -> l.size == started.size && l.indices.all { l[it] === started[it] } })
        shown(keep = true)
        val rest = HeapMap.held(*order).sumOf { it.second } shr 20
        val g = Libraries.games.first { it.platform.id == n.keys.last().id }
        val png = java.io.ByteArrayOutputStream().also { Bitmap.createBitmap(30, 42, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        repeat(6) { i ->
            val from = System.nanoTime()
            File(Library.romsDir, "downloaded_media/${g.platform.artIds.first()}/covers/${g.stem}__tandem$i.png").writeBytes(png)
            Store.update(g.key) { it.copy(rating = i / 10f) }
            val before = Libraries.all!!
            shown(keep = true)
            assertEquals("only the system with the new picture is another", listOf(g.platform.id), Libraries.all!!.filterIndexed { j, l -> l !== before[j] }.map { it.platform.id })
            note("picture ${i + 1}: used ${"%.1f".format(used())} MB, ${(System.nanoTime() - from) / 1_000_000} ms")
        }
        note("AFTER SIX PICTURES\n" + HeapMap.said(*order))
        val end = HeapMap.held(*order).sumOf { it.second } shr 20
        // Android gives an app 256 MB for all of it, the pictures being drawn and the screens too. It was 259 here once; on a
        // handheld the same library holds less than on a computer, whose paths are longer.
        assertTrue("$rest MB held at rest", rest < REST_MB)
        assertTrue("$end MB held after six pictures, $rest before", end <= rest + 3)
    }

    /** A cover just saved is read before the thousands of others that wait, and once it shows the old one never comes back. */
    @Test fun aNewCoverWaitsForNobody() {
        BigLibrary.write(Platforms.all(ctx), games = 3_000)
        Libraries.all = Library.scan(Platforms.load(ctx))
        BigLibrary.details(Libraries.all!!)
        val g = Libraries.games.last()
        val covers = File(Library.romsDir, "downloaded_media/${g.platform.artIds.first()}/covers")
        val picture = java.io.ByteArrayOutputStream().also { Bitmap.createBitmap(150, 210, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 80, it) }.toByteArray()
        val old = File(covers, "${g.stem}.png").apply { writeBytes(picture) }
        CoverArts.of(ctx, Libraries.games.first())
        val queue = CoverArts::class.java.getDeclaredField("queue").apply { isAccessible = true }.get(CoverArts) as io.github.zahakj.tandem.ui.ReadQueue<*, *>
        fun cover() = CoverArts.of(ctx, g)?.firstOrNull()?.file
        fun turn() { Thread.sleep(2); main.idle(); Snapshot.sendApplyNotifications() }
        while (cover() != old) turn()
        assertTrue("shown while the others still wait: ${queue.size}", queue.size > 1_000)
        val new = File(covers, "${g.stem}__tandem.png").apply { writeBytes(picture) }
        FileChecks.forget(new.path); CoverArts.forget(g.key, new.path)
        Store.update(g.key) { it.copy(box = new.path) }
        val left = queue.size
        val seen = ArrayList<File?>()
        while (seen.lastOrNull() != new) { seen += cover(); turn() }
        assertTrue("${left - queue.size} others were read first", left - queue.size <= 200)
        Libraries.all = Library.scan(Platforms.load(ctx), keep = true)
        while (queue.busy || queue.size > 0) { seen += cover(); turn() }
        assertEquals("the old one, then the new one, and that is all", listOf(old, new), seen.fold(emptyList<File?>()) { l, f -> if (l.lastOrNull() == f) l else l + f })
    }

    private companion object { const val REST_MB = 125L }
}
