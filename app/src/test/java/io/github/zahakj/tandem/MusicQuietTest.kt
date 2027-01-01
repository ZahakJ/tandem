package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.Music
import io.github.zahakj.tandem.ui.SynthEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import java.util.concurrent.TimeUnit

/** With the volume at zero the music rests where it is, and goes on from there when somebody can hear it again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-xhdpi")
class MusicQuietTest {
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val open = ArrayList<ActivityController<MainActivity>>()

    private fun ticks(ms: Long) { repeat((ms / 100).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); Thread.sleep(5) } }
    private fun until(what: () -> Boolean): Boolean { repeat(200) { ticks(100); if (what()) return true; Thread.sleep(20) }; return false }

    @org.junit.Before fun fresh() {
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("sdcard")
        // Each test is an app started anew: Music listens to the screen from the first time it is told of an app.
        org.robolectric.util.ReflectionHelpers.setStaticField(Music::class.java, "app", null)
    }

    private fun library(): ActivityController<MainActivity> = Robolectric.buildActivity(MainActivity::class.java).also { open += it }
    /** Android's own word for the screen an activity is on, which this test's activities are made without. */
    private fun onScreen(a: MainActivity) {
        var c: Context = a
        while (c is android.content.ContextWrapper) c = c.baseContext
        org.robolectric.util.ReflectionHelpers.setField(c, "mContextType", 2)
        org.robolectric.util.ReflectionHelpers.setField(c, "mDisplay", app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0))
    }

    /** Set before the window opens: a new Tandem begins with its opening, which has a sound of its own. */
    private fun shown(c: ActivityController<MainActivity>) { Store.init(app); Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, look = it.look.copy(music = true)) }; onScreen(c.get()); c.create().start().resume(); Music.resume(c.get()) }

    @After fun gone() { for (c in open) runCatching { c.pause().stop().destroy() }; until { !Music.playing } }
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    /** As Android does it: the volume is set, then everybody is told. */
    private fun volume(v: Int) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0); app.sendBroadcast(Intent("android.media.VOLUME_CHANGED_ACTION")); ticks(100) }
    private fun bottom(v: Int) { Settings.System.putInt(app.contentResolver, "secondary_screen_volume_level", v); ticks(100) }
    private fun at() = SynthEngine.player!!.seconds

    @Test fun restsAtZeroAndGoesOnFromThere() {
        volume(7)
        shown(library())
        assertTrue("it plays", until { SynthEngine.running && SynthEngine.player != null && at() > 0.5 })
        assertFalse(SynthEngine.asleep)
        val song = SynthEngine.player
        volume(0)
        assertTrue("it rests", until { SynthEngine.asleep })
        val rested = at()
        // Longer than the look that starts missing music again.
        ticks(12_000)
        assertTrue("and stays at rest", SynthEngine.asleep)
        assertEquals("nothing is made meanwhile", rested, at(), 0.0)
        volume(3)
        assertTrue("it is back", until { !SynthEngine.asleep })
        assertTrue("the same song goes on", until { at() != rested })
        assertTrue("not from its beginning", SynthEngine.player === song && at() > rested)
    }

    /** The soundtrack is chosen by name: what one test chose is still there in the next. */
    private fun choose(id: String) { Store.init(app); Store.updateSettings { it.copy(look = it.look.copy(soundtrack = id, placeMusic = false)) } }
    private fun playing(id: String) {
        volume(7)
        org.robolectric.util.ReflectionHelpers.setField(Music, "lastJingle", -60_000L)
        choose(id)
        shown(library())
        assertTrue("$id plays", until { SynthEngine.running && SynthEngine.player?.song?.id == id && at() > 0.5 })
    }

    /**
     * Good news rings over the music: the same song plays on under it, and is alone again after. At most once a minute.
     * (Nothing holds the sound to real time here: a tune is over in a moment, so the ones that rang out are counted.)
     */
    @Test fun goodNewsLeavesTheMusicPlaying() {
        playing("cloud")
        val song = SynthEngine.player
        val before = at()
        val rung = SynthEngine.rung
        Music.jingle()
        assertTrue("the tune rings out", until { SynthEngine.rung == rung + 1 })
        assertTrue("the song went on", SynthEngine.player === song && at() > before)
        Music.jingle()
        ticks(2_000)
        assertEquals("not twice in a minute", rung + 1, SynthEngine.rung)
    }

    /** Good news while another song comes in (a place with music of its own, Next song) rings over that one. */
    @Test fun aChangeOfSongDoesntLoseTheTune() {
        playing("cloud")
        var rung = SynthEngine.rung
        choose("lamp")
        Music.refresh()
        Music.jingle()
        assertTrue("it rings over the song that came", until { SynthEngine.rung == rung + 1 && SynthEngine.player?.song?.id == "lamp" })
        // The other way round: the song changes when the tune has only just been asked for.
        org.robolectric.util.ReflectionHelpers.setField(Music, "lastJingle", -60_000L)
        rung = SynthEngine.rung
        Music.jingle()
        ShadowLooper.idleMainLooper()
        choose("shore")
        Music.refresh()
        assertTrue("it rings out all the same", until { SynthEngine.rung == rung + 1 })
        assertTrue("shore plays", until { SynthEngine.player?.song?.id == "shore" })
        ticks(2_000)
        assertEquals("and once", rung + 1, SynthEngine.rung)
    }

    @Test fun theBottomScreenKeepsItOn() {
        bottom(4)
        volume(0)
        shown(library())
        assertTrue("it plays", until { SynthEngine.running && SynthEngine.player != null })
        ticks(2_000)
        assertFalse("the bottom screen is still heard", SynthEngine.asleep)
        bottom(0)
        assertTrue("both at zero", until { SynthEngine.asleep })
        bottom(2)
        assertTrue("back with either", until { !SynthEngine.asleep })
    }

    /**
     * Speaker, headphones and Bluetooth each have their own level, and a change of output is no change of volume to
     * Android: the word that the output changed is enough, and so is the output itself coming or going.
     */
    @Test fun anotherOutputHasItsOwnLevel() {
        volume(7)
        shown(library())
        assertTrue("it plays", until { SynthEngine.running && SynthEngine.player != null && at() > 0.5 })
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
        app.sendBroadcast(Intent("android.media.STREAM_DEVICES_CHANGED_ACTION"))
        assertTrue("headphones at zero", until { SynthEngine.asleep })
        val rested = at()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        org.robolectric.Shadows.shadowOf(audio).addOutputDevice(
            org.robolectric.shadows.AudioDeviceInfoBuilder.newBuilder().setType(android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build(), true)
        assertTrue("back to the speaker", until { !SynthEngine.asleep })
        assertTrue("from its place", until { at() > rested })
    }

    /** A device that never says its volume changed: a volume key, a button, a touch or the focus coming back is enough. */
    @Test fun aDeviceThatTellsNothing() {
        fun silently(v: Int) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
        val now = { android.os.SystemClock.uptimeMillis() }
        fun key(code: Int) { for (act in 0..1) open.first().get().dispatchKeyEvent(android.view.KeyEvent(now(), now(), act, code, 0)) }
        silently(7)
        shown(library())
        assertTrue("it plays", until { SynthEngine.running && SynthEngine.player != null && at() > 0.5 })
        val ways = listOf<Pair<String, () -> Unit>>(
            "a volume key" to { key(android.view.KeyEvent.KEYCODE_VOLUME_UP) },
            "a button" to { key(android.view.KeyEvent.KEYCODE_DPAD_DOWN) },
            "a touch" to { android.view.MotionEvent.obtain(now(), now(), android.view.MotionEvent.ACTION_DOWN, 5f, 5f, 0).let { open.first().get().dispatchTouchEvent(it); it.recycle() } },
            "the focus back" to { open.first().get().onWindowFocusChanged(true) },
        )
        // The library has opened: nothing of its start looks at the volume any more.
        ticks(3_000)
        for ((name, way) in ways) {
            silently(0)
            key(android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
            assertTrue("before $name: it rests", until { SynthEngine.asleep })
            // The look after that key is over too, so the next one to see the volume is [way].
            ticks(1_000)
            silently(5)
            ticks(6_000)
            assertTrue("before $name: nobody told it", SynthEngine.asleep)
            way()
            assertTrue("$name brings it back", until { !SynthEngine.asleep })
        }
    }

    /** Started in silence, stopped in its sleep: no thread is left behind, and it starts again. */
    @Test fun stopsInItsSleep() {
        volume(0)
        val one = library(); shown(one)
        assertTrue("it rests from the start", until { SynthEngine.asleep })
        one.pause().stop()
        assertTrue("stopped", until { !SynthEngine.running })
        volume(5)
        one.start().resume()
        assertTrue("it plays", until { SynthEngine.running && !SynthEngine.asleep && SynthEngine.player != null })
    }

    @Test fun itsOwnLevelAtZero() {
        volume(7)
        shown(library())
        assertTrue("it plays", until { SynthEngine.running && SynthEngine.player != null })
        val was = Store.settings.look.musicVolume
        try {
            Store.updateSettings { it.copy(look = it.look.copy(musicVolume = 0f)) }; Music.refresh()
            assertTrue("it rests", until { SynthEngine.asleep })
        } finally { Store.updateSettings { it.copy(look = it.look.copy(musicVolume = was)) }; Music.refresh() }
        assertTrue("it is back", until { !SynthEngine.asleep })
    }

    /** The user's own files wait where they are too. */
    @Test fun aFileWaits() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(600_000, 0) }
        val file = java.io.File(Music.dir.apply { mkdirs() }, "made up.mp3").apply { writeBytes(ByteArray(64)) }
        try {
            volume(7)
            shown(library())
            Store.updateSettings { it.copy(look = it.look.copy(myMusic = true)) }; Music.refresh()
            assertTrue("the file plays", until { !SynthEngine.running && Music.playing })
            volume(0)
            assertTrue("it waits", until { !Music.playing })
            ticks(12_000)
            assertFalse("and stays so", Music.playing)
            assertEquals("made up", Music.now?.title)
            volume(3)
            assertTrue("it is back", until { Music.playing })
        } finally { file.delete(); Store.updateSettings { it.copy(look = it.look.copy(myMusic = false)) }; Music.refresh() }
    }
}
