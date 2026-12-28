package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The highlight stays on the same thing when Start › Layout changes the home layout (LayoutFocus.kt). */
class LayoutFocusTest {
    private val zelda = LayoutSpot(game = "zelda", system = "switch")

    @Test fun aGameWithItsOwnTileStaysOnIt() {
        assertEquals("game:zelda", LayoutFocus.target("grid", zelda.copy(gameOnGrid = true)).home)
    }

    @Test fun aGameWithoutATileLandsOnItsSystem() {
        assertEquals("s:switch", LayoutFocus.target("grid", zelda).home)
        assertEquals("s:switch", LayoutFocus.target("console", zelda).home)
    }

    /** The Library's rows are games alone: a system's or a collection's key would leave it without a highlight. */
    @Test fun theLibraryLandsOnTheGameOrItsFirstRow() {
        assertEquals("lib:zelda", LayoutFocus.target("list", zelda).home)
        for (s in listOf(LayoutSpot(system = "switch"), LayoutSpot(collection = "fav"), LayoutSpot(app = "com.limelight"), LayoutSpot()))
            assertEquals("No row's key, so nothing of the layout before stays remembered", "lib:", LayoutFocus.target("list", s).home)
    }

    /** The Carousel's boxes are games on reels: a key of a system or a collection would be no box's. */
    @Test fun carouselLandsOnAGameOfTheRightReel() {
        val t = LayoutFocus.target("carousel", zelda)
        assertEquals("g:zelda", t.home)
        assertEquals("s:switch", t.group)
        val fav = LayoutFocus.target("carousel", LayoutSpot(collection = "fav"))
        assertEquals("col:fav", fav.group)
        assertEquals("No box is named after a collection: the reel's first box takes the highlight", null, fav.home)
        assertEquals(null, LayoutFocus.target("carousel", LayoutSpot(system = "switch")).home)
    }

    @Test fun shelvesFindTheGameInContinue() {
        assertEquals("c:zelda", LayoutFocus.target("shelves", zelda.copy(continuing = true)).home)
        assertEquals("s:switch", LayoutFocus.target("shelves", zelda).home)
    }

    @Test fun stageFlipsToTheGamesPageAndLandsOnIt() {
        val stage = LayoutFocus.target("stage", zelda)
        assertEquals(LayoutFocus.STAGE_STAGE, stage.home)
        assertEquals("s:switch", stage.group)
        assertEquals("zelda", stage.item)
        assertEquals("col:fav", LayoutFocus.target("stage", LayoutSpot(collection = "fav")).group)
        assertEquals("apps", LayoutFocus.target("stage", LayoutSpot(app = "com.limelight")).group)
    }

    @Test fun prismDistinguishesTheSystemListFromAnOpenSystem() {
        assertEquals(LayoutTarget("prism", "systems", "s:switch"), LayoutFocus.target("prism", zelda.copy(game = null)))
        assertEquals(LayoutTarget("prism", "s:switch", "zelda"), LayoutFocus.target("prism", zelda))
    }

    @Test fun prismKeepsCollectionsAndAppsInTheirOwnCategories() {
        assertEquals(LayoutTarget("prism", "collections", "col:fav"), LayoutFocus.target("prism", LayoutSpot(collection = "fav")))
        assertEquals(LayoutTarget("prism", "apps", "apps"), LayoutFocus.target("prism", LayoutSpot(app = "com.limelight")))
    }

    @Test fun orbitAndSpotlightTurnToTheGroup() {
        val orbit = LayoutFocus.target("orbit", zelda)
        assertEquals(LayoutFocus.ORBIT_STAGE, orbit.home)
        assertEquals("s:switch", orbit.group)
        val spot = LayoutFocus.target("spotlight", zelda)
        assertEquals(LayoutFocus.SPOTLIGHT_STAGE, spot.home)
        assertEquals("s:switch", spot.group)
        assertEquals("zelda", spot.item)
    }

    @Test fun aCollectionIsACollectionEverywhere() {
        val fav = LayoutSpot(collection = "fav")
        for (l in listOf("grid", "shelves", "console")) assertEquals(l, "col:fav", LayoutFocus.target(l, fav).home)
        assertEquals("col:fav", LayoutFocus.target("orbit", fav).group)
        assertEquals("col:fav", LayoutFocus.target("spotlight", fav).group)
    }

    @Test fun anApp() {
        val app = LayoutSpot(app = "com.limelight")
        assertEquals("app:com.limelight", LayoutFocus.target("grid", app).home)
        assertEquals("apps", LayoutFocus.target("shelves", app).home)
        assertEquals("apps", LayoutFocus.target("spotlight", app).group)
        assertEquals("app:com.limelight", LayoutFocus.target("spotlight", app).item)
    }

    @Test fun nothingInParticular() {
        assertEquals(null, LayoutFocus.target("grid", LayoutSpot()).home)
    }
}
