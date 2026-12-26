package io.github.zahakj.tandem.inside

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64

/** InsideGame reads each system's pictures and names out of files made here ([MadeUp]), and shrugs at broken ones. */
class InsideGameTest {
    @get:Rule val dir = TemporaryFolder()

    /** Colours every format here keeps exactly: each quarter its own, a corner marked so a flip or a turn shows. */
    private val colours = listOf(0xFF0000, 0x00FF00, 0x0000FF, 0xFFFFFF)
    private fun quarters(w: Int, h: Int): (Int, Int) -> Int = { x, y -> if (x < w / 8 && y < h / 8) 0 else colours[(if (x < w / 2) 0 else 1) + (if (y < h / 2) 0 else 2)] }

    private fun file(name: String, d: ByteArray): File = File(dir.root, name).apply { parentFile!!.mkdirs(); writeBytes(d) }
    private fun read(system: String, name: String, d: ByteArray) = InsideGame.read(system, file(name, d))

    private fun check(pic: Pic?, w: Int, h: Int) {
        val r = (pic as Pic.Pixels).raster
        assertEquals("$w x $h", "${r.width} x ${r.height}", "$w x $h")
        val want = quarters(w, h)
        for (y in 0 until h) for (x in 0 until w) assertEquals("$x,$y", want(x, y), r.argb[y * w + x] and 0xFFFFFF)
    }

    private val icon = MadeUp.png(144, 80, quarters(144, 80))
    private val back = MadeUp.png(480, 272, quarters(480, 272))
    private val front = MadeUp.png(310, 180, quarters(310, 180))

    private fun ds(version: Int = 1): ByteArray {
        val q = quarters(32, 32)
        return MadeUp.nds(listOf("つきの たび\nひつじ", "Moon Trip\nThe Long Way\nSheep Works", "Voyage\nSheep Works"), listOf(0, 0) + colours, version) { x, y -> q(x, y).let { c -> if (c == 0) 1 else 2 + colours.indexOf(c) } }
    }

    @Test fun nintendoDs() {
        val f = read("nds", "a.nds", ds())!!
        check(f.icon, 32, 32)
        assertEquals("Moon Trip The Long Way", f.title)
        assertEquals("つきの たび", f.titles["ja"])
        check(read("nds", "b.zip", MadeUp.zip(mapOf("readme.txt" to ByteArray(9), "b.nds" to ds(3))))!!.icon, 32, 32)
        assertNull("two games in one", InsideGame.read("nds", file("c.zip", MadeUp.zip(mapOf("a.nds" to ds(), "b.nds" to ds())))))
        assertNull("no such version", read("nds", "d.nds", ds(9)))
    }

    @Test fun nintendo3ds() {
        val s = MadeUp.smdh(mapOf(0 to "ほしのえき", 1 to "Star Station:\nLast Train")) { x, y -> quarters(48, 48)(x, y) }
        for ((name, d) in mapOf("a.3ds" to MadeUp.ncsd(MadeUp.ncch(s)), "a.cxi" to MadeUp.ncch(s), "a.cia" to MadeUp.cia(MadeUp.ncch(s, scrambled = true), s), "b.cia" to MadeUp.cia(MadeUp.ncch(s), null))) {
            val f = InsideGame.read("n3ds", file(name, d))
            assertNotNull(name, f)
            check(f!!.icon, 48, 48)
            assertEquals("Star Station: Last Train", f.title)
        }
        val homebrew = MadeUp.Out(0x100 + s.size).put(0, "3DSX").le(4, 0x2C, 2).le(0x20, 0x100, 4).le(0x24, s.size.toLong(), 4).put(0x100, s).b
        check(read("n3ds", "a.3dsx", homebrew)!!.icon, 48, 48)
        assertNull("an encrypted one is left alone", read("n3ds", "c.3ds", MadeUp.ncsd(MadeUp.ncch(s, scrambled = true))))
    }

