package io.github.zahakj.tandem.remote

import android.content.Context
import android.content.ContextWrapper
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.PlatformLibrary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What a big library costs in memory while nobody uses it. A folder on a PC can hold a hundred thousand files of which
 * a few hundred are games (one unpacked game alone is thousands): only the games stay, the whole list goes back to its
 * file and is read again when a look, a download or a cover needs it.
 */
class PcListRestTest {
    private val dir: File = File.createTempFile("rest", "").let { it.delete(); it.mkdirs(); it }
    private val ctx = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getNoBackupFilesDir(): File = dir
    }
    private fun field(name: String) = PcGames::class.java.getDeclaredField(name).apply { isAccessible = true }
    private fun reset() {
        for ((n, v) in listOf("app" to null, "awake" to false, "indexLoaded" to false, "index" to null, "onDisk" to false, "gamesFor" to null, "queue" to null, "stale" to false, "games0" to emptyMap<String, List<Game>>())) field(n).set(PcGames, v)
        for (n in listOf("dir", "kept")) PcStore::class.java.getDeclaredField(n).apply { isAccessible = true }.set(PcStore, null)
    }

    @After fun over() { PcStore.initIn(dir.apply { deleteRecursively(); mkdirs() }); reset(); PcGames.loop = null; dir.deleteRecursively() }

    private fun used(): Long {
        val r = Runtime.getRuntime()
        repeat(4) { System.gc(); Thread.sleep(60) }
        return r.totalMemory() - r.freeMemory()
    }

    /** 3,000 games over four systems, one of them unpacked: 90,000 files of its own. */
    private fun files(): List<RemoteFile> = buildList {
        for (i in 1..750) for (s in listOf("gb", "snes", "psx", "psp")) {
            val end = when (s) { "gb" -> "gb"; "snes" -> "sfc"; "psx" -> "chd"; else -> "iso" }
            add(RemoteFile("$s/Some Made Up Game Number $i.$end", 1_000_000L + i, 1L))
        }
        for (i in 1..90_000) add(RemoteFile("switch/Big Unpacked Game/base/romfs/Actor/Pack/Folder ${i % 300}/SomeThing_With_A_Name_$i.pack.zs", 10L, 1L))
        for (n in listOf("main", "main.npdm", "sdk")) add(RemoteFile("switch/Big Unpacked Game/base/exefs/$n", 10L, 1L))
    }

    @Test fun onlyTheGamesStayInMemory() {
        reset()
        PcGames.loop = object : PcGames.Loop {
            override fun post(r: Runnable) = Unit
            override fun postDelayed(r: Runnable, ms: Long) = Unit
            override fun removeCallbacks(r: Runnable) = Unit
        }
        val address = "192.168.1.20:8080"
        File(dir, PcStore.FILE).writeText("""{"kind":"folder","address":"$address"}""")
        files().let { f -> RemoteIndex(RemoteListing(f, mapOf("" to 1L))).save(File(dir, "pc-list.bin"), PcConfig("folder", address).id, 1L) }
        val platforms = FakePc.platforms
        val libs = platforms.map { p ->
            val own = if (p.id == "gb") listOf(Game(p, File("/sdcard/ROMs/gb/Mine.gb"), "Mine", null)) else emptyList()
            PlatformLibrary(p, own, ArtIndex(p.artIds, true, emptyList(), File("/sdcard/ROMs")))
        }
        val before = used()
        PcGames.init(ctx)
        field("awake").set(PcGames, true)
        val shown = PcGames.blend(libs, platforms, false, emptyList())
        val found = shown.sumOf { it.games.size }
        assertTrue("the games were found: $found", found > 3_000)
        assertNotNull(field("index").get(PcGames))
        val whole = used() - before

        (field("toFile").get(PcGames) as Runnable).run()
        assertNull("the list went back to its file", field("index").get(PcGames))
        val rest = used() - before
        println("PC list of ${files().size} files: whole ${whole / 1024} kB, at rest ${rest / 1024} kB, $found games")
        assertTrue("at rest the PC's games take ${rest / 1024} kB", rest < 6L * 1024 * 1024)

        // A scan needs no list for the games it knows; a look, a download or a cover reads it again, whole.
        val loads = RemoteIndex.loads
        assertEquals(found, PcGames.blend(libs, platforms, false, emptyList()).sumOf { it.games.size })
        assertEquals(loads, RemoteIndex.loads)
        assertEquals(93_003, PcGames.list!!.listing.files.size)
        assertEquals(loads + 1, RemoteIndex.loads)
        assertEquals("the same list: its games are not looked for again", found, PcGames.blend(libs, platforms, false, emptyList()).sumOf { it.games.size })
        assertEquals(loads + 1, RemoteIndex.loads)
        assertTrue(shown.isNotEmpty())
    }
}
