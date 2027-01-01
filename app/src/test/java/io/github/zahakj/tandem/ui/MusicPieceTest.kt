package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.PageEdit
import org.junit.Assert.assertEquals
import org.junit.Test

/** The music piece's sizes, and how seldom the line of the song's place is looked at. */
class MusicPieceTest {
    @Test fun everySizeTheStudioOffersHasItsWay() {
        assertEquals(MusicSize.Tile, MusicSize.of(2, 2)); assertEquals(MusicSize.Row, MusicSize.of(4, 1)); assertEquals(MusicSize.Row, MusicSize.of(3, 1))
        assertEquals(MusicSize.Middle, MusicSize.of(4, 2)); assertEquals(MusicSize.Large, MusicSize.of(6, 3)); assertEquals(MusicSize.Large, MusicSize.of(4, 4))
        assertEquals(3, PageEdit.styles(Kinds.MUSIC).size)
    }

    @Test fun thePlaceIsLookedAtWhenItHasMovedByAPoint() {
        assertEquals("a short song on a long line: once a second", 1_000L, placeEvery(120_000, 800))
        assertEquals(3_000L, placeEvery(1_800_000, 600))
        assertEquals("before it is laid out", 10_000L, placeEvery(3_600_000, 0))
    }
}
