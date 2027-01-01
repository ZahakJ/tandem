package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.Brightness
import io.github.zahakj.tandem.monitor.DeviceState
import io.github.zahakj.tandem.monitor.Hub
import io.github.zahakj.tandem.monitor.HubHost
import io.github.zahakj.tandem.monitor.HubSection
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.Spot
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Brightness of two screens: the Monitor's Controls, the quick panel, the side panel and the settings' pictures. Only with `-Ptandem.shots[=folder]`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class BrightnessShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "bright").apply { mkdirs() } }
    private val host = object : HubHost { override fun close() {}; override fun watch() {} }

    @Before fun two() { Store.init(ctx); lower(9) }

    @After fun shut() {
        Panels.close(); Lang.choose("en"); Brightness.device = Brightness.Real
        MonitorLink.update(ctx) { MonitorSettings() }
    }

    private fun lower(level: Int?) { Brightness.device = Brightness.Lower({ level }, { _, _ -> true }); Brightness.readLower(ctx) }
    private fun together() = MonitorLink.update(ctx) { it.copy(brightTogether = true) }

    private fun shoot(name: String, tag: String = "en", density: Float = 369f / 160f, font: Float = 1f, screen: @Composable () -> Unit) {
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, font)) {
                TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night)) { screen() } }
            }
        }
        repeat(12) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(30) }
        File(dir, "$name-$tag.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable private fun Controls(both: Boolean, bottom: Int?) {
        val hub = androidx.compose.runtime.remember {
            Hub(ctx, host).apply {
                preview(DeviceState(perf = 1, fan = 4, hz = 60, rates = listOf(60, 120), focus = 0, style = 1, bypass = false, vibrate = true, led = true, landscape = false, screens = 0, wifi = true,
                    brightness = 11, volume = 9, maxVolume = 15, canWrite = true, bottomBrightness = bottom, bottomVolume = bottom?.let { 7 }, brightTogether = both), HubSection.Controls, Spot(1, 0))
            }
        }
        MonitorTheme { MonitorHub(hub, Snapshot(at = 1_795_000_000_000), MonitorSettings(), null) }
    }

    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsEach() = shoot("controls-each") { Controls(false, 9) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsBoth() = shoot("controls-both") { Controls(true, 9) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsArabic() = shoot("controls-each", "ar") { Controls(false, 9) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsLarge() = shoot("controls-large", "pt-BR", font = 1.3f) { Controls(false, 20) }

    @Test fun quickEach() { Panels.quick = true; shoot("quick-each") { QuickPanel() } }
    @Test fun quickBoth() { together(); Panels.quick = true; shoot("quick-both") { QuickPanel() } }
    @Test fun quickArabic() { Panels.quick = true; shoot("quick-each", "ar") { QuickPanel() } }
    @Test fun quickLarge() { Panels.quick = true; shoot("quick-large", "fr", font = 1.3f) { QuickPanel() } }
    @Config(qualifiers = "w640dp-h480dp-land-mdpi") @Test fun quickSmallOne() { lower(null); Panels.quick = true; shoot("quick-small-one", density = 1f) { QuickPanel() } }
    @Test fun sideEach() { Panels.side = true; shoot("side-each") { SidePanelHost() } }

    @Test fun pictures() = shoot("pictures") {
        Row(Modifier.padding(40.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (b in listOf(false, true)) Box(Modifier.size(180.dp, 130.dp)) { BrightnessScene(b) }
            for (n in Brightness.STEPS) Box(Modifier.size(180.dp, 130.dp)) { StepScene(n) }
        }
    }
}
