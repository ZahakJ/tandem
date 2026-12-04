package io.github.zahakj.tandem.audio

import io.github.zahakj.tandem.audio.FocusHold.Gain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusHoldTest {
    @Test fun musicHoldsTheFullFocus() {
        assertEquals(Gain.Music, FocusHold.want(visible = true, gameUp = false, yielded = false, music = true, sounds = true))
        assertEquals(Gain.Music, FocusHold.want(visible = true, gameUp = false, yielded = false, music = true, sounds = false))
    }

    @Test fun uiSoundsAloneStillHoldAFocus() {
        // Without it AYN plays Tandem at the bottom screen's volume: silent UI sounds with the music off.
        assertEquals(Gain.Sounds, FocusHold.want(visible = true, gameUp = false, yielded = false, music = false, sounds = true))
    }

    @Test fun nothingWhenAwayOrQuiet() {
        assertNull(FocusHold.want(visible = false, gameUp = false, yielded = false, music = true, sounds = true))
        assertNull(FocusHold.want(visible = true, gameUp = true, yielded = false, music = true, sounds = true))
        assertNull(FocusHold.want(visible = true, gameUp = false, yielded = true, music = true, sounds = true))
        assertNull(FocusHold.want(visible = true, gameUp = false, yielded = false, music = false, sounds = false))
    }

    @Test fun readsAynsUidList() {
        assertTrue(FocusHold.listed("10155", 10155))
        assertTrue(FocusHold.listed("10091,10155", 10155))
        assertTrue(FocusHold.listed("10155, 10200", 10155))
        assertFalse(FocusHold.listed("", 10155))
        assertFalse(FocusHold.listed(null, 10155))
        assertFalse(FocusHold.listed("101550,1015", 10155))
    }

    @Test fun gateLetsOneThrough() {
        val gate = FocusHold.Gate(gapMs = 1_500)
        assertTrue(gate.allow(10_000))
        assertFalse(gate.allow(10_100))
        assertFalse(gate.allow(11_499))
        assertTrue(gate.allow(11_500))
    }
}
