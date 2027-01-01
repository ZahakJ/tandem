package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where icon grid tiles sit (GridSlots): gaps, moves, Tidy up and changing the number of rows. */
class GridSlotsTest {
    private val e = GridSlots.EMPTY

    @Test
    fun aPackedOrderFromBeforeSlotsShowsTheSameAtAnyRows() {
        val order = listOf("s:snes", "s:gba", "folder:a", "col:fav")
        val present = listOf("s:snes", "s:gba", "col:fav", "folder:a")
        for (rows in 1..5) assertEquals(order, GridSlots.shown(order, 0, rows, present))
    }

    @Test
    fun anOldArrangementClosesUpOverMissingTilesAsBefore() {
        // Saved before slots (lanes 0): a tile that is gone (a hidden system) leaves no gap, like the packed grid did.
        val order = listOf("s:snes", "s:psx", "s:gba")
        assertEquals(listOf("s:snes", "s:gba"), GridSlots.shown(order, 0, 3, listOf("s:snes", "s:gba")))
    }

    @Test
    fun aMissingTileKeepsItsSlotOncePlaced() {
        val order = listOf("s:snes", "s:psx", "s:gba")
        val shown = GridSlots.shown(order, 3, 3, listOf("s:snes", "s:gba"))
        assertEquals(order, shown)
        assertTrue(GridSlots.free(shown, 1, setOf("s:snes", "s:gba")))
    }

    @Test
    fun newTilesFollowTheLastSlotInDefaultOrder() {
        val order = listOf("a", e, "b")
        assertEquals(listOf("a", e, "b", "c", "d"), GridSlots.shown(order, 2, 2, listOf("c", "a", "b", "d")))
    }

    @Test
    fun aDuplicateKeyOnlyKeepsItsFirstSlot() {
        assertEquals(listOf("a", e, "b"), GridSlots.shown(listOf("a", "a", "b"), 2, 2, listOf("a", "b")))
    }

    @Test
    fun insertAtAnEmptySlot() {
        assertEquals(listOf("a", e, e, e, e, "f"), GridSlots.putAt(listOf("a"), "f", 5))
        assertEquals(listOf("a", "f", "b"), GridSlots.putAt(listOf("a", e, "b"), "f", 1))
        // Already on the grid: it leaves a gap where it was.
        assertEquals(listOf(e, "b", "a"), GridSlots.putAt(listOf("a", "b"), "a", 2))
    }

    @Test
    fun moveIntoAGapLeavesAGapBehind() {
        assertEquals(listOf(e, "b", "a"), GridSlots.move(listOf("a", "b", e), 0, 2))
        // Past the end: the list grows, and nothing trails after the last tile.
        assertEquals(listOf(e, "b", e, e, "a"), GridSlots.move(listOf("a", "b"), 0, 4))
        // Onto a tile: the two trade places.
        assertEquals(listOf("b", "a"), GridSlots.move(listOf("a", "b"), 0, 1))
        // Moving the last tile back drops the empty slots after it.
        assertEquals(listOf("a"), GridSlots.move(listOf(e, e, "a"), 2, 0))
    }

    @Test
    fun removingLeavesAGap() {
        assertEquals(listOf("a", e, "c"), GridSlots.clear(listOf("a", "b", "c"), "b"))
        assertEquals(listOf("a"), GridSlots.clear(listOf("a", "b"), "b"))
    }

    @Test
    fun tidyUpPacksInOrder() {
        assertEquals(listOf("a", "b", "c"), GridSlots.tidy(listOf(e, "a", e, e, "b", "c", e)))
        // Tiles that aren't on the grid are let go.
        assertEquals(listOf("a", "c"), GridSlots.tidy(listOf("a", "gone", e, "c"), setOf("a", "c")))
    }

    @Test
    fun trailingEmptySlotsAreNeverKept() {
        assertEquals(listOf("a", e, "b"), GridSlots.trim(listOf("a", e, "b", e, e)))
        assertFalse(GridSlots.hasGaps(listOf("a", "b", e)))
        assertTrue(GridSlots.hasGaps(listOf("a", e, "b")))
    }

    @Test
    fun moreRowsKeepEachTilesColumnAndRow() {
        // 2 rows: column 0 = a, b; column 1 empty; column 2 = c, -.
        val two = listOf("a", "b", e, e, "c")
        val three = GridSlots.relayout(two, 2, 3)
        assertEquals(listOf("a", "b", e, e, e, e, "c"), three)
    }

    @Test
    fun fewerRowsKeepPositionsWhenTheyFit() {
        // 3 rows with nothing in the bottom row: going to 2 rows keeps every column.
        val three = listOf("a", "b", e, e, e, e, "c", "d")
        assertEquals(listOf("a", "b", e, e, "c", "d"), GridSlots.relayout(three, 3, 2))
    }

