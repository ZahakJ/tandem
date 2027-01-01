package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.SystemsData
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Settings › Library & art › ES-DE & Cocoon: its rows and what each shows, on and off. Pictures: <shots>/taking/. */
@OptIn(ExperimentalLayoutApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class TakingShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "taking").apply { mkdirs() } }

    @Test fun page() {
        SettingsClarityShot.start(rule.activity)
        val old = setOf("Emulators from ES-DE", "Read ES-DE again")
        var scale by mutableStateOf(1f)
        var before by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1.55f, scale), LocalLayoutDirection provides Lang.layoutDirection) {
                TandemTheme {
                    val sections = settingsCatalog().first { it.id == "library/esde" }.sections
                    Row(Modifier.fillMaxSize().background(Palette.Night)) {
                        key(before) {
                            Column(Modifier.width(430.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                sections.map { s -> s to s.rows.filter { !before || it.en in old } }.filter { it.second.isNotEmpty() }.forEachIndexed { i, (s, rows) ->
                                    SettingsHeader(s.title, s.note, first = i == 0)
                                    for (r in rows) SettingRowCard(r) {}
                                }
                            }
                            FlowRow(Modifier.width(800.dp)) {
                                for (r in sections.flatMap { it.rows }.filter { !before || it.en in old }) Column(Modifier.padding(4.dp).width(190.dp).height(330.dp).background(Palette.Card).padding(10.dp)) {
                                    PanelHeader(r.icon, r.color, r.label, r.shownValue)
                                    Spacer(Modifier.height(SettingsGrid.PanelGap))
                                    PanelBody(r)
                                }
                            }
                        }
                    }
                }
            }
        }
        fun shoot(name: String, lang: String, s: Float, b: Boolean, data: SystemsData) {
            rule.runOnUiThread { Lang.choose(lang); scale = s; before = b; SystemPrefs.update { data } }
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(2500)
            SettingsClarityShot.picture(rule.activity).let { p -> File(dir, "$name.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) }; p.recycle() }
        }
        val off = SystemsData(esDePictures = false, esDeVideos = false, esDeDetails = false, cocoonArt = false, cocoonDetails = false)
        shoot("before", "en", 1f, true, SystemsData())
        shoot("on", "en", 1f, false, SystemsData())
        shoot("off", "en", 1f, false, off)
        shoot("ar", "ar", 1f, false, off)
        shoot("fr-large", "fr", 1.3f, false, SystemsData())
        rule.runOnUiThread { Lang.choose("en"); SystemPrefs.update { SystemsData() } }
    }
}
