package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.MainAwake
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.ToolPlan
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsState
import io.github.zahakj.tandem.data.ToolsStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Change layout beside a tool on one screen, for all four tools: every choice comes whole into view above the
 * buttons, with Up and Down and with a finger. change/<tool>-<size>-<language>-<row>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1100dp-land-mdpi")
class ToolChangeShot {
    @get:Rule(order = 0) val awake = MainAwake()
    @get:Rule(order = 1) val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "change").apply { mkdirs() } }

    private fun settle(ms: Int = 900) {
        repeat(ms / 100) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
    }

    private fun save(name: String, w: Int, h: Int) {
        val all = SettingsClarityShot.picture(rule.activity)
        val b = Bitmap.createBitmap(all, 0, 0, w, h)
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle(); all.recycle()
    }

    private fun node(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode()

    /** Where [tag] stands, cut by nothing. */
    private fun top(tag: String) = node(tag).positionInRoot.y
    private fun bottom(tag: String) = node(tag).let { it.positionInRoot.y + it.size.height }

    private fun through(size: String, lang: String, w: Int, h: Int, font: Float = 1f) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false) }
        SystemPrefs.update { it.copy(singleScreen = true) }
        ToolsStore.update { ToolsState() }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val d = LocalDensity.current
            Box(with(d) { Modifier.size((w * 2).toDp(), (h * 2).toDp()) }.clipToBounds()) {
                CompositionLocalProvider(LocalDensity provides Density(2f, font)) { SwapStage(ScreenSlot.Top) { TandemTheme { ToolStage(ToolChange.inTool) { } } } }
            }
        }
        for (p in ToolPlans.all) {
            rule.runOnUiThread { ToolChange.show(p) }; settle()
            byButtons(p, "${p.id}-$size-$lang", w * 2, h * 2)
            byFinger(p, "${p.id}-$size-$lang", w * 2, h * 2)
            rule.runOnUiThread { ToolChange.drop() }; settle(300)
        }
        rule.runOnUiThread { SystemPrefs.update { it.copy(singleScreen = false) } }
    }

    private fun byButtons(p: ToolPlan, name: String, w: Int, h: Int) {
        for (r in 1..p.lines.size) {
            rule.runOnUiThread { ToolChange.pad(0, 1) }; settle()
            save("$name-$r", w, h)
            val row = "tool-row-$r"
            // A line higher than the list shows the value chosen; every other stands whole.
            val whole = node(row).size.height <= node(LIST).size.height
            seen(if (whole) row else "$row-${ToolChange.chosen(p, r)}", "$name, row $r by buttons")
        }
        // And back up: the layouts lead again.
        repeat(p.lines.size) { rule.runOnUiThread { ToolChange.pad(0, -1) }; settle() }
        seen("tool-${p.layouts.first()}", "$name, the layouts again")
    }

    private fun byFinger(p: ToolPlan, name: String, w: Int, h: Int) {
        repeat(3) { rule.onNodeWithTag(LIST).performTouchInput { swipe(Offset(center.x, height * 0.85f), Offset(center.x, height * 0.1f), 250) }; settle() }
        save("$name-finger", w, h)
        val last = "tool-row-${p.lines.size}"
        assertTrue("$name: the last line's end above the buttons, by finger", bottom(last) <= bottom(LIST) + 1f)
        seen("$last-${p.lines.last().values.last()}", "$name, the last value by finger")
    }

    /** [tag] stands whole inside the list, and nothing is left to scroll for under the very last one. */
    private fun seen(tag: String, what: String) {
        val axis = node(LIST).config[SemanticsProperties.VerticalScrollAxisRange]
        val say = "$what: ${top(tag)}..${bottom(tag)} in ${top(LIST)}..${bottom(LIST)}, scrolled ${axis.value()} of ${axis.maxValue()}"
        assertTrue(say, top(tag) >= top(LIST) - 1f && bottom(tag) <= bottom(LIST) + 1f)
    }

    @Test fun small() = through("43", "en", 640, 480)
    @Test fun smallJapanese() = through("43", "ja", 640, 480)
    @Test fun smallArabic() = through("43", "ar", 640, 480)
    @Test fun smallLarge() = through("43-large", "fr", 569, 427, 1.3f)
    @Test fun wide() = through("169", "en", 854, 480)

    private companion object { const val LIST = "tool-change-list" }
}
