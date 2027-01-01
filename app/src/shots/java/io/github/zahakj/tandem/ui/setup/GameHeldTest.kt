package io.github.zahakj.tandem.ui.setup

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.Ambient
import io.github.zahakj.tandem.ui.SettingsClarityShot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** With something of Android's in front (Home, a permission) the setup's game stands as it was, and goes on from there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h180dp-land-mdpi")
class GameHeldTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun pass(ms: Int) = repeat(ms / 40) {
        Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(40, TimeUnit.MILLISECONDS)
        rule.mainClock.advanceTimeBy(40); rule.waitForIdle()
    }

    private fun picture(): Bitmap { pass(40); return SettingsClarityShot.picture(rule.activity) }

    private fun until(what: String, ok: (Long) -> Boolean) {
        var n = 0
        while (!ok(Ambient.ms % ROUND)) { assertTrue("never $what: the clock stands at ${Ambient.ms}", n++ < 600); pass(40) }
    }

    @Test fun standsAsItWas() {
        Store.init(ApplicationProvider.getApplicationContext<Application>())
        Store.updateSettings { it.copy(reduceMotion = false) }
        rule.mainClock.autoAdvance = false
        rule.setContent { GameAbove(paused = true, Modifier.fillMaxSize()) }
        val scenario = rule.activityRule.scenario

        // In the middle of a hop, no key there.
        until("mid-hop") { it in 1000L..1400L }
        scenario.moveToState(Lifecycle.State.STARTED)
        val left = picture()
        val at = Ambient.ms
        assertTrue("it has to be in the air: ${paused(at)}", HopGame.over(paused(at)) > 0.1f)
        assertTrue("left at ${at % ROUND}", at % ROUND in 1000L..1700L)
        pass(600)
        assertEquals("the clock went on behind Android", at, Ambient.ms)
        assertTrue("the picture moved behind Android", left.sameAs(picture()))
        assertTrue("it snapped to the held picture", key(left) != KEY)
        scenario.moveToState(Lifecycle.State.RESUMED)
        pass(40)
        assertTrue("it jumped by ${Ambient.ms - at} ms on the way back", Ambient.ms - at in 0L..200L)

        // Held still, with the pause key.
        until("held") { it in HOLD.toLong() + 200L..HOLD.toLong() + 400L }
        val held = picture()
        assertEquals("no pause key", KEY, key(held))
        scenario.moveToState(Lifecycle.State.STARTED)
        pass(400)
        assertTrue("held still, it changed behind Android", held.sameAs(picture()))
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue("held still, it changed on the way back", held.sameAs(picture()))
        until("going on") { it > ON.toLong() + 300L }
        assertFalse("it never went on", held.sameAs(picture()))
    }

    /** The dark bar of the pause key, left of the middle. */
    private fun key(b: Bitmap) = b.getPixel(b.width / 2 - b.height / 29, (b.height * HopGame.KEY_Y / 1080f).toInt())

    private companion object { const val KEY = 0xFF17132A.toInt() }
}
