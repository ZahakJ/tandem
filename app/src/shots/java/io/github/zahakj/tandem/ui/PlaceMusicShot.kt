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
import io.github.zahakj.tandem.Lang
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Settings › Sound with Music for each place on it, and the row's picture off and on. music/places-*.png; only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class PlaceMusicShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "music")

    @After fun after() {
        Lang.choose("en")
        while (Nav.back()) Unit
        Nav.route = Route.Home
    }

    private fun pass(ms: Long) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }

    private fun save(name: String) = File(dir, "$name.png").apply { parentFile?.mkdirs() }.outputStream().use {
        SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it)
    }

    @Test fun places() {
        SettingsClarityShot.start(rule.activity)
        rule.mainClock.autoAdvance = false
        var page by mutableStateOf(true)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                TandemTheme {
                    if (page) Box(Modifier.fillMaxSize().background(Palette.Night)) { SettingsPage("sound") }
                    else Row(Modifier.fillMaxWidth().background(Palette.Card).padding(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        for (on in listOf(false, true)) Box(Modifier.width(420.dp).height(260.dp)) { PlaceMusicScene(on) }
                    }
                }
            }
        }
        for (lang in listOf("en", "ar")) {
            rule.runOnUiThread { Lang.choose(lang); page = true; Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route("sound")) }
            pass(3000)
            save("places-page-$lang")
            rule.runOnUiThread { while (Nav.back()) Unit; Nav.route = Route.Home; page = false }
            pass(1000)
            save("places-$lang")
        }
        assertTrue("it has its own picture", hasSwitchScene("Music for each place"))
    }
}
