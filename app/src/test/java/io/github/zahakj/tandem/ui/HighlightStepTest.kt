package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One step of the highlight ([Motion.focus]): off in its first frame, a hair past its place, soon at rest. */
class HighlightStepTest {
    private fun step(style: AnimationStyle) = TargetBasedAnimation(Motion.focus<Float>(style), Float.VectorConverter, 0f, 1f)
    private fun at(style: AnimationStyle, ms: Int) = step(style).getValueFromNanos(ms * 1_000_000L)
    private val moving = listOf(AnimationStyle.Bouncy, AnimationStyle.Smooth, AnimationStyle.Minimal)

    @Test fun theFirstFrameHasSetOff() {
        for (s in moving) assertTrue("$s: ${at(s, 0)}", at(s, 0) in 0.03f..0.3f)
        assertEquals("Off is there at once", 1f, at(AnimationStyle.Off, 0), 0.0001f)
    }

    @Test fun mostOfTheWayInATenthOfASecond() { for (s in moving) assertTrue("$s: ${at(s, 100)}", at(s, 100) > 0.85f) }

    /** Weight, no wobble: past its place by no more than a hair, once, and still after a quarter of a second. */
    @Test fun itSettlesWithoutWobble() {
        for (s in moving) {
            val way = (0..600).map { at(s, it) }
            assertTrue("$s goes ${way.max()} far", way.max() < 1.04f)
            assertTrue("$s swings back to ${way.drop(way.indexOf(way.max())).min()}", way.drop(way.indexOf(way.max())).min() > 0.995f)
            assertTrue("$s still moves", way.drop(250).all { it in 0.985f..1.015f })
        }
    }

    /** Pressed again on the way it goes on at the speed it had, with no stop and no jump back. */
    @Test fun aPressOnTheWayKeepsItsSpeed() {
        val spec: FiniteAnimationSpec<Float> = Motion.focus(AnimationStyle.Bouncy)
        val first = TargetBasedAnimation(spec, Float.VectorConverter, 0f, 1f)
        val t = 50_000_000L
        val was = first.getValueFromNanos(t)
        val speed = first.getVelocityVectorFromNanos(t).value
        val next = TargetBasedAnimation(spec, Float.VectorConverter, was, 2f, speed)
        assertTrue("on from $was: ${next.getValueFromNanos(0)}", next.getValueFromNanos(0) > was)
        assertTrue("no slower", next.getVelocityVectorFromNanos(0).value >= speed)
    }
}
