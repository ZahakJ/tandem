package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.Music
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The music never outlives Tandem's time on screen, whatever order Android starts and stops its windows in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-xhdpi")
class MusicSleepTest {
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
    private fun power(on: Boolean) {
        shadowOf(app.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(on)
        app.sendBroadcast(Intent(if (on) Intent.ACTION_SCREEN_ON else Intent.ACTION_SCREEN_OFF))
        ticks(100)
    }
    private fun silent(why: String) {
        assertTrue(why, until { !Music.playing })
        // Longer than the look that starts missing music again.
        ticks(12_000)
        assertFalse("$why, and stays so", Music.playing)
    }

    @After fun gone() { for (c in open) runCatching { c.pause().stop().destroy() }; until { !Music.playing } }

    /** A new library took over while the old one was still up: the old one stops after it. */
    @Test fun sleepsAfterASecondLibrary() {
        val old = library(); shown(old)
        assertTrue("it plays", until { Music.playing })
        old.pause()
        val new = library(); shown(new)
        old.stop().destroy()
        ticks(2_000)
        assertTrue("the one in front plays on", Music.playing)
        power(false)
        new.pause().stop()
        silent("asleep")
        power(true)
        new.start().resume()
        assertTrue("awake", until { Music.playing })
    }

    /** A window that never says it stopped: the screen going off is enough. */
    @Test fun sleepsWhateverTheWindowsSay() {
        val lost = Any()
        val one = library(); shown(one)
        Music.resume(lost)
        assertTrue("it plays", until { Music.playing })
        one.pause().stop()
        ticks(2_000)
        assertTrue("the lost one keeps it on", Music.playing)
        power(false)
        silent("asleep")
        power(true)
        ticks(12_000)
        assertFalse("awake with nothing of Tandem in front", Music.playing)
    }

    /** The screen goes off and comes back with the window started all along (a single screen, some devices). */
    @Test fun comesBackWithoutAStart() {
        val one = library(); shown(one)
        assertTrue("it plays", until { Music.playing })
        power(false)
        silent("asleep")
        power(true)
        assertTrue("awake", until { Music.playing })
    }

    /** Closed without a second one: gone from the list, and silent. */
    @Test fun closedIsSilent() {
        val one = library(); shown(one)
        assertTrue("it plays", until { Music.playing })
        one.pause().stop().destroy()
        silent("closed")
    }
}
