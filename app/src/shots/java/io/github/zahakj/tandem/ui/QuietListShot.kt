package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The one list of rows in motion: words are in the highlight's colors exactly where it is under them, in every frame. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w600dp-h600dp-mdpi")
class QuietListShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun near(a: Int, b: Color): Boolean { val c = Color(a); return abs(c.red - b.red) + abs(c.green - b.green) + abs(c.blue - b.blue) < 0.06f }
    private fun frame() { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    /** A frame that fails is kept: quiet-list/<name>.png. */
    private fun keep(b: android.graphics.Bitmap, name: String) = java.io.File(System.getProperty("tandem.shots") ?: "build/shots", "quiet-list").apply { mkdirs() }.let { d -> java.io.File(d, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; Unit }

    @Test fun wordsReadInEveryFrame() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        val at = mutableIntStateOf(0)
        lateinit var ink: RowInk
        rule.setContent {
            TandemTheme {
                ink = rowInk
                // Each row has one bar in its words' color over the left half; the right half shows where the highlight is.
                Box(Modifier.size(300.dp, 400.dp).background(ink.ground)) {
                    QuietList("reads", 6, at.intValue, 56.dp, ink, onTap = {}) { _, on -> Canvas(Modifier.fillMaxHeight().fillMaxWidth(0.5f)) { drawRect(if (on.value) ink.onMark else ink.ink) } }
                }
            }
        }
        repeat(60) { frame() }
        var between = 0
        for (to in listOf(1, 2, 0)) {
            rule.runOnUiThread { at.intValue = to }
            repeat(24) { n ->
                frame()
                val b = SettingsClarityShot.picture(rule.activity)
                if (n == 0 || n == 6 || n == 23) keep(b, "bars-$to-$n")
                // Three rows of 60, clear of the list's soft end.
                val marks = (0 until 180).map { near(b.getPixel(b.width * 3 / 4, it), ink.mark) }
                for (y in 3 until 177) {
                    // The highlight's own soft edge belongs to neither side, the gap between two rows to no row.
                    if ((-3..3).any { marks[y + it] != marks[y] } || y % 60 !in 5..54) continue
                    val p = b.getPixel(b.width / 4, y)
                    assertTrue("to row $to, frame $n, line $y: ${Integer.toHexString(p)} ${if (marks[y]) "on" else "beside"} the highlight", near(p, if (marks[y]) ink.onMark else ink.ink))
                }
                if (marks.indexOf(true).let { it >= 0 && it % 60 !in 0..4 }) between++
                b.recycle()
            }
        }
        assertTrue("some frames caught it between two rows: $between", between > 5)
    }

    /** The rows as they are, with their words: none is ever in its own light color on the highlight, at rest or on the way. */
    private fun words(tag: String, name: String, line: String) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        val at = mutableIntStateOf(0)
        lateinit var ink: RowInk
        rule.setContent {
            TandemTheme {
                ink = rowInk
                CompositionLocalProvider(LocalLayoutDirection provides if (tag == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Box(Modifier.size(300.dp, 400.dp).background(ink.ground)) {
                        QuietList("words", 6, at.intValue, 56.dp, ink, onTap = {}) { _, on -> QuietRow(name, line, ink, on, 56.dp, part = 0.5f, end = "24%") { } }
                    }
                }
            }
        }
        repeat(60) { frame() }
        for (to in listOf(1, 2, 0)) {
            rule.runOnUiThread { at.intValue = to }
            repeat(24) { n ->
                frame()
                val b = SettingsClarityShot.picture(rule.activity)
                if (n == 0 || n == 6 || n == 23) keep(b, "words-$tag-$to-$n")
                // A column at the edge no word reaches says where the highlight is.
                val marks = (0 until 180).map { near(b.getPixel(8, it), ink.mark) }
                var dark = 0
                for (y in 3 until 177) {
                    if (!(-3..3).all { marks[y + it] }) continue
                    for (x in 20 until 280) {
                        val p = b.getPixel(x, y)
                        assertTrue("to row $to, frame $n, $x,$y: ${Integer.toHexString(p)} on the highlight", !near(p, ink.ink))
                        if (near(p, ink.onMark)) dark++
                    }
                }
                if (n == 23) assertTrue("the row's words are on the highlight, dark: $dark", dark > 40)
                b.recycle()
            }
        }
    }

    @Test fun wordsOnTheHighlight() = words("en", "Lantern Bay", "All 34 earned")
    @Test fun wordsOnTheHighlightArabic() = words("ar", "خليج الفوانيس", "كل الإنجازات")
}
