package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.SystemsData
import org.junit.Assert.assertEquals
import org.junit.Test

class ClipLengthTest {
    @Test fun aClipIsAsLongAsBeforeUntilALengthIsChosen() {
        assertEquals(15, GameClip.length(SystemsData().clipSeconds))
        for (s in GameClip.LENGTHS) assertEquals(s, GameClip.length(s))
        // A number from a broken or later file never becomes a recording without an end.
        for (s in listOf(0, -1, 7, 100_000)) assertEquals(15, GameClip.length(s))
    }
}