    @Test fun psp() {
        val sfo = MadeUp.sfo(mapOf("CATEGORY" to "UG", "TITLE" to "Tide Run", "TITLE_00" to "うみのみち", "TITLE_17" to "Corrida da Maré"))
        val pbp = read("psp", "a.pbp", MadeUp.pbp(listOf(sfo, icon, null, front, back)))!!
        assertArrayEquals(icon, (pbp.icon as Pic.Packed).data)
        assertArrayEquals(back, (pbp.wide as Pic.Packed).data)
        assertEquals("Tide Run", pbp.title)
        assertEquals("うみのみち", pbp.titles["ja"])
        assertEquals("Corrida da Maré", pbp.titles["pt-BR"])
        assertArrayEquals("no PIC1: PIC0", front, (read("psx", "b.pbp", MadeUp.pbp(listOf(sfo, icon, null, front)))!!.wide as Pic.Packed).data)
        val iso = read("psp", "a.iso", MadeUp.iso(mapOf("UMD_DATA.BIN" to ByteArray(48), "PSP_GAME/PARAM.SFO" to sfo, "PSP_GAME/ICON0.PNG" to icon, "PSP_GAME/PIC1.PNG" to back)))!!
        assertArrayEquals(icon, (iso.icon as Pic.Packed).data)
        assertArrayEquals(back, (iso.wide as Pic.Packed).data)
        assertNull("what isn't a picture isn't shown", read("psp", "c.pbp", MadeUp.pbp(listOf(sfo, ByteArray(500) { 7 }, null, null, null)))!!.icon)
    }

    @Test fun ps3() {
        val sfo = MadeUp.sfo(mapOf("TITLE" to "Iron Kite", "TITLE_ID" to "TEST00001"))
        val big = MadeUp.png(320, 176, quarters(320, 176))
        file("Iron Kite.ps3/PS3_GAME/PARAM.SFO", sfo); file("Iron Kite.ps3/PS3_GAME/ICON0.PNG", big); file("Iron Kite.ps3/PS3_GAME/PIC1.PNG", back)
        val f = InsideGame.read("ps3", File(dir.root, "Iron Kite.ps3"))!!
        assertArrayEquals(big, (f.icon as Pic.Packed).data)
        assertNotNull(f.wide)
        assertEquals("Iron Kite", f.title)
        assertArrayEquals(big, (read("ps3", "a.iso", MadeUp.iso(mapOf("PS3_GAME/PARAM.SFO" to sfo, "PS3_GAME/ICON0.PNG" to big)))!!.icon as Pic.Packed).data)
    }

    @Test fun gameCube() {
        val disc = MadeUp.gameCube(MadeUp.banner(listOf("Lantern Bay"), quarters(96, 32)))
        for ((name, d) in mapOf("a.iso" to disc, "a.ciso" to MadeUp.ciso(disc), "a.gcz" to MadeUp.gcz(disc), "a.rvz" to MadeUp.rvz(disc))) {
            val f = InsideGame.read("gc", file(name, d))
            assertNotNull(name, f)
            check(f!!.icon, 96, 32)
            assertEquals("Lantern Bay", f.title)
        }
        val many = read("gc", "b.gcm", MadeUp.gameCube(MadeUp.banner(listOf("Lantern Bay", "Laternenbucht", "Baie des lanternes", "Bahia", "Baia", "Baai"), quarters(96, 32)), 'P'))!!
        assertEquals("Baie des lanternes", many.titles["fr"])
        assertEquals(6, many.titles.size)
    }

    @Test fun dreamcast() {
        val head = MadeUp.Out(256).put(0, "SEGA SEGAKATANA ").put(0x80, "NIGHT KITE      ").b
        for (kind in 1..3) {
            val disc = MadeUp.iso(mapOf("1ST_READ.BIN" to ByteArray(10), "0GDTEX.PVR" to MadeUp.pvr(256, kind, quarters(256, 256))), DreamcastTracks.START, head)
            file("track03.bin", disc)
            val f = read("dreamcast", "a.gdi", "3\n1 0 4 2352 track01.bin 0\n2 600 0 2352 track02.raw 0\n3 45000 4 2048 track03.bin 0\n".toByteArray())!!
            check(f.icon, 256, 256)
            assertEquals("NIGHT KITE", f.title)
        }
        val cue = "REM SINGLE-DENSITY AREA\nFILE \"track01.bin\" BINARY\n  TRACK 01 MODE1/2352\n    INDEX 01 00:00:00\nREM HIGH-DENSITY AREA\nFILE \"track03.bin\" BINARY\n  TRACK 03 MODE1/2048\n    INDEX 01 00:00:00\n"
        check(read("dreamcast", "a.cue", cue.toByteArray())!!.icon, 256, 256)
        assertNull("nothing outside the game's folder", read("dreamcast", "b.gdi", "1\n3 45000 4 2048 ../track03.bin 0\n".toByteArray()))
    }

