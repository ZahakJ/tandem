package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.SafeJson
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Stores
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.coroutines.Job
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** The read ahead of a start hangs, and the scan goes on without it: from the request to the library shown and what is on disk. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScanGoesOnTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val kept = File(ctx.filesDir, "library.json")
    private val snes = File(Library.romsDir, "snes")
    private val back = CountDownLatch(1)

    /** Nothing scans, nothing is read ahead, as in a process just started. */
    private fun fresh() {
        val runner = ReflectionHelpers.getField<Any>(LibraryScan, "runner")
        ReflectionHelpers.getField<Job?>(runner, "job")?.cancel()
        ReflectionHelpers.setField(runner, "job", null)
        for (f in listOf("again", "againAnnounce")) ReflectionHelpers.setField(runner, f, false)
        ReflectionHelpers.setField(runner, "limit", ReflectionHelpers.getField<Long>(runner, "stuckMs"))
        for (f in listOf("early", "awaited", "adopted")) ReflectionHelpers.setField(LibraryScan, f, null)
        Libraries.all = null
    }

    private fun game(name: String) = File(snes, "$name.sfc").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(2048)) }

    private fun onDisk(): Map<String, GameMeta> { Store.flush(); return SafeJson.read(kept, Store.json) { emptyMap() } }

    private fun shown() = Libraries.all.orEmpty().flatMap { it.games }.mapTo(sortedSetOf()) { it.key }

    /** Runs the main thread until [there], for a minute at most. */
    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 60_000_000_000
        while (!there()) {
            assertTrue(what, System.nanoTime() < end)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(5)
        }
    }

    @Before fun aLibraryFromBefore() {
        fresh()
        Stores.ready(ctx); Store.flush()
        snes.deleteRecursively()
        SystemPrefs.update { it.copy(roots = emptyList()) }
        game("Paper Lantern"); game("Quiet Harbour")
        // The last run: both games known, one a favourite and both played.
        for (f in listOf("metaFile", "settingsFile")) ReflectionHelpers.setField(Store, f, null)
        kept.parentFile!!.mkdirs()
        kept.writeText(Store.json.encodeToString(played))
        File(ctx.filesDir, "settings.json").writeText("""{"autoImportDone":true,"welcomeDone":true}""")
        Store.init(ctx)
        Library.scan(Platforms.load(ctx)); Store.flush()
        assertEquals("the made-up library is read", played, onDisk())
    }

    private val played = mapOf(
        "snes/Paper Lantern.sfc" to GameMeta(title = "Paper Lantern", favorite = true, playCount = 12, playSeconds = 7_200, firstSeen = 1_700_000_000_000),
        "snes/Quiet Harbour.sfc" to GameMeta(title = "Quiet Harbour", playCount = 3, playSeconds = 900, firstSeen = 1_700_000_000_001),
    )

    @After fun quiet() {
        back.countDown()
        fresh(); Store.flush()
        snes.deleteRecursively()
        for (n in listOf("library.json", "library.json.before", "settings.json", "scan-cache.json")) File(ctx.filesDir, n).delete()
    }

    @Test fun theScanGoesOnAndTheReadComesBackLate() {
        // What the start reads ahead: stuck, then the library as the last scan left it.
        val platforms = Platforms.load(ctx)
        val old = Library.scan(platforms, quick = true)
        val read = FutureTask { back.await(120, TimeUnit.SECONDS); platforms to Library.scan(platforms, quick = true) }
        ReflectionHelpers.setField(LibraryScan, "early", read)
        val reading = Thread(read).apply { start() }

        val first = LibraryScan.request(ctx, announce = false, onlyIfChanged = false)
        assertNotNull(first)
        until("the first scan waits for it") { ReflectionHelpers.getField<Any?>(LibraryScan, "awaited") === read }
        assertNull("nothing is shown yet", Libraries.all)

        // A new game, and Tandem asked again once the first scan has taken too long.
        val new = "snes/Tin Meadow.sfc"
        game("Tin Meadow")
        snes.setLastModified(System.currentTimeMillis() + 5_000)
        ReflectionHelpers.setField(ReflectionHelpers.getField<Any>(LibraryScan, "runner"), "limit", 0L)
        val second = LibraryScan.request(ctx, announce = false, onlyIfChanged = true)
        assertNotNull("another scan takes its place", second)
        until("the scan ends without the read") { second!!.isCompleted }

        val all = (played.keys + new).toSortedSet()
        assertEquals("the new game is shown", all, shown())
        val after = onDisk()
        assertEquals("the games from before keep all they had", played, after - new)
        assertTrue("the new one has its beginning", (after[new]?.firstSeen ?: 0) > 0)
        // What is played and chosen now is not the read's to undo.
        Store.update("snes/Quiet Harbour.sfc") { it.copy(favorite = true, playSeconds = 960) }
        val now = onDisk()

        // The read comes back at last.
        assertTrue("it was stuck all along", reading.isAlive)
        val library = Libraries.all
        back.countDown()
        reading.join(60_000)
        assertTrue("it has ended", read.isDone)
        assertEquals(old.flatMap { it.games }.size, 2)
        until("the first scan ends too") { first!!.isCompleted }
        repeat(20) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); Thread.sleep(5) }
        assertSame("the library shown stays", library, Libraries.all)
        assertEquals("library.json stays", now, onDisk())
        assertNull(ReflectionHelpers.getField<Any?>(LibraryScan, "early")); assertNull(ReflectionHelpers.getField<Any?>(LibraryScan, "awaited"))

        // And the next scan is one like any other.
        val third = LibraryScan.request(ctx, announce = false, onlyIfChanged = false)
        assertNotNull(third)
        until("the next scan ends") { third!!.isCompleted }
        assertEquals(all, shown())
        assertEquals("library.json stays after it", now, onDisk())
    }
}