    @Test
    fun fewerRowsReflowWhenTilesDontFit() {
        // Something in the bottom row: everything flows in reading order, gaps included.
        val three = listOf("a", "b", "c", e, e, e, "d")
        assertEquals(three, GridSlots.relayout(three, 3, 2))
    }

    @Test
    fun aPackedGridAlwaysFlows() {
        val packed = listOf("a", "b", "c", "d", "e")
        assertEquals(packed, GridSlots.relayout(packed, 2, 3))
        assertEquals(packed, GridSlots.relayout(packed, 3, 1))
    }

    /** Lines of [slots] no item covers any cell of, before the last one used. */
    private fun emptyLines(slots: List<String>, lanes: Int, ext: Map<String, GridSlots.Extent>): List<Int> {
        val own = GridSlots.owners(slots, lanes, ext)
        return (0..own.indexOfLast { it >= 0 } / lanes).filter { l -> (l * lanes until (l + 1) * lanes).all { own.getOrElse(it) { -1 } < 0 } }
    }

    @Test fun aSmallerScreenHasNoEmptyLineBesideWidgets() {
        // A home saved on three rows: three widgets two columns wide one above the other, tiles after them.
        val tiles = List(14) { "t$it" }
        val widgets = listOf("clock", "storage", "memory")
        val ext = widgets.associateWith { GridSlots.Extent(2, 1) }
        val saved = widgets + List(3) { "" } + tiles
        assertEquals("as it was saved on its own screen", saved, GridSlots.shown(saved, 3, 3, widgets + tiles, ext))
        for (lanes in 1..8) for (page in listOf(0, 4)) {
            val now = GridSlots.shown(saved, 3, lanes, widgets + tiles, ext, page)
            assertEquals("nothing lost on $lanes", (widgets + tiles).toSet(), now.filter { it.isNotEmpty() }.toSet())
            assertEquals("no empty line on $lanes, page $page: $now", emptyList<Int>(), emptyLines(now, lanes, ext))
            // Four rows of a home saved on three: the fourth had nothing in it at all.
            val own = GridSlots.owners(now, lanes, ext, page)
            assertEquals("no empty row on $lanes, page $page: $now", emptyList<Int>(), (0 until lanes).filter { lane -> own.indices.none { it % lanes == lane && own[it] >= 0 } })
            assertEquals("the widgets first on $lanes: $now", widgets, now.filter { it in ext })
            assertEquals("the tiles in their order on $lanes: $now", tiles, now.filter { it in tiles })
        }
    }

    @Test fun anArrangementMadeByHandStaysOnMoreRows() {
        // The gap after a was left by hand: every item keeps its line and row on four rows, as without widgets.
        val ext = mapOf("w" to GridSlots.Extent(2, 1))
        val saved = listOf("w", "a", "", "", "b", "c")
        assertEquals(listOf("w", "a", "", "", "", "b", "c"), GridSlots.shown(saved, 3, 4, listOf("w", "a", "b", "c"), ext))
    }

    @Test fun aGapLeftByHandStaysBesideWidgets() {
        val ext = mapOf("w" to GridSlots.Extent(2, 1))
        // w covers slot 3 as well; the gap after b was left by hand.
        val saved = listOf("w", "a", "b", "", "", "c", "d")
        assertEquals(listOf("w", "a", "", "b", "", "c", "d"), GridSlots.shown(saved, 3, 2, listOf("w", "a", "b", "c", "d"), ext))
    }

    @Test
    fun shownAtNewRowsKeepsPlacesAndAddsNewTilesAfter() {
        val stored = listOf("a", e, e, e, "b")
        assertEquals(listOf("a", e, e, e, e, e, "b", "c"), GridSlots.shown(stored, 2, 3, listOf("a", "b", "c")))
    }

    @Test
    fun aNewTileTakesTheSlotOfOneThatNoLongerShows() {
        // A game renamed outside Tandem leaves its old key behind: the new one goes there, not after a gap.
        val stored = listOf("a", "b", "old")
        assertEquals(listOf("a", "b", "new", "c"), GridSlots.shown(stored, 0, 3, listOf("a", "b", "new", "c")).filter { it.isNotEmpty() })
        assertEquals("new", GridSlots.shown(stored, 1, 3, listOf("a", "b", "new"))[2])
    }

