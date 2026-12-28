package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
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

/** The order in which a place comes and goes on two screens, frame by frame ([PlaceTurn], [PlaceCover]). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h400dp-land-mdpi")
class PlaceTurnTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var showing by mutableStateOf(false)
    private var second by mutableStateOf(false)
    private var taps = 0

    @Composable private fun Screen(slot: ScreenSlot) = CompositionLocalProvider(LocalScreenSlot provides slot) {
        Box(Modifier.width(400.dp).fillMaxHeight()) {
            Box(Modifier.fillMaxSize().underPlaces().background(Color.Red).clickable { taps++ }) { Text("home $slot") }
            PlaceTurn(showing && !second, Modifier.fillMaxSize(), still = true) { Box(Modifier.fillMaxSize().background(Color.Blue)) { Text("page $slot") } }
            PlaceTurn(second, Modifier.fillMaxSize(), still = true) { Text("other $slot") }
        }
    }

    private fun start(two: Boolean = true) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        ScreenRoles.hasBottom = two; ScreenRoles.bottomTaken = false
        rule.mainClock.autoAdvance = false
        rule.setContent { Row { Screen(ScreenSlot.Top); Screen(ScreenSlot.Bottom) } }
        frames(10)
    }

    @After fun over() { animation(AnimationStyle.Smooth); SettingsClarityShot.fresh() }

    private fun animation(a: AnimationStyle) {
        val live = Themes::class.java.declaredFields.first { it.name == "live\$delegate" }.apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (live.get(Themes) as MutableState<ThemeSpec>).value = BuiltInThemes.PastelNight.copy(animation = a)
    }

    private fun frame() { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    private fun frames(n: Int) = repeat(n) { frame() }
    private fun set(f: () -> Unit) = rule.runOnUiThread(f)
    private fun has(words: String) = rule.onAllNodesWithText(words, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun covers(s: ScreenSlot) = PlaceCover.covers(s)

    /** Opens the place, up to the frame its upper page is there. */
    private fun open() { set { showing = true }; var n = 0; while (!has("page Top")) { frame(); assertTrue("it never came", ++n < 5) } }

    /** The frame in which [what] is first so, counted from 1. */
    private fun first(vararg what: () -> Boolean): List<Int> {
        val at = IntArray(what.size)
        for (f in 1..30) { frame(); what.forEachIndexed { i, w -> if (at[i] == 0 && w()) at[i] = f } }
        return at.toList()
    }

    @Test fun oneScreenAfterTheOther() {
        start()
        set { showing = true }
        val (top, low, whole) = first({ has("page Top") }, { has("page Bottom") }, { covers(ScreenSlot.Top) && covers(ScreenSlot.Bottom) })
        assertTrue("made in frames $top and $low", top in 1..2 && low - top in 1..3)
        assertTrue("before it shows (90 ms): $low", low * 16 < 90)
        assertTrue("then the home isn't drawn: $whole", whole > low)
        set { showing = false }
        val (upBack, lowBack, gone) = first({ !covers(ScreenSlot.Top) }, { !covers(ScreenSlot.Bottom) }, { !has("page Top") && !has("page Bottom") })
        assertTrue("the homes come back in frames $upBack and $lowBack", upBack >= 1 && lowBack > upBack)
        assertTrue("under a cover still whole: $lowBack", lowBack * 16 < 90)
        assertTrue("the place goes last: $gone", gone > lowBack)
    }

    @Test fun aFingerBeforeThePageIsThereReachesNothing() {
        start()
        open()
        assertFalse(has("page Bottom"))
        rule.onRoot().performTouchInput { click(Offset(600f, 200f)) }
        frames(30)
        assertEquals(0, taps)
        set { showing = false }; frames(40)
        rule.onRoot().performTouchInput { click(Offset(600f, 200f)) }; frames(5)
        assertEquals("the home is itself again", 1, taps)
    }

    @Test fun leavingAtOnceMakesNoSecondPage() {
        start()
        open()
        set { showing = false }
        repeat(30) { frame(); assertFalse("frame $it", has("page Bottom")) }
        for (s in ScreenSlot.entries) assertFalse(covers(s))
        assertFalse(has("page Top")); assertFalse(PlaceCover.still)
    }

    @Test fun turnedRoundItIsWholeAgain() {
        for (n in 1..12) {
            if (n == 1) start()
            set { showing = true }; frames(30)
            set { showing = false }; frames(n)
            set { showing = true }
            repeat(30) { frame(); assertTrue("back after $n, frame $it", has("page Top") && has("page Bottom")) }
            for (s in ScreenSlot.entries) assertTrue("back after $n: $s", covers(s))
            assertTrue(PlaceCover.still)
            set { showing = false }; frames(30)
            for (s in ScreenSlot.entries) assertFalse("gone after $n: $s", covers(s))
            assertFalse("gone after $n", PlaceCover.still)
        }
    }

    /** From one place to another, also while the first is still coming. */
    @Test fun oneOverAnother() {
        start()
        for (n in listOf(2, 5, 30)) {
            set { showing = true }; frames(n)
            set { second = true }; frames(30)
            for (s in ScreenSlot.entries) { assertTrue("other $s", has("other $s")); assertFalse("page $s", has("page $s")); assertTrue("$s", covers(s)) }
            set { second = false; showing = false }; frames(30)
            for (s in ScreenSlot.entries) assertFalse("$s", covers(s))
            assertFalse(PlaceCover.still)
        }
    }

    @Test fun withoutAnimationsNoFrameIsEmpty() {
        start(); animation(AnimationStyle.Off); frames(3)
        repeat(2) {
            open()
            assertTrue("both at once", has("page Bottom"))
            frames(5)
            set { showing = false }
            repeat(5) { f ->
                frame()
                // The page whole or the home whole, on either screen.
                val p = SettingsClarityShot.picture(rule.activity)
                for (x in listOf(200, 600)) p.getPixel(x, 300).let { assertTrue("frame $f at $x: ${Integer.toHexString(it)}", it == android.graphics.Color.BLUE || it == android.graphics.Color.RED) }
                p.recycle()
            }
            for (s in ScreenSlot.entries) assertFalse("$s", covers(s))
            assertFalse(has("page Top") || has("page Bottom"))
        }
    }

    /** With one screen, whichever it is, there is nothing to wait for. */
    @Test fun oneScreenAtOnce() {
        start(two = false)
        set { showing = true }
        val (top, low) = first({ has("page Top") }, { has("page Bottom") })
        assertEquals(top, low)
    }
}
