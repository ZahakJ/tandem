package io.github.zahakj.tandem.access

import android.media.AudioAttributes
import io.github.zahakj.tandem.access.GameLevel.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The game in front alone is turned down, and always gets its own sound back. */
class GameLevelTest {
    private val game = "org.azahar_emu.azahar"
    private val other = "app.gamenative"
    private class One(val key: Int, val usage: Int = AudioAttributes.USAGE_GAME) { var level = 1f; var sent = 0; var deaf = false }
    private val apps = HashMap(mapOf(game to 10_101, other to 10_102))
    private val plays = HashMap<Int, MutableList<One>>().apply { put(10_101, mutableListOf(One(1), One(2))); put(10_102, mutableListOf(One(3))); put(10_103, mutableListOf(One(4))) }
    private var places = HashMap(mapOf(game to Place.Front))
    private var mode = 0
    private var awake = true
    private var broken = false
    private var tells = true
    private var news: (() -> Unit)? = null
    private val level = GameLevel(object : GameLevel.Device {
        override fun number(pkg: String) = apps[pkg]
        override fun players(number: Int): List<GameLevel.Player> { check(!broken); return plays[number].orEmpty().map { o -> GameLevel.Player(o.key, o.usage) { check(!o.deaf); o.sent++; o.level = it } } }
        override fun tells() = tells
        override fun mode() = mode
        override fun awake() = awake
        override fun place(pkg: String) = places[pkg] ?: Place.Gone
        override fun listen(news: (() -> Unit)?) { this@GameLevelTest.news = news }
    })
    private fun levels(number: Int = 10_101) = plays[number].orEmpty().map { it.level }
    private fun seconds(n: Int) = repeat(n) { level.look(second = true) }

