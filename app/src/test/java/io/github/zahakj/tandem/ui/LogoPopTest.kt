package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoPopTest {
    /** A logo stands against the screen's edge: popping in, it is never larger than its own size. */
    @Test fun neverPastItsOwnSize() {
        fun run(stiffness: Float) = TargetBasedAnimation(spring(0.8f, stiffness), Float.VectorConverter, 0f, 1f)
        val fast = run(330f)
        val slow = run(150f)
        for (ms in 0..2000 step 4) {
            val (x, y) = logoPop(fast.getValueFromNanos(ms * 1_000_000L), slow.getValueFromNanos(ms * 1_000_000L))
            assertTrue("$ms ms: $x x $y", x <= 1f && y <= 1f && x > 0.4f && y > 0.4f)
        }
        val (x, y) = logoPop(1f, 1f)
        assertEquals(1f, x, 0f)
        assertEquals(1f, y, 0f)
    }
}
