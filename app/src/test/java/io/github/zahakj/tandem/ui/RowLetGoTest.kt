package io.github.zahakj.tandem.ui

import android.app.Application
import androidx.compose.runtime.MonotonicFrameClock
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** One row left for more rows: the sizes kept for the way back to one size are let go of, however that way ends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class RowLetGoTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val keys = List(12) { if (it == 3) "widget:clock" else "tile:$it" }
    private val form = RowForm(chosen = 160, slot = 100, gap = 20, s0 = 1.6f, s1 = 1.2f, dims = true, room = 0.2f, lead = 40, padTop = 0, rtl = false)

    @Before fun fresh() { Store.init(app); Store.updateSettings { Settings(reduceMotion = false) } }
    @After fun over() { Store.updateSettings { Settings() } }

    /** The row with the two-cell clock chosen, then left. */
    private fun left(): RowGlide = RowGlide().apply {
        shape = form
        place(3.5f, 0.5f)
        leave(keys) { if (it == 3) 2f else 1f }
    }

    private class Frames : MonotonicFrameClock {
        var at = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { yield(); at += 16_666_667; return onFrame(at) }
    }

    @Test fun leftToItselfItEndsAtOneSize() {
        val glide = left()
        assertTrue("the chosen one starts larger", glide.lingering("widget:clock") > 1.05f)
        runBlocking(Frames()) { glide.settleLeft() }
        assertEquals(1f, glide.lingering("widget:clock"), 0f)
        assertFalse(glide.holds)
    }

    /** Cut short after any number of frames, nothing stays larger. */
    @Test fun cutShortItStillLetsGo() {
        for (frames in 0..10) {
            val glide = left()
            val clock = Frames()
            runBlocking(clock) {
                val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { glide.settleLeft() }
                while (clock.at < frames * 16_666_667L && job.isActive) yield()
                job.cancelAndJoin()
            }
            assertEquals("cut after $frames frames", 1f, glide.lingering("widget:clock"), 0f)
            assertFalse("cut after $frames frames", glide.holds)
        }
    }

    /** Left a second time while the first is easing away: the second one's sizes stay for its own way, and go with it. */
    @Test fun leftAgainMeanwhileTheNewSizesStay() {
        val glide = left()
        val clock = Frames()
        runBlocking(clock) {
            val first = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { glide.settleLeft() }
            while (clock.at < 4 * 16_666_667L && first.isActive) yield()
            // The row came back and went again.
            glide.shape = form
            glide.leave(keys) { if (it == 3) 2f else 1f }
            first.cancelAndJoin()
            assertTrue("the new leave keeps its sizes", glide.holds)
            assertTrue("and starts from the full size", glide.lingering("widget:clock") > 1.05f)
            glide.settleLeft()
        }
        assertEquals(1f, glide.lingering("widget:clock"), 0f)
        assertFalse(glide.holds)
    }
}
