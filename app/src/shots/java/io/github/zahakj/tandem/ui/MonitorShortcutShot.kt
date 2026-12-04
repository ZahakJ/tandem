package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorSettings
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Settings › Two screens › Tandem Monitor's Open the Monitor with rows (MonitorSettingsRows.kt), at the Thor's
 * top-screen size, in English and Arabic: a Retroid Pocket with a picked button (and its suggestion offered), the
 * same before a button is picked, the Thor's middle button, and the popup that waits for the button. Only with
 * `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class MonitorShortcutShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() }

    @After fun reset() {
        MonitorKeyPick.kind = null
        MonitorKeyPick.access = null
        MonitorKeyPick.presetKey = null
        MonitorKeyPick.close()
    }

    private fun shoot(name: String, tag: String, kind: DeviceKind, s: MonitorSettings, access: Boolean, picking: Boolean = false) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        MonitorKeyPick.kind = kind
        MonitorKeyPick.access = access
        // A stand-in for the Retroid's bottom-left key, still unknown (ShortcutPresets.RETROID_BOTTOM_LEFT_KEY).
        MonitorKeyPick.presetKey = 188
        MonitorLink.settings = s
        if (picking) MonitorKeyPick.open { }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SettingsPage("screens/monitor") }
                    MonitorKeyPickOverlay()
                }
            }
        }
        repeat(8) { rule.mainClock.advanceTimeBy(500); rule.waitForIdle() }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "monitor-shortcut-$name-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val picked = MonitorSettings(shortcut = "key", shortcutKey = 109, shortcutGesture = "double")

    @Test fun retroidEn() = shoot("retroid", "en", DeviceKind.Retroid, picked, access = false)
    @Test fun retroidAr() = shoot("retroid", "ar", DeviceKind.Retroid, picked, access = false)
    @Test fun freshEn() = shoot("fresh", "en", DeviceKind.Other, MonitorSettings(), access = true)
    @Test fun freshAr() = shoot("fresh", "ar", DeviceKind.Other, MonitorSettings(), access = true)
    @Test fun thorEn() = shoot("thor", "en", DeviceKind.Thor, MonitorSettings(), access = true)
    @Test fun thorAr() = shoot("thor", "ar", DeviceKind.Thor, MonitorSettings(), access = true)
    @Test fun pickEn() = shoot("pick", "en", DeviceKind.Retroid, picked, access = true, picking = true)
    @Test fun pickAr() = shoot("pick", "ar", DeviceKind.Retroid, picked, access = true, picking = true)
}