    @Test fun wiiU() {
        file("Paper Fox/meta/iconTex.tga", MadeUp.tga(128, 128, 4, quarters(128, 128)))
        file("Paper Fox/meta/bootTvTex.tga", MadeUp.tga(1280, 720, 3, quarters(1280, 720)))
        file("Paper Fox/meta/meta.xml", "<menu><longname_en type=\"string\">Paper Fox &amp; Friends</longname_en><longname_ja type=\"string\">かみのきつね</longname_ja></menu>".toByteArray())
        val f = read("wiiu", "Paper Fox/code/fox.rpx", ByteArray(64))!!
        check(f.icon, 128, 128)
        check(f.wide, 1280, 720)
        assertEquals("Paper Fox & Friends", f.title)
        assertNull("on its own there is nothing beside it", read("wiiu", "loose.rpx", ByteArray(64)))
    }

    @Test fun others() {
        val picture = MadeUp.png(256, 256, quarters(256, 256))
        val nro = read("switch", "a.nro", MadeUp.nro(picture, mapOf(0 to "Tiny Tools", 2 to "ちいさなどうぐ")))!!
        assertArrayEquals(picture, (nro.icon as Pic.Packed).data)
        assertEquals("ちいさなどうぐ", nro.titles["ja"])
        assertNull("shop and cartridge games are never opened", read("switch", "a.nsp", MadeUp.nro(picture, emptyMap())))
        val manifest = "Manifest-Version: 1.0\r\nMIDlet-Name: Bee Li\r\n ne\r\nMIDlet-1: Bee Line, /i/bee.png, B\r\n".toByteArray()
        val jar = read("j2me", "a.jar", MadeUp.zip(mapOf("META-INF/MANIFEST.MF" to manifest, "i/bee.png" to icon)))!!
        assertArrayEquals(icon, (jar.icon as Pic.Packed).data)
        assertEquals("Bee Line", jar.title)
        val rows = (0 until 128).joinToString("\n") { y -> (0 until 128).joinToString("") { x -> if (x < 64) "8" else if (y < 64) "c" else "g" } }
        val pico = (read("pico8", "a.p8", "pico-8 cartridge\n__lua__\nprint()\n__label__\n$rows\n\n__gfx__\n".toByteArray())!!.icon as Pic.Pixels).raster
        assertEquals(0xFF004D, pico.argb[0] and 0xFFFFFF)
        assertEquals(0x291814, pico.argb[127 * 128 + 127] and 0xFFFFFF)
        assertNotNull(read("pico8", "a.p8.png", picture)!!.icon)
    }

    @Test fun nothingInThere() {
        for (system in InsideGame.SYSTEMS) for (ext in listOf("nds", "3ds", "cia", "iso", "cso", "pbp", "rvz", "gcz", "ciso", "gdi", "cue", "rpx", "nro", "jar", "p8", "zip")) {
            for ((i, d) in listOf(ByteArray(0), ByteArray(3) { 1 }, ByteArray(70_000)).withIndex()) assertNull("$system $ext", InsideGame.read(system, file("e$i.$ext", d)))
        }
        assertNull(InsideGame.read("nds", File(dir.root, "gone.nds")))
        assertNull("another system's file", read("snes", "a.nds", ds()))
    }

