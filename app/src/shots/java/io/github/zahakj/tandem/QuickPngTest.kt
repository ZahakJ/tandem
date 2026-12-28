package io.github.zahakj.tandem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import java.io.ByteArrayOutputStream

/** What [QuickPng] packs comes out as it went in, and every test has it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class QuickPngTest {
    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    private fun check(w: Int, h: Int, alpha: Boolean, color: (Int, Int) -> Int) {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        b.setPixels(IntArray(w * h) { color(it % w, it / w) }, 0, w, 0, 0, w, h)
        b.setHasAlpha(alpha)
        assertTrue(Shadow.extract<Any>(b) is QuickPng)
        val out = ByteArrayOutputStream()
        assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, out))
        val back = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
        assertEquals("$w x $h", w to h, back.width to back.height)
        assertEquals(alpha, back.hasAlpha())
        assertArrayEquals("$w x $h", pixels(b), pixels(back))
    }

    @Test fun samePixels() {
        val dice = java.util.Random(7)
        for ((w, h) in listOf(1 to 1, 3 to 64, 5 to 65, 640 to 480, 1920 to 1080)) {
            check(w, h, false) { x, y -> android.graphics.Color.rgb(x and 255, y and 255, (x * y) and 255) }
            check(w, h, true) { x, _ -> if (x % 7 == 0) 0 else 0xFF336699.toInt() }
            check(w, h, false) { _, _ -> dice.nextInt() or (0xFF shl 24) }
        }
    }
}
