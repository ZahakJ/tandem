package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatsTest {
    private fun trophy(have: Long, goal: Long, earned: Boolean = have >= goal) = Feat("t:x", FeatFrom.Tandem, "T", "d", earned, have = have, goal = goal)
    private fun item(id: String, earned: Boolean = false, holders: Int = 0, missable: Boolean = false, at: Long = 0) = FeatItem(id, "A $id", "d", earned, at, holders, missable)

    @Test fun withinReachStartsAtFourFifthsAndNotBefore() {
        assertTrue(Feats.near(trophy(80, 100)))
        assertFalse(Feats.near(trophy(79, 100)))
        assertFalse("earned is not within reach, it is there", Feats.near(trophy(100, 100)))
        assertFalse(Feats.near(trophy(0, 1)))
    }

    @Test fun inAGameWithinReachIsThreeOrFewerLeft() {
        fun game(locked: Int) = Feats.ofGame(FeatFrom.Retro, "snes/a", "A", 0, (1..10).map { item("$it", earned = it > locked) }).first { !it.earned }
        assertTrue(Feats.near(game(1)))
        assertTrue(Feats.near(game(3)))
        assertFalse(Feats.near(game(4)))
    }

    @Test fun thePercentIsRoundedDownAndSaysNothingWithoutPlayers() {
        fun f(holders: Int, players: Int) = Feat("r", FeatFrom.Retro, "a", "d", false, game = "g", holders = holders, players = players)
        assertEquals(31, Feats.percent(f(319, 1000)))
        assertEquals("under one in a hundred", 0, Feats.percent(f(9, 1000)))
        assertEquals(1, Feats.percent(f(10, 1000)))
        assertEquals(100, Feats.percent(f(1200, 1000)))
        assertNull(Feats.percent(f(5, 0)))
        assertNull("nobody holds it: no percent to boast of", Feats.percent(f(0, 1000)))
    }

    @Test fun whatIsLeftToGoNeverGoesBelowNothing() {
        assertEquals(4L, Feats.toGo(trophy(96, 100)))
        assertEquals(0L, Feats.toGo(trophy(120, 100)))
    }

    @Test fun aGamesAchievementsKnowHowManyAreLeft() {
        val g = Feats.ofGame(FeatFrom.Steam, "steam/a", "A", 50, listOf(item("1", earned = true), item("2"), item("3")))
        assertEquals(listOf(2, 2, 2), g.map { it.left })
        assertEquals(3, g[0].inGame)
        assertEquals(1f / 3, g[1].progress, 0.001f)
        assertEquals(1f, g[0].progress, 0f)
    }

    @Test fun closestShowsOneOfEachGameAndTheNearestFirst() {
        val far = Feats.ofGame(FeatFrom.Retro, "snes/far", "Far", 100, (1..10).map { item("$it", holders = it) })
        val nearly = Feats.ofGame(FeatFrom.Retro, "snes/near", "Near", 100, listOf(item("a", earned = true), item("b", earned = true), item("c", holders = 5), item("d", holders = 60)))
        val all = far + nearly + trophy(96, 100) + trophy(100, 100)
        val list = Feats.list(all, FeatView.Closest, null)
        assertEquals(listOf("t:x", "r:snes/near:d", "r:snes/far:10"), list.map { it.key })
        assertTrue(list.none { it.earned })
    }

    @Test fun aMissableOneLeadsItsGameWhenBothAreAsFar() {
        val g = Feats.ofGame(FeatFrom.Retro, "snes/a", "A", 100, listOf(item("common", holders = 90), item("rare", holders = 2, missable = true)))
        assertEquals("r:snes/a:rare", Feats.list(g, FeatView.Closest, null).single().key)
    }

    @Test fun allPutsTheEarnedFirstNewestFirst() {
        val g = Feats.ofGame(FeatFrom.Retro, "snes/a", "A", 0, listOf(item("old", earned = true, at = 10), item("new", earned = true, at = 20), item("open")))
        assertEquals(listOf("r:snes/a:new", "r:snes/a:old", "r:snes/a:open"), Feats.list(g, FeatView.All, null).map { it.key })
    }

    @Test fun lockedAndMissableKeepOnlyWhatTheySay() {
        val g = Feats.ofGame(FeatFrom.Retro, "snes/a", "A", 0, listOf(item("1", earned = true, missable = true), item("2", missable = true), item("3")))
        assertEquals(listOf("r:snes/a:2", "r:snes/a:3"), Feats.list(g, FeatView.Locked, null).map { it.key })
        assertEquals(listOf("r:snes/a:2"), Feats.list(g, FeatView.Missable, null).map { it.key })
    }

    @Test fun aSourceShowsOnlyItsOwn() {
        val all = Feats.ofGame(FeatFrom.Retro, "snes/a", "A", 0, listOf(item("1"))) + Feats.ofGame(FeatFrom.Steam, "steam/b", "B", 0, listOf(item("1"))) + trophy(1, 10)
        assertEquals(listOf(FeatFrom.Steam), Feats.list(all, FeatView.All, FeatFrom.Steam).map { it.from })
        assertEquals(3, Feats.list(all, FeatView.All, null).size)
        assertTrue(Feats.list(emptyList(), FeatView.Closest, null).isEmpty())
    }

    @Test fun aCrownOnlyForAGameWithAllOfThem() {
        val done = Feats.ofGame(FeatFrom.Retro, "snes/done", "D", 0, listOf(item("1", earned = true), item("2", earned = true)))
        val open = Feats.ofGame(FeatFrom.Retro, "snes/open", "O", 0, listOf(item("1", earned = true), item("2")))
        assertEquals(setOf("snes/done"), Feats.crowned(done + open + trophy(1, 1)))
    }

    @Test fun tandemsTrophiesComeAcrossWithTheirCountAndDay() {
        val facts = TrophyFacts(listOf(GameMeta(playSeconds = 96 * 3600L, playCount = 3)), emptyList(), 1)
        val feats = Feats.tandem(TrophyList.withMaster, facts, mapOf("hour" to 5L)) { it.id to "" }
        val hundred = feats.first { it.key == "t:hundred-hours" }
        assertEquals(96 * 3600L, hundred.have)
        assertTrue(hundred.seconds)
        assertFalse(hundred.best)
        assertTrue(Feats.near(hundred))
        assertEquals(4 * 3600L, Feats.toGo(hundred))
        assertTrue(feats.first { it.key == "t:marathon" }.best)
        assertEquals(5L, feats.first { it.key == "t:hour" }.earnedAt)
    }

    @Test fun finishedGamesAreAViewOfTheirOwnAndInNoOtherCount() {
        val old = Feats.finished("snes/a", "Alder", "Finished", 1_000, completed = false)
        val late = Feats.finished("snes/b", "Birch", "Completed", 2_000, completed = true)
        val undated = Feats.finished("snes/c", "Cedar", "Finished", 0, completed = false)
        val game = Feats.ofGame(FeatFrom.Retro, "snes/a", "Alder", 10, listOf(item("1", earned = true)))
        val all = listOf(undated, old, late) + game + trophy(100, 100)
        assertEquals(listOf("Birch", "Alder", "Cedar"), Feats.list(all, FeatView.Finished, null).map { it.title })
        assertEquals("the source filter says nothing about finished games", 3, Feats.list(all, FeatView.Finished, FeatFrom.Steam).size)
        for (v in listOf(FeatView.All, FeatView.Closest, FeatView.Locked, FeatView.Missable)) assertTrue(Feats.list(all, v, null).none { it.finished })
        assertEquals(TrophyTier.Platinum, late.tier)
        assertEquals(TrophyTier.Gold, old.tier)
        assertEquals("a finished game alone crowns nothing", setOf("snes/a"), Feats.crowned(all))
        assertTrue(Feats.crowned(listOf(late)).isEmpty())
    }
}
