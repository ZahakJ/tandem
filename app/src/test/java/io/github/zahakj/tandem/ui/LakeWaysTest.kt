package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** The lanterns over the lake, for twenty minutes on two screens' sky and on one screen's. */
class LakeWaysTest {
    private val moon = { ms: Long -> 832 * SaverCare.lightX(0.36f + ms / 46_800_000f, ms) to 421 * (1f - SaverCare.lightY(0.36f + ms / 46_800_000f, ms)) }
    private fun ways(h: Float, n: Int, pace: Float = 1f) = LakeWays(832f, h, List(n) { listOf(1.4f, 1f, 0.7f, 1.7f)[it % 4] }, List(n) { "Game $it" }, pace) { ms -> moon(ms).let { (x, y) -> x to y * h / 421f } }

    @Test fun noLanternTouchesAnotherTheClockOrTheMoon() {
        for (h in listOf(421f, 337f)) for (pace in listOf(1f, 0.5f)) {
            val sky = ways(h, 40, pace)
            var near = 0; var far = 0; var steps = 0
            for (s in 0 until 1_200) {
                val ms = s * 1_000L
                val up = sky.shown(ms).filter { it.from <= ms }
                steps++; near += up.count { it.near }; far += up.count { !it.near }
                val (lx, ly) = moon(ms).let { (x, y) -> x to y * h / 421f }
                for ((i, a) in up.withIndex()) {
                    val x = a.x(ms); val y = a.y(ms); val w = a.wide(ms); val high = w * a.tall
                    assertTrue("the clock at $ms", x - w / 2 > LakeWays.CLOCK_W - 2 || y + high / 2 < h - LakeWays.CLOCK_H + 2)
                    assertTrue("the moon at $ms", hypot(x - lx, y - ly) > 20f + minOf(w, high) / 2)
                    assertTrue("off the sky at $ms", x - w / 2 > 0 && x + w / 2 < 832)
                    for (k in 0 until i) { val b = up[k]; val bw = b.wide(ms); val gap = if (a.near != b.near) 10f else 0f
                        assertTrue("${a.id} touches ${b.id} at $ms", abs(x - b.x(ms)) > (w + bw) / 2 + gap || abs(y - b.y(ms)) > (high + bw * b.tall) / 2 + gap) }
                }
            }
            println("lake $h, pace $pace: ${near / steps.toFloat()} near, ${far / steps.toFloat()} far")
            assertTrue(near >= steps * 5 && far >= steps * 18)
        }
    }

    /** The sun rises at 6 and sets at 19, the moon goes and comes about then: no lantern is where the new light turns up. */
    @Test fun noLanternIsInFrontOfTheLightWhenTheDayChanges() {
        for (start in listOf(5.8f, 18.8f)) for (h in listOf(421f, 337f)) {
            val light = { ms: Long -> LakeWays.light(start + ms / 3_600_000f, ms, 832f, h) }
            val sky = LakeWays(832f, h, List(40) { 1.4f }, List(40) { "Game $it" }, 1f, light)
            var seen = 0; var dark = 0
            for (s in 0 until 1_800) {
                val ms = s * 1_000L
                val (lx, ly) = light(ms) ?: run { dark++; null } ?: continue
                seen++
                for (a in sky.shown(ms).filter { it.from <= ms }) {
                    val w = a.wide(ms)
                    assertTrue("${a.id} is in front of the light at $start + $s s", hypot(a.x(ms) - lx, a.y(ms) - ly) > 20f + minOf(w, w * a.tall) / 2)
                }
            }
            println("light from $start: $seen s seen, $dark s without")
            assertTrue(seen > 600)
        }
    }

    @Test fun theSkyAndTheLanternsKnowTheSameLight() {
        for (m in 0 until 24 * 60) {
            val hour = m / 60f; val sky = SkyAt.at(hour)
            assertEquals("at $hour", if (sky.sun >= 0) sky.sun else if (sky.night > SkyAt.DARK) sky.moon else -1f, SkyAt.light(hour), 0.0001f)
        }
    }

    @Test fun theyRiseSteadilyAndNoneAppearsOrGoesAtOnce() {
        val sky = ways(421f, 40)
        var before = emptyMap<Int, FloatArray>()
        for (s in 0 until 12_000) {
            val ms = s * 50L
            val now = sky.shown(ms).filter { it.from <= ms }.associate { it.id to floatArrayOf(it.x(ms), it.y(ms), it.seen(ms), if (it.near) it.y(ms) - it.size * it.tall / 2 - 421f else -1f, it.shine(ms)) }
            if (s > 0) for (id in now.keys + before.keys) {
                val a = before[id]; val b = now[id]
                if (a == null || b == null) (a ?: b)!!.let { assertTrue("$id at $ms", (it[2] < 0.001f || it[3] > -2f) && it[4] < 0.001f) }
                else assertTrue("$id jumps at $ms", hypot(a[0] - b[0], a[1] - b[1]) < 0.5f && b[1] > a[1] && abs(a[2] - b[2]) < 0.03f && abs(a[4] - b[4]) < 0.03f)
            }
            before = now
        }
    }

    @Test fun eachGameOnceAtATimeAndPlainPaperWhenThereAreTooFew() {
        for (n in listOf(0, 1, 3, 40)) {
            val sky = ways(421f, n)
            val seen = HashSet<Int>()
            for (s in 0 until 1_200) { val g = sky.shown(s * 1_000L).filter { it.near && it.from <= s * 1_000L }.map { it.game }.filter { it >= 0 }; assertEquals(g.size, g.toSet().size); seen += g }
            assertEquals(n, seen.size)
            assertTrue(sky.shown(1_200_000L).count { it.near } >= 5)
        }
    }
}
