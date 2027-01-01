package io.github.zahakj.tandem.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.MusicPrefs
import io.github.zahakj.tandem.data.MusicStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The game's sound beside the music: kept for each game, set again, and always given back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameMixTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val usual = Album.deckOf
    private val heardUsual = Album.unheardOf
    private val was = Triple(GameMix.possible, GameMix.ask, GameMix.isAt)
    private val wasPlaying = GameMix.playing
    private val wasOpen = GameMix.open
    /** What the games are at, as the helper would have them. */
    private val at = HashMap<String, Float>()
    private val zelda = GameMix.Beside("n64:zelda", "org.example.n64")

    private class Silent : Deck {
        override fun load(now: Piece, next: Piece?, ms: Long) {}
        override fun next(next: Piece?) {}
        override fun run() {}
        override fun pause() {}
        override fun seek(ms: Long) {}
        override fun volume(v: Float) {}
        override val ms = 0L
        override val length = 200_000L
        override fun release() {}
    }

    private fun pass(ms: Long = 1_000) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)
    private fun sound() = at[zelda.pkg] ?: 1f
    private fun play() { Album.play(app, From.Songs, listOf(Piece(Tune("/m", "one.mp3", 1, 1, Tags("one", "a", "b", "a", 1, 1, 2020, 200_000L)))), 0, shuffle = false); pass() }

    @Before fun fresh() {
        app.getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 7, 0)
        io.github.zahakj.tandem.ui.Music.init(app)
        MusicStore.update { MusicPrefs(inGames = true) }
        Album.deckOf = { _, _ -> Silent() }; Album.unheardOf = { false }
        GameMix.possible = { true }; GameMix.ask = { _, g, l -> at[g] = l }; GameMix.isAt = { at[it] ?: 1f }
        Album.gameStarting(); GameMix.play(app, zelda); play()
    }

    @After fun away() {
        Album.gameOver(); Album.stop(); pass()
        MusicStore.update { MusicPrefs() }; Album.deckOf = usual; Album.unheardOf = heardUsual
        GameMix.possible = was.first; GameMix.ask = was.second; GameMix.isAt = was.third
        GameMix.playing = wasPlaying; GameMix.open = wasOpen
    }

    @Test fun nobodyWhoChoseNothingHasAnythingSet() { assertTrue(GameMix.offered); Album.pause(); Album.resume(); pass(); assertTrue(at.isEmpty()) }

    @Test fun onlyMyMusicIsSilenceWhileTheMusicPlays() {
        GameMix.level(0.4f); assertEquals(0.4f, sound(), 0f)
        GameMix.only(true); assertEquals(0f, sound(), 0f)
        assertEquals("its own level is remembered", 0.4f, GameMix.level, 0f)
        Album.pause(); pass(); assertEquals("paused, the game is heard", 0.4f, sound(), 0f)
        Album.resume(); pass(); assertEquals(0f, sound(), 0f)
        Album.asleep(true); pass(); assertEquals("asleep nothing changes", 0f, sound(), 0f)
        Album.asleep(false); pass()
        GameMix.level(0.6f); assertFalse("a level drawn is a level heard", GameMix.only); assertEquals(0.6f, sound(), 0f)
    }

    @Test fun offAfterSilenceTheGameIsHeard() { GameMix.level(0f); GameMix.only(true); GameMix.only(false); assertEquals(1f, sound(), 0f) }

    @Test fun everyWayOutGivesTheGameItsSound() {
        GameMix.only(true); Album.stop(); pass(); assertEquals("the music ended", 1f, sound(), 0f)
        play(); assertEquals("and began again", 0f, sound(), 0f)
        Album.gameOver(); pass(); assertEquals("the game closed", 1f, sound(), 0f)
        assertFalse(GameMix.offered)
    }

    @Test fun theChoiceIsTheGamesAndLasts() {
        GameMix.level(0.3f); Album.gameOver(); pass()
        GameMix.play(app, GameMix.Beside("snes:mario", "org.example.snes")); assertEquals("another game is as it was", 1f, GameMix.level, 0f)
        Album.gameStarting(); GameMix.play(app, zelda); GameMix.follow()
        assertEquals(0.3f, sound(), 0f)
        GameMix.level(1f); assertTrue("nothing is kept of what is as usual", MusicStore.prefs.sounds.isEmpty())
    }

    @Test fun musicThatIsSilentForAGameDoesNotSilenceTheGame() {
        Album.gameOver(); pass()
        MusicStore.update { it.copy(inGames = false, sounds = mapOf(zelda.key to Mixed(only = true))) }
        // Put on before the game, so it isn't meant for it.
        play(); Album.gameStarting(); GameMix.play(app, zelda); GameMix.follow(); pass()
        assertEquals(1f, sound(), 0f)
        Album.playPause(); pass(); assertEquals("asked for in the game, it plays there", 0f, sound(), 0f)
    }

    @Test fun homeAndBackByAndroidItselfTheGameIsStillKnown() {
        GameMix.only(true)
        // Tandem in front has ended its note of the game, which is open behind it.
        GameMix.playing = { null }; GameMix.open = { true }
        Album.back(open = true); GameMix.look(app); pass()
        assertTrue(GameMix.offered)
        Album.pause(); pass(); assertEquals("nothing plays, the game is heard", 1f, sound(), 0f)
        Album.resume(); pass(); assertEquals(0f, sound(), 0f)
        GameMix.open = { false }; GameMix.looked(app); pass()
        assertEquals("it has closed", 1f, sound(), 0f); assertFalse(GameMix.offered)
    }

    @Test fun homeBeforeAnybodyLookedWhatIsOpenLosesNothing() {
        GameMix.only(true)
        // The first Home after a start: the list of open games is still the empty one from before it.
        GameMix.playing = { null }; GameMix.open = { false }
        Album.back(open = false); GameMix.look(app); pass()
        assertTrue("not looked yet", GameMix.offered); assertEquals(0f, sound(), 0f)
        GameMix.open = { true }; GameMix.looked(app); GameMix.look(app); pass()
        assertTrue("it is open", GameMix.offered); assertEquals(0f, sound(), 0f)
        GameMix.open = { false }; GameMix.looked(app); pass()
        assertFalse("it has closed", GameMix.offered); assertEquals(1f, sound(), 0f)
    }

    @Test fun homeWithOnlyAnOlderGameOnTheListLosesNothing() {
        GameMix.only(true)
        // Another emulator was left open behind; the list is from before this game began.
        GameMix.playing = { null }; GameMix.open = { it == "org.example.older" }
        Album.back(open = true); GameMix.look(app); pass()
        assertTrue("not looked yet", GameMix.offered); assertEquals(0f, sound(), 0f)
        GameMix.open = { true }; GameMix.looked(app); GameMix.look(app); pass()
        assertTrue("it is open", GameMix.offered); assertEquals(0f, sound(), 0f)
    }

    @Test fun anotherGameLeavesNothingBehind() { GameMix.only(true); GameMix.play(app, GameMix.Beside("a", "org.example.other")); assertEquals(1f, sound(), 0f) }

    @Test fun onAPageMadeOfPiecesEachLevelIsAStepOfItsOwn() {
        fun music(d: io.github.zahakj.tandem.MusicDo) = io.github.zahakj.tandem.CompanionItem.Music(d)
        val page = io.github.zahakj.tandem.bottom.BuiltIn.openGame
        val own = page.copy(pieces = page.pieces.filter { it.y == 0 } + io.github.zahakj.tandem.bottom.Piece("mine", io.github.zahakj.tandem.bottom.Kinds.MUSIC, 0, 1, 6, 4, "open"))
        val rows = io.github.zahakj.tandem.CompanionNav.rows(own, false, emptyList(), emptyList()).filter { r -> r.any { it is io.github.zahakj.tandem.CompanionItem.Music } }
        assertEquals("the buttons side by side", 4, rows[0].size)
        assertEquals(listOf(io.github.zahakj.tandem.MusicDo.Level, io.github.zahakj.tandem.MusicDo.Game, io.github.zahakj.tandem.MusicDo.Only).map { listOf(music(it)) }, rows.drop(1))
    }

    @Test fun neverBothSilent() {
        GameMix.level(0.7f); GameMix.only(true); assertEquals(0f, sound(), 0f)
        Album.unheardOf = { Album.loud == 0f }
        Album.loud(0f); pass(); assertEquals("music at nothing", 0.7f, sound(), 0f)
        Album.loud(0.4f); pass(); assertEquals(0f, sound(), 0f)
    }

    @Test fun anAndroidGameMayBeAskedForAndNoOtherApp() {
        val session = app.getSharedPreferences("session", Context.MODE_PRIVATE)
        assertFalse(io.github.zahakj.tandem.GameSound.known(app, "org.example.androidgame"))
        session.edit().putString("key", "apps:x").putString("pkg", "org.example.androidgame").commit()
        assertTrue(io.github.zahakj.tandem.GameSound.known(app, "org.example.androidgame"))
        session.edit().clear().commit()
        assertFalse(io.github.zahakj.tandem.GameSound.known(app, "org.example.androidgame"))
        io.github.zahakj.tandem.GameSound.launched(app, "org.example.androidgame")
        assertTrue("also with Tandem in front meanwhile", io.github.zahakj.tandem.GameSound.known(app, "org.example.androidgame"))
        assertFalse(io.github.zahakj.tandem.GameSound.known(app, app.packageName))
    }

    @Test fun asItComesTheGameGetsItsLevelAgain() {
        val usual = GameMix.playing
        MusicStore.update { it.copy(sounds = mapOf(zelda.key to Mixed(0.5f))) }
        try { GameMix.playing = { zelda }; GameMix.started(app); assertEquals(1f, sound(), 0f); pass(4_000); assertEquals(0.5f, sound(), 0f) } finally { GameMix.playing = usual }
    }

    @Test fun theControllerGoesFromTheSongsToTheLevels() {
        val ui = io.github.zahakj.tandem.ui.CompanionMusic
        fun pad(vararg p: io.github.zahakj.tandem.monitor.Pad) = p.forEach { ui.onPad(app, it, rtl = false) }
        io.github.zahakj.tandem.ui.MusicUi.enter(From.Songs, Album.list(), 0)
        val down = io.github.zahakj.tandem.monitor.Pad.Down; val up = io.github.zahakj.tandem.monitor.Pad.Up; val left = io.github.zahakj.tandem.monitor.Pad.Left; val a = io.github.zahakj.tandem.monitor.Pad.A
        try {
            pad(down); assertEquals(io.github.zahakj.tandem.MusicDo.Level, ui.low)
            pad(down, left, left); assertEquals("the game's level", 0.9f, sound(), 0f)
            pad(down, down, a); assertEquals("Only my music", 0f, sound(), 0f)
            assertTrue("the song plays on", Album.beside)
            pad(up, up, up); assertEquals("back on the songs", null, ui.low)
        } finally { io.github.zahakj.tandem.ui.MusicUi.leave() }
    }

    @Test fun whereItCannotBeNothingIsOfferedOrAsked() {
        GameMix.possible = { false }; GameMix.play(app, zelda)
        assertFalse(GameMix.offered)
        GameMix.level(0.2f); assertTrue(at.isEmpty())
    }
}
