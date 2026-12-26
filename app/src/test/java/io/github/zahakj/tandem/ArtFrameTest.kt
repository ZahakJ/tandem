package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.ArtFrame
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.data.Framing
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.ScreenArt
import io.github.zahakj.tandem.ui.FrameAlign
import io.github.zahakj.tandem.ui.FrameScale
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The part of a picture a screen shows (data/ArtFrame.kt): never past an edge, on both screens, whatever the picture's shape. */
class ArtFrameTest {
    private val screens = listOf(1920f to 1080f, 1240f to 1080f, 1080f to 1920f)
    private val pictures = listOf(1920f to 1080f, 1240f to 1080f, 6000f to 500f, 300f to 4000f, 640f to 300f, 512f to 512f, 1f to 1f)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    private fun each(f: (pw: Float, ph: Float, w: Float, h: Float) -> Unit) { for ((w, h) in screens) for ((pw, ph) in pictures) f(pw, ph, w, h) }

    @Test fun filledItNeverShowsAnEdge() = each { pw, ph, w, h ->
        for (z in listOf(1f, 1.01f, 1.7f, 4f)) for (x in listOf(-9f, 0f, 0.3f, 0.5f, 1f, 9f)) for (y in listOf(-9f, 0f, 0.8f, 1f)) {
            val p = Framing.place(ArtFrame(x, y, z), pw, ph, w, h)
            assertTrue("$pw x $ph on $w x $h at $x, $y, $z: $p", p.covers(w, h))
            assertEquals("its own shape", pw / ph, p.width / p.height, pw / ph * 0.001f)
        }
    }

    @Test fun wholeItStaysOnTheScreen() = each { pw, ph, w, h ->
        val z = Framing.whole(pw, ph, w, h)
        for (x in listOf(-9f, 0.5f, 9f)) for (y in listOf(-9f, 0.5f, 9f)) {
            val p = Framing.place(ArtFrame(x, y, z), pw, ph, w, h)
            assertTrue("$pw x $ph on $w x $h: $p", p.left >= -0.5f && p.top >= -0.5f && p.left + p.width <= w + 0.5f && p.top + p.height <= h + 0.5f)
        }
    }

    @Test fun aFrameIsWhatItCameFrom() = each { pw, ph, w, h ->
        for (z in listOf(Framing.whole(pw, ph, w, h), 1f, 2.5f)) {
            val p = Framing.place(ArtFrame(0.4f, 0.7f, z), pw, ph, w, h)
            val q = Framing.place(Framing.of(p, pw, ph, w, h), pw, ph, w, h)
            assertEquals(p.left, q.left, 0.6f); assertEquals(p.top, q.top, 0.6f); assertEquals(p.width, q.width, p.width * 0.001f + 0.01f)
        }
    }

    /** Opened on the automatic crop, the picture lies exactly where a crop with that alignment puts it. */
    @Test fun automaticIsTheCropItself() = each { pw, ph, w, h ->
        for (b in listOf(-1f, -0.35f, 0f, 1f)) {
            val p = Framing.place(Framing.automatic(b, b, pw, ph, w, h), pw, ph, w, h)
            val k = maxOf(w / pw, h / ph)
            assertEquals((w - pw * k) / 2f * (1f + b), p.left, 0.6f)
            assertEquals((h - ph * k) / 2f * (1f + b), p.top, 0.6f)
        }
    }

