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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    private fun lower(level: Int?) { Brightness.device = Brightness.Lower({ level?.toFloat() }, { _, _, _ -> true }); Brightness.readLower(ctx) }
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

    @Composable private fun Controls(both: Boolean, bottom: Int?, stuck: Boolean = false) {
        val hub = androidx.compose.runtime.remember {
            Hub(ctx, host).apply {
                preview(DeviceState(perf = 1, fan = 4, hz = 60, rates = listOf(60, 120), focus = 0, style = 1, bypass = false, vibrate = true, led = true, landscape = false, screens = 0, wifi = true,
                    brightness = 11, volume = 9, maxVolume = 15, canWrite = true, bottomBrightness = bottom, bottomVolume = bottom?.let { 7 }, brightTogether = both, lowerThere = bottom != null, lowerStuck = stuck), HubSection.Controls, Spot(1, 0))
            }
        }
        MonitorTheme { MonitorHub(hub, Snapshot(at = 1_795_000_000_000), MonitorSettings(), null) }
    }

    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsEach() = shoot("controls-each") { Controls(false, 9) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsBoth() = shoot("controls-both") { Controls(true, 9) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsArabic() = shoot("controls-each", "ar") { Controls(false, 9) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsLarge() = shoot("controls-large", "pt-BR", font = 1.3f) { Controls(false, 20) }

    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsStuck() = shoot("controls-stuck") { Controls(false, 9, stuck = true) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsStuckArabic() = shoot("controls-stuck", "ar") { Controls(false, 9, stuck = true) }
    @Config(qualifiers = "w1240dp-h1080dp-land-mdpi") @Test fun controlsStuckLarge() = shoot("controls-stuck-large", "es", font = 1.3f) { Controls(false, 9, stuck = true) }

    @Test fun quickEach() { Panels.quick = true; shoot("quick-each") { QuickPanel() } }
    @Test fun quickBoth() { together(); Panels.quick = true; shoot("quick-both") { QuickPanel() } }
    @Test fun quickArabic() { Panels.quick = true; shoot("quick-each", "ar") { QuickPanel() } }
    @Test fun quickLarge() { Panels.quick = true; shoot("quick-large", "fr", font = 1.3f) { QuickPanel() } }
    @Config(qualifiers = "w640dp-h480dp-land-mdpi") @Test fun quickSmallOne() { lower(null); Panels.quick = true; shoot("quick-small-one", density = 1f) { QuickPanel() } }
    /** A finger drawn along the one slider, with a bottom screen that takes levels and with one that refuses them all. */
    private fun finger(takes: Boolean) {
        var got = 9f; var asked = 0
        Brightness.device = Brightness.Lower({ got }, { _, l, _ -> asked++; if (takes) got = l; takes }); Brightness.forget(); Brightness.readLower(ctx)
        Panels.quick = true
        shoot(if (takes) "quick-finger" else "quick-refused") { QuickPanel() }
        val name = io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.panels_quick_brightness)
        // A name is measured more than once: the places are what counts.
        fun bars() = rule.onAllNodes(androidx.compose.ui.test.hasText(name, substring = true), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0 }.distinctBy { it.top }.also { assertEquals("one slider", 1, it.size) }.first()
        val was = bars()
        fun still() = assertEquals("one slider, exactly where it was", was, bars())
        val seen = ArrayList<Float>()
        repeat(3) { round ->
            rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(was.left + 4, was.center.y)) }
            for (k in 1..20) {
                rule.onRoot().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(if (round == 1) 9f else 15f, 0f)) }
                rule.mainClock.advanceTimeBy(16); assertTrue("slow", Brightness.settled(5_000)); seen += SystemControls.brightnessFine(ctx)
                still()
            }
            rule.onRoot().performTouchInput { up() }
            rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
            still()
        }
        assertTrue("the top screen goes along without steps: $seen", seen.take(20).distinct().size > 12)
        assertTrue("$asked", asked > 0)
        // A tap sets it there too, and leaves Auto as it is.
        val auto = SystemControls.autoBrightness(ctx); val before = SystemControls.brightnessFine(ctx)
        rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(bars().left + 6, was.center.y)) }
        rule.mainClock.advanceTimeBy(300); rule.waitForIdle(); still()
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle(); assertTrue("slow", Brightness.settled(5_000))
        assertTrue("a tap at its start", SystemControls.brightnessFine(ctx) < minOf(before, 3f)); assertEquals(auto, SystemControls.autoBrightness(ctx))
        if (takes) assertEquals(SystemControls.brightnessFine(ctx), got, 0.3f) else assertEquals(9f, got)
    }
    @Test fun aFingerMovesBothScreens() = finger(takes = true)
    @Test fun nothingGoesWhenTheBottomScreenRefuses() = finger(takes = false)

    /** The picture beside a row: a look that is chosen shows at once and stays; before that each has its turn. */
    @Test fun theChosenLookStays() {
        val names = listOf("a" to "Tandem's", "b" to "Maker's", "c" to "Both")
        val now = androidx.compose.runtime.mutableStateOf("b")
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.size(400.dp)) { ChoiceShowcase(names, now.value, Palette.Sky) { androidx.compose.material3.Text("picture $it") } } } }
        fun there(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        fun pass(ms: Long) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
        pass(1_000)
        assertTrue(there("picture b"))
        for (to in listOf("a", "c", "b")) {
            rule.runOnUiThread { now.value = to; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
            rule.waitForIdle()
            pass(1_500)
            repeat(6) {
                val seen = names.flatMap { (id, name) -> listOf("picture $id", name) }.filter(::there)
                assertEquals("$to and nothing else", listOf("picture $to", names.first { it.first == to }.second), seen)
                pass(1_500)
            }
        }
    }

    @Test fun sideEach() { Panels.side = true; shoot("side-each") { SidePanelHost() } }

    @Test fun pictures() = shoot("pictures") {
        Row(Modifier.padding(40.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (b in listOf(false, true)) Box(Modifier.size(180.dp, 130.dp)) { BrightnessScene(b) }
            for (n in Brightness.STEPS) Box(Modifier.size(180.dp, 130.dp)) { StepScene(n) }
        }
    }
}
