package io.github.zahakj.tandem.ui.whatsnew

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.TandemTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The 0.20 deck's pictures, each at the design size (360 × 232 dp) at twice its pixels, on the deck's card colour,
 * at three moments of its loop, in English, Arabic and French, and held still with Reduce motion. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class WhatsNew020Shot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(id: String, tag: String = "en", still: Boolean = false, light: Boolean = false, large: Float = 1f) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        Store.updateSettings { it.copy(reduceMotion = still, look = it.look.copy(theme = if (light) "paper" else io.github.zahakj.tandem.data.Look().theme)) }
        io.github.zahakj.tandem.ui.Themes.init(ApplicationProvider.getApplicationContext())
        val slide = Decks.of("0.20.0")!!.slides.first { it.id == id }
        sampleGames(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, large)) {
                // In a box of the window's size: the root is held to the whole window, its child can be smaller.
                TandemTheme { Box(Modifier.fillMaxSize()) { Box(Modifier.size(DesignW, DesignH).background(Palette.Card)) { Arrivals { slide.visual() } } } }
            }
        }
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() }
        for ((n, ms) in listOf(1 to 2600L, 2 to 2400L, 3 to 2400L, 4 to 3000L, 5 to 3000L, 6 to 4000L)) {
            rule.mainClock.advanceTimeBy(ms)
            repeat(8) { Thread.sleep(25); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            val full = io.github.zahakj.tandem.ui.SettingsClarityShot.picture(rule.activity)
            val w = (DesignW.value * 2).toInt()
            val h = (DesignH.value * 2).toInt()
            // The picture sits at the window's top start corner.
            val x = if (tag == "ar") full.width - w else 0
            val bmp = Bitmap.createBitmap(full, x.coerceAtLeast(0), 0, w, h)
            File(dir, "wn020-$id-$tag${if (still) "-still" else ""}${if (light) "-light" else ""}${if (large > 1f) "-large" else ""}-$n.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun home() = shoot("home")
    @Test fun homeStill() = shoot("home", still = true)
    @Test fun homeArabic() = shoot("home", "ar")
    @Test fun homeLight() = shoot("home", light = true)
    @Test fun edge() = shoot("edge")
    @Test fun edgeStill() = shoot("edge", still = true)
    @Test fun edgeArabic() = shoot("edge", "ar")
    @Test fun edgeLight() = shoot("edge", light = true)
    @Test fun frames() = shoot("frames")
    @Test fun framesStill() = shoot("frames", still = true)
    @Test fun framesArabic() = shoot("frames", "ar")
    @Test fun framesLight() = shoot("frames", light = true)
    @Test fun pocket() = shoot("pocket")
    @Test fun pocketStill() = shoot("pocket", still = true)
    @Test fun pocketArabic() = shoot("pocket", "ar")
    @Test fun pocketLight() = shoot("pocket", light = true)
    @Test fun styles() = shoot("styles")
    @Test fun stylesStill() = shoot("styles", still = true)
    @Test fun stylesArabic() = shoot("styles", "ar")
    @Test fun stylesLight() = shoot("styles", light = true)
    @Test fun secret() = shoot("secret")
    @Test fun secretStill() = shoot("secret", still = true)
    @Test fun secretArabic() = shoot("secret", "ar")
    @Test fun secretLight() = shoot("secret", light = true)
}
