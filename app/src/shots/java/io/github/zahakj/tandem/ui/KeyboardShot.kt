package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Chords
import io.github.zahakj.tandem.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The keyboards: typing a login, and searching Settings, on the top screen, with the hints the bottom screen has. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1220dp-land-mdpi")
class KeyboardShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun keyboards() {
        SettingsClarityShot.start(rule.activity)
        var scale by mutableStateOf(1f)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, scale), LocalLayoutDirection provides Lang.layoutDirection) {
                TandemTheme {
                    Column(Modifier.background(Palette.Night)) {
                        Box(Modifier.fillMaxWidth().height(444.dp)) {
                            SettingsSearchOverlay()
                            TextEntryOverlay()
                        }
                        // As wide as the bottom screen (1240 px), in the bar it has there.
                        Box(Modifier.fillMaxWidth().height(84.dp).background(Palette.NightDeep), contentAlignment = Alignment.Center) {
                            Box(Modifier.width((1240f / (369f / 160f)).dp), contentAlignment = Alignment.Center) { KeyHints.row?.let { KeyHintBar(content = it) } }
                        }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "keyboard").apply { mkdirs() }
        fun shoot(name: String) {
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(2500)
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(500)
            File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        for (tag in listOf("en", "fr", "ar", "ja", "es", "pt-BR", "zh-CN")) for (f in listOf(1f, 1.3f)) {
            rule.runOnUiThread { SettingsClarityShot.twoScreens(); Lang.choose(tag); scale = f; TextEntry.ask({ "ScreenScraper" }, "player.one@", note = { "https://www.screenscraper.fr" }) {} }
            shoot("typing-$tag-$f")
            // A password has one hint more (show it), and the most hints of all.
            rule.runOnUiThread { TextEntry.request = null; TextEntry.ask({ "ScreenScraper" }, "pass", secret = true) {} }
            shoot("secret-$tag-$f")
            rule.runOnUiThread { TextEntry.request = null; SettingsSearch.show(); SettingsSearch.query = "b" }
            shoot("search-$tag-$f")
            rule.runOnUiThread { SettingsSearch.close() }
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(1000)
        }
    }

    /** X held deletes on; a touch beside the keyboard loses nothing. */
    @Test fun heldAndBeside() {
        SettingsClarityShot.start(rule.activity)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f)) {
                TandemTheme { Box(Modifier.fillMaxWidth().height(444.dp)) { TextEntryOverlay() } }
            }
        }
        fun settle() { Snapshot.sendApplyNotifications(); repeat(10) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() } }
        settle()
        fun key(code: Int, action: Int, repeat: Int = 0) = rule.runOnUiThread { Chords.onKey(KeyEvent(0L, repeat * 50L, action, code, repeat), code); Snapshot.sendApplyNotifications() }
        fun tap(code: Int) { key(code, KeyEvent.ACTION_DOWN); key(code, KeyEvent.ACTION_UP); settle() }
        fun beside() { rule.onRoot().performTouchInput { down(Offset(6f, 300f)); up() }; settle() }
        var done: String? = null
        val words = "a".repeat(40)

        rule.runOnUiThread { TextEntry.ask({ "Name" }, words) { done = it } }; settle()
        key(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.ACTION_DOWN)
        for (n in 1..24) key(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.ACTION_DOWN, n)
        for (n in 25..30) key(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.ACTION_DOWN, n)
        key(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.ACTION_UP); settle()
        // Changed: a touch beside it does nothing.
        beside()
        assertNotNull(TextEntry.request)
        tap(KeyEvent.KEYCODE_BUTTON_START)
        assertEquals(40 - 1 - 12 - 6, done?.length)
        assertNull(TextEntry.request)

        // Unchanged: it closes, and nothing is saved.
        done = null
        rule.runOnUiThread { TextEntry.ask({ "Name" }, words) { done = it } }; settle()
        beside()
        assertNull(TextEntry.request)
        assertNull(done)

        // A search that follows the typing keeps what was typed.
        var live = ""
        rule.runOnUiThread { TextEntry.ask({ "Search" }, "abc", onChange = { live = it }) { done = it } }; settle()
        tap(KeyEvent.KEYCODE_BUTTON_X)
        beside()
        assertNull(TextEntry.request)
        assertEquals("ab", live)
        assertEquals("ab", done)
    }
}
