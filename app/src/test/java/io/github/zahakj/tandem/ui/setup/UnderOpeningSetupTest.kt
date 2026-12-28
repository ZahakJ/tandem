package io.github.zahakj.tandem.ui.setup

import android.app.Application
import androidx.compose.runtime.MonotonicFrameClock
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.ScreenSlot
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The first question stands ready under the opening, but nobody has got to it until A is pressed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class UnderOpeningSetupTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before fun fresh() {
        Store.init(app)
        Store.updateSettings { Settings(welcomeDone = false, reduceMotion = true) }
        Setup.like = Setup.Like(files = false, folder = false)
        Setup.first(app)
    }

    @After fun over() { Opening.off(); if (Setup.open) Setup.later(); Setup.like = null; Store.updateSettings { Settings() } }

    /** Closed on the opening, Tandem has nothing written down and begins with it again. */
    @Test fun closedOnTheOpeningItBeginsAgain() {
        Setup.under(app)
        assertTrue(Setup.open)
        assertNull(Store.settings.setupAt)
        Setup.uncover(app)
        assertEquals(Setup.step?.name, Store.settings.setupAt)
        assertEquals(Setup.Step.Files, Setup.step)
    }

    /** Pressed before it was ready, it begins with the press. */
    @Test fun pressedEarlyItBeginsThen() {
        assertTrue(!Setup.open)
        Setup.uncover(app)
        assertEquals(Setup.Step.Files.name, Store.settings.setupAt)
    }

    /** An activity made anew while the opening stands (a dock, another screen) runs it again, but puts the question there only once. */
    @Test fun madeAnewItIsPutThereOnce() {
        var times = 0
        Opening.off()
        Opening.begin(app, ready = { times++ })
        ScreenSlot.entries.forEach(Opening::shown)
        val frames = object : MonotonicFrameClock {
            var at = 0L
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { yield(); at += 16_666_667; return onFrame(at) }
        }
        runBlocking(frames) { Opening.run(); Opening.run() }
        assertEquals(Opening.Phase.Settled, Opening.phase)
        assertEquals(1, times)
    }

    /** A pressed while the question is being drawn ahead, at any moment of it: from the next frame on nothing of it shows, until it comes for good. */
    @Test fun aPressNeverShowsItStandAndGo() {
        for (at in 1..30) {
            Opening.off()
            Opening.begin(app)
            Opening.hold(Spark.END)
            val shown = androidx.compose.animation.core.Animatable(0f)
            var frame = 0
            var seen = 0f
            val frames = object : MonotonicFrameClock {
                override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                    kotlinx.coroutines.delay(1); frame++
                    if (frame > at + 1) seen = maxOf(seen, shown.value)
                    if (frame == at) Opening.go()
                    return onFrame(frame * 16_666_667L)
                }
            }
            runBlocking(frames) {
                val it = launch { Opening.uncovers(shown) }
                // What draws goes on whatever the question waits for.
                while (it.isActive) androidx.compose.runtime.withFrameNanos { }
            }
            assertEquals("pressed in frame $at", 0f, seen)
            assertEquals(0f, shown.value)
        }
    }

    /**
     * A at any moment after the light: nothing is put together while the words leave, the night lifts only over what is
     * there, soon after, and the details under the question come later. Once all is there, it lifts with the press.
     */
    @Test fun anEarlyPressLiftsOnlyWhatIsThere() {
        Store.updateSettings { it.copy(reduceMotion = false) }
        for (at in listOf(1, 3, 6, 9, 14, 20, 30, 45, 60, 90)) {
            Opening.off(); if (Setup.open) Setup.later()
            Setup.first(app)
            ScreenSlot.entries.forEach(Opening::shown)
            fun there() = ScreenSlot.entries.sumOf { (if (Opening.wall(it)) 1 else 0) + (if (Opening.page(it)) 1 else 0) } + (1..4).count { Opening.part(it) }
            val shown = androidx.compose.animation.core.Animatable(0f)
            var frame = 0; var settled = 0; var pressed = 0; var lifted = 0
            var had = 0; var ready = false
            // One frame for all of them, as on a screen.
            val frames = androidx.compose.runtime.BroadcastFrameClock()
            runBlocking(frames) {
                val ticks = launch { while (true) { kotlinx.coroutines.delay(1); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); if (Opening.page(ScreenSlot.Top)) Opening.homeComposed(); frame++; frames.sendFrame(frame * 16_666_667L) } }
                val run = launch { Opening.run() }
                while (Opening.phase != Opening.Phase.Settled) androidx.compose.runtime.withFrameNanos { }
                settled = frame
                val question = launch { Opening.uncovers(shown) }
                while (frame < settled + at) androidx.compose.runtime.withFrameNanos { }
                ready = Opening.calm
                Opening.go(); pressed = frame; had = there()
                assertEquals("the night waits when not all is there (pressed at $at)", ready, Opening.lifting)
                launch { Opening.gone.animateTo(1f, androidx.compose.animation.core.tween(170)) }
                while (Opening.gone.value < 1f) { androidx.compose.runtime.withFrameNanos { }; if (Opening.gone.value < 1f) assertEquals("put together while the words leave (pressed at $at)", had, there()) }
                val gone = frame
                while (!Opening.lifting && frame < gone + 200) androidx.compose.runtime.withFrameNanos { }
                lifted = frame
                assertTrue("the night never lifts (pressed at $at)", Opening.lifting)
                assertTrue("${lifted - gone} frames (pressed at $at)", lifted - gone <= 12)
                assertTrue("lifted over nothing (pressed at $at)", Opening.wall(ScreenSlot.Bottom) && Opening.paints(ScreenSlot.Top))
                run.join(); question.join()
                assertEquals(0f, shown.value)
                Opening.end()
                assertTrue(!Opening.on)
                Opening.rest()
                assertTrue("the details never come (pressed at $at)", Opening.part(4))
                ticks.cancel()
            }
        }
    }
}
