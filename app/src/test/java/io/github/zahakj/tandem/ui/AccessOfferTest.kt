package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Access.Way
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.access.MakerService
import io.github.zahakj.tandem.data.MusicPrefs
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.monitor.Pad
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.Deck
import io.github.zahakj.tandem.music.From
import io.github.zahakj.tandem.music.GameMix
import io.github.zahakj.tandem.music.Piece
import io.github.zahakj.tandem.music.Tags
import io.github.zahakj.tandem.music.Tune
import io.github.zahakj.tandem.ui.setup.Setup
import io.github.zahakj.tandem.ui.whatsnew.Decks
import io.github.zahakj.tandem.ui.whatsnew.WhatsNew
import io.github.zahakj.tandem.ui.whatsnew.accessSlide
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
import java.io.File
import java.util.concurrent.TimeUnit

/** Who is shown what about the handheld's own device access (AccessWins.kt): in setup, in What's new and beside the music. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessOfferTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val usual = AccessOffer.shizuku
    private val mark get() = File(ctx.noBackupFilesDir, "access-told")
    private val chosen get() = File(ctx.noBackupFilesDir, "device-access")

    @Before fun fresh() {
        Store.init(ctx)
        Handheld.reset(); Access.reset(); mark.delete(); chosen.delete()
        Store.updateSettings { it.copy(accessTold = false, welcomeDone = true) }
    }

    @After fun away() {
        WhatsNew.close(); CompanionMusic.hide(); AccessOffer.shizuku = usual
        fresh()
    }

    private fun on(own: Boolean, shizuku: Boolean, way: Way? = null) {
        Handheld.offered = own; AccessOffer.shizuku = { shizuku }
        if (way == null) chosen.delete() else chosen.writeText(way.id)
        Access.reset()
    }

    // --- Setup

    @Test fun setupShowsWhatThisHandheldAndThisWayGive() {
        assertEquals(listOf(AccessWin.Pause, AccessWin.Capture, AccessWin.Volume, AccessWin.Wireless, AccessWin.Speed), AccessWin.of(own = true, ayn = true, volume = true))
        assertEquals("no performance modes on a Retroid", listOf(AccessWin.Pause, AccessWin.Capture, AccessWin.Volume, AccessWin.Wireless), AccessWin.of(own = true, ayn = false, volume = true))
        assertEquals("Shizuku pauses nothing and sets no game's volume", listOf(AccessWin.Resume, AccessWin.Capture, AccessWin.Wireless), AccessWin.of(own = false, ayn = false, volume = true))
        assertTrue(AccessWin.Speed in AccessWin.of(own = false, ayn = true))
        assertFalse("switched off, it is promised nowhere", AccessWin.Volume in AccessWin.of(own = true, ayn = true, volume = false) + AccessWin.over(volume = false))
    }

    /** Y in setup's question opens the whole list and gives no answer: B, and A too, go back to the answer that was highlighted. */
    @Test fun setupHasTheWholeListBehindY() {
        val taken = ArrayList<String>(); val keep = Setup.keep
        Setup.keep = { taken += it; true }; Setup.like = Setup.Like(shizuku = true)
        try {
            Setup.begin(ctx, Setup.Step.Resume)
            Setup.at = 1
            for (leave in listOf<() -> Unit>({ Setup.back() }, { Setup.take(ctx) })) {
                assertTrue(Setup.canRead); Setup.read()
                assertEquals(0, Setup.reading); assertFalse(Setup.canRead)
                leave()
                assertNull(Setup.reading); assertEquals(Setup.Step.Resume to 1, Setup.step to Setup.at)
            }
            assertEquals("nothing was allowed", emptyList<String>(), taken)
            Setup.like = Setup.Like(access = false, shizuku = true, maker = null)
            assertFalse("the list is the handheld's own", Setup.canRead)
        } finally { Setup.later(); Setup.like = null; Setup.keep = keep; Store.updateSettings { it.copy(setupAt = null) } }
    }

    // --- What's new

    private fun told(): Boolean { WhatsNew.begin(Decks.of("0.18.0")); WhatsNew.offer(ctx); return accessSlide in WhatsNew.deck!!.slides }

    @Test fun onlyAShizukuUserWhoseHandheldHasItsOwnIsTold() {
        on(own = true, shizuku = true); assertTrue(told())
        assertEquals("after everything new", accessSlide, WhatsNew.deck!!.slides.last())
        on(own = true, shizuku = true, way = Way.Handheld); assertFalse("has it", told())
        on(own = true, shizuku = true, way = Way.Shizuku); assertFalse("chose, with both before them", told())
        on(own = true, shizuku = false, way = Way.Off); assertFalse("turned it off", told())
        on(own = false, shizuku = true); assertFalse("there is none here", told())
        on(own = true, shizuku = false); assertFalse("no Shizuku", told())
        on(own = false, shizuku = false); assertFalse(told())
    }

    @Test fun theDeckOpenedFromSettingsSaysNothing() {
        on(own = true, shizuku = true)
        WhatsNew.show(Decks.of("0.18.0")); WhatsNew.offer(ctx)
        assertFalse(accessSlide in WhatsNew.deck!!.slides)
    }

    @Test fun itIsToldOnce() {
        on(own = true, shizuku = true)
        assertTrue(told()); WhatsNew.close()
        assertTrue("closed before it came: not told yet", told())
        WhatsNew.offer(ctx); assertEquals("once in a deck", 1, WhatsNew.deck!!.slides.count { it === accessSlide })
        WhatsNew.go(WhatsNew.deck!!.slides.lastIndex); WhatsNew.close()
        assertFalse(told())
        // A backup from before brings settings that don't know.
        Store.updateSettings { it.copy(accessTold = false) }
        assertFalse(told())
        // Another handheld, with the settings of this one.
        mark.delete(); Store.updateSettings { it.copy(accessTold = true) }
        assertFalse(told())
    }

    @Test fun sayingYesOnlyOpensTheQuestion() {
        on(own = true, shizuku = true)
        accessSlide.ask!!.take(ctx)
        assertTrue(Confirm.request != null)
        assertNull("nobody is switched by the slide", Access.way(ctx))
        Confirm.back()
        assertNull(Access.way(ctx))
    }

    // --- Beside the music

    @Test fun theMusicPageSaysWhatTheGamesVolumeNeeds() {
        fun row(own: Boolean, way: Way?, can: Boolean = false, trouble: Boolean = false, on: Boolean = true) = AccessOffer.volume(own, way, can, trouble, on)
        assertTrue(row(own = true, way = null)); assertTrue(row(own = true, way = Way.Shizuku)); assertTrue(row(own = true, way = Way.Off))
        assertFalse("it stands there itself", row(own = true, way = Way.Handheld, can = true))
        assertFalse("it is starting", row(own = true, way = Way.Handheld))
        assertTrue("it didn't start", row(own = true, way = Way.Handheld, trouble = true))
        for (w in listOf(null, Way.Shizuku, Way.Off)) assertFalse("nothing to lead to", row(own = false, way = w))
        assertFalse(row(own = true, way = null, on = false))
    }

    @Test fun besideAGameNotNowIsFirstAndChangesNothing() {
        on(own = true, shizuku = true)
        CompanionMusic.ask(ctx)
        CompanionMusic.onPad(ctx, Pad.A, false)
        assertNull(CompanionMusic.question); assertNull(Access.way(ctx))
        CompanionMusic.ask(ctx); CompanionMusic.onPad(ctx, Pad.Down, false); CompanionMusic.onPad(ctx, Pad.B, false)
        assertNull(CompanionMusic.question); assertNull(Access.way(ctx))
        CompanionMusic.ask(ctx); CompanionMusic.hide()
        assertNull("gone with the page", CompanionMusic.question)
    }

    @Test fun theRowIsThereOnlyBesideAGameWithMusicOn() {
        on(own = true, shizuku = true)
        assertFalse("no music, no game", MusicDo.Access in CompanionMusic.lows)
        beside { songs ->
            assertFalse("no music", MusicDo.Access in CompanionMusic.lows)
            songs()
            assertTrue(MusicDo.Access in CompanionMusic.lows)
            GameMix.possible = { true }; GameMix.look(ctx)
            assertTrue("the level stands in its place", MusicDo.Access !in CompanionMusic.lows && MusicDo.Game in CompanionMusic.lows)
            GameMix.possible = { false }; GameMix.look(ctx)
            on(own = false, shizuku = true)
            assertFalse("nothing to lead to", MusicDo.Access in CompanionMusic.lows)
            on(own = true, shizuku = true); GameMix.over()
            assertFalse("no game", MusicDo.Access in CompanionMusic.lows)
        }
    }

    /** From the row, by the controller: down is Allow, and A there turns on the handheld's own and nothing before it. */
    @Test fun allowOnTheMusicPageTurnsItOn() {
        on(own = true, shizuku = true)
        // Where Android puts an app: from anywhere else the service is never asked.
        ctx.applicationInfo.nativeLibraryDir = "/data/app/~~a==/${ctx.packageName}-b==/lib/arm64"
        val asked = java.util.concurrent.CountDownLatch(1)
        Handheld.built = { true }; Handheld.maker = MakerService({ asked.countDown(); null }, answerMs = 100); Handheld.takeMs = 100
        beside { songs ->
            songs(); CompanionMusic.show(ctx)
            repeat(40) { if (CompanionMusic.low != MusicDo.Access) CompanionMusic.onPad(ctx, Pad.Down, false) }
            assertEquals(MusicDo.Access, CompanionMusic.low)
            CompanionMusic.onPad(ctx, Pad.A, false)
            assertTrue(CompanionMusic.question != null)
            // Where the rows are more than fit, the first goes to their end.
            repeat(2) { if (CompanionMusic.answer == 0) CompanionMusic.onPad(ctx, Pad.Down, false) }; assertEquals(1, CompanionMusic.answer)
            assertNull("only looked at", Access.way(ctx)); assertEquals(1L, asked.count)
            CompanionMusic.onPad(ctx, Pad.A, false)
            assertNull("answered", CompanionMusic.question)
            assertTrue("the handheld is asked", asked.await(5, TimeUnit.SECONDS))
            assertEquals(Way.Handheld, Access.way(ctx))
        }
    }

    /** With a game in front whose level can't be set; its block gets what puts a song on. */
    private fun beside(run: (songs: () -> Unit) -> Unit) {
        val deck = Album.deckOf; val heard = Album.unheardOf; val possible = GameMix.possible; val playing = GameMix.playing
        try {
            (ctx as android.app.Application).getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 7, 0)
            Music.init(ctx)
            Album.deckOf = { _, _ -> Mute() }; Album.unheardOf = { false }
            GameMix.possible = { false }; GameMix.playing = { GameMix.Beside("stand:in", "org.example.game") }; GameMix.look(ctx)
            run { Album.play(ctx, From.Songs, listOf(Piece(Tune("/m", "one.mp3", 1, 1, Tags("one", "a", "b", "a", 1, 1, 2020, 200_000L)))), 0, shuffle = false); GameMix.look(ctx) }
        } finally {
            CompanionMusic.hide(); GameMix.over(); Album.stop(); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
            Album.deckOf = deck; Album.unheardOf = heard; GameMix.possible = possible; GameMix.playing = playing
            MusicStore.update { MusicPrefs() }
        }
    }

    private class Mute : Deck {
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
}
