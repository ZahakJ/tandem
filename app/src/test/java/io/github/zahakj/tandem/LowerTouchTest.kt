package io.github.zahakj.tandem

import android.os.SystemClock
import android.view.MotionEvent
import io.github.zahakj.tandem.ui.FocusMemory
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A finger on the bottom-screen home counts as one on the top screen does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LowerTouchTest {
    private val home = Robolectric.buildActivity(SecondaryHomeActivity::class.java).get().apply { window.decorView }

    private fun finger() {
        val at = SystemClock.uptimeMillis()
        for (what in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) MotionEvent.obtain(at, at, what, 5f, 5f, 0).let { home.dispatchTouchEvent(it); it.recycle() }
    }

    @After fun over() { FocusMemory.pressed(); Screensaver.wake() }

    /** The highlight kept for a tile that is still on its way may go where the finger says. */
    @Test fun aHeldHighlightEnds() {
        FocusMemory.promise("made-up", "coming", goes = true)
        assertFalse(FocusMemory.mayTake("made-up", "touched"))
        finger()
        assertTrue(FocusMemory.mayTake("made-up", "touched"))
    }

    /** Tandem is in use: the screensaver's time starts over, and one that runs goes. */
    @Test fun itIsUse() {
        Screensaver.start(dark = true)
        finger()
        assertFalse(Screensaver.active)
    }
}