    @Test
    fun alwaysAnEmptyColumnAfterTheLastTile() {
        // 5 tiles in 2 rows use 3 columns; one more empty column makes 8 slots.
        assertEquals(8, GridSlots.shownCount(listOf("a", "b", "c", "d", "e"), 2))
        // A screenful at least.
        assertEquals(12, GridSlots.shownCount(listOf("a"), 2, atLeast = 6))
        // Pages of 3 columns: the used page, then a whole empty page.
        assertEquals(12, GridSlots.shownCount(listOf("a", "b", "c"), 2, minEmpty = 3, page = 3))
        assertEquals(0 + 2, GridSlots.shownCount(emptyList(), 2))
    }

    @Test
    fun firstFreeSkipsTilesButNotMissingOnes() {
        val slots = listOf("a", "gone", e, "b")
        assertEquals(1, GridSlots.firstFree(slots, 0, setOf("a", "b")))
        assertEquals(2, GridSlots.firstFree(slots, 0))
        assertEquals(4, GridSlots.firstFree(slots, 3, setOf("a", "b")))
    }

    /** Every item's cells fit the grid and no two items share a cell. */
    private fun assertNoOverlap(slots: List<String>, lanes: Int, ext: Map<String, GridSlots.Extent>) {
        val taken = HashSet<Int>()
        for ((i, k) in slots.withIndex()) {
            if (k.isEmpty()) continue
            val c = GridSlots.cells(i, lanes, GridSlots.extentOf(ext, k, lanes))
            assertTrue("$k at $i runs off the grid", c != null)
            for (x in c!!) assertTrue("$k at $i overlaps cell $x", taken.add(x))
        }
    }

    @Test
    fun droppingATileOnAnotherSwapsThem() {
        assertEquals(listOf("d", "b", "c", "a"), GridSlots.swapInto(listOf("a", "b", "c", "d"), 2, emptyMap(), "a", 3))
        // Onto an empty spot it just moves there.
        assertEquals(listOf(e, "a", "b"), GridSlots.swapInto(listOf("a", e, "b"), 2, emptyMap(), "a", 1))
        // Onto itself nothing changes.
        assertEquals(listOf("a", "b"), GridSlots.swapInto(listOf("a", "b"), 2, emptyMap(), "a", 0))
    }

    @Test
    fun aWidgetDroppedOnTilesSendsThemToTheCellsItLeft() {
        val ext = mapOf("w" to GridSlots.Extent(1, 2))
        val out = GridSlots.swapInto(listOf("w", e, "x", "y"), 2, ext, "w", 2)!!
        assertEquals(listOf("x", "y", "w"), out)
        assertNoOverlap(out, 2, ext)
    }

    @Test
    fun aTileDroppedOnAWidgetSwapsOnlyWhenTheWidgetFits() {
        val ext = mapOf("w" to GridSlots.Extent(1, 2))
        // The widget fits where the tile was: a plain swap.
        val fits = GridSlots.swapInto(listOf("w", e, "a"), 2, ext, "a", 0)!!
        assertEquals(listOf("a", e, "w"), fits)
        assertNoOverlap(fits, 2, ext)
        // It doesn't (the tile sat in the last lane): refused, nothing is pushed along.
        assertEquals(null, GridSlots.swapInto(listOf("w", e, "a", "b"), 2, ext, "b", 0))
    }

    /** 1500 icons: every one has its place, the next free one after them shows, and a widget there is found room. */
    @Test
    fun aLargeLibraryShowsWhole() {
        val icons = (1..1500).map { "g$it" }
        for (lanes in 1..8) for (page in listOf(0, 7)) {
            assertTrue("$lanes lanes, pages of $page", GridSlots.shownCount(icons, lanes, minEmpty = 1, page = page) > 1500)
            assertEquals(1500, GridSlots.firstFit(icons, lanes, emptyMap(), 700, page = page))
        }
        val ext = mapOf("w" to GridSlots.Extent(1, 2))
        val at = GridSlots.firstFit(icons, 4, ext, 700, GridSlots.Extent(1, 2))
        assertEquals(1500, at)
        assertTrue(GridSlots.shownCount(icons + "w", 4, ext = ext) >= 1502)
        assertEquals("nothing is let go", icons.toSet() + "w", GridSlots.tidy(icons + "w", lanes = 4, ext = ext).filter { it.isNotEmpty() }.toSet())
    }