    /** What the screens draw with (a scale and an alignment) is what the editor showed. */
    @Test fun theScreensDrawTheSamePlace() = each { pw, ph, w, h ->
        if (pw < 2f) return@each
        for (f in listOf(ArtFrame(0.2f, 0.9f, 1f), ArtFrame(0.5f, 0.1f, 2.2f), ArtFrame(0.5f, 0.5f, Framing.whole(pw, ph, w, h)))) {
            val p = Framing.place(f, pw, ph, w, h)
            val k = FrameScale(f).computeScaleFactor(androidx.compose.ui.geometry.Size(pw, ph), androidx.compose.ui.geometry.Size(w, h))
            assertEquals(p.width, pw * k.scaleX, p.width * 0.001f)
            for (dir in androidx.compose.ui.unit.LayoutDirection.entries) {
                val at = FrameAlign(f).align(androidx.compose.ui.unit.IntSize(p.width.toInt(), p.height.toInt()), androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()), dir)
                assertEquals("never mirrored", p.left, at.x.toFloat(), 2f)
                assertEquals(p.top, at.y.toFloat(), 2f)
            }
        }
    }

    /** The part shown, for measuring how bright it is: inside the picture, and of the screen's shape once filled. */
    @Test fun theWindow() = each { pw, ph, w, h ->
        for (z in listOf(Framing.whole(pw, ph, w, h), 1f, 3f)) {
            val (l, t, r, b) = Framing.window(ArtFrame(0.8f, 0.2f, z), pw, ph, w / h)
            assertTrue(l in 0f..1f && t in 0f..1f && r in 0f..1f && b in 0f..1f && r > l && b > t)
            if (z >= 1f) assertEquals(w / h, (r - l) * pw / ((b - t) * ph), w / h * 0.01f)
        }
    }

    @Test fun theStop() {
        assertEquals(1f, Framing.stop(0.9f, 1.1f), 0f)
        assertEquals(1f, Framing.stop(1.2f, 0.95f), 0f)
        assertEquals("and on past it", 1.05f, Framing.stop(1f, 1.05f), 0f)
        assertEquals(1.3f, Framing.stop(1.2f, 1.3f), 0f)
    }

    @Test fun settledItMovesAtOnce() {
        // Pushed far past the edge, the frame is at the edge: the next step back is seen.
        val s = Framing.settle(ArtFrame(7f, 0.5f, 1f), 3840f, 1080f, 1920f, 1080f, 0.5f)
        assertEquals(0.75f, s.x, 0.001f)
        assertEquals("no smaller than allowed", 0.5f, Framing.settle(ArtFrame(zoom = 0.1f), 3840f, 1080f, 1920f, 1080f, 0.5f).zoom, 0f)
    }

    @Test fun oldDataReadsAndWritesAsBefore() {
        val old = """{"title":"Star Drift","topArt":"/a.png"}"""
        val m = json.decodeFromString<GameMeta>(old)
        assertNull(m.topFrames); assertNull(m.bottomFrames)
        assertEquals("nothing new is written", old, json.encodeToString(m))
        assertTrue(json.decodeFromString<Look>("{}").wallFrames.isEmpty())
        assertFalse("wallFrames" in json.encodeToString(Look()))
    }

    @Test fun kept() {
        val f = ArtFrame(0.25f, 0.6f, 1.8f, 42)
        val m = ScreenArt.framed(GameMeta(topArt = "/a.png"), ArtScreen.Top, "/a.png", f)
        val back = json.decodeFromString<GameMeta>(json.encodeToString(m))
        assertEquals(f, back.topFrames?.get("/a.png"))
        assertNull("another screen has its own", back.bottomFrames)
        assertNull("another picture too", back.topFrames?.get("/b.png"))
        assertEquals("a copy keeps it", f, ScreenArt.reframed(m, "/a.png", "/c.png").topFrames?.get("/c.png"))
        assertNull("Automatic leaves nothing behind", ScreenArt.framed(m, ArtScreen.Top, "/a.png", null).topFrames)
    }

    @Test fun nonsenseIsNoFrame() {
        assertNull(ArtFrame(Float.NaN, 0f, 1f).tidy())
        assertNull(ArtFrame(0f, 0f, 0f).tidy())
        assertEquals(Framing.MAX_ZOOM, ArtFrame(0f, 0f, 99f).tidy()!!.zoom, 0f)
    }

    @Test fun anotherPictureSavedOverItStartsAutomatic() {
        val file = File.createTempFile("frame", ".png").apply { writeBytes(ByteArray(10)); deleteOnExit() }
        assertTrue(ArtFrame(bytes = 10).fits(file))
        file.writeBytes(ByteArray(11))
        assertFalse(ArtFrame(bytes = 10).fits(file))
        assertTrue("a theme's asks nothing", ArtFrame().fits(file))
    }
}
