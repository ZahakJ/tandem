package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of the screen while a GIF plays (MovingPictures.kt): Android's own way to one closed Tandem. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MovingPicturesTest {
    @get:Rule val tmp = TemporaryFolder()

    /** A GIF of two frames, one red and one blue, a tenth of a second each. */
    private fun gif(): File {
        fun u(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
        var bytes = "GIF89a".toByteArray() + u(2, 0, 2, 0, 0x80, 0, 0) + u(0xFF, 0, 0, 0, 0, 0xFF) +
            u(0x21, 0xFF, 0x0B) + "NETSCAPE2.0".toByteArray() + u(3, 1, 0, 0, 0)
        for (data in listOf(u(3, 0x04, 0x08, 0x14, 0), u(3, 0x4C, 0x98, 0x14, 0)))
            bytes += u(0x21, 0xF9, 4, 0, 10, 0, 0, 0) + u(0x2C, 0, 0, 0, 0, 2, 0, 2, 0, 0) + u(2) + data
        return tmp.newFile().apply { writeBytes(bytes + u(0x3B)) }
    }

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /**
     * What is under the GIF and beside it is in the picture as it is on the screen, and the GIF plays on. Robolectric has no
     * hardware buffers, so here [MovingPictures.draw] gives nothing and this is the way round it; draw itself needs a handheld.
     */
    @Test fun aPictureWithAGifPlaying() {
        val d = moving()
        lateinit var layer: GraphicsLayer
        rule.setContent { layer = rememberGraphicsLayer() }
        rule.waitForIdle()
        rule.runOnUiThread {
            // Drawn here, not in a Canvas: nothing in this test draws the page itself.
            layer.record(Density(1f), LayoutDirection.Ltr, IntSize(80, 40)) {
                drawRect(Color.Green, size = Size(size.width / 2, size.height))
                drawIntoCanvas { c -> d.setBounds((size.width * 0.75f).toInt(), 0, size.width.toInt(), size.height.toInt()); d.draw(c.nativeCanvas) }
            }
            MovingPictures.play(d)
            assertTrue(MovingPictures.any)
            for (take in 1..3) {
                val p = runBlocking { layer.picture() }.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                assertEquals(layer.size.width to layer.size.height, p.width to p.height)
                assertEquals("picture $take: what stands beside the GIF", 0xFF00FF00.toInt(), p.getPixel(p.width / 4, p.height / 2))
                assertEquals("picture $take: see-through where nothing is drawn", 0, p.getPixel(p.width * 5 / 8, p.height / 2) ushr 24)
                assertTrue("picture $take: the GIF plays on", d.isRunning)
            }
            MovingPictures.rest(d)
            assertFalse(MovingPictures.any)
        }
    }

    @Test fun onlyWhatPlayedGoesOnAfterAStop() {
        val plays = moving(); val rests = moving()
        MovingPictures.play(plays); MovingPictures.play(rests); MovingPictures.rest(rests)
        assertFalse("none runs meanwhile", MovingPictures.stopped { plays.isRunning || rests.isRunning })
        assertTrue(plays.isRunning)
        assertFalse(rests.isRunning)
        runCatching { MovingPictures.stopped { error("no picture") } }
        assertTrue("it goes on after a picture that failed, too", plays.isRunning)
        MovingPictures.rest(plays)
    }

    /** Held (Start open) and let go again, a GIF is never stopped: a stopped one starts from its first frame. */
    @Test fun aHeldWallpaperGoesOnWhereItWas() {
        val file = gif()
        var paused by androidx.compose.runtime.mutableStateOf(false)
        val asked = ArrayList<android.graphics.drawable.AnimatedImageDrawable>()
        val was = MovingPictures.stillBy
        MovingPictures.stillBy = { asked += it; Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888) }
        try {
            rule.setContent { MovingPicture(file, paused) }
            fun view(): MovingView? {
                fun find(v: android.view.View): MovingView? = v as? MovingView ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
                return find(rule.activity.window.decorView)
            }
            rule.waitUntil(5_000) { view() != null && MovingPictures.any }
            val d = view()!!.drawable as android.graphics.drawable.AnimatedImageDrawable
            paused = true
            rule.waitUntil(5_000) { view()!!.held != null }
            assertEquals(listOf(d), asked)
            assertTrue("not stopped while it is held", d.isRunning)
            paused = false
            rule.waitUntil(5_000) { view()!!.held == null }
            assertTrue(d.isRunning)
        } finally { MovingPictures.stillBy = was }
    }

    private fun moving() = readMoving(gif()).also { assertNotNull("read as frames that play", it) }!!

    /** Every picture of a layer goes through [picture]. Stats' own sheet holds no GIF. */
    @Test fun everyPictureIsTakenThatWay() {
        val src = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
        val straight = src.walk().filter { it.extension == "kt" && "toImageBitmap()" in it.readText() }.map { it.name }.sorted().toList()
        assertEquals(listOf("MovingPictures.kt", "StatsSheet.kt"), straight)
        // And whoever plays one leaves starting and stopping to MovingPictures.
        val players = src.walk().filter { it.extension == "kt" && it.name != "MovingPictures.kt" && "AnimatedImageDrawable" in it.readText() }.toList()
        assertTrue(players.size >= 3)
        for (f in players) assertFalse("${f.name} starts or stops one itself", Regex("""\b(d|anim|moving)\??\.(start|stop)\(\)""").containsMatchIn(f.readText()))
    }
}