    /** Every game has its tile, however many: with and without widgets, for every number of lanes, in pages or not. */
    @Test
    fun asManyTilesAsGames() {
        for (n in listOf(0, 999, 1000, 1001, 1500, 5000)) {
            val games = (1..n).map { "g$it" }
            for (lanes in 1..8) for (page in listOf(0, 5)) for (ext in listOf(emptyMap(), mapOf("w" to GridSlots.Extent(2, 2), "v" to GridSlots.Extent(9, 9)))) {
                val said = "$n games, $lanes lanes, pages of $page, ${ext.size} widgets"
                // The widgets on top of tiles, and one starting in the last lane, where it can't be whole.
                val saved = if (ext.isEmpty()) games else games.toMutableList().apply { add(minOf(size, lanes - 1), "w"); add(size / 2, "v") }
                val present = games + ext.keys
                val shown = GridSlots.shown(saved, lanes, lanes, present, ext, page)
                whole("shown, $said", shown, present, lanes, ext, page)
                whole("tidied, $said", GridSlots.tidy(shown, present.toSet(), lanes, ext, page), present, lanes, ext, page)
            }
        }
    }

    /** Each of [keys] once in [slots], none over another, and every cell of them within what the grid shows. */
    private fun whole(said: String, slots: List<String>, keys: List<String>, lanes: Int, ext: Map<String, GridSlots.Extent>, page: Int) {
        assertEquals(said, keys.size, slots.count { it.isNotEmpty() })
        assertEquals(said, keys.toSet(), slots.filter { it.isNotEmpty() }.toSet())
        val used = HashSet<Int>()
        val count = GridSlots.shownCount(slots, lanes, page = page, ext = ext)
        for ((i, k) in slots.withIndex()) if (k.isNotEmpty()) for (c in GridSlots.cells(i, lanes, GridSlots.extentOf(ext, k, lanes), page)!!) {
            assertTrue("$said: $k over another", used.add(c))
            assertTrue("$said: $k past the end", c < count)
        }
    }

    /**
     * A home as 0.16.2 saved it: gaps, widgets, folders and a tile placed far out. That version left out everything from
     * slot 1000 on when there were widgets. What was placed stays where it is, and the rest come after it, in order.
     */
    @Test
    fun aHomeSavedWithTilesMissingGetsThemBackAtTheEnd() {
        for (lanes in 3..6) for (page in listOf(0, 7)) for (vertical in listOf(false, true)) {
            if (vertical && page > 0) continue
            val said = "$lanes lanes, pages of $page, ${if (vertical) "up and down" else "sideways"}"
            val ext = mapOf("widget:a" to GridSpan(2, 1), "widget:b" to GridSpan(1, 2), "widget:c" to GridSpan(2, 2)).mapValues { GridSlots.extent(it.value, vertical) }
            val games = (1..1500).map { "game:$it" }
            val full = ArrayList<String>()
            val taken = HashSet<Int>()
            fun put(k: String, from: Int) {
                var at = from
                while (true) {
                    val c = GridSlots.cells(at, lanes, GridSlots.extentOf(ext, k, lanes), page)
                    if (c != null && c.none { it in taken }) { taken += c; while (full.size <= at) full += e; full[at] = k; return }
                    at++
                }
            }
            put("widget:a", 0); put("folder:one", 5); put("widget:b", 40); put("game:1500", 77); put("widget:c", 500); put("folder:two", 990)
            var next = 0
            for (g in games.dropLast(1)) { while (next in taken || next % 11 == 3) next++; put(g, next) }
            val saved = GridSlots.trim(full.take(1000))
            val present = listOf("folder:one", "folder:two") + ext.keys + games
            val missing = present.filter { it !in saved }
            assertTrue("$said: some were left out", missing.size > 400)
            val shown = GridSlots.shown(saved, lanes, lanes, present, ext, page)
            for ((i, k) in saved.withIndex()) assertEquals("$said: slot $i", k, shown[i])
            assertEquals("$said: the rest after it", missing, shown.drop(saved.size).filter { it.isNotEmpty() })
            whole(said, shown, present, lanes, ext, page)
            // And once more from what is saved then: nothing moves any longer.
            assertEquals("$said: again", shown, GridSlots.shown(shown, lanes, lanes, present, ext, page))
        }
    }

    @Test
    fun aDropOutsideTheGridIsRefused() {
        val ext = mapOf("w" to GridSlots.Extent(1, 2))
        assertEquals(null, GridSlots.swapInto(listOf("a", "b"), 2, emptyMap(), "a", -1))
        assertEquals(null, GridSlots.swapInto(listOf("a", "b"), 2, emptyMap(), "a", 2 + GridSlots.BEYOND))
        // A two-wide widget can't start in the last lane.
        assertEquals(null, GridSlots.swapInto(listOf("w", e, "a"), 2, ext, "w", 3))
        // Not on the grid at all.
        assertEquals(null, GridSlots.swapInto(listOf("a"), 2, emptyMap(), "z", 0))
    }

    @Test
    fun aKeyNotShownGivesUpItsSlotToASwap() {
        assertEquals(listOf("a"), GridSlots.swapInto(listOf("gone", "a"), 2, emptyMap(), "a", 0, setOf("a")))
    }
}
