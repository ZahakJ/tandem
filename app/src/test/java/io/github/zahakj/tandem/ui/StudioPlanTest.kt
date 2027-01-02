package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Studio's plan (StudioPlan.kt): its parts are one strip in a fixed order, the D-pad goes along it and round its
 * ends, and any part is four presses away at most.
 */
class StudioPlanTest {
    private val ids = StudioPlan.spots.map { it.id }

    @Test fun thePartsKeepTheirOrder() {
        assertEquals(listOf("topbar", "tiles", "games", "hero", "widgets", "dock", "highlight", "screens", "feel"), ids)
        assertEquals("No part is listed twice", ids.size, ids.toSet().size)
        assertTrue("The Studio opens on a part of the strip", StudioPlan.START in ids)
    }

    @Test fun theStripGoesRoundAtItsEnds() {
        assertEquals(ids.first(), StudioPlan.moveSpot(ids.last(), 1))
        assertEquals(ids.last(), StudioPlan.moveSpot(ids.first(), -1))
        for (i in ids.indices) {
            assertEquals(ids[(i + 1) % ids.size], StudioPlan.moveSpot(ids[i], 1))
            // A step one way and one back is where it started.
            assertEquals(ids[i], StudioPlan.moveSpot(StudioPlan.moveSpot(ids[i], 1), -1))
        }
        assertEquals("A part that is gone lands on the first one", StudioPlan.START, StudioPlan.moveSpot("nowhere", 1))
    }

    @Test fun everyPartIsWithinFourPresses() {
        for (from in ids) for (to in ids) {
            // The shorter way round, counted by stepping.
            val ways = listOf(1, -1).map { by ->
                var at = from
                var n = 0
                while (at != to) { at = StudioPlan.moveSpot(at, by); n++ }
                n
            }
            assertTrue("$from to $to takes ${ways.min()} presses", ways.min() <= 4)
        }
    }

