package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRowsTest {
    private fun ids(rows: List<RowSpec>) = rows.map { it.id }
    private val backlog = RowSpec("row-1", of = "backlog")
    private val rule = RowSpec("row-2", rule = SmartRule(genres = listOf("Puzzle")))

    /** Every home that could be chosen before shows the same rows in the same order, and is kept as it was. */
    @Test fun existingHomesAreIdentical() {
        val old = listOf(
            listOf("continue", "systems", "collections"), listOf("systems", "continue", "collections"), listOf("systems", "collections", "continue"),
            listOf("continue", "systems"), listOf("systems", "collections"), listOf("systems"),
        )
        for (sections in old) {
            val look = Look(homeSections = sections)
            assertEquals(sections, ids(HomeRows.shown(look)))
            assertTrue(HomeRows.shown(look).none { it.own })
            assertEquals("putting it back changes nothing", look, HomeRows.put(look, HomeRows.all(look)))
        }
        // As before, an empty list is the systems alone.
        assertEquals(listOf("systems"), ids(HomeRows.shown(Look(homeSections = emptyList()))))
    }

    /** With Tandem's rows alone only the old field is written, so an older version reads the same home. */
    @Test fun tandemsRowsStayInTheOldField() {
        val look = HomeRows.put(Look(), HomeRows.moved(HomeRows.all(Look()), "collections", -2))
        assertEquals(listOf("collections", "continue", "systems"), look.homeSections)
        assertTrue(look.homeRows.isEmpty())
        val own = HomeRows.put(look, HomeRows.added(HomeRows.all(look), backlog))
        assertEquals(listOf("collections", "continue", "systems"), own.homeSections)
        assertEquals(4, own.homeRows.size)
        // The last own row gone, the new field is empty again.
        assertEquals(look, HomeRows.put(own, HomeRows.removed(HomeRows.all(own), "row-1")))
    }

    @Test fun anyOrderAndAnyRowHidden() {
        var rows = HomeRows.all(Look())
        rows = HomeRows.toggled(rows, "systems")
        assertEquals(listOf("continue", "collections", "systems"), ids(rows))
        assertTrue(rows.last().hidden)
        rows = HomeRows.toggled(rows, "continue")
        assertEquals(listOf("collections"), HomeRows.put(Look(), rows).homeSections)
        // The last one stays, hidden or taken away.
        assertSame(rows, HomeRows.toggled(rows, "collections"))
        // The one last hidden comes first among them, and a row shown again goes after the others.
        assertEquals(listOf("collections", "continue", "systems"), ids(rows))
        assertEquals(listOf("collections", "systems", "continue"), ids(HomeRows.toggled(rows, "systems")))
    }

    @Test fun onlyOwnRows() {
        var rows = HomeRows.added(HomeRows.all(Look()), backlog)
        for (id in HomeRows.BUILT_IN) rows = HomeRows.toggled(rows, id)
        assertSame(rows, HomeRows.toggled(rows, "row-1"))
        assertSame(rows, HomeRows.removed(rows, "row-1"))
        val look = HomeRows.put(Look(), rows)
        assertEquals(listOf("row-1"), ids(HomeRows.shown(look)))
        // What an older version reads still shows something.
        assertEquals(Look().homeSections, look.homeSections)
        assertEquals(4, HomeRows.all(look).size)
    }

    @Test fun movingStopsAtTheEndsAndLeavesHiddenRowsBehind() {
        val rows = HomeRows.toggled(HomeRows.added(HomeRows.all(Look()), backlog), "systems")
        assertEquals(listOf("continue", "collections", "row-1", "systems"), ids(rows))
        assertEquals(listOf("continue", "row-1", "collections", "systems"), ids(HomeRows.moved(rows, "row-1", -1)))
        assertSame(rows, HomeRows.moved(rows, "row-1", 1))
        assertSame(rows, HomeRows.moved(rows, "continue", -1))
        assertSame(rows, HomeRows.moved(rows, "systems", -1))
        assertSame(rows, HomeRows.moved(rows, "gone", 1))
    }

    @Test fun twelveRowsAtMostEachWithItsOwnId() {
        var rows = HomeRows.all(Look())
        repeat(20) { rows = HomeRows.added(rows, RowSpec(HomeRows.newId(rows), of = "fav")) }
        assertEquals(HomeRows.MAX, rows.size)
        assertEquals(rows.size, ids(rows).distinct().size)
    }

    @Test fun aLookFileCarriesNothingOfThePlayers() {
        val rows = HomeRows.BUILT_IN.map { RowSpec(it) } + listOf(
            backlog.copy(name = "For the train"), rule, RowSpec("row-3", of = "s:gba"), RowSpec("row-4", of = "genre:Puzzle"),
            RowSpec("row-5", of = "smart:abc"), RowSpec("row-6", of = "own:mine"), RowSpec("row-7", of = "genre:Aunt Jo's folder"),
            RowSpec("row-8", rule = SmartRule(regex = true, pattern = "x")), RowSpec("row-9", rule = SmartRule(statuses = listOf("own:mine"))),
        )
        val out = HomeRows.shared(rows)
        assertEquals(HomeRows.BUILT_IN + listOf("row-1", "row-2", "row-3", "row-4"), ids(out))
        assertTrue(out.all { it.name.isEmpty() })
        assertEquals(out, HomeRows.sanitized(out))
    }

    @Test fun aLookFileIsNotTrusted() {
        assertNull("nothing to show", HomeRows.sanitized(listOf(RowSpec("continue", hidden = true), backlog.copy(hidden = true))))
        assertNull("no own row: the old field says it", HomeRows.sanitized(listOf(RowSpec("systems"))))
        assertNull(HomeRows.sanitized(listOf(RowSpec("../x", of = "fav"), RowSpec("row-1", of = "fav\u0000"))))
        val got = HomeRows.sanitized(List(30) { RowSpec("row-${it % 14}", of = "fav", most = 9999) })!!
        assertTrue(got.size <= HomeRows.MAX && ids(got).distinct().size == got.size && got.all { it.most == 30 })
    }
}
