package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.BatteryManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A battery on its charger in the quick panel, the side panel and the battery widget: Tandem's own bolt beside the
 * number, never the emoji. At the Thor's top screen, in English and Arabic. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ChargeShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "charge").apply { mkdirs() } }

    @Before fun plugIn() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Shadows.shadowOf(ctx.getSystemService(BatteryManager::class.java)).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 82)
        @Suppress("DEPRECATION")
        ctx.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING)
                .putExtra(BatteryManager.EXTRA_LEVEL, 82).putExtra(BatteryManager.EXTRA_SCALE, 100)
                .putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_AC).putExtra(BatteryManager.EXTRA_TEMPERATURE, 310),
        )
        Store.init(ctx)
    }

    @After fun shut() { Panels.close(); Lang.choose("en") }

    private fun shoot(name: String, tag: String, screen: @Composable () -> Unit) {
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night)) { screen() } }
            }
        }
        repeat(12) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(40) }
        File(dir, "$name-$tag.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val said = rule.onAllNodes(SemanticsMatcher("words") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { n -> n.config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().map { it.text } }
        assertTrue("the level is not shown: $said", said.any { "82" in it })
        assertEquals(emptyList<String>(), said.filter { "⚡" in it })
    }

    @Test fun quick() { Panels.quick = true; shoot("quick", "en") { QuickPanel() } }
    @Test fun quickArabic() { Panels.quick = true; shoot("quick", "ar") { QuickPanel() } }
    @Test fun side() { Panels.side = true; shoot("side", "en") { SidePanelHost() } }
    @Test fun sideArabic() { Panels.side = true; shoot("side", "ar") { SidePanelHost() } }
    @Test fun widget() = shoot("widget", "en") { Widgets() }
    @Test fun widgetArabic() = shoot("widget", "ar") { Widgets() }

    /** The Native badge in a line of facts, small and large, and what the row of details says. */
    @Test fun native() = shoot("native", "en") { NativeLines() }
    @Test fun nativeArabic() = shoot("native", "ar") { NativeLines() }

    @Composable
    private fun NativeLines() = androidx.compose.foundation.layout.Column(Modifier.padding(40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        val facts = listOf("Switch", Tx.numbers("2026"), "★ 4.7", withBolt(Tx.s(R.string.library_extras_native_badge)), "82").joinParts()
        for (style in listOf(MaterialTheme.typography.titleSmall, MaterialTheme.typography.headlineMedium)) SignText(facts, style, Palette.Text)
        Box(Modifier.width(150.dp)) { SignText(facts, MaterialTheme.typography.titleSmall, Palette.Mint, maxLines = 2) }
    }

    /** The battery widget in each of its sizes, and a small one shrunk as the gallery shows it. */
    @Composable
    private fun Widgets() = Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val kind = WidgetKinds.byId("battery")!!
        for (size in kind.sizes) ScaledPreview(Widget("w-$size", "battery", size), size, WidgetArea.Top, DpSize(220.dp, 330.dp))
        ScaledPreview(Widget("w-gallery", "battery", kind.defaultSize), kind.defaultSize, WidgetArea.Top, DpSize(80.dp, 60.dp))
    }
}
