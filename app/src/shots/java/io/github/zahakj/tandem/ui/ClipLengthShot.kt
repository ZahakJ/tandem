package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.GameClip
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Settings › Two screens › Companion & captures with Clip length on it, and the row's picture for each length. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ClipLengthShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "clips")

    @After fun after() {
        SystemPrefs.update { it.copy(clipSeconds = 15) }
        Lang.choose("en")
        while (Nav.back()) Unit
        Nav.route = Route.Home
    }

    private fun pass(ms: Long) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }

    private fun save(name: String) = File(dir, "$name.png").apply { parentFile?.mkdirs() }.outputStream().use {
        SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it)
    }

    @Test fun lengths() {
        SettingsClarityShot.start(rule.activity)
        rule.mainClock.autoAdvance = false
        var page by mutableStateOf(true)
        var row by mutableStateOf<SettingRow?>(null)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                TandemTheme {
                    if (page) Box(Modifier.fillMaxSize().background(Palette.Night)) { SettingsPage("screens/companion") }
                    else {
                        val now = settingsCatalog().flatMap { c -> c.sections.flatMap { it.rows } }.first { it.en == "Clip length" }
                        androidx.compose.runtime.SideEffect { row = now }
                        Row(Modifier.fillMaxWidth().background(Palette.Card).padding(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            for (s in GameClip.LENGTHS) Box(Modifier.width(280.dp).height(210.dp)) { now.optionLook?.invoke("$s") }
                        }
                    }
                }
            }
        }
        for (lang in listOf("en", "ar")) {
            rule.runOnUiThread { Lang.choose(lang); page = true; Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route("screens/companion")) }
            pass(3000)
            save("page-$lang")
            rule.runOnUiThread { while (Nav.back()) Unit; Nav.route = Route.Home; page = false }
            pass(1000)
            save("lengths-$lang")
        }
        val r = row
        assertNotNull("the row is in Settings", r)
        assertEquals("15", r!!.selected)
        assertTrue("it has its own picture", hasScenes(r.en))
        rule.runOnUiThread { r.pick!!.invoke("60") }
        assertEquals(60, SystemPrefs.data.clipSeconds)
        assertEquals(60, GameClip.length())
    }
}
