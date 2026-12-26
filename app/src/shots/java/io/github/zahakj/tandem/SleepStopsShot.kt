package io.github.zahakj.tandem

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.zahakj.tandem.ui.WhileShown
import io.github.zahakj.tandem.ui.everyWhileShown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** What a screen has going ends the moment its window stops, and is there again when it is back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-xhdpi")
class SleepStopsShot {
    /** Compose's waits run on the real clock. */
    private fun real(ms: Long) = repeat((ms / 10).toInt()) { Thread.sleep(10); ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS) }
    private fun ticks(ms: Long) = repeat((ms / 50).toInt()) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }

    @Test fun restsOnlyInARealSleep() {
        val said = ArrayList<String>()
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val rest = SleepRest(android.os.Handler(android.os.Looper.getMainLooper()), rest = { said += "rest" }, back = { said += "back" })
        rest.listen(app); rest.listen(app)
        fun screen(on: Boolean) { app.sendBroadcast(android.content.Intent(if (on) android.content.Intent.ACTION_SCREEN_ON else android.content.Intent.ACTION_SCREEN_OFF)); ticks(50) }
        screen(false); ticks(5_000); screen(true); ticks(20_000)
        assertEquals("a quick look away", emptyList<String>(), said)
        screen(false); ticks(20_000)
        assertEquals(listOf("rest"), said)
        assertTrue(rest.resting)
        screen(true); ticks(20_000)
        assertEquals(listOf("rest", "back"), said)
    }

    /** A video holds the moment the window stops, lets its decoder go after a while, and plays on when it is back. */
    @Test fun aPlayerHoldsAsleep() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).create()
        // Without a file it is ready at once, and at its end.
        val p = androidx.media3.exoplayer.ExoPlayer.Builder(c.get()).build().apply { prepare() }
        var anew = 0
        c.get().setContent { io.github.zahakj.tandem.ui.PlaysWhileShown(p, { anew++ }) { true } }
        c.start().resume().visible()
        ticks(500)
        assertTrue("it plays", p.playWhenReady)
        assertEquals("as it was", 0, anew)
        c.pause().stop()
        assertEquals("held at once", false, p.playWhenReady)
        ticks(10_000)
        assertEquals("its decoder let go", androidx.media3.common.Player.STATE_IDLE, p.playbackState)
        c.start().resume()
        ticks(100)
        assertTrue("it plays on", p.playWhenReady)
        assertEquals("its picture comes anew", 1, anew)
        assertTrue("made ready", p.playbackState != androidx.media3.common.Player.STATE_IDLE)
        // A quick look away keeps the decoder.
        c.pause().stop(); ticks(2_000); c.start().resume(); ticks(20_000)
        assertEquals(1, anew)
        assertTrue(p.playWhenReady)
        p.release()
    }

    @Test fun endsWithTheWindow() {
        var told = 0
        var looks = 0
        val c = Robolectric.buildActivity(ComponentActivity::class.java).create()
        c.get().setContent {
            WhileShown { told++; { told-- } }
            val owner = LocalLifecycleOwner.current
            LaunchedEffect(owner) { owner.everyWhileShown({ 100L }) { looks++ } }
        }
        c.start().resume().visible()
        real(1_000)
        assertEquals("told, in front", 1, told)
        assertTrue("it looks: $looks", looks >= 2)
        c.pause().stop()
        assertEquals("told at once", 0, told)
        real(100)
        val then = looks
        real(1_000)
        assertEquals("no timer asleep", then, looks)
        assertEquals("told, asleep", 0, told)
        c.start().resume()
        assertEquals("told, back", 1, told)
        real(50)
        assertTrue("it looks at once", looks > then)
    }
}
