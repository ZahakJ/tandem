package io.github.zahakj.tandem.audio

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.exp

class DecaysTest {
    private val rate = 48_000

    private fun exact(t: Int, tau: Double, from: Double) = exp(-(t.toDouble() / rate - from) / tau)

    @Test fun stepsMatchExpOverTenSeconds() {
        val d = Decays(rate)
        for (t in 0 until rate * 10) {
            // Three curves at once, the way a drum hit mixes them, one of them asked twice in a sample.
            assertEquals(exact(t, 0.3, 0.0), d.at(t, 0.3), 1e-12)
            assertEquals(exact(t, 0.05, 0.012), d.at(t, 0.05, 0.012), 1e-12 * exact(t, 0.05, 0.012).coerceAtLeast(1.0))
            assertEquals(exact(t, 0.9, 0.0), d.at(t, 0.9), 1e-12)
            assertEquals(exact(t, 0.3, 0.0), d.at(t, 0.3), 1e-12)
        }
    }

    @Test fun jumpsAndNewCurvesAreExact() {
        val d = Decays(rate, size = 2)
        assertEquals(exact(100, 0.1, 0.0), d.at(100, 0.1), 0.0)
        // A restarted hit (t back to 0) and a curve that pushes another out are worked out afresh.
        assertEquals(exact(0, 0.1, 0.0), d.at(0, 0.1), 0.0)
        d.at(1, 0.2); d.at(1, 0.4)
        assertEquals(exact(2, 0.1, 0.0), d.at(2, 0.1), 0.0)
        assertEquals(exact(5_000, 0.7, 0.5), d.at(5_000, 0.7, 0.5), 0.0)
    }
}
