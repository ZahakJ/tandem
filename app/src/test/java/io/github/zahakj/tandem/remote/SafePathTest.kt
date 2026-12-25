package io.github.zahakj.tandem.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Names and archives from a PC never lead outside the game's folder (SafePath.kt, Unzip.kt). */
class SafePathTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun namesThatAreRefused() {
        for (n in listOf("", ".", "..", "a/b", "a\\b", "C:", "a\u0000b", "a\nb", "con", "NUL.txt", "com1.gb", "a.", "a ", " a", "a\u202Egb.exe", "x".repeat(300), "\ud800"))
            assertFalse(n, SafePath.name(n))
        for (n in listOf("Tetris (World).gb", "ポケモン.gba", "Pokémon – Émeraude.gba", "a..b", "console.gb", "🎮.nes")) assertTrue(n, SafePath.name(n))
    }

    @Test fun pathsThatAreRefused() {
        for (p in listOf("/etc/passwd", "../x", "a/../../x", "a//b", "a/", "~/../x/..", (1..20).joinToString("/") { "d" })) assertFalse(p, SafePath.path(p))
        assertTrue(SafePath.path("psx/Game/Game (Track 1).bin"))
    }

    @Test fun sheetsOnlyNameTheirOwnFolder() {
        assertEquals("psx/G/t.bin", SafePath.beside("psx/G/g.cue", "./t.bin"))
        assertEquals("psx/G/sub/t.bin", SafePath.beside("psx/G/g.cue", "sub\\t.bin"))
        assertNull(SafePath.beside("psx/G/g.cue", "..\\..\\x"))
        assertNull(SafePath.beside("psx/G/g.cue", "/etc/passwd"))
        assertNull(SafePath.beside("psx/G/g.cue", "C:\\x.bin"))
    }

    @Test fun linksInTheWayAreRefused() {
        val root = tmp.newFolder("roms"); val out = tmp.newFolder("elsewhere")
        assertEquals(File(root, "gb/a.gb").canonicalPath, SafePath.inside(root, "gb/a.gb").path)
        Files.createSymbolicLink(File(root, "gb").toPath(), out.toPath())
        assertThrows(IOException::class.java) { SafePath.inside(root, "gb/a.gb") }
        assertThrows(IOException::class.java) { SafePath.inside(root, "../x") }
    }

    private fun zip(vararg e: Pair<String, ByteArray>): File = tmp.newFile().also { f -> ZipOutputStream(f.outputStream()).use { z -> for ((n, b) in e) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } } }

    @Test fun zipsUnpackInsideOnly() {
        val into = tmp.newFolder("in")
        assertEquals(listOf("Game/g.cue", "Game/g.bin"), Unzip.unpack(zip("Game/g.cue" to byteArrayOf(1), "Game/g.bin" to ByteArray(3000), "__MACOSX/x" to byteArrayOf(1)), into, 1L shl 30))
        assertEquals(3000L, File(into, "Game/g.bin").length())
        assertFalse(File(into, "__MACOSX").exists())
        for (bad in listOf("../x.gb", "/x.gb", "a/../../x.gb", "..\\x.gb", "C:/x")) {
            val at = tmp.newFolder()
            assertThrows(bad, IOException::class.java) { Unzip.unpack(zip("ok.gb" to byteArrayOf(1), bad to byteArrayOf(1)), at, 1L shl 30) }
            assertTrue("nothing written for $bad", at.list()!!.isEmpty())
        }
    }

    @Test fun zipsThatGrowTooMuchStop() {
        assertThrows(Unzip.NoRoom::class.java) { Unzip.unpack(zip("a.gb" to ByteArray(5000)), tmp.newFolder(), 4000) }
        // The same name in capitals would land on itself on a card.
        assertThrows(IOException::class.java) { Unzip.unpack(zip("a.gb" to byteArrayOf(1), "A.GB" to byteArrayOf(2)), tmp.newFolder(), 1L shl 30) }
        assertThrows(IOException::class.java) { Unzip.unpack(zip("d/" to ByteArray(0)), tmp.newFolder(), 1L shl 30) }
        // 700 MB of nothing in a few hundred kilobytes.
        val bomb = tmp.newFile()
        ZipOutputStream(bomb.outputStream()).use { z -> z.putNextEntry(ZipEntry("a.iso")); val b = ByteArray(1 shl 20); repeat(700) { z.write(b) }; z.closeEntry() }
        assertThrows(Unzip.TooMuch::class.java) { Unzip.unpack(bomb, tmp.newFolder(), 1L shl 40) }
    }
}
