package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.BatteryShow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pictures on Battery's and Clock's cards: every time and percentage in them is there whole. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w840dp-h400dp-land-xhdpi")
class StatusCardShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun nothingIsCut() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        var clock by mutableStateOf("12")
        var battery by mutableStateOf(BatteryShow.OFF)
        var clocks by mutableStateOf(false)
        var size by mutableStateOf(DpSize(180.dp, 143.dp))
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.size(size).clipToBounds()) { StatusScene(clock, battery, clocks) } } }
        val wrong = ArrayList<String>()
        var words = 0
        for (tag in listOf("en", "ar", "ja")) for (s in listOf(DpSize(180.dp, 143.dp), DpSize(150.dp, 110.dp), DpSize(330.dp, 220.dp), DpSize(120.dp, 70.dp)))
            for (c in listOf("12", "24", "system", "off")) for (b in BatteryShow.ids) for (k in listOf(false, true)) {
                Lang.choose(tag); size = s; clock = c; battery = b; clocks = k
                rule.mainClock.advanceTimeBy(200); rule.waitForIdle()
                fun walk(n: SemanticsNode) {
                    val said = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                    if (said != null) {
                        words++
                        // A cut one is narrower for its height than it was laid out.
                        val seen = n.boundsInRoot
                        val cut = seen.height < 1f || seen.width / seen.height < n.size.width.toFloat() / n.size.height * 0.96f
                        if (cut) wrong += "$tag $s $c $b $k: \"$said\" is cut"
                    }
                    n.children.forEach { walk(it) }
                }
                walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
            }
        assertTrue("nothing said", words > 100)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
