package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.remote.FakePc
import io.github.zahakj.tandem.ui.CoverArts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

/**
 * What a long scrape may hold and make: an Android app has 256 MB for everything, its screens too. Each of these once
 * grew with the library or the download until Tandem closed.
 */
@RunWith(RobolectricTestRunner::class)
class ScrapeMemoryTest {
    private lateinit var dir: File

    @Before fun setUp() { dir = Files.createTempDirectory("heap").toFile() }
    @After fun tearDown() { dir.deleteRecursively(); Libraries.all = null }

    private fun used(): Long { repeat(4) { System.gc(); Thread.sleep(50) }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } }
    private fun mb(b: Long) = b shr 20

    private val words = listOf("Moon", "Harbour", "Lantern", "Kite", "Glass", "Echo", "Paper", "Signal", "Velvet", "Marble", "Drift", "Orchard", "Comet", "Willow")
    /** A list as long as the big systems have, of names as long as theirs. */
    private fun names(n: Int) = List(n) { "${words[it % 14]} ${words[it / 14 % 14]} $it - The ${words[it * 5 % 14]} of ${words[it * 3 % 14]} (USA, Europe) (En,Fr,De)" }

    private val systems = listOf(
        "Nintendo - Nintendo DS", "Nintendo - Game Boy Advance", "Nintendo - Nintendo 3DS", "Nintendo - Game Boy", "Nintendo - Game Boy Color",
        "Nintendo - Nintendo Entertainment System", "Nintendo - Super Nintendo Entertainment System", "Nintendo - Nintendo 64", "Nintendo - GameCube", "Nintendo - Wii",
        "Sony - PlayStation", "Sony - PlayStation 2", "Sony - PlayStation Portable", "Sega - Saturn", "Sega - Dreamcast", "Sega - Game Gear",
    )

    @Test fun theListsOfAWholeLibraryStaySmall() {
        val lists = File(dir, "libretro-2").apply { mkdirs() }
        val text = LibretroListing(LibretroHost.GitHub, names(8_000)).serialize()
        for (s in systems) for (f in listOf("Named_Boxarts", "Named_Titles", "Named_Snaps")) File(lists, "${s}_$f.txt").writeText(text)
        val l = Libretro(dir)
        val before = used()
        for (s in systems) for (k in listOf(MediaKind.Box, MediaKind.Title, MediaKind.Gameplay)) assertTrue(l.listed(s, k, names(3).last()))
        val held = used() - before
        assertTrue("the lists of ${systems.size} systems hold ${mb(held)} MB", held < 30L shl 20)
        // One let go of answers as before, and is still fetched from the host that listed it.
        val g = Game(Platform("nds", "nds", "nds", listOf("nds"), setOf("nds"), emptySet(), listOf("nds"), emptyList()), File("/ROMs/nds/${names(9).last()}.nds"), "x", null)
        assertTrue(l.find(g, MediaKind.Box, Region.US)!!.startsWith("https://raw.githubusercontent.com/"))
    }

    /** What the calling thread makes while [block] runs, whether or not it is let go of again. */
    private fun made(block: () -> Unit): Long {
        // Android has no such counter, so its classes are asked for by name.
        val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val count = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        fun now() = count.invoke(bean, Thread.currentThread().id) as Long
        val from = now(); block(); return now() - from
    }

    @Test fun aLongClipIsNeverHeld() {
        val clip = ByteArray(20 shl 20)
        FakePc { FakePc.Say(200, clip) }.use { pc ->
            val f = File(dir, "clip.mp4")
            val made = made { assertEquals(clip.size.toLong(), Net.toFile("http://127.0.0.1:${pc.port}/clip.mp4", f, 24 shl 20)) }
            assertTrue("${mb(made)} MB for a 20 MB clip", made < 4L shl 20)
        }
    }

    @Test fun aHugeAnswerIsReadPieceByPiece() {
        val file = File(dir, "tree.json")
        file.bufferedWriter().use { w ->
            w.write("""{"tree":[""")
            for (n in names(40_000)) w.write("""{"path":"Named_Boxarts/$n.png","mode":"100644","type":"blob","sha":"${"0123456789".repeat(4)}","size":1234,"url":"https://example.com/${"0123456789".repeat(4)}"},""")
            w.write("{}]}")
        }
        var found = 0
        val made = made { file.bufferedReader().use { found = LibretroListing.fromGitHubTree(it, listOf("Named_Boxarts", "Named_Snaps")).getValue("Named_Boxarts").size } }
        assertEquals(40_000, found)
        // Its bytes and its text at once would be twice the file, before a single name.
        assertTrue("${mb(made)} MB made for ${mb(file.length())} MB", made < file.length() * 4)
        assertEquals(LibretroListing.fromGitHubTree(file.readText(), "Named_Boxarts").size, found)
    }

    /** With no network at all: what is on the device is used, however old, and a folder known to be empty isn't asked for again. */
    @Test fun keptListsServeWhenNobodyAnswers() {
        HomeStore.updateSettings { it.copy(privateMode = true) }
        try {
            val lists = File(dir, "libretro-2").apply { mkdirs() }
            File(lists, "Old_Named_Boxarts.txt").apply { writeText(LibretroListing(LibretroHost.GitHub, listOf("Moon Hop (USA)")).serialize()); setLastModified(System.currentTimeMillis() - 30 * 86_400_000L) }
            File(lists, "Empty_Named_Boxarts.txt").writeText(LibretroListing(LibretroHost.GitHub, emptyList()).serialize())
            val l = Libretro(dir)
            assertTrue(l.listed("Old", MediaKind.Box, "Moon Hop (USA)"))
            assertTrue(!l.listed("Empty", MediaKind.Box, "Moon Hop (USA)"))
            assertTrue(!l.listed("Never read", MediaKind.Box, "Moon Hop (USA)"))
            val unread = Libretro::class.java.getDeclaredField("unread").apply { isAccessible = true }.get(l) as Set<*>
            assertEquals("only the one never read was missed", setOf("Never read/Named_Boxarts"), unread)
        } finally { HomeStore.updateSettings { it.copy(privateMode = false) } }
    }

    @Test fun aSavedPictureReadsNoOtherGamesPicturesAgain() {
        val reads = AtomicInteger()
        val p = Platform("snes", "snes", "snes", listOf("snes"), setOf("sfc"), emptySet(), listOf("snes"), emptyList(), fallbackArt = { reads.incrementAndGet(); null })
        val games = List(300) { Game(p, File("/ROMs/snes/${names(300)[it]}.sfc"), "Game $it", null) }
        Libraries.all = listOf(PlatformLibrary(p, games, ArtIndex(p.artIds, true, emptyList(), dir)))
        val ctx = RuntimeEnvironment.getApplication()
        fun settle() { var quiet = 0; while (quiet < 5) { val n = reads.get(); shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(30); quiet = if (reads.get() == n) quiet + 1 else 0 } }
        games.forEach { CoverArts.of(ctx, it) }
        settle()
        reads.set(0)
        repeat(50) { i ->
            CoverArts.forget(games[i].key, "/ROMs/downloaded_media/snes/icon/$i.jpg")
            shadowOf(android.os.Looper.getMainLooper()).idle()
            games.forEach { CoverArts.of(ctx, it) }
            settle()
        }
        assertTrue("$reads reads for 50 pictures in a library of 300", reads.get() <= 150)
    }

    /** A scrape saves the library's details every few seconds: once for 17,000 games, with their descriptions. */
    @Test fun savingALargeLibraryIsWrittenPieceByPiece() {
        val about = names(40).joinToString(" ").take(900) + " Pokémon 冒険"
        val meta = names(17_000).associate { n -> "snes/$n.sfc" to GameMeta(title = n, description = about, genres = listOf("Action"), developer = "Someone", box = "/storage/emulated/0/ROMs/downloaded_media/snes/icon/$n.jpg") }
        val f = File(dir, "library.json")
        val made = made { Store.write(f, meta) }
        println("library.json: ${mb(f.length())} MB, ${mb(made)} MB made")
        assertEquals(meta, SafeJson.load<Map<String, GameMeta>>(f, kotlinx.serialization.json.Json).value)
        // All it asked for from start to end, let go of on the way (31 MB seen); as one text it was over 200.
        assertTrue("${mb(made)} MB made for ${mb(f.length())} MB", made < 60L shl 20)
    }
}