    @Test fun downAndBack() {
        assertTrue(level.ask(1, game, 0.4f)); assertEquals(listOf(0.4f, 0.4f), levels()); assertEquals(0.4f, level.of(game)); assertTrue(level.holds)
        assertTrue(level.ask(1, game, 0f)); assertEquals(listOf(0f, 0f), levels())
        assertTrue(level.ask(1, game, 1f)); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds); assertEquals(null, news)
    }

    @Test fun nobodyElse() {
        // Behind, not installed (or shared, or Android's own), and no name of an app at all.
        for (p in listOf(other, "com.android.settings", "", "a.b;c", "$game ")) assertFalse(p, level.ask(1, p, 0f))
        for (v in listOf(-0.1f, 1.1f, Float.NaN, Float.POSITIVE_INFINITY)) assertFalse("$v", level.ask(1, game, v))
        assertFalse(level.holds)
        level.ask(1, game, 0f); seconds(3)
        assertEquals(listOf(1f), levels(10_102)); assertEquals(listOf(1f), levels(10_103))
    }

    @Test fun behindSomethingElseItHasItsOwnSound() {
        level.ask(1, game, 0.2f)
        places[game] = Place.Behind; seconds(1); assertEquals(listOf(1f, 1f), levels())
        places[game] = Place.Front; seconds(1); assertEquals(listOf(0.2f, 0.2f), levels())
        // Asleep nothing is in front.
        awake = false; places[game] = Place.Behind; seconds(1); assertEquals(listOf(0.2f, 0.2f), levels())
    }

    @Test fun nothingPilesUpInAGameThatIsPausedAsleep() {
        level.ask(1, game, 0.2f); awake = false; seconds(1)
        val sent = plays[10_101]!!.map { it.sent }
        seconds(1_000); assertEquals(sent, plays[10_101]!!.map { it.sent })
        plays[10_101]!! += One(9); seconds(1); assertEquals("a new one is still met", 0.2f, levels().last())
    }

    @Test fun onceItEndsNothingIsTurnedDownAnyMore() {
        level.ask(1, game, 0f); level.now()
        assertFalse(level.ask(1, game, 0f)); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds)
    }

    @Test fun onePlayerThatCouldNotBeSetIsNotForgotten() {
        level.ask(1, game, 0f); plays[10_101]!![0].deaf = true
        assertFalse(level.ask(1, game, 1f)); assertTrue(level.holds)
        plays[10_101]!![0].deaf = false; seconds(1); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds)
    }

    @Test fun whereAndroidDoesNotSayWhoseThePlayersAre() {
        tells = false
        assertFalse(level.ask(1, game, 0f)); assertFalse(level.holds); assertTrue(level.ask(1, game, 1f)); assertEquals(listOf(1f, 1f), levels())
    }

    @Test fun closed() {
        level.ask(1, game, 0f); places.clear(); plays[10_101]!!.clear()
        seconds(GameLevel.CLOSED_S - 1); assertTrue(level.holds); seconds(1); assertFalse(level.holds); assertEquals(1f, level.of(game))
    }

    @Test fun quietAndBehindForLongItIsForgottenButNotWhileItMayStillPlay() {
        level.ask(1, game, 0f); places[game] = Place.Behind
        seconds(GameLevel.AWAY_S + 5); assertTrue(level.holds)
        plays[10_101]!!.clear(); seconds(GameLevel.AWAY_S); assertFalse(level.holds)
    }

    @Test fun whoAskedIsGone() {
        level.ask(1, game, 0f); level.gone(2); assertEquals(listOf(0f, 0f), levels())
        level.gone(1); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds)
    }

    @Test fun whoAskedIsGoneWhileAndroidDoesNotAnswer() {
        level.ask(1, game, 0f); broken = true; level.gone(1); assertTrue(level.holds)
        broken = false; seconds(1); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds)
    }

    @Test fun theHelperEnds() { level.ask(1, game, 0f); mode = GameLevel.CALL; level.now(); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds) }

    @Test fun theNextHelperGivesBackWhatAKilledOneLeft() {
        plays[10_101]!!.forEach { it.level = 0f }
        places[game] = Place.Behind
        assertTrue(level.ask(1, game, 1f)); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds)
        assertTrue("one that was removed has nothing left", level.ask(1, "gone.game", 1f))
    }

    @Test fun newPlayersFollow() {
        level.ask(1, game, 0.3f)
        plays[10_101]!! += One(9); news!!; level.look(second = false); assertEquals(listOf(0.3f, 0.3f, 0.3f), levels())
    }

    /** Uses that have to be heard, 99 one that no Android has yet. */
    private val heard = listOf(AudioAttributes.USAGE_ALARM, AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING, AudioAttributes.USAGE_NOTIFICATION,
        AudioAttributes.USAGE_NOTIFICATION_RINGTONE, AudioAttributes.USAGE_NOTIFICATION_EVENT, AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE, AudioAttributes.USAGE_ASSISTANT, 99)
    private val turned = listOf(AudioAttributes.USAGE_UNKNOWN, AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME, AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)

    @Test fun onlyWhatPlaysAsAGameIsTurnedDown() {
        // An alarm that something else had turned down is put at 1.
        plays[10_101] = (turned + heard).mapIndexed { i, u -> One(i, u).apply { this.level = 0.5f } }.toMutableList()
        assertTrue(level.ask(1, game, 0f)); assertEquals(turned.map { 0f } + heard.map { 1f }, levels())
        assertTrue(level.ask(1, game, 0.3f)); seconds(3); assertEquals(turned.map { 0.3f } + heard.map { 1f }, levels())
        assertTrue(level.ask(1, game, 1f)); assertTrue(levels().all { it == 1f }); assertFalse(level.holds)
    }

    @Test fun anAlarmThatComesLaterIsHeardAlsoAsleepAndInItsOwnCall() {
        level.ask(1, game, 0f)
        for ((asleep, m) in listOf(false to GameLevel.NORMAL, true to GameLevel.NORMAL, true to 3, false to 3)) {
            awake = !asleep; mode = m
            plays[10_101] = (listOf(AudioAttributes.USAGE_GAME) + heard).mapIndexed { i, u -> One(m * 100 + (if (asleep) 50 else 0) + i + 20, u) }.toMutableList()
            level.look(second = false); assertEquals("asleep=$asleep mode=$m", listOf(0f) + heard.map { 1f }, levels())
        }
    }

    @Test fun givenBackIsForAllWhateverTheyPlayFor() {
        plays[10_101] = (turned + heard).mapIndexed { i, u -> One(i, u).apply { this.level = 0f } }.toMutableList()
        assertTrue(level.ask(1, game, 1f)); assertTrue(levels().all { it == 1f })
        level.ask(1, game, 0f); plays[10_101]!!.forEach { it.level = 0f }; level.now(); assertTrue(levels().all { it == 1f })
    }

    @Test fun aCallIsLeftAloneAndAllIsSetAgainAfter() {
        level.ask(1, game, 0.3f)
        for (m in listOf(GameLevel.RINGS, GameLevel.CALL)) { mode = m; plays[10_101]!!.forEach { it.level = 0f }; seconds(2); assertEquals(listOf(0f, 0f), levels()) }
        // Android gives them 1 when it is over.
        plays[10_101]!!.forEach { it.level = 1f }; mode = 0; seconds(1); assertEquals(listOf(0.3f, 0.3f), levels())
    }

    @Test fun givenBackInACallIsAfterIt() {
        level.ask(1, game, 0.3f); mode = GameLevel.CALL
        assertFalse(level.ask(1, game, 1f)); assertEquals(listOf(0.3f, 0.3f), levels()); assertTrue(level.holds); assertEquals(1f, level.of(game))
        mode = 0; seconds(1); assertEquals(listOf(1f, 1f), levels()); assertFalse(level.holds)
    }

    @Test fun theNextGameGivesTheFirstItsSound() {
        level.ask(1, game, 0f); places[game] = Place.Behind; places[other] = Place.Front
        assertTrue(level.ask(1, other, 0.5f)); assertEquals(listOf(1f, 1f), levels()); assertEquals(listOf(0.5f), levels(10_102))
    }

    @Test fun anotherAppUnderItsNumber() {
        level.ask(1, game, 0f); apps.remove(game); seconds(10); assertFalse(level.holds); assertEquals(listOf(1f, 1f), levels())
    }
}
