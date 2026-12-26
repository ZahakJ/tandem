package io.github.zahakj.tandem.inside

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GamePicturesTest {
    @Test fun keptListReadsBack() {
        val (key, e) = GamePictures.read(GamePictures.line("nds:Moon Trip", GamePictures.Entry("/r/Moon\tTrip.nds", 12, 34, "a-cover.png", null, "Moon\nTrip")))!!
        assertEquals("nds:Moon Trip", key)
        assertEquals(listOf("/r/Moon Trip.nds", 12L, 34L, "a-cover.png", null, "Moon Trip"), listOf(e.path, e.size, e.modified, e.cover, e.wide, e.title))
        // A file with nothing in it is remembered too.
        val none = GamePictures.read(GamePictures.line("k", GamePictures.Entry("/r/x.nds", 1, 2, null, null, null)))!!.second
        assertEquals(listOf(null, null, null), listOf(none.cover, none.wide, none.title))
    }

    @Test fun brokenLinesAreLeftOut() {
        for (l in listOf("", "one", "a\tb\tc\td\te\tf\tg", "k\t/p\t1\t2\tx")) assertNull(l, GamePictures.read(l))
    }
}
