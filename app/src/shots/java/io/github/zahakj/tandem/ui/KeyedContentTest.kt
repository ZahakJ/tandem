package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** [KeyedContent] moves as AnimatedContent does, frame by frame, and shows what is new under the same key at once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h400dp-land-mdpi")
class KeyedContentTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Thing(val key: String, val words: String, val color: Color)

    private val a = Thing("a", "First", Color.Red); private val b = Thing("b", "Second one", Color.Green); private val c = Thing("c", "3", Color.Blue)
    private var shown by mutableStateOf(a)

    private fun spec(): ContentTransform = (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 4 }) togetherWith fadeOut(tween(120))

    @Composable private fun Face(t: Thing) = Column(Modifier.fillMaxSize().background(t.color.copy(alpha = 0.5f))) { Text(t.words) }

    private fun half(b: Bitmap, right: Boolean): IntArray = IntArray(400 * 400).also { b.getPixels(it, 0, 400, if (right) 400 else 0, 0, 400, 400) }

    /** Slowly, and faster than a change takes, there and back: both halves are the same picture in every frame. */
    @Test fun movesTheSame() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AnimatedContent(shown, Modifier.width(400.dp).height(400.dp), contentKey = { it.key }, transitionSpec = { spec() }, label = "own") { Face(it) }
                Box(Modifier.width(800.dp), contentAlignment = androidx.compose.ui.Alignment.TopEnd) {
                    KeyedContent(shown, Modifier.width(400.dp).height(400.dp), contentKey = { it.key }, transitionSpec = { spec() }, label = "keyed") { Face(it) }
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        var moving = 0
        for ((to, frames) in listOf(b to 30, c to 5, a to 4, b to 3, a to 6, c to 2, b to 30, a to 7, b to 30)) {
            rule.runOnUiThread { shown = to }
            repeat(frames) { f ->
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val p = SettingsClarityShot.picture(rule.activity)
                val l = half(p, false); val r = half(p, true)
                assertTrue("to ${to.key}, frame $f", l.contentEquals(r))
                if (l.toSet().size > 40) moving++
            }
        }
        assertTrue("$moving", moving > 20)
    }

    @Test fun newUnderTheSameKey() {
        rule.mainClock.autoAdvance = false
        rule.setContent { KeyedContent(shown, contentKey = { it.key }, transitionSpec = { spec() }, label = "keyed") { Face(it) } }
        rule.mainClock.advanceTimeBy(500)
        fun change(t: Thing) { rule.runOnUiThread { shown = t }; repeat(2) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() } }
        change(Thing("a", "Newer", Color.Red))
        rule.onAllNodesWithText("First").assertCountEquals(0); rule.onAllNodesWithText("Newer").assertCountEquals(1)
        // Also in the middle of a change, and for one that is back while it was leaving.
        change(b); change(Thing("b", "Second, newer", Color.Green))
        rule.onAllNodesWithText("Second, newer").assertCountEquals(1); rule.onAllNodesWithText("Second one").assertCountEquals(0)
        change(Thing("a", "Back", Color.Red))
        rule.onAllNodesWithText("Back").assertCountEquals(1); rule.onAllNodesWithText("Newer").assertCountEquals(0)
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText("Back").assertCountEquals(1); rule.onAllNodesWithText("Second, newer").assertCountEquals(0)
    }
}
