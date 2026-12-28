package io.github.zahakj.tandem.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeardTest {
    private fun nobody(media: Int? = 5, muted: Boolean = false, bottom: Int? = null, fixed: Boolean = false, own: Float = 0.4f) = Heard.nobody(media, muted, bottom, fixed, own)

    @Test fun atZeroOrMuted() {
        assertFalse(nobody())
        assertFalse(nobody(media = 1))
        assertTrue(nobody(media = 0))
        assertTrue(nobody(muted = true))
    }

    /** AYN may play Tandem at the bottom screen's volume: that one has to be at zero too. */
    @Test fun theBottomScreensVolumeCounts() {
        assertFalse(nobody(media = 0, bottom = 3))
        assertFalse(nobody(media = 3, bottom = 0))
        assertTrue(nobody(media = 0, bottom = 0))
    }

    @Test fun itsOwnLevel() { assertTrue(nobody(own = 0f)); assertTrue(nobody(bottom = 7, fixed = true, own = 0f)) }

    /** In doubt it plays. */
    @Test fun unknownOrFixed() { assertFalse(nobody(media = null)); assertFalse(nobody(media = 0, fixed = true)) }
}
