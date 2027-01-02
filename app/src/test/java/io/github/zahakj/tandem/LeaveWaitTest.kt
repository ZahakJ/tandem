package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.LaunchFx
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** A start still waiting ([LaunchWait]) is called off when Tandem is left, and not by the game itself coming to the front. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-xhdpi")
class LeaveWaitTest {
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    private lateinit var library: ActivityController<MainActivity>

    @Before fun shown() {
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("sdcard")
        Store.init(app); Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false) }
        library = Robolectric.buildActivity(MainActivity::class.java)
        // Android's own word for the screen an activity is on, which this test's activities are made without.
        var c: Context = library.get()
        while (c is android.content.ContextWrapper) c = c.baseContext
        ReflectionHelpers.setField(c, "mContextType", 2)
        ReflectionHelpers.setField(c, "mDisplay", app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0))
        library.create().start().resume()
    }
    @After fun gone() { LaunchFx.waiting?.drop(); runCatching { library.pause().stop() }; runCatching { library.destroy() } }

    @Test(timeout = 60_000) fun anotherAppInFront() {
        val w = LaunchWait(app); library.pause(); assertFalse("only paused", w.dropped.isCompleted)
        library.stop(); assertTrue(w.dropped.isCompleted); assertFalse(w.claim()); assertNull(LaunchFx.waiting)
    }

    @Test(timeout = 60_000) fun homeWhereTandemIsHome() {
        val w = LaunchWait(app); library.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        assertTrue(w.dropped.isCompleted); assertFalse(w.claim())
    }

    @Test(timeout = 60_000) fun theGameItselfInFront() {
        val w = LaunchWait(app); assertTrue(w.claim()); library.pause().stop(); assertFalse(w.dropped.isCompleted)
    }
}
