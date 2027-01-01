package io.github.zahakj.tandem

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl
import java.util.concurrent.TimeUnit

/**
 * The companion with no game running, back to Tandem: its opaque window never fades in its own drawing (it showed its
 * earlier pictures through itself, then cut to Tandem); Android fades the window, on its last picture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CompanionLeaveTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun pass(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    private val opened = ArrayList<ActivityController<CompanionActivity>>()

    private fun still(on: Boolean) = Store.updateSettings { it.copy(reduceMotion = on) }

    @Before fun start() { Store.init(ctx); SystemPrefs.init(ctx); still(false); ShadowSettings.setCanDrawOverlays(true) }

    /** As Android does with one that finished. Left standing, its clock ran on under the next test class in this process, which then never came to rest. */
    @After fun end() { still(true); opened.forEach { it.pause().stop().destroy() }; pass(50); still(false) }

    private fun open(): CompanionActivity {
        val i = CompanionInfo.noGame().putInto(Intent(ctx, CompanionActivity::class.java)).putExtra(GameCompanion.X_PANEL, true)
        val c = Robolectric.buildActivity(CompanionActivity::class.java, i).create()
        opened += c
        val a = c.get()
        // An activity made here knows no display, which the window's own context is made from: it is given one.
        val display = ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        ContextWrapper::class.java.getDeclaredField("mBase").apply { isAccessible = true }.set(a, ctx.createDisplayContext(display))
        c.start().postCreate(null).resume()
        // It comes up without motion: the clock its art drifts on asks for a frame after each frame, and Robolectric waited
        // a minute for that to end. Then its window is opened again with motion, and looked at before any of it can run.
        still(true); c.visible(); pass(50); still(false)
        a.panel.close(); a.panel.open()
        assertTrue(a.panel.up)
        return a
    }

    private fun windows(a: CompanionActivity): List<View> =
        (shadowOf(a.windowContext().getSystemService(WindowManager::class.java)) as ShadowWindowManagerImpl).views
            .filter { (it.layoutParams as? WindowManager.LayoutParams)?.title == "Tandem companion" }

    @Test fun androidFadesTheWindowNotItsDrawing() {
        val w = windows(open()).single()
        assertEquals(R.style.Tandem_Panel, (w.layoutParams as WindowManager.LayoutParams).windowAnimations)
        assertEquals(1f, w.alpha); assertEquals(0f, w.translationY)
    }

    @Test fun everyWayBackTakesItAwayAtOnce() {
        for (code in listOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_START)) {
            val a = open()
            val w = windows(a).single()
            w.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            // Gone in the same step, before it could draw anything else; and as it stood.
            assertTrue("$code", windows(a).isEmpty())
            assertEquals(1f, w.alpha); assertEquals(0f, w.translationY)
            assertFalse(a.panel.up); assertTrue(a.isFinishing)
        }
    }
}
