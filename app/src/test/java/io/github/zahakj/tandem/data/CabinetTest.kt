package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.RaUnlocks
import io.github.zahakj.tandem.RetroAchievements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CabinetTest {
    private fun item(id: String, at: Long = 0, holders: Int = 0, missable: Boolean = false, secret: Boolean = false) =
        FeatItem(id, "T $id", "d", at > 0, at, holders, missable, secret = secret)

    /** A game with [earned] of [total], the first earned first. */
    private fun game(name: String, earned: Int, total: Int, from: FeatFrom = FeatFrom.Retro) =
        Feats.ofGame(from, "snes/$name", name, 1000, (1..total).map { item("$it", at = if (it <= earned) it * 10L else 0, holders = if (it <= earned) 900 else total - it + 1) })

    private fun of(all: List<Feat>, by: ShelvesBy = ShelvesBy.Played, played: Map<String, Long> = emptyMap()) = Cabinet.of(Feats.unique(all), by, played, "Tandem")

    @Test fun aShelfHasTheEarnedFirstThenTheLikeliest() {
        val s = of(Feats.ofGame(FeatFrom.Retro, "g", "G", 100, listOf(item("rare", holders = 2), item("late", at = 20), item("common", holders = 80), item("early", at = 10)))).shelves.single()
        assertEquals(listOf("T early", "T late", "T common", "T rare"), s.feats.map { it.title })
        assertEquals(2, s.start)
        assertEquals("T common", s.next?.title)
        assertEquals(listOf("T late", "T early", "T common", "T rare"), s.tab(ShelfTab.All).map { it.title })
        assertEquals(listOf("T late", "T early"), s.tab(ShelfTab.Earned).map { it.title })
    }

    @Test fun onlyWhatTheSourceCallsMissableIsAndOnlyWhileItIsLeft() {
        val s = of(Feats.ofGame(FeatFrom.Retro, "g", "G", 0, listOf(item("a", missable = true), item("b"), item("c", at = 5, missable = true)))).shelves.single()
        assertEquals(listOf("T a"), s.tab(ShelfTab.Missable).map { it.title })
    }

    @Test fun theThreeOrdersOfTheShelves() {
        val all = game("half", 5, 10) + game("done", 8, 8) + game("fresh", 0, 2) + game("nearly", 9, 10) + Feat("t:hour", FeatFrom.Tandem, "Hour", "", true, have = 1, goal = 1)
        val played = mapOf("snes/fresh" to 40L, "snes/half" to 30L, "snes/done" to 20L)
        fun names(by: ShelvesBy) = of(all, by, played).shelves.map { it.title }
        assertEquals("never played comes last, Tandem's own after that", listOf("fresh", "half", "done", "nearly", "Tandem"), names(ShelvesBy.Played))
        assertEquals(listOf("nearly", "done", "half", "fresh", "Tandem"), names(ShelvesBy.Earned))
        assertEquals("done has nothing near, and one not begun is far", listOf("nearly", "half", "fresh", "done", "Tandem"), names(ShelvesBy.Nearest))
    }

    @Test fun oneGameInBothServicesIsTwoShelves() {
        val c = of(game("a", 1, 3) + game("a", 2, 3, FeatFrom.Steam))
        assertEquals(2, c.shelves.size)
        assertEquals(2, c.shelves.map { it.key }.toSet().size)
    }

    @Test fun keptToOneSourceWhileItHasAny() {
        val all = game("A", 1, 3) + game("B", 2, 4, FeatFrom.Steam)
        assertEquals(setOf(FeatFrom.Steam), Cabinet.from(all, FeatFrom.Steam).map { it.from }.toSet())
        assertEquals(all, Cabinet.from(all, null))
        assertEquals("one with nothing leaves the page as it is", all, Cabinet.from(all, FeatFrom.Tandem))
    }

    @Test fun withinReachNeedsAReason() {
        assertTrue(of(game("begun", 1, 10)).reach.isEmpty())
        assertEquals("the last ones of a game", 1, of(game("nearly", 8, 10)).reach.size)
        assertTrue("three to a game and none of them earned is no reason", of(game("small", 0, 3)).reach.isEmpty())
        val common = Feats.ofGame(FeatFrom.Retro, "g", "G", 100, listOf(item("1", at = 1)) + (2..9).map { item("$it", holders = if (it == 5) 64 else 3) })
        assertEquals(listOf("T 5"), of(common).reach.map { it.title })
        val hidden = Feats.ofGame(FeatFrom.Steam, "g", "G", 100, listOf(item("1", at = 1), item("2", holders = 90, secret = true)))
        assertTrue("a secret one is not pointed at", of(hidden).reach.isEmpty())
    }

    @Test fun everyListHoldsEachTrophyOnce() {
        val twin = FeatItem("7", "Twin", "d", true, 50)
        val c = of(game("a", 9, 10) + game("b", 0, 1) + game("c", 200, 200) + Feats.ofGame(FeatFrom.Retro, "d", "D", 0, listOf(twin, twin, item("8"))))
        for (l in listOf(c.reach, c.latest, c.closest) + c.shelves.flatMap { s -> ShelfTab.entries.map { s.tab(it) } }) assertEquals(l.size, l.map { it.key }.toSet().size)
        assertTrue(c.closest.none { it.earned })
        assertTrue(c.latest.zipWithNext().all { (a, b) -> a.earnedAt >= b.earnedAt })
        assertEquals(c.shelves.sumOf { it.total }, c.total)
    }

    @Test fun nothingAndAllAndOne() {
        assertTrue(of(emptyList()).shelves.isEmpty())
        val done = of(game("done", 3, 3)).shelves.single()
        assertTrue(done.done)
        assertEquals("the newest", 2, done.start)
        assertNull(done.next)
        assertTrue(of(game("done", 3, 3)).closest.isEmpty())
        assertEquals(0, of(game("one", 0, 1)).shelves.single().start)
    }

    @Test fun aLongRowSaysWhatIsBeyondIt() {
        for (total in listOf(1, 2, 3, 11, 12, 13, 14, 25, 60, 200)) for (slots in listOf(3, 5, 12, 24)) {
            var last = -1
            for (at in 0 until total) {
                val p = Cabinet.part(total, at, slots)
                val what = "$at of $total in $slots: $p"
                assertEquals(what, total, p.before + p.count + p.after)
                assertEquals(what, p.first, p.before)
                assertTrue(what, at in p.first until p.first + p.count)
                assertTrue(what, p.slots <= slots)
                assertTrue(what, p.slot(at) in 0 until p.slots)
                assertTrue("never '+1' where the one itself would stand: $what", total <= slots || p.before != 1 && p.after != 1)
                assertTrue("only ever on: $what", p.first >= last)
                last = p.first
            }
        }
    }

    @Test fun onlyWhatWasEarnedDuringTheGameIsNew() {
        fun a(id: Int, at: String) = RetroAchievements.Achievement("A$id", "", 5, "", at.isNotBlank(), false, id, id = id, earnedAt = at)
        val start = java.time.Instant.parse("2026-05-01T10:00:00Z").toEpochMilli()
        val p = RetroAchievements.Progress(1, "G", 4, 3, false, listOf(a(1, "2026-04-30 10:00:00"), a(2, "2026-05-01 10:20:00"), a(3, "2026-05-01 10:05:00"), a(4, "")))
        assertEquals(listOf(3, 2), RaUnlocks.fresh(p, start, emptySet()).map { it.id })
        assertEquals("told once", listOf(2), RaUnlocks.fresh(p, start, setOf(3)).map { it.id })
        assertFalse(RaUnlocks.fresh(p, start, emptySet()).any { !it.earned })
    }
}
