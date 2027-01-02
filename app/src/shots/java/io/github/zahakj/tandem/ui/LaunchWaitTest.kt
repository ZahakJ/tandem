package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Platforms
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A launch that waits to see what runs never shows the home again before it has its answer ([LaunchFx.run]). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h400dp-land-mdpi")
class LaunchWaitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val look = CompletableDeferred<(() -> Unit)?>()
    private var asked = false

    /** B, as the window hands it on, and then an answer that comes too late. */
    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        var last = home()
        repeat(15) { forward(32); val now = home(); assertTrue("it flickers: $last, $now", now >= last); last = now }
        assertEquals(255, last); assertFalse(LaunchFx.busy); assertEquals(null, LaunchFx.waiting)
        rule.runOnUiThread { look.complete { asked = true } }
        forward(500); assertEquals(255, home()); assertFalse(asked)
        assertEquals(null, org.robolectric.Shadows.shadowOf(rule.activity.application).nextStartedActivity)
    }
    @Test(timeout = 90_000) fun backFromTheDark() { begin(quick = true, held = false, wait = true); forward(800); assertTrue(home() < 60); back() }
    @Test(timeout = 90_000) fun backWhileItIsHeld() { begin(quick = false, held = true, wait = true); forward(700); assertTrue(home() < 200); back() }

    @After fun over() {
        LaunchFx.waiting?.drop()
        LaunchFx.done(); LaunchFx.problem = null; SettingsClarityShot.fresh()
    }

    private fun begin(quick: Boolean, held: Boolean, wait: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        rule.mainClock.autoAdvance = false
        rule.setContent { Box(Modifier.fillMaxSize().background(Color.Red)) { LaunchOverlay() } }
        forward(200)
        assertEquals(255, home())
        org.robolectric.Shadows.shadowOf(rule.activity.application).clearNextStartedActivities()
        val p = Platforms.all(ctx).first { it.id == "snes" }
        rule.runOnUiThread { LaunchFx.play(rule.activity, Launcher.Plan(Game(p, File("Made Up.sfc"), "Made Up", null), p.allPlayers.first(), null, null, false), quick, look, held, if (wait) io.github.zahakj.tandem.LaunchWait(ctx) else null) }
    }

    /** Frame by frame: moved on in one go, the time is over before the press is even composed. */
    private fun forward(ms: Long) { rule.waitForIdle(); repeat((ms / 16).toInt() + 1) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() } }
    /** How much of the red home is seen beside the card, 0 to 255. */
    private fun home(): Int {
        // The window draws by the system's clock, which stands still here: moved on, it draws what Compose has now.
        repeat(2) {
            SettingsClarityShot.picture(rule.activity).recycle()
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
            rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        }
        return SettingsClarityShot.picture(rule.activity).let { p -> android.graphics.Color.red(p.getPixel(60, 300)).also { p.recycle() } }
    }

    @Test(timeout = 90_000) fun theZoomsLastPictureStays() {
        begin(quick = true, held = false)
        forward(100); home().let { assertTrue("nothing moves at the press: $it, ${LaunchFx.playing}", it < 250) }
        forward(700)
        repeat(20) { home().let { assertTrue("the home is back: $it", it < 60) }; forward(50) }
        rule.runOnUiThread { look.complete { assertFalse("asked before the card is back", LaunchFx.busy); asked = true } }
        var last = home()
        repeat(20) { forward(32); val now = home(); assertTrue("it flickers: $last, $now", now >= last); last = now }
        assertTrue(asked); assertFalse(LaunchFx.busy); assertEquals(255, home())
    }

    /** After the first moment it says that it waits; not before, and not once it is over. */
    @Test(timeout = 90_000) fun aLongWaitSaysSo() {
        begin(quick = true, held = false, wait = true)
        fun said() = rule.onAllNodesWithText(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.play_wait)).fetchSemanticsNodes().size
        forward(1_000); assertEquals(0, said())
        forward(1_000); assertEquals(1, said()); System.getProperty("tandem.shots")?.let { d -> File(d).mkdirs(); File(d, "launch-wait.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        rule.runOnUiThread { LaunchFx.waiting!!.drop() }; forward(1_000); assertEquals(0, said())
    }

    @Test(timeout = 90_000) fun aHeldOneComesForwardAndZoomsOnceAnswered() {
        begin(quick = false, held = true)
        forward(700)
        val waits = home()
        assertTrue("no answer to the press: $waits, ${LaunchFx.playing}", waits < 200)
        forward(500); assertEquals(waits, home())
        rule.runOnUiThread { look.complete(null) }
        forward(200); home().let { assertTrue("it doesn't zoom: $it after $waits", it < waits) }
    }
}
