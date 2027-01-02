package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.ScrapeSource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The room round everything on every Settings page, its panels and the cards it opens, in every language, at the usual
 * text size and the largest: `spacing.txt` in the shots folder names each thing that touches or leaves its box, is cut,
 * or lies over its neighbour, and each such page is drawn beside it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3240dp-h2760dp-land-mdpi")
class SettingsSpacingShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val density = 369f / 160f

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "spacing").apply { mkdirs() }
    private val sweep by lazy { SpacingSweep(rule, density, dir) }

    @OptIn(ExperimentalLayoutApi::class)
    @Test fun roomEverywhere() {
        SettingsClarityShot.start(rule.activity)
        dir.listFiles()?.forEach { it.delete() }
        // With the menu over a game on: its rows are only there then.
        io.github.zahakj.tandem.monitor.MonitorLink.settings = io.github.zahakj.tandem.monitor.MonitorLink.settings.copy(menu = true)
        var scale by mutableStateOf(1f)
        var page by mutableStateOf("screens")
        var kind by mutableStateOf("rows")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, scale), LocalLayoutDirection provides Lang.layoutDirection) {
                TandemTheme {
                    val cat = settingsCatalog().firstOrNull { it.id == page }
                    Box(Modifier.fillMaxSize().background(Palette.Night)) {
                        key(page, kind) {
                            when (kind) {
                                "rows" -> Column(Modifier.width(500.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    cat?.sections?.forEachIndexed { i, s ->
                                        if (s.rows.isNotEmpty()) SettingsHeader(s.title, s.note, first = i == 0)
                                        for (r in s.rows) SettingRowCard(r) {}
                                    }
                                }
                                "panels" -> FlowRow(Modifier.width(1370.dp)) {
                                    for (r in cat?.sections.orEmpty().flatMap { it.rows }) Column(
                                        Modifier.padding(4.dp).width(264.dp).height(360.dp).background(Palette.Card).padding(SettingsGrid.PanelPadding),
                                    ) {
                                        PanelHeader(r.icon, r.color, r.label, r.shownValue)
                                        androidx.compose.foundation.layout.Spacer(Modifier.height(SettingsGrid.PanelGap))
                                        PanelBody(r)
                                    }
                                }
                                else -> Box(Modifier.requiredWidth(820.dp).requiredHeight(440.dp).padding(16.dp), contentAlignment = Alignment.Center) {
                                    SourceSheet(ScrapeSource.valueOf(kind), 780.dp, 420.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
        val pages = SettingsPlan.pages.keys.toList()
        for (l in Lang.offered) for (f in listOf(1f, 1.3f)) {
            rule.runOnUiThread { Lang.choose(l.tag); scale = f }
            for (p in pages) for (k in listOf("rows", "panels")) {
                rule.runOnUiThread { page = p; kind = k }
                Snapshot.sendApplyNotifications()
                sweep.sweep("$p $k ${l.tag} $f", draw = l.tag == "en" && f == 1.3f)
            }
            for (s in ScrapeSource.entries) {
                rule.runOnUiThread { kind = s.name }
                Snapshot.sendApplyNotifications()
                sweep.sweep("card ${s.name} ${l.tag} $f", draw = s == ScrapeSource.ScreenScraper)
            }
            File(dir, "spacing.txt").writeText(sweep.faults.joinToString("\n"))
        }
    }
}
