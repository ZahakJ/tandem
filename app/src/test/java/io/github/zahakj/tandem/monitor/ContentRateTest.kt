package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContentRateTest {
    @Test fun repeatsShowAsTheGamesOwnRate() {
        // Gravity Rush 2 on Bachata: 36 presents a second, each picture shown twice.
        assertEquals(18f, ContentRate.trueFps(36f, 18f))
        // Every present new (or a change missed by sampling): the presents stand.
        assertNull(ContentRate.trueFps(60f, 58f))
        assertNull(ContentRate.trueFps(60f, 60f))
        // A still screen (a menu): no reading rather than "0 fps".
        assertNull(ContentRate.trueFps(60f, 0f))
        assertNull(ContentRate.trueFps(null, 20f))
        assertNull(ContentRate.trueFps(30f, null))
    }

    @Test fun burstsAddUpOverAFewSeconds() {
        val b = ContentRate.Bursts(keep = 4)
        // One quarter-second burst alone is too short to believe.
        assertNull(b.add(ContentRate.Bursts.Burst(changes = 4, ms = 240, taken = 30)))
        // Two: 9 changes over 480 ms is 18.75 a second.
        assertEquals(18.75f, b.add(ContentRate.Bursts.Burst(changes = 5, ms = 240, taken = 30))!!, 0.01f)
        // Too few captures (the screen couldn't be captured) say nothing and change nothing.
        assertNull(b.add(ContentRate.Bursts.Burst(changes = 0, ms = 240, taken = 3)))
        // Only the last four count.
        repeat(4) { b.add(ContentRate.Bursts.Burst(changes = 6, ms = 200, taken = 25)) }
        assertEquals(30f, b.add(ContentRate.Bursts.Burst(changes = 6, ms = 200, taken = 25))!!, 0.01f)
    }

    @Test fun burstLinesParse() {
        assertEquals(ContentRate.Bursts.Burst(7, 242, 29), ContentRate.Bursts.parse("burst 7 242 29"))
        assertNull(ContentRate.Bursts.parse("content 7 29"))
        assertNull(ContentRate.Bursts.parse("ok"))
    }
}
