package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lean at the end of a row (RowEnd): seen in its first frame, as far as it says, and home again with no swinging. */
class RowEndTest {
    private val way = RowEnd.back.vectorize(Float.VectorConverter)
    private val none = AnimationVector1D(0f)
    private fun at(ms: Int) = way.getValueFromNanos(ms * 1_000_000L, none, none, AnimationVector1D(RowEnd.PUSH)).value

    @Test fun theFirstFrameHasMoved() = assertTrue("${at(0)}", at(0) > 0.5f)

    @Test fun itGoesOutOnceAndComesBack() {
        val all = (0..400).map(::at)
        assertEquals(1f, all.max(), 0.06f)
        assertTrue("swings back past its place by ${all.min()}", all.min() > -0.06f)
        // A sixth of a dp at the most by then (RowEnd.REACH is 4).
        assertTrue("${all.drop(200).maxOf { kotlin.math.abs(it) }}", all.drop(200).all { kotlin.math.abs(it) < 0.04f })
    }
}
