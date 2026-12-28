package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.CRC32

/** GIFs made by ImageMagick, whose own whole pictures (coalesced, as RGBA) these checksums are of. */
class GifFramesTest {
    private fun gif(name: String): ByteArray = javaClass.getResourceAsStream("/gif/$name")!!.readBytes()

    private fun walk(b: ByteArray): Pair<Boolean, List<Pair<Int, String>>> {
        val out = ArrayList<Pair<Int, String>>()
        val ok = GifFrames.walk(b) { px, w, h, ms ->
            val rgba = ByteArray(w * h * 4)
            for ((i, c) in px.withIndex()) if (i < w * h) { rgba[i * 4] = (c shr 16).toByte(); rgba[i * 4 + 1] = (c shr 8).toByte(); rgba[i * 4 + 2] = c.toByte(); rgba[i * 4 + 3] = (c ushr 24).toByte() }
            out += ms to "%08x".format(CRC32().apply { update(rgba) }.value)
            true
        }
        return ok to out
    }

    @Test fun everyPictureIsWholeAsImageMagickSeesIt() {
        // Interlaced; parts drawn over what is there and taken away again.
        assertEquals(listOf(70 to "c4fa7030", 70 to "c40937e5", 130 to "654e9607", 130 to "05a70736"), walk(gif("kite.gif")).second)
        // See-through, cleared between pictures.
        assertEquals(listOf(200 to "5b8a419d", 200 to "68898ec1"), walk(gif("clear.gif")).second)
    }

    /** A GIF of [w] by [h] whose one picture is told dot by dot: a code for each, the table cleared before it grows. */
    private fun plain(w: Int, h: Int, dot: (Int, Int) -> Int): ByteArray {
        val o = java.io.ByteArrayOutputStream()
        fun u16(v: Int) { o.write(v and 0xFF); o.write(v shr 8) }
        o.write("GIF89a".toByteArray()); u16(w); u16(h); o.write(0x80 or 6); o.write(0); o.write(0)
        for (c in 0 until 128) { o.write(c); o.write(c * 2); o.write(255 - c) }
        o.write(0x2C); u16(0); u16(0); u16(w); u16(h); o.write(0); o.write(7)
        // Eight bits a code for as long as the table has fewer than 256: cleared every 100.
        val data = java.io.ByteArrayOutputStream()
        for (n in 0 until w * h) { if (n % 100 == 0) data.write(128); data.write(dot(n % w, n / w)) }
        data.write(129)
        data.toByteArray().toList().chunked(255).forEach { o.write(it.size); o.write(it.toByteArray()) }
        o.write(0); o.write(0x3B)
        return o.toByteArray()
    }

    @Test fun aLargeOneIsReadSmaller() {
        fun dot(x: Int, y: Int) = (x * 7 + y * 13) % 128
        for ((w, h, step) in listOf(Triple(1024, 40, 1), Triple(1025, 41, 2), Triple(2500, 1300, 3), Triple(4096, 4096, 4))) {
            var seen = 0
            assertTrue(GifFrames.walk(plain(w, h, ::dot)) { px, cw, ch, _ ->
                seen++
                assertEquals((w + step - 1) / step, cw); assertEquals((h + step - 1) / step, ch); assertEquals(cw * ch, px.size)
                assertTrue(maxOf(cw, ch) <= GifFrames.MAX_SIDE)
                for (y in 0 until ch) for (x in 0 until cw) dot(x * step, y * step).let { c -> if (px[y * cw + x] != ((0xFF shl 24) or (c shl 16) or (c * 2 shl 8) or (255 - c))) throw AssertionError("$w x $h at $x, $y") }
                true
            })
            assertEquals(1, seen)
        }
    }

    /** Whoever has enough says so, and nothing after it is unpacked. */
    @Test fun itStopsWhenItIsTold() {
        var seen = 0
        assertTrue(GifFrames.walk(gif("kite.gif")) { _, _, _, _ -> ++seen < 2 })
        assertEquals(2, seen)
    }

    @Test fun brokenGifsDoNoHarm() {
        val whole = gif("kite.gif")
        // Cut anywhere, or with any byte wrong: no crash, never more pictures than there are.
        for (n in 0..whole.size step 37) assertTrue(walk(whole.copyOf(n)).second.size <= 4)
        val r = java.util.Random(7)
        repeat(400) { val b = whole.clone(); repeat(3) { b[r.nextInt(b.size)] = r.nextInt(256).toByte() }; if (b[7].toInt() and 0xF0 == 0 && b[9].toInt() and 0xF0 == 0) walk(b) }
        assertFalse(walk(ByteArray(40)).first)
        // Says it is far larger than any screen: not opened.
        assertFalse(walk(whole.clone().also { it[7] = -1; it[9] = -1 }).first)
    }
}
