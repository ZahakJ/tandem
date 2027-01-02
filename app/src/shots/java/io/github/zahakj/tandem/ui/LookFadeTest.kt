package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
/** A setting's picture while its value is changed quickly: one look gives way to the next, never to the dark behind them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class LookFadeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun quickPressesNeverDip() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        var at by mutableStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme(bare = true) { Box(Modifier.size(480.dp)) { Showcase(listOf("a", "b", "c", "d"), at) { Box(Modifier.fillMaxSize().background(Color.White)) } } } }
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "look-fade").apply { mkdirs() }
        var darkest = 255
        for (n in 0 until 60) {
            if (n % 7 == 0 && n < 42) rule.runOnUiThread { at = intArrayOf(1, 2, 3, 2, 1, 0)[n / 7]; Snapshot.sendApplyNotifications() }
            rule.mainClock.advanceTimeBy(16); rule.waitForIdle()
            val b = SettingsClarityShot.picture(rule.activity)
            darkest = minOf(darkest, b.getPixel(240, 150) and 255)
            if (n % 3 == 0) File(dir, "%03d.png".format(n)).outputStream().use { android.graphics.Bitmap.createBitmap(b, 0, 0, 480, 360).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            b.recycle()
        }
        assertTrue("four white looks stay white all along: $darkest", darkest > 250)
    }
}
