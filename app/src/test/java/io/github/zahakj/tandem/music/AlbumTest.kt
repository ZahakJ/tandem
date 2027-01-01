package io.github.zahakj.tandem.music

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.MusicPrefs
import io.github.zahakj.tandem.data.MusicStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The player's album: when it sounds, what a game and the clock do to it, and that nothing is left once it is put away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlbumTest {
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** Makes no sound and says what it was told. */
    private class Silent : Deck {
        var song: Piece? = null; var after: Piece? = null; var runs = false; var gone = false; var loud = 0f; var stops = false
        override fun load(now: Piece, next: Piece?, ms: Long) { song = now; after = next; this.ms = ms }
        override fun next(next: Piece?) { after = next }
        override fun run() { runs = true }
        override fun pause() { runs = false }
        override fun seek(ms: Long) { this.ms = ms }
        override fun volume(v: Float) { loud = v }
        override fun stopAtEnd(on: Boolean) { stops = on }
        override var ms = 0L
        override val length = 0L
        override fun release() { runs = false; gone = true }
    }
    private val decks = ArrayList<Silent>()
    private val deck get() = decks.last()
    private val usual = Album.deckOf

    private fun songs(vararg names: String) = names.map { Piece(Tune("/m/a", "$it.mp3", 1, 1, Tags(title = it, album = "A", ms = 200_000))) }
    private val list = songs("one", "two", "three")
    private val from = From.Album("f:/m/a\na")
    private fun pass(ms: Long = 1_000) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)
    private fun play(at: Int = 0) { Album.play(app, from, list, at, shuffle = false); pass() }
    private val title get() = Album.now?.title

    private fun sounds() = assertTrue("it sounds; on ${Album.on}, ${Album.now}, held by ${Album.holds()}, focus ${Album.focus}, decks ${decks.map { it.runs to it.gone }}", deck.runs)

    @Before fun fresh() { app.getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 7, 0); io.github.zahakj.tandem.ui.Music.init(app); MusicStore.update { MusicPrefs() }; Album.deckOf = { _, _ -> Silent().also { decks += it } } }
    @After fun away() { Album.gameOver(); Album.asleep(false); Album.call(false); Album.stop(); io.github.zahakj.tandem.ui.Music.playsAgain(); pass(); MusicStore.update { MusicPrefs() }; Album.deckOf = usual }

    @Test fun theNextSongIsKnownBeforeItIsDue() {
        play()
        sounds()
        assertEquals("two", deck.after?.tune?.title)
        Album.moved()
        assertEquals("two", title)
        assertEquals("three", deck.after?.tune?.title)
        Album.moved()
        assertNull("nothing follows the last", deck.after)
    }

    @Test fun theLastSongEndsItAndNothingIsLeft() {
        play(at = 2)
        val d = deck
        Album.ended()
        pass()
        assertFalse(Album.on)
        assertTrue(d.gone)
        assertEquals("it starts from the front next time", "one", MusicStore.prefs.place?.tune?.title)
    }

    @Test fun aGameHoldsItAndItGoesOnAfter() {
        play()
        Album.gameStarting(); pass()
        assertFalse(deck.runs)
        assertTrue(Album.on)
        Album.back(open = true); pass()
        sounds()
        assertEquals("one", title)
    }

    @Test fun itGoesOnInGamesWhenWantedAndSofter() {
        play()
        val before = deck.loud
        MusicStore.update { it.copy(inGames = true) }
        Album.settings()
        Album.gameStarting(); pass()
        sounds()
        assertTrue(deck.loud < before)
        assertFalse("it asks for nothing there", Album.focus)
    }

    @Test fun aGamesOwnAlbumPlaysAndTheOldOneComesBack() {
        play(at = 1)
        deck.ms = 42_000
        val other = songs("storm")
        MusicStore.update { it.copy(games = mapOf("game" to "songs")) }
        Album.gameStarting()
        Album.gameStarted(app, "game") { f, got -> assertEquals(From.Songs, f); got(other) }
        pass()
        assertEquals("storm", title)
        sounds()
        assertEquals("it goes round while the game lasts", "storm", deck.after?.tune?.title)
        Album.back(open = false); pass()
        assertEquals("two", title)
        assertEquals(42_000, deck.ms)
        sounds()
        assertTrue("the place is the player's own", MusicStore.prefs.place?.tune?.title != "storm")
    }

    @Test fun aGamesOwnAlbumLeavesNothingWhereNothingWas() {
        MusicStore.update { it.copy(games = mapOf("game" to "songs")) }
        Album.gameStarting()
        Album.gameStarted(app, "game") { _, got -> got(songs("storm")) }
        pass()
        sounds()
        Album.gameOver(); pass()
        assertFalse(Album.on)
        assertTrue(decks.all { it.gone })
    }

    /** Stop music lasts for a game that is only gone back to; one started anew has its album again. */
    @Test fun aStoppedGameAlbumStaysStoppedWhenTheGameIsGoneBackTo() {
        val music = io.github.zahakj.tandem.ui.Music
        MusicStore.update { it.copy(games = mapOf("game" to "songs")) }
        Album.gameStarting(); Album.gameStarted(app, "game") { _, got -> got(songs("storm")) }; pass()
        sounds()
        Album.back(open = true); pass()
        music.stopMusic(); pass()
        assertFalse(Album.on)
        Album.gameStarting(); Album.gameStarted(app, "game", newPlay = false) { _, got -> got(songs("storm")) }; pass()
        assertFalse("gone back to", Album.on)
        // Something else played since doesn't bring it back either.
        Album.back(open = true); play(); Album.stop(); pass()
        Album.gameStarting(); Album.gameStarted(app, "game", newPlay = false) { _, got -> got(songs("storm")) }; pass()
        assertFalse("nor later", Album.on)
        Album.gameOver()
        Album.gameStarting(); Album.gameStarted(app, "game") { _, got -> got(songs("storm")) }; pass()
        assertEquals("a new play", "storm", title)
    }

    /** After Stop music nothing of Tandem's plays by itself, and its setting is as it was. */
    @Test fun stopMusicKeepsTheMenuMusicSilentUntilSomethingIsPlayed() {
        val music = io.github.zahakj.tandem.ui.Music
        fun comes(on: Boolean): Boolean { repeat(60) { pass(100); if (music.playing == on) return true; Thread.sleep(50) }; return false }
        val here = Any()
        try {
            music.resume(here)
            assertTrue("the menu music plays", comes(true))
            // It is what plays: Stop works for it.
            music.stopMusic()
            assertTrue("it stops", comes(false))
            music.refresh(); pass(30_000)
            assertFalse("and nothing brings it back", music.playing)
            music.pause(here); music.resume(here); pass(10_000)
            assertFalse("nor leaving Tandem and coming back", music.playing)
            assertTrue("the setting stays", io.github.zahakj.tandem.data.Store.settings.look.music)
            // An album the player puts on, and that ends by itself: as ever.
            play(); Album.stop()
            assertTrue("it is back", comes(true))
            // An album that is stopped by hand: silent.
            play(); music.stopMusic()
            assertTrue(comes(false)); pass(30_000)
            assertFalse("silent after the album", music.playing); assertFalse(Album.on)
        } finally { music.pause(here) }
    }

    @Test fun playInAGameIsThePlayersWord() {
        play()
        Album.gameStarting(); pass()
        Album.playPause(); pass()
        sounds()
        Album.playPause(); pass()
        assertFalse(deck.runs)
    }

    @Test fun theScreenOffHoldsItUnlessWanted() {
        play()
        Album.asleep(true); pass()
        assertFalse(deck.runs)
        Album.asleep(false); pass()
        sounds()
        MusicStore.update { it.copy(screenOff = true) }
        Album.settings()
        Album.asleep(true); pass()
        sounds()
    }

    @Test fun pausedLongEnoughEverythingIsLetGo() {
        play(at = 1)
        val d = deck
        Album.pause(); pass()
        assertTrue(Album.on)
        pass(TimeUnit.MINUTES.toMillis(6))
        assertFalse(Album.on)
        assertTrue(d.gone)
        assertEquals("two", MusicStore.prefs.place?.tune?.title)
    }

    @Test fun theSleepTimerFadesAndStops() {
        play()
        Album.sleepIn(60_000)
        pass(50_000)
        sounds()
        assertTrue("fading", deck.loud < MusicStore.prefs.level * 0.7f)
        pass(12_000)
        assertFalse(deck.runs)
        assertNull(Album.timer)
    }

    @Test fun afterThisSongTheNextOneWaits() {
        play()
        Album.sleepAfterSong()
        assertTrue(deck.stops)
        Album.ended(); pass()
        assertFalse(deck.runs)
        assertEquals("two", title)
        assertFalse(deck.stops)
    }

    @Test fun aBadFileIsPassedOverAndAllBadEndsIt() {
        play()
        Album.failed(); pass()
        assertEquals("two", title)
        Album.failed(); Album.failed(); pass()
        assertFalse(Album.on)
    }

    @Test fun aCallHoldsItAndHeadphonesPulledOutPauseIt() {
        play()
        Album.call(true); pass()
        assertFalse(deck.runs)
        Album.call(false); pass()
        sounds()
        Album.unplugged(); pass()
        assertFalse(deck.runs)
        Album.focusBack(); pass()
        assertFalse("paused by the player's hand, so it stays so", deck.runs)
    }

    @Test fun theLevelIsTheGamesWhileOneRunsAndOnlyTheMusicMoves() {
        MusicStore.update { it.copy(inGames = true) }
        val am = app.getSystemService(android.media.AudioManager::class.java)
        play()
        Album.gameStarting(); pass()
        Album.loud(0.3f); pass()
        assertEquals(0.3f, Album.loud, 0.001f)
        assertEquals(0.3f, MusicStore.prefs.gameLevel, 0.001f)
        assertEquals("the usual level stays", 0.8f, MusicStore.prefs.level, 0.001f)
        assertEquals("what is shown is what is heard", 0.3f, deck.loud, 0.01f)
        assertEquals("the device's own stays", 7, am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC))
        Album.loud(0f); pass()
        assertFalse("at nothing it rests", deck.runs)
        Album.loud(0.5f); pass()
        sounds()
        Album.back(open = false); pass()
        assertEquals(0.8f, Album.loud, 0.001f)
    }

    @Test fun atNothingInAGameItIsHeardAgainAfterIt() {
        play(); Album.gameStarting(); Album.playPause(); Album.loud(0f); pass()
        assertFalse(deck.runs)
        Album.back(open = true); pass(); Album.resume(); pass()
        sounds()
    }

    @Test fun atNothingAtHomeItIsHeardInAGame() {
        MusicStore.update { it.copy(inGames = true) }
        play(); Album.loud(0f); pass()
        assertFalse(deck.runs)
        Album.gameStarting(); pass()
        assertEquals(MusicStore.prefs.gameLevel, deck.loud, 0.01f); assertTrue(deck.runs)
    }

    @Test fun everyoneIsToldOfASongMovedByHandAndOfWhatComes() {
        play()
        assertEquals(listOf("two", "three"), Album.coming(3).map { it.tune?.title })
        val was = Album.moves
        Album.seek(5_000)
        assertEquals(was + 1, Album.moves)
        Album.next(); pass()
        assertEquals(listOf("three"), Album.coming(3).map { it.tune?.title })
    }

    @Test fun headphonesPulledOutWhileItIsHeldBackKeepItQuietAfter() {
        play()
        Album.asleep(true); pass()
        Album.unplugged()
        Album.asleep(false); pass()
        assertFalse("not out of the speaker", deck.runs)
        assertTrue(Album.on)
        play(at = 1)
        MusicStore.update { it.copy(games = mapOf("game" to "songs")) }
        Album.gameStarting(); Album.gameStarted(app, "game") { _, got -> got(songs("storm")) }; pass()
        Album.unplugged(); Album.back(open = false); pass()
        assertEquals("two", title)
        assertFalse("nor the one before the game", deck.runs)
    }

    @Test fun aPausedSongIsNotHeardWhenItComesBackAfterAGame() {
        play(at = 1); Album.pause(); pass()
        MusicStore.update { it.copy(games = mapOf("game" to "songs")) }
        Album.gameStarting(); Album.gameStarted(app, "game") { _, got -> got(songs("storm")) }; pass()
        sounds()
        Album.back(open = false)
        assertEquals("two", title)
        assertFalse("not for a moment", deck.runs)
        pass()
        assertFalse(deck.runs)
        Album.resume(); pass()
        sounds()
        assertTrue(deck.loud > 0f)
    }

    @Test fun aCardTakenOutKeepsThePlace() {
        play(at = 1)
        deck.ms = 42_000
        Album.pause(); Album.resume(); pass()
        repeat(3) { Album.failed() }; pass()
        assertFalse(Album.on)
        assertEquals("two", MusicStore.prefs.place?.tune?.title)
        assertEquals(42_000L, MusicStore.prefs.place?.ms)
        assertEquals("nothing of the list is kept", 0, Album.list().size)
    }
}
