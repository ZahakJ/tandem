package io.github.zahakj.tandem.remote

import android.content.Context
import android.content.ContextWrapper
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.PlatformLibrary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What a start with a PC connected may cost: nothing is read, asked for or put on a thread until the home is up. */
class StartTest {
    private val dir: File = File.createTempFile("start", "").let { it.delete(); it.mkdirs(); it }
    private val ctx = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getNoBackupFilesDir(): File = dir
    }
    private fun field(name: String) = PcGames::class.java.getDeclaredField(name).apply { isAccessible = true }
    private fun reset() {
        for ((n, v) in listOf("app" to null, "awake" to false, "indexLoaded" to false, "index" to null, "gamesFor" to null, "queue" to null, "stale" to false)) field(n).set(PcGames, v)
        // Another test may have set it up already.
        for (n in listOf("dir", "kept")) PcStore::class.java.getDeclaredField(n).apply { isAccessible = true }.set(PcStore, null)
    }

    @After fun over() { PcStore.initIn(dir.apply { deleteRecursively(); mkdirs() }); reset(); dir.deleteRecursively() }

    @Test fun aStartReadsNothingOfThePc() {
        reset()
        val address = "192.168.1.20:8080"
        File(dir, PcStore.FILE).writeText("""{"kind":"folder","address":"$address"}""")
        val files = (1..200).map { RemoteFile("gb/Game $it.gb", 1000L + it, 1L, null, null) }
        RemoteIndex(RemoteListing(files, mapOf("" to 1L, "gb" to 1L), emptyMap(), emptyMap(), 0, emptyMap())).save(File(dir, "pc-list.bin"), PcConfig("folder", address).id, 1L)
        File(dir, "pc-downloads.json").writeText("[]")
        val gb = FakePc.platforms.first { it.id == "gb" }
        val libs = listOf(PlatformLibrary(gb, listOf(Game(gb, File("/sdcard/ROMs/gb/Mine.gb"), "Mine", null)), ArtIndex(gb.artIds, true, emptyList(), File("/sdcard/ROMs"))))
        val loads = RemoteIndex.loads
        val threads = Thread.getAllStackTraces().keys.filter { it.name.startsWith("tandem-pc") || it.name == "tandem-get" }.toSet()

        // As MainActivity.onCreate, the first scans and onResume do it.
        PcGames.init(ctx)
        assertTrue("the Shop is there from the first frame", PcGames.on)
        assertSame(libs, PcGames.blend(libs, FakePc.platforms, true, emptyList()))
        PcGames.resumed()
        assertSame("nor the full scan before the home was up", libs, PcGames.blend(libs, FakePc.platforms, false, emptyList()))
        assertEquals("the list was read during the start", loads, RemoteIndex.loads)
        assertFalse("its downloads were", field("queue").get(PcGames) != null)
        assertEquals("the connection was", null, PcStore::class.java.getDeclaredField("kept").apply { isAccessible = true }.get(PcStore))
        assertEquals("a thread was started", threads, Thread.getAllStackTraces().keys.filter { it.name.startsWith("tandem-pc") || it.name == "tandem-get" }.toSet())

        PcGames.wake()
        for (i in 1..200) { if (field("indexLoaded").get(PcGames) == true && field("index").get(PcGames) != null) break; Thread.sleep(20) }
        assertEquals(loads + 1, RemoteIndex.loads)
        assertEquals("and then it is there", 200, (field("index").get(PcGames) as RemoteIndex).listing.files.size)
    }
}