    @Test fun boardsMoveWithinTheirRows() {
        for (n in 1..15) for (at in 0 until n) for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
            assertTrue(StudioPlan.moveKnob(at, n, dx, dy) in 0 until n)
        }
    }

    /** Customize, from Y on a game or a tile: a part this home has, and a row that is on it. */
    @Test(timeout = 10_000) fun customizeOpensWhereItsLooksAre() {
        for (layout in StudioPlan.layouts) for (onHome in listOf(true, false)) for (on in StudioPlan.On.entries) {
            val (spot, knob) = StudioPlan.looksOf(layout, onHome, on)
            assertTrue("$layout: $spot", spot in ids)
            if (knob != null) {
                assertTrue("$layout offers $knob", StudioPlan.offers(knob, home(layout)))
                assertEquals("$layout: $knob", spot, StudioPlan.partOf(knob, home(layout)))
            }
            if (!onHome) assertEquals("$layout: a page of games", "games", spot)
        }
        fun game(layout: String, on: StudioPlan.On = StudioPlan.On.Game) = StudioPlan.looksOf(layout, onHome = true, on)
        for (layout in listOf("carousel", "list", "prism", "grid")) assertEquals(layout, StudioPlan.START to null, game(layout))
        assertEquals("games" to "Continue row", game("console"))
        assertEquals("hero" to "Continue card", game("grid", StudioPlan.On.Card))
        assertEquals("hero" to "Resume page", game("grid", StudioPlan.On.Resume))
        assertEquals("hero" to "Recently played strip", game("grid", StudioPlan.On.Strip))
    }

    /** From a home, the row Customize lands on leaves that home in view: none that shows only on the pages of games. */
    @Test(timeout = 10_000) fun customizeKeepsTheHomeInView() {
        for (layout in StudioPlan.layouts) for (oneScreen in listOf(false, true)) for (on in StudioPlan.On.entries) {
            val state = home(layout).copy(oneScreen = oneScreen)
            val (spot, knob) = StudioPlan.looksOf(layout, onHome = true, on)
            val kind = SettingsPlan.homeKind(layout)
            val parts = StudioPlan.spots.associate { s -> s.id to s.picks.filter { SettingsPlan.shows(it.layout, kind) }.map { it.label } }
            val rows = StudioPlan.arrange(parts, state) { it }.getValue(spot)
            val row = knob ?: rows.first()
            assertTrue("$layout, $on: $row is not on $spot", row in rows)
            val place = StudioPlan.place(row, state)
            assertTrue("$layout, $on: $row shows on $place", place == StudioPlan.Place.Home || place == StudioPlan.Place.Resume)
        }
    }

    /** Down gets to the last line from every column, and Up to it round the top: the nearest one there when it is short. */
    @Test fun aShortLastLineIsReachedFromEveryColumn() {
        for (columns in 2..3) for (n in columns + 1..15) {
            val last = (n - 1) / columns * columns
            for (c in 0 until columns) {
                val there = minOf(last + c, n - 1)
                assertEquals("down, $c of $n", there, StudioPlan.moveKnob(last - columns + c, n, 0, 1, columns))
                assertEquals("up round the top, $c of $n", there, StudioPlan.moveKnob(c, n, 0, -1, columns))
            }
        }
    }

    @Test fun everyDialIsAHandleOnAPart() {
        val lost = StudioPlan.tune.filter { StudioPlan.spotOf(it) == null }
        assertTrue("Fine-tune dials on no part: $lost", lost.isEmpty())
    }

    @Test fun mirrorsAreRowsOfThePart() {
        for (s in StudioPlan.spots) assertTrue("${s.id} mirrors rows it doesn't show", s.picks.containsAll(s.mirrors))
        // A mirrored row stays on a Settings page.
        val placed = SettingsPlan.pages.values.flatten().flatMap { it.main }.map { it.section to it.label }.toSet()
        val homeless = StudioPlan.spots.flatMap { it.mirrors }.filter { (it.section to it.label) !in placed }
        assertTrue("Mirrored rows no Settings page has: $homeless", homeless.isEmpty())
    }

    private val layouts = StudioPlan.layouts

    private fun home(layout: String, systemBar: Boolean = true) = StudioPlan.State(layout, systemBar = systemBar)

    @Test fun aHomeWithoutTheTopBarShowsItsClockWithTheScreens() {
        val parts = StudioPlan.spots.associate { s -> s.id to s.picks.map { it.label } } + (StudioPlan.TUNE to StudioPlan.tune)
        for (layout in layouts) {
            val state = home(layout, systemBar = false)
            val shown = StudioPlan.arrange(parts, state) { it }
            // On the home itself: in the top bar, or at the end of the grid's strip.
            val bar = StudioPlan.hasBar(layout) || layout == "grid"
            assertEquals("$layout: the clock", bar, "Clock" in shown.getValue("topbar"))
            assertEquals("$layout: the clock", !bar, "Clock" in shown.getValue("screens"))
            assertEquals("$layout: the bar's buttons", StudioPlan.hasBar(layout), shown.values.any { "Stats and Quick buttons" in it })
            // Nothing is shown twice on a part, and a tab keeps only its own rows.
            for ((id, rows) in shown) assertEquals("$layout $id", rows.size, rows.toSet().size)
            assertEquals(StudioPlan.tune.filter { StudioPlan.offers(it, state) }, shown.getValue(StudioPlan.TUNE))
            // A row asked for by name opens the part that shows it.
            for ((id, rows) in shown) if (StudioPlan.spot(id) != null) for (r in rows) {
                val mirrored = StudioPlan.spots.any { s -> s.mirrors.any { it.label == r } }
                if (!mirrored) assertTrue("$layout: $r is on $id", StudioPlan.partOf(r, state) == id || parts.values.count { r in it } > 1)
            }
        }
        assertEquals(null, StudioPlan.partOf("Stats and Quick buttons", home("grid")))
        assertEquals("topbar", StudioPlan.partOf("Battery", home("grid")))
        assertEquals("screens", StudioPlan.partOf("Battery", home("prism")))
        assertEquals("topbar", StudioPlan.partOf("Battery", home("shelves")))
    }

    private val everyRow = (StudioPlan.spots.flatMap { it.picks } + StudioPlan.share).map { it.label }.distinct() + StudioPlan.tune

    @Test fun theTableKnowsEveryRowOnEveryHome() {
        val unknown = everyRow.distinct().filter { en -> layouts.any { StudioPlan.place(en, home(it)) == null } }
        assertEquals("Rows the table has no answer for", emptyList<String>(), unknown)
    }

    @Test fun aRowTheTableOffersIsBuiltForThatHome() {
        // The table decides; a row it offers must be one the home's kind of layout builds, or the deck could never show it.
        val picks = StudioPlan.spots.flatMap { it.picks } + StudioPlan.share
        val lost = ArrayList<String>()
        for (layout in layouts) for (en in everyRow.distinct()) {
            if (!StudioPlan.offers(en, home(layout)) || !StudioPlan.offers(en, home(layout, systemBar = false))) continue
            if (picks.none { it.label == en && SettingsPlan.shows(it.layout, SettingsPlan.homeKind(layout)) }) lost += "$layout: $en"
        }
        assertEquals(emptyList<String>(), lost)
    }

    @Test fun aRowIsOfferedOnlyWhereItDoesSomething() {
        fun none(en: String, vararg on: String) = on.forEach { assertTrue("$it: $en", !StudioPlan.offers(en, home(it))) }
        fun some(en: String, vararg on: String) = on.forEach { assertTrue("$it: $en", StudioPlan.offers(en, home(it))) }
        // No dock, no dock rows.
        for (en in listOf("Apps dock", "Dock icons", "Dock style", "Dock icon shape", "Dock on top", "Auto-hide dock", "Choose dock apps")) none(en, "spotlight", "prism")
        for (en in listOf("Dock style", "Dock icon shape", "Dock on top", "Auto-hide dock")) none(en, "shelves", "orbit")
        some("Apps dock", "grid", "shelves", "carousel", "list", "console", "orbit", "stage")
        some("Dock on top", "carousel", "console")
        assertTrue("in the edge the grid has it too", StudioPlan.offers("Dock on top", StudioPlan.State("grid", dockEdge = true)) && !StudioPlan.offers("Dock on top", StudioPlan.State("grid")))
        // The rows of a home of shelves.
        none("Home rows", "grid", "carousel", "list", "orbit", "spotlight", "stage", "prism")
        none("System tiles", "grid", "carousel", "list", "console", "orbit", "spotlight", "stage", "prism")
        some("System tiles", "shelves")
        none("Now playing", "grid", "orbit", "spotlight", "stage", "prism")
        // With that bar there is nothing that hides, no shape of its own and no corner for X and Y.
        for (en in listOf("Auto-hide dock", "Dock icon shape", "X and Y buttons")) assertTrue(en, StudioPlan.offers(en, StudioPlan.State("grid", dockEdge = true)) && !StudioPlan.offers(en, StudioPlan.State("grid", dockEdge = true, edgeTop = true)))
        // Only the icon grid has a zoom hint, X and Y in its corners and numbers on its folders; the bar is on every home.
        for (en in listOf("Zoom hint", "X and Y buttons", "Game counts", "Icon frame", "Bar style")) {
            some(en, "grid")
            none(en, "shelves", "carousel", "list", "console", "orbit", "spotlight", "stage", "prism")
        }
        for (layout in layouts) some("Bar icons", layout)
        // What another setting hides is not offered while it does.
        for (layout in layouts) {
            assertTrue(!StudioPlan.offers("Stats and Quick buttons", home(layout)))
            assertTrue(!StudioPlan.offers("Bar buttons", home(layout, systemBar = false)))
            assertTrue("no icons to color", !StudioPlan.offers("Bar buttons", StudioPlan.State(layout, barEmpty = true)) && StudioPlan.offers("Bar icons", StudioPlan.State(layout, barEmpty = true)))
            assertTrue(!StudioPlan.offers("Bar icons", home(layout, systemBar = false)))
            assertTrue(!StudioPlan.offers("Picture dimming", StudioPlan.State(layout, picture = false)))
            assertTrue(!StudioPlan.offers("Dock icons", StudioPlan.State(layout, dock = false)))
        }
        // One big picture there takes the place of what stands beside one row, and covers its color.
        for (en in listOf("Beside one row", "Color on the other screen")) {
            assertEquals(StudioPlan.Place.Other, StudioPlan.place(en, StudioPlan.State("grid", oneRow = true, rowView = true)))
            assertEquals(StudioPlan.Place.Nowhere, StudioPlan.place(en, StudioPlan.State("grid", oneRow = true, rowView = true, gridSpotlight = false, gridPicture = true)))
        }
        // The grid has a clock and battery of its own, at the end of its strip, whatever the other screen shows.
        assertEquals(StudioPlan.Place.Home, StudioPlan.place("Clock", home("grid")))
        assertEquals(StudioPlan.Place.Home, StudioPlan.place("Battery", StudioPlan.State("grid", gridSpotlight = false)))
        // A grid without that readout: on the other screen with the Spotlight there, or nowhere.
        assertEquals(StudioPlan.Place.Other, StudioPlan.place("Clock", StudioPlan.State("grid", gridReadout = false)))
        assertEquals(StudioPlan.Place.Nowhere, StudioPlan.place("Battery", StudioPlan.State("grid", gridSpotlight = false, gridReadout = false)))
        assertEquals(StudioPlan.Place.Home, StudioPlan.place("Clock", home("carousel")))
        assertEquals(StudioPlan.Place.Pages, StudioPlan.place("Clock", home("prism")))
        assertEquals(StudioPlan.Place.Pages, StudioPlan.place("Battery", home("prism")))
        // With a readout of its own, the grid shows both on the home, with the top bar's rows.
        val readout = StudioPlan.State("grid", gridReadout = true, gridSpotlight = false)
        assertEquals(StudioPlan.Place.Home, StudioPlan.place("Clock", readout))
        assertEquals(StudioPlan.Place.Home, StudioPlan.place("Battery", readout))
        assertEquals(null, StudioPlan.moved("Battery", readout))
    }

    @Test fun aPartWithNothingLeftLeavesTheRail() {
        val parts = StudioPlan.spots.associate { s -> s.id to s.picks.map { it.label } }
        for (layout in listOf("spotlight", "prism")) {
            // As the catalog builds them for this kind of home, then as the table leaves them.
            val built = StudioPlan.spots.associate { s -> s.id to s.picks.filter { SettingsPlan.shows(it.layout, SettingsPlan.homeKind(layout)) }.map { it.label } }
            val live = StudioPlan.live(StudioPlan.arrange(built, home(layout)) { it }).map { it.id }
            assertTrue("$layout has no dock part", "dock" !in live)
            assertTrue(StudioPlan.START in live)
            // The strip still goes round, over the parts that are left.
            val spots = StudioPlan.spots.filter { it.id in live }
            assertEquals(live.first(), StudioPlan.moveSpot(live.last(), 1, spots))
            assertEquals(StudioPlan.START, StudioPlan.moveSpot("dock", 1, spots))
        }
        assertEquals(StudioPlan.spots.size, StudioPlan.live(parts).size)
    }

    @Test fun theIconSourcesAreOneRow() {
        val labels = StudioPlan.spots.flatMap { it.picks }.map { it.label }
        assertTrue("Icon art" in labels)
        for (old in listOf("Icon style", "Icons from", "Art set", "Real art", "Fetch system art", "Rows of icons")) assertTrue("$old is gone", old !in labels)
    }

    /** Whether a row with the id [en] is built with a picture of its options (look, preview or art), read from the source. */
    private fun pictured(en: String): Boolean {
        val dir = listOf("src/main/java/io/github/zahakj/tandem/ui", "app/src/main/java/io/github/zahakj/tandem/ui").map { java.io.File(it) }.first { it.isDirectory }
        val mark = "en = \"" + en + "\""
        return dir.listFiles().orEmpty().filter { it.name.endsWith(".kt") }.any { f ->
            val s = f.readText()
            var at = s.indexOf(mark)
            var found = false
            while (at >= 0 && !found) {
                val from = listOf("choice(", "toggle(", "number(", "SettingRow(").maxOf { s.lastIndexOf(it, at) }
                if (from >= 0) found = Regex("\\b(look|preview|art) = ").containsMatchIn(s.substring(from, at))
                at = s.indexOf(mark, at + 1)
            }
            found
        }
    }

    @Test fun everyRowShowsWhatItDoesOnEveryLayoutThatOffersIt() {
        val dead = ArrayList<String>()
        for (layout in layouts) for (bar in listOf(true, false)) for (en in StudioPlan.offered(home(layout, bar))) {
            val shows = en in StudioPlan.doors || en in StudioPlan.heard || en in StudioPlan.onHome || pictured(en)
            if (!shows) dead += layout + ": " + en
        }
        assertEquals("Rows with nothing to see while they are held", emptyList<String>(), dead)
    }

    @Test fun rowsTheHomeShowsHaveNoNeedOfTheOtherLists() {
        // The three lists are the exceptions, kept honest: a row is in one of them at most, and each is a row of the plan.
        val all = (StudioPlan.spots.flatMap { it.picks } + StudioPlan.share).map { it.label }.toSet()
        val lists = listOf(StudioPlan.doors, StudioPlan.heard, StudioPlan.onHome)
        for (l in lists) assertTrue((l - all).toString(), all.containsAll(l))
        assertEquals(lists.sumOf { it.size }, lists.flatten().toSet().size)
    }

    @Test fun cardCornersIsOfferedOnlyWhereCardsShowIt() {
        for (l in listOf("grid", "list")) assertFalse(l, StudioPlan.offers("Card corners", StudioPlan.State(l)))
        for (l in StudioPlan.layouts - listOf("grid", "list")) assertTrue(l, StudioPlan.offers("Card corners", StudioPlan.State(l)))
    }

    @Test fun theTopBarPointsToTheClockOnlyWhereItIsOffered() {
        // The grid shows its clock and battery itself: nothing points elsewhere. Prism's are on the other screen.
        assertNull(StudioPlan.pointer("topbar", StudioPlan.State("grid")))
        assertNull(StudioPlan.pointer("topbar", StudioPlan.State("grid", gridSpotlight = false)))
        assertNotNull(StudioPlan.pointer("topbar", StudioPlan.State("prism")))
        assertNull(StudioPlan.pointer("topbar", StudioPlan.State("console")))
        assertNull(StudioPlan.pointer("dock", StudioPlan.State("grid")))
    }

    /** With one screen, what shows only on the other one is not offered; everything else is, as before. */
    @Test fun oneScreenOffersWhatShowsOnIt() {
        for (l in StudioPlan.layouts) {
            val two = StudioPlan.State(l)
            val one = two.copy(oneScreen = true)
            val gone = StudioPlan.offered(two) - StudioPlan.offered(one).toSet()
            assertEquals(l, StudioPlan.offered(two).filter { StudioPlan.place(it, two) == StudioPlan.Place.Other && it != "Customize widgets" }, gone)
            assertTrue("$l: Bottom screen", "Bottom screen" in gone)
            // The bottom screen during a game has its door here, and none where there is no such screen.
            assertTrue("$l: In game", "In game" in StudioPlan.offered(two) && "In game" in gone)
        }
    }

    /** The deck on a screen it shares: room for a line of options, and the home still over it. */
    @Test fun theDeckLeavesRoomForTheHome() {
        for (tall in listOf(320, 360, 480, 540, 720)) for (font in listOf(1f, 1.3f)) {
            val deck = StudioFit.deck(androidx.compose.ui.unit.Dp(tall.toFloat()), font).value
            assertTrue("$tall x$font: $deck", deck >= 230f && deck <= tall * 0.75f)
        }
    }

    /** The homes of games have no system's icon: Icon art is there for the folder panel, or for a pack's frames over covers. */
    @Test fun iconArtIsOfferedWhereItShows() {
        val games = listOf("carousel", "list", "spotlight", "stage", "console")
        for (l in StudioPlan.layouts - games.toSet()) assertEquals(l, StudioPlan.Place.Home, StudioPlan.place("Icon art", StudioPlan.State(l)))
        for (l in games) {
            // The Console has it beside the highlighted system, where there is another screen.
            assertEquals(l, if (l == "console") StudioPlan.Place.Other else StudioPlan.Place.Nowhere, StudioPlan.place("Icon art", StudioPlan.State(l)))
            assertFalse(l, StudioPlan.offers("Icon art", StudioPlan.State(l, oneScreen = true)))
            assertEquals(l, StudioPlan.Place.Pages, StudioPlan.place("Icon art", StudioPlan.State(l, folderPanel = true)))
            assertEquals(l, if (l == "spotlight") StudioPlan.Place.Pages else StudioPlan.Place.Home, StudioPlan.place("Icon art", StudioPlan.State(l, packFrames = true)))
        }
    }

    /** What Tandem draws is offered only where a drawing shows: with a set, or on the homes whose tiles wear one. */
    @Test fun drawingsAreOfferedWhereTheyShow() {
        val letters = { l: String -> StudioPlan.State(l, setWorn = false, tilesDrawn = false) }
        for (l in listOf("grid", "console")) {
            assertFalse(l, StudioPlan.offers("Drawings show", letters(l)))
            assertTrue(l, StudioPlan.offers("Drawings show", letters(l).copy(tilesDrawn = true)))
            assertTrue(l, StudioPlan.offers("Drawings show", letters(l).copy(setWorn = true)))
        }
        for (l in listOf("shelves", "orbit", "prism")) assertTrue(l, StudioPlan.offers("Drawings show", letters(l)))
        for (l in listOf("carousel", "list", "spotlight", "stage")) assertFalse(l, StudioPlan.offers("Drawings show", StudioPlan.State(l)))
        assertFalse("beside a system on the other screen", StudioPlan.offers("Drawings show", StudioPlan.State("console", oneScreen = true)))
        for (l in listOf("shelves", "spotlight")) assertFalse(l, StudioPlan.offers("Tiles show", StudioPlan.State(l)))
        assertTrue(StudioPlan.offers("Tiles show", StudioPlan.State("grid")))
    }
}
