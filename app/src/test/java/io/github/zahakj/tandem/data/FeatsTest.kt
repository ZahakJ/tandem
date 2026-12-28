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

    @Test fun twoAlikeInEverythingStillHaveAKeyEach() {
        // One title, one second, one id: what a service sent once and the page crashed on.
        val twice = Feats.ofGame(FeatFrom.Retro, "snes/a", "A", 0, listOf(item("1", earned = true, at = 5), item("1", earned = true, at = 5), item("2")))
        val all = Feats.unique(twice + twice)
        assertEquals(6, all.size)
        assertEquals(all.size, all.map { it.key }.toSet().size)
        assertEquals("a first one keeps its own", "r:snes/a:1", all.first().key)
        assertEquals(all.map { it.key }, Feats.unique(all).map { it.key })
    }
}
