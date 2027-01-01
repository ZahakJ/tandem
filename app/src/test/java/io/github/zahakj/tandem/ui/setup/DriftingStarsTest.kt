package io.github.zahakj.tandem.ui.setup

import android.app.Application
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.ScreenSlot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The opening's stars: which way they go and how evenly, that they never jump, and that they stand with motion turned off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DriftingStarsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val w = 960
    private val h = 540
    // Nothing here can draw the shader's way; what it goes by ([Drift]) is tried below, its picture on a device.
    private val painters: List<Pair<String, LightPainter>> = listOf("plain" to BrushLight())
    private val top = LightPlace(h.toFloat(), 1f, 1f)
    private val bottom = LightPlace(0f, 1f, 1f)
    private val one = LightPlace(h * 0.62f, 0.7f, 1.25f)

    @After fun over() { Opening.off(); Store.updateSettings { Settings() } }

    /** The green of every pixel. */
    private fun drawn(draw: DrawScope.() -> Unit): IntArray {
        val b = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat()), draw)
        return IntArray(w * h).also { b.asAndroidBitmap().getPixels(it, 0, w, 0, 0, w, h) }.also { p -> for (i in p.indices) p[i] = p[i] shr 8 and 255 }
    }

    /** As it is seen at rest: the settled light, and the stars over it. */
    private fun LightPainter.rest(place: LightPlace, sky: Double) = drawn { light(Spark.END, place, stars = false); stars(place, sky) }
    private fun most(a: IntArray, b: IntArray) = a.indices.maxOf { abs(a[it] - b[it]) }

    /** The stars alone, each spread over nine pixels of its row, for they don't all go equally far. */
    private fun LightPainter.alone(place: LightPlace, sky: Double): IntArray {
        val p = drawn { drawRect(Color.Black); stars(place, sky) }
        return IntArray(p.size) { i -> var n = 0; for (x in maxOf(0, i % w - 4)..minOf(w - 1, i % w + 4)) n += p[i / w * w + x]; n }
    }

    /** How far to the right [b] has gone from [a], by what fits best. */
    private fun went(a: IntArray, b: IntArray): Int = (-60..60).minBy { by ->
        var off = 0L
        for (y in 0 until h) for (x in 60 until w - 60) { val d = b[y * w + x] - a[y * w + x - by]; off += d.toLong() * d }
        off
    }

    @Test fun atRestItIsTheSamePictureAsInTheLight() {
        for ((name, it) in painters) for (place in listOf(top, bottom, one)) for (sky in listOf(0.0, 7.3)) {
            val off = most(it.rest(place, sky), drawn { with(it) { light(Spark.END, place, sky) } })
            assertTrue("$name after $sky s: $off levels", off <= 3)
        }
    }

    @Test fun allGoTheSameWayTheNearOnesFaster() {
        for ((name, it) in painters) {
            val by = listOf(top, bottom, one).map { p -> went(it.alone(p, 4.0), it.alone(p, 14.0)) }
            // Half a unit a pixel here: ten seconds are 15 to 25 pixels.
            assertTrue("$name: $by", by.all { it in 13..26 })
        }
        assertTrue(Drift.NEAR > Drift.FAR)
    }

    @Test fun nothingJumps() {
        for ((name, it) in painters) for (place in listOf(top, one)) {
            // Between one drawing and the next a star changes a little; where one of its rounds ends, no more than elsewhere.
            fun step(s: Double) = most(it.rest(place, s - 0.0167), it.rest(place, s + 0.0167))
            val usual = listOf(1.0, 8.0, 33.3, 200.0, 90_000.0).maxOf(::step)
            assertTrue("$name: $usual levels", usual in 1..24)
            for (s in listOf(3.0, 60.0, w / 0.5 / Drift.FAR)) assertTrue("$name at $s s: ${step(s)} levels, elsewhere $usual", step(s) <= usual * 3 / 2)
        }
    }

    /** The shader's cells come round by whole ones, 1024 of them, and its twinkling by whole turns, with no step in between. */
    @Test fun theRoundsCloseWithoutAStep() {
        for ((way, cell, speed) in listOf(Triple(Drift::far, 62, Drift.FAR), Triple(Drift::near, 190, Drift.NEAR))) {
            val round = cell * 1024 / speed
            assertEquals(1024f, way(round - 1e-6) / cell, 0.001f)
            assertEquals(way(5.0), way(5.0 + round), 0.01f)
            assertTrue(way(round / 2 + 0.03) - way(round / 2) in 0.05f..0.2f)
        }
        assertEquals(1f, Drift.turn(60 - 1e-6), 0.0001f)
        assertEquals(0f, Drift.turn(60.0), 0f)
        assertEquals(0f, Drift.twinkle(0.0), 0f)
        assertEquals(1f, Drift.twinkle(1000.0), 0f)
    }

    private fun frames(moving: Boolean): Double {
        Store.updateSettings { it.copy(reduceMotion = !moving) }
        Opening.off(); Opening.begin(app)
        ScreenSlot.entries.forEach(Opening::shown)
        val clock = BroadcastFrameClock()
        runBlocking(clock) {
            val it = launch(start = CoroutineStart.UNDISPATCHED) { Opening.drift() }
            val run = launch(start = CoroutineStart.UNDISPATCHED) { Opening.run() }
            var before = 0.0
            for (n in 1..600) {
                kotlinx.coroutines.delay(1)
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                clock.sendFrame(n * 16_666_667L)
                val step = Opening.sky.doubleValue - before
                assertTrue("a step of $step s", step in 0.0..0.11)
                before = Opening.sky.doubleValue
            }
            assertEquals(Opening.Phase.Settled, Opening.phase)
            it.cancelAndJoin(); run.cancelAndJoin()
        }
        return Opening.sky.doubleValue
    }

    @Test fun theyGoOnWhileItWaitsAndStandWithReduceMotion() {
        val went = frames(true)
        assertTrue("$went s", went > 7)
        assertEquals(0.0, frames(false), 0.0)
        assertTrue(!Opening.drifts)
    }

    /** Behind the setup's shelf they go on from there, no faster when one shelf goes while the next comes. */
    @Test fun theyGoOnBehindTheShelf() {
        val before = frames(true)
        val clock = BroadcastFrameClock()
        runBlocking(clock) {
            val shelves = List(2) { launch(start = CoroutineStart.UNDISPATCHED) { Opening.driftOn() } }
            assertEquals(before, Opening.sky.doubleValue, 0.0)
            Opening.off()
            for (n in 1..120) { kotlinx.coroutines.delay(1); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); clock.sendFrame((600 + n) * 16_666_667L) }
            shelves.forEach { it.cancelAndJoin() }
        }
        assertEquals(before + 2, Opening.sky.doubleValue, 0.15)
    }

    /** Gone with the opening: nothing asks for another frame. */
    @Test fun itEndsWithTheOpening() {
        frames(true)
        val clock = BroadcastFrameClock()
        runBlocking(clock) {
            val it = launch(start = CoroutineStart.UNDISPATCHED) { Opening.drift() }
            Opening.off()
            for (n in 1..5) { kotlinx.coroutines.delay(1); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); clock.sendFrame(n * 16_666_667L) }
            assertTrue(it.isCompleted)
        }
    }
}
