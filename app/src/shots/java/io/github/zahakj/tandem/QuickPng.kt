package io.github.zahakj.tandem

import android.graphics.Bitmap
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.GraphicsShadowPicker
import org.robolectric.shadows.ShadowLegacyBitmap
import org.robolectric.shadows.ShadowNativeBitmap
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.stream.IntStream
import java.util.zip.Adler32
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * Bitmap.compress to PNG in a fraction of the time: the same pixels, packed in strips side by side and a little less
 * tightly. In place for every test that draws for real (robolectric.properties); other formats go the usual way.
 */
@Implements(value = Bitmap::class, shadowPicker = QuickPng.Picker::class, minSdk = 26, isInAndroidSdk = false, callNativeMethodsByDefault = true)
class QuickPng : ShadowNativeBitmap() {
    class Picker : GraphicsShadowPicker<Any>(ShadowLegacyBitmap::class.java, QuickPng::class.java)

    @RealObject private lateinit var real: Bitmap

    @Implementation
    fun compress(format: Bitmap.CompressFormat, quality: Int, stream: OutputStream): Boolean {
        if (format != Bitmap.CompressFormat.PNG || real.isRecycled || real.config != Bitmap.Config.ARGB_8888)
            return Shadow.directlyOn(real, Bitmap::class.java).compress(format, quality, stream)
        val px = IntArray(real.width * real.height)
        real.getPixels(px, 0, real.width, 0, 0, real.width, real.height)
        write(px, real.width, real.height, real.hasAlpha(), stream)
        return true
    }

    companion object {
        private const val STRIP = 64
        private const val LEVEL = 4

        fun write(px: IntArray, w: Int, h: Int, alpha: Boolean, to: OutputStream) {
            val strips = (h + STRIP - 1) / STRIP
            val rows = arrayOfNulls<ByteArray>(strips)
            val packed = arrayOfNulls<ByteArray>(strips)
            IntStream.range(0, strips).parallel().forEach { s ->
                val raw = lines(px, w, s * STRIP, minOf(h, (s + 1) * STRIP), if (alpha) 4 else 3)
                rows[s] = raw
                val d = Deflater(LEVEL, true)
                try {
                    d.setInput(raw)
                    val out = ByteArrayOutputStream(raw.size / 3 + 64); val buf = ByteArray(1 shl 16)
                    if (s == strips - 1) { d.finish(); while (!d.finished()) out.write(buf, 0, d.deflate(buf)) }
                    // Ends on a whole byte with nothing kept back, so the next strip can simply follow.
                    else do { val n = d.deflate(buf, 0, buf.size, Deflater.SYNC_FLUSH); out.write(buf, 0, n) } while (n == buf.size)
                    packed[s] = out.toByteArray()
                } finally { d.end() }
            }
            val sum = Adler32(); rows.forEach { sum.update(it!!) }
            to.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
            chunk(to, "IHDR", ByteBuffer.allocate(13).putInt(w).putInt(h).put(8).put(if (alpha) 6 else 2).put(0).put(0).put(0).array())
            chunk(to, "IDAT", byteArrayOf(0x78, 0x5E), *packed.requireNoNulls(), ByteBuffer.allocate(4).putInt(sum.value.toInt()).array())
            chunk(to, "IEND")
        }

        /** The rows from [from] to [until], each told as what changes from its neighbours, whichever way is smallest. */
        private fun lines(px: IntArray, w: Int, from: Int, until: Int, bpp: Int): ByteArray {
            val n = w * bpp
            val out = ByteArray((until - from) * (n + 1))
            var above = ByteArray(n); var row = ByteArray(n)
            fun read(y: Int, to: ByteArray) {
                var k = 0
                for (i in y * w until y * w + w) {
                    val p = px[i]
                    to[k++] = (p shr 16).toByte(); to[k++] = (p shr 8).toByte(); to[k++] = p.toByte()
                    if (bpp == 4) to[k++] = (p ushr 24).toByte()
                }
            }
            if (from > 0) read(from - 1, above)
            val sub = ByteArray(n); val up = ByteArray(n); val paeth = ByteArray(n)
            for (y in from until until) {
                read(y, row)
                var a = 0; var b = 0; var c = 0
                for (i in 0 until n) {
                    val v = row[i].toInt(); val u = above[i].toInt() and 255
                    val l = if (i >= bpp) row[i - bpp].toInt() and 255 else 0
                    val e = if (i >= bpp) above[i - bpp].toInt() and 255 else 0
                    val pl = Math.abs(u - e); val pu = Math.abs(l - e); val pe = Math.abs(l + u - 2 * e)
                    sub[i] = (v - l).toByte(); up[i] = (v - u).toByte()
                    paeth[i] = (v - if (pl <= pu && pl <= pe) l else if (pu <= pe) u else e).toByte()
                    a += Math.abs(sub[i].toInt()); b += Math.abs(up[i].toInt()); c += Math.abs(paeth[i].toInt())
                }
                val at = (y - from) * (n + 1)
                val (kind, best) = if (b <= a && b <= c) 2 to up else if (a <= c) 1 to sub else 4 to paeth
                out[at] = kind.toByte()
                best.copyInto(out, at + 1)
                above = row.also { row = above }
            }
            return out
        }

        private fun chunk(to: OutputStream, name: String, vararg parts: ByteArray) {
            val crc = CRC32(); val tag = name.toByteArray()
            fun int(v: Int) = ByteBuffer.allocate(4).putInt(v).array()
            to.write(int(parts.sumOf { it.size })); to.write(tag); crc.update(tag)
            parts.forEach { to.write(it); crc.update(it) }
            to.write(int(crc.value.toInt()))
        }
    }
}
