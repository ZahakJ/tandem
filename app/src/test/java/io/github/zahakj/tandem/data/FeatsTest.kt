package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.RaUnlocks
import io.github.zahakj.tandem.RetroAchievements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatsTest {
    private fun item(id: String, at: Long = 0, holders: Int = 0, missable: Boolean = false, secret: Boolean = false, points: Int = 0) =
        FeatItem(id, "T $id", "d", at > 0, at, holders, missable, secret = secret, points = points)

    /** A game with [earned] of [total], the first earned first. */
    private fun game(name: String, earned: Int, total: Int, from: FeatFrom = FeatFrom.Retro, day: Long = 10) =
        Feats.ofGame(from, "snes/$name", name, 1000, (1..total).map { item("$it", at = if (it <= earned) it * day else 0, holders = if (it <= earned) 900 else total - it + 1) })

    private fun of(all: List<Feat>, by: FeatSort = FeatSort.Played, played: Map<String, Long> = emptyMap()) = Feats.games(Feats.unique(all), by, played)

    @Test fun thePercentIsRoundedDownAndSaysNothingWithoutPlayers() {
        fun f(holders: Int, players: Int) = Feat("r", FeatFrom.Retro, "a", "d", false, game = "g", holders = holders, players = players)
        assertEquals(31, Feats.percent(f(319, 1000)))
        assertEquals("under one in a hundred", 0, Feats.percent(f(9, 1000)))
        assertEquals(1, Feats.percent(f(10, 1000)))
        assertEquals(100, Feats.percent(f(1200, 1000)))
        assertNull(Feats.percent(f(5, 0)))
        assertNull("nobody holds it: no percent to boast of", Feats.percent(f(0, 1000)))
    }

    @Test fun aGamesAchievementsKnowHowManyAreLeft() {
        val g = Feats.ofGame(FeatFrom.Steam, "steam/a", "A", 50, listOf(item("1", at = 1), item("2"), item("3")))
        assertEquals(listOf(2, 2, 2), g.map { it.left })
        assertEquals(3, g[0].inGame)
        assertEquals(1f / 3, g[1].progress, 0.001f)
        assertEquals(1f, g[0].progress, 0f)
    }

    @Test fun twoAlikeInEverythingStillHaveAKeyEach() {
        // One title, one second, one id: what a service sent once and the page crashed on.
        val twice = Feats.ofGame(FeatFrom.Retro, "snes/a", "A", 0, listOf(item("1", at = 5), item("1", at = 5), item("2")))
        val all = Feats.unique(twice + twice)
        assertEquals(6, all.size)
        assertEquals(all.size, all.map { it.key }.toSet().size)
        assertEquals("a first one keeps its own", "r:snes/a:1", all.first().key)
        assertEquals(all.map { it.key }, Feats.unique(all).map { it.key })
    }

    @Test fun aGameHasTheEarnedFirstThenTheLikeliest() {
        val g = of(Feats.ofGame(FeatFrom.Retro, "g", "G", 100, listOf(item("rare", holders = 2, points = 5), item("late", at = 20, holders = 40, points = 25), item("common", holders = 80, points = 10), item("early", at = 10, holders = 90)))).games.single()
        fun names(v: FeatView, o: FeatOrder = FeatOrder.Likeliest) = g.view(v, o).map { it.title }
        assertEquals(listOf("T early", "T late", "T common", "T rare"), g.feats.map { it.title })
        assertEquals("T common", g.next?.title)
        assertEquals(listOf("T common", "T rare"), names(FeatView.Closest))
        assertEquals(listOf("T late", "T early", "T common", "T rare"), names(FeatView.All))
        assertEquals("the newest first", listOf("T late", "T early"), names(FeatView.Earned))
        assertEquals(listOf("T rare", "T late", "T common", "T early"), names(FeatView.All, FeatOrder.Rarest))
        assertEquals(listOf("T late", "T common", "T rare", "T early"), names(FeatView.All, FeatOrder.Points))
        assertEquals("as the service lists them", listOf("T rare", "T late", "T common", "T early"), names(FeatView.All, FeatOrder.Own))
        assertEquals(40, g.points)
        assertEquals(25, g.pointsEarned)
    }

    @Test fun onlyWhatTheSourceCallsMissableIsAndOnlyWhileItIsLeft() {
        val g = of(Feats.ofGame(FeatFrom.Retro, "g", "G", 0, listOf(item("a", missable = true), item("b"), item("c", at = 5, missable = true)))).games.single()
        assertEquals(listOf("T a"), g.view(FeatView.Missable).map { it.title })
        assertFalse("Steam does not say", FeatView.Missable in of(game("s", 1, 2, FeatFrom.Steam)).games.single().views)
    }

    @Test fun theOrdersOfTheGames() {
        val all = game("half", 5, 10) + game("done", 8, 8) + game("fresh", 0, 2) + game("nearly", 9, 10, day = 100)
        val played = mapOf("snes/fresh" to 40L, "snes/half" to 30L, "snes/done" to 20L)
        fun names(by: FeatSort) = of(all, by, played).games.map { it.title }
        assertEquals("never played comes last", listOf("fresh", "half", "done", "nearly"), names(FeatSort.Played))
        assertEquals(listOf("nearly", "done", "half", "fresh"), names(FeatSort.Earned))
        assertEquals("done has nothing near, and one not begun is far", listOf("nearly", "half", "fresh", "done"), names(FeatSort.Nearest))
        assertEquals(listOf("nearly", "done", "half", "fresh"), names(FeatSort.Latest))
    }

    @Test fun theLatestGoAcrossTheGamesDayByDay() {
        val d = 86_400_000L
        val all = of(
            Feats.ofGame(FeatFrom.Retro, "a", "A", 0, listOf(item("1", at = 9 * d + 5), item("2", at = 7 * d), item("3"))) +
                Feats.ofGame(FeatFrom.Steam, "b", "B", 0, listOf(item("4", at = 9 * d + 9), item("5", at = 9 * d + 1), item("6", at = 0).copy(earned = true))),
        ).latest
        assertEquals(listOf("T 4", "T 1", "T 5", "T 2", "T 6"), all.map { it.title })
        assertEquals("a line over each day, and one over what nobody dated", listOf(0, 3, 4), Feats.days(all, java.time.ZoneOffset.UTC))
        assertEquals(emptyList<Int>(), Feats.days(emptyList(), java.time.ZoneOffset.UTC))
    }

    @Test fun oneGameInBothServicesIsTwo() {
        val c = of(game("a", 1, 3) + game("a", 2, 3, FeatFrom.Steam))
        assertEquals(2, c.games.map { it.key }.toSet().size)
        assertEquals(3, c.earned)
        assertEquals(6, c.total)
    }

    @Test fun keptToOneSourceWhileItHasAny() {
        val all = game("A", 1, 3) + game("B", 2, 4, FeatFrom.Steam)
        assertEquals(setOf(FeatFrom.Steam), Feats.from(all, FeatFrom.Steam).map { it.from }.toSet())
        assertEquals(all, Feats.from(all, null))
        assertEquals("one with nothing leaves the page as it is", game("A", 1, 3), Feats.from(game("A", 1, 3), FeatFrom.Steam))
    }

    @Test fun theNextOneIsNotOneItsGameHides() {
        val g = of(Feats.ofGame(FeatFrom.Steam, "g", "G", 100, listOf(item("1", at = 1), item("2", holders = 90, secret = true), item("3", holders = 4)))).games.single()
        assertEquals("T 3", g.next?.title)
        val only = of(Feats.ofGame(FeatFrom.Steam, "g", "G", 100, listOf(item("2", holders = 90, secret = true)))).games.single()
        assertEquals("unless nothing else is left", "T 2", only.next?.title)
    }

    /** Beside how far the story is, no step still to come is named: the likeliest next one often is one. */
    @Test fun aStepOfTheStoryIsNotNamed() {
        fun id(f: Feat?) = f?.key?.substringAfterLast(':')
        val step = item("The harbour burns", holders = 90).copy(story = true)
        val s = of(Feats.ofGame(FeatFrom.Retro, "g", "G", 100, listOf(item("a", at = 5), step, item("lamps", holders = 40)))).games.single()
        assertEquals("the page of all games names none either", "lamps", id(s.next))
        assertEquals("lamps", id(s.nextOutsideStory))
        assertEquals("the row leads to the one it names", "lamps", id(s.landing))
        assertEquals("nor what is next of all games", listOf("lamps"), Feats.closest(listOf(s)).map(::id))
        assertEquals("its own list has it, first as ever", "The harbour burns", id(s.view(FeatView.Closest).first()))
        val storyLeft = of(Feats.ofGame(FeatFrom.Retro, "g", "G", 100, listOf(item("a", at = 5), step))).games.single()
        assertEquals(null, storyLeft.nextOutsideStory)
        assertEquals("only the story is left: the newest earned", "a", id(storyLeft.landing))
        assertEquals(null, of(Feats.ofGame(FeatFrom.Retro, "g", "G", 100, listOf(step))).games.single().landing)
    }

    @Test fun nothingAndAllAndEveryListHoldsEachOnce() {
        assertTrue(of(emptyList()).games.isEmpty())
        val done = of(game("done", 3, 3))
        assertTrue(done.games.single().done)
        assertNull(done.games.single().next)
        assertTrue(done.closest.isEmpty())
        val twin = FeatItem("7", "Twin", "d", true, 50)
        val c = of(game("a", 9, 10) + game("b", 0, 1) + game("c", 200, 200) + Feats.ofGame(FeatFrom.Retro, "d", "D", 0, listOf(twin, twin, item("8"))))
        for (l in listOf(c.closest) + c.games.flatMap { g -> g.views.map { g.view(it) } }) assertEquals(l.size, l.map { it.key }.toSet().size)
        assertTrue(c.closest.none { it.earned })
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
