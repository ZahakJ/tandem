package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.audio.Tracks
import io.github.zahakj.tandem.data.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceMusicTest {
    @Test fun placesHaveSoundtracksThatExistAndTheHomeKeepsTheChosenOne() {
        val places = listOf(Route.Settings, Route.SettingsPage("play"), Route.ThemePacks, Route.Tool("shop"), Route.Tool("plaza"), Route.Tool("stats"), Route.Tool("gallery"))
        for (r in places) assertTrue(r.key, PlaceMusic.of(r) in Tracks.ids)
        for (r in listOf(Route.Home, Route.System("snes"), Route.Collection("fav"), Route.Genres, Route.Tool("notes"), Route.Manual("x"))) assertNull(r.key, PlaceMusic.of(r))
        assertEquals("five places apart", 5, places.map { PlaceMusic.of(it) }.toSet().size)
    }

    /** Plaza's and Terrace's grooves are for the Plaza and the Gallery; what the play stats and the others play has no drums. */
    @Test fun noDrumsWhereStatsAreRead() {
        for (id in listOf("stats", "achievements", "journal", "upnext", "me")) {
            val song = Tracks.of(PlaceMusic.of(Route.Tool(id))!!)
            assertTrue("$id plays ${song.id}", song.parts.none { it.kit != null })
        }
    }

    /** Where a soundtrack is chosen, it is the one heard. */
    @Test fun theSoundPageKeepsTheChosenOne() = assertNull(PlaceMusic.of(Route.SettingsPage("sound")))

    @Test fun offUntilChosen() = assertFalse(Look().placeMusic)
}
