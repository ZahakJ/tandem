package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.MenuItem
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** How Pip moves in the menu over a game: its head comes at once over the bar, and a lean goes as softly as it came. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class MenuPipMovesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "menu-pip").apply { mkdirs() } }
    private fun step(ms: Long) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    private fun look(name: String) = SettingsClarityShot.picture(rule.activity).also { b -> File(dir, name + ".png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun headOverTheBarAtOnce() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        var open by mutableStateOf(false)
        // Enough of them for every way of coming up.
        rule.setContent { TandemTheme(bare = true) { Row(Modifier.fillMaxSize().background(Color.Black)) { if (open) repeat(12) { Box(Modifier.size(120.dp).clipToBounds()) { MenuPip(MenuItem.Resume, 1f, 120.dp, false, false, false, below = true, spec = null, hour = 12) } } } } }
        step(100)
        rule.runOnUiThread { open = true }
        step(16); repeat(9) { step(16) }
        val b = look("bar-after-150ms")
        val up = (0 until 12).map { n -> (0 until 120).firstOrNull { y -> (n * 120 until n * 120 + 120).any { x -> b.getPixel(x, y) and 0xFFFFFF != 0 } }?.let { 120 - it } ?: 0 }
        assertTrue("a good part of every head is there after 150 ms: $up", up.all { it > 60 })
    }

    @Test fun leanGoesSoftly() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        var item by mutableStateOf(MenuItem.Monitor)
        rule.setContent { TandemTheme(bare = true) { Box(Modifier.size(500.dp).background(Color.Black)) { Box(Modifier.size(400.dp).clipToBounds()) { MenuPip(item, 1f, 300.dp, false, false, false, Modifier, spec = null, hour = 12) } } } }
        repeat(120) { step(16) }
        // The middle of its upper part.
        fun top(b: android.graphics.Bitmap): Float { var sum = 0L; var n = 0; for (y in 0 until 130 step 3) for (x in 0 until 400 step 2) if (b.getPixel(x, y) and 0xFFFFFF != 0) { sum += x; n++ }; return if (n == 0) 0f else sum.toFloat() / n }
        val leaning = top(look("lean"))
        rule.runOnUiThread { item = MenuItem.Screenshot }
        var last = leaning; var most = 0f
        repeat(60) { n -> step(16); val now = top(look("leaving-%03d".format(n))); most = maxOf(most, kotlin.math.abs(now - last)); last = now }
        assertTrue("it leaned, and stands straight: $leaning, $last", kotlin.math.abs(leaning - last) > 8f)
        assertTrue("never more than a little from frame to frame: $most of ${last - leaning}", most < kotlin.math.abs(last - leaning) * 0.45f)
    }
}
