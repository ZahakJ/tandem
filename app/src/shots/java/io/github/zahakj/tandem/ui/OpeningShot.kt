package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.ui.setup.BrushLight
import io.github.zahakj.tandem.ui.setup.LightPlace
import io.github.zahakj.tandem.ui.setup.Opening
import io.github.zahakj.tandem.ui.setup.OpeningStage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The opening's light, moment by moment, on both screens and on one of each shape; and as Android 11 and 12 draw it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class OpeningShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val out = File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() }
    private val all = listOf(20, 150, 350, 600, 900, 1100, 1200, 1550, 2000)

    private fun save(tag: String) = SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, File(out, "opening-$tag.png").outputStream())

    private fun frames(tag: String, slot: ScreenSlot, one: Boolean, times: List<Int>, langs: List<String> = listOf("en")) {
        val a = rule.activity
        SettingsClarityShot.start(a)
        if (one) { ScreenRoles.plainSecond = false; SystemPrefs.update { it.copy(singleScreen = true) } }
        rule.mainClock.autoAdvance = false
        for (lang in langs) {
            Lang.choose(lang)
            Opening.off()
            Opening.begin(a)
            Opening.hold(0f)
            rule.runOnUiThread { a.setContent { CompositionLocalProvider(LocalScreenSlot provides slot) { OpeningStage(slot, one) } } }
            for (t in times) {
                Opening.hold(t.toFloat())
                repeat(4) { rule.mainClock.advanceTimeByFrame() }
                rule.waitForIdle()
                save("$tag-$lang-${t.toString().padStart(4, '0')}")
            }
        }
    }

    @Test fun top() = frames("top", ScreenSlot.Top, false, all)
    @Test @Config(qualifiers = "w620dp-h540dp-land-xhdpi") fun bottom() = frames("bottom", ScreenSlot.Bottom, false, all)
    @Test @Config(qualifiers = "w620dp-h540dp-land-xhdpi") fun languages() = frames("bottom", ScreenSlot.Bottom, false, listOf(2000), Lang.offered.map { it.tag })
    @Test fun wide() = frames("one169", ScreenSlot.Top, true, all)
    @Test @Config(qualifiers = "w512dp-h384dp-land-xhdpi") fun square() = frames("one43", ScreenSlot.Top, true, listOf(600, 1200, 2000), listOf("en", "ar"))
    @Test @Config(qualifiers = "w320dp-h240dp-land-xhdpi") fun small() = frames("small", ScreenSlot.Top, true, listOf(600, 2000), listOf("en", "fr"))

    /** With motion turned off the finished picture is there at once, and a press goes on at once. */
    @Test fun still() {
        SettingsClarityShot.start(rule.activity)
        ScreenRoles.plainSecond = false; SystemPrefs.update { it.copy(singleScreen = true) }
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(reduceMotion = true) }
        rule.mainClock.autoAdvance = false
        var pressed = false
        Opening.off()
        Opening.begin(rule.activity) { pressed = true }
        rule.runOnUiThread { rule.activity.setContent { CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Top) { OpeningStage(ScreenSlot.Top, true) } } }
        repeat(8) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        org.junit.Assert.assertEquals(Opening.Phase.Settled, Opening.phase)
        org.junit.Assert.assertEquals(2000f, Opening.clock.floatValue, 0f)
        rule.runOnUiThread { Opening.go() }
        var frames = 0
        while (Opening.on && frames < 10) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); frames++ }
        org.junit.Assert.assertTrue("pressed: $pressed, ${Opening.phase} after $frames frames", pressed && !Opening.on)
    }

    @Test fun plain() {
        val t = mutableFloatStateOf(0f)
        SettingsClarityShot.start(rule.activity)
        rule.runOnUiThread { rule.activity.setContent { Canvas(Modifier.fillMaxSize()) { with(BrushLight()) { light(t.floatValue, LightPlace(size.height * 0.62f, 0.7f, 1.25f)) } } } }
        for (at in listOf(350, 900, 1200, 2000)) { t.floatValue = at.toFloat(); rule.waitForIdle(); save("plain-${at.toString().padStart(4, '0')}") }
    }

    /** The settled light with its stars after some seconds, as Android 11 and 12 draw it (nothing here draws the shader). */
    @Test fun plainStars() {
        val sky = mutableFloatStateOf(0f)
        SettingsClarityShot.start(rule.activity)
        rule.runOnUiThread { rule.activity.setContent { Canvas(Modifier.fillMaxSize()) { with(BrushLight()) { LightPlace(size.height * 0.62f, 0.7f, 1.25f).let { light(2000f, it, stars = false); stars(it, sky.floatValue.toDouble()) } } } } }
        for (at in listOf(0, 10, 20)) { sky.floatValue = at.toFloat(); rule.waitForIdle(); save("plain-stars-${at.toString().padStart(2, '0')}") }
    }
}