    /** Files cut short or with bytes changed end in nothing, or in a picture of a sensible size: never in a crash. */
    @Test fun brokenFiles() {
        val s = MadeUp.smdh(mapOf(1 to "Star")) { x, y -> x * y }
        val sfo = MadeUp.sfo(mapOf("TITLE" to "Tide Run"))
        val disc = MadeUp.gameCube(MadeUp.banner(listOf("Lantern Bay"), quarters(96, 32)))
        val cases = listOf(
            Triple("nds", "x.nds", ds()), Triple("nds", "x.zip", MadeUp.zip(mapOf("x.nds" to ds()))), Triple("n3ds", "x.3ds", MadeUp.ncsd(MadeUp.ncch(s))), Triple("n3ds", "x.cia", MadeUp.cia(MadeUp.ncch(s), s)),
            Triple("psp", "x.pbp", MadeUp.pbp(listOf(sfo, icon, null, front, back))), Triple("psp", "x.iso", MadeUp.iso(mapOf("PSP_GAME/PARAM.SFO" to sfo, "PSP_GAME/ICON0.PNG" to icon))),
            Triple("gc", "x.iso", disc), Triple("gc", "x.ciso", MadeUp.ciso(disc)), Triple("gc", "x.gcz", MadeUp.gcz(disc)), Triple("gc", "x.rvz", MadeUp.rvz(disc)),
            Triple("switch", "x.nro", MadeUp.nro(icon, mapOf(0 to "Tiny"))), Triple("j2me", "x.jar", MadeUp.zip(mapOf("META-INF/MANIFEST.MF" to "MIDlet-Icon: a.png\n".toByteArray(), "a.png" to icon))),
        )
        val r = java.util.Random(11)
        for ((system, name, good) in cases) {
            assertNotNull(name, InsideGame.read(system, file(name, good)))
            repeat(60) { n ->
                val b = if (n % 4 == 0) good.copyOf(r.nextInt(good.size)) else good.copyOf()
                // Mostly in the headers, where the sizes are.
                if (b.isNotEmpty()) repeat(1 + r.nextInt(12)) { b[r.nextInt(if (r.nextBoolean()) minOf(b.size, 0x480) else b.size)] = r.nextInt(256).toByte() }
                InsideGame.read(system, file(name, b))?.let { f -> for (p in listOf(f.icon, f.wide)) if (p is Pic.Pixels) assertTrue(p.raster.width <= Raster.MOST) }
            }
        }
    }

    /** Data from the zstd tool itself, small and with every part in it: tables, repeats, a long run. */
    @Test fun zstdData() {
        val want = ZSTD_TEXT.toByteArray()
        assertArrayEquals(want, Zstd.unpack(Base64.getDecoder().decode(ZSTD_DATA), want.size))
        val broken = runCatching { Zstd.unpack(Base64.getDecoder().decode(ZSTD_DATA), want.size - 1) }.exceptionOrNull()
        assertTrue("never more than was allowed", broken is Broken)
        assertArrayEquals(ByteArray(250_000) { (it / 7).toByte() }, Zstd.unpack(MadeUp.zstd(ByteArray(250_000) { (it / 7).toByte() }), 250_000))
    }

    private companion object {
        val ZSTD_TEXT = (0 until 400).joinToString("") { "row ${it * it % 97}: the kite went over hill ${it % 13}\n" } + "z".repeat(3000)
        const val ZSTD_DATA = "KLUv/QRoxRMABm5aF5CpkgMAQ9cXqra707J7V0RE4oCMpwEBYwBNAE0An3bYTrD4MZF6G9FN6fJLx3MsEw4GwzFh4Vw0Sv+LZOojq0ViluAOq2k/9BSC9OziFlNU6oI4Eulj+tNeL84qAQgHBgwQGHCQQMACBAcKDghgcCBAAYECBwIGKDgIEA4YIEgQXXQxcR4yhOhPO6wULH5MpN5GdFO6/NLxHMuEg8FwTFg4F43S/yJTH1ktErMEd6hph55CkJ5dXHSU9NPTu0ZBncs7p72EXSwmzkOGmOhBvbxz2kvYxWLiPGSIif60w3aCxY+J1NuIbkqXXzqeY5lwMBiOCQvnolH6XyRTH1ktErMEd1hNO/QUgvTs4qIdJf309K5RUOfyzmkvYQ1GST89vWsU1Lm8c9pL2EUXE+chQ4j+tMN2gsWPidTbiG5Kl1866hzLhIPBcExYOBeN0v8iUx/ZapGYJbhDTTv0FIL07OKio6Sfnt41CoGXqCFAfv/PAaOSkukSQFAIEIL/LQQJQde9b7YDtEOtoM5dRADd4W5CeZG972tvh28OsQ9b8L9davnGlxIuizqQPjK2gMB44LcfW4XeOe/kPN0HCkcUxIUuussoL3q5hNmJtpGQXqK75CbVUhkO/b5bkQiEciPagFYAG8PfTilC75h3Qg66LwUHzV7oInc3kBfb67bm61PAIRTtJ0JhAi1zLlMIqrC/r7aBAiEwy3A6RQX2Q78fQRX0jnmn6el+7CioEje6yN2GvMjexVhbOd1WYRvbPGt8fZb7fQohCAOHsANfATzDf1cVX6T3wSufS55NS5BFkiWypCzN5XKpkEu5HGmWNHvJhRBAXwWQhiep"
    }
}
