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
 * The 0.17 deck's pictures, each at the design size (360 × 232 dp) at twice its pixels, on the deck's card colour,
 * at three moments of its loop, in English, Arabic and French, and held still with Reduce motion. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class WhatsNew017Shot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(id: String, tag: String = "en", still: Boolean = false) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        Store.updateSettings { it.copy(reduceMotion = still) }
        val slide = Decks.of("0.17.0")!!.slides.first { it.id == id }
        // The screensavers' made-up covers are drawn off the main thread: here they are there already.
        if (id == "savers") sampleGames(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                // In a box of the window's size: the root is held to the whole window, its child can be smaller.
                TandemTheme { Box(Modifier.fillMaxSize()) { Box(Modifier.size(DesignW, DesignH).background(Palette.Card)) { Arrivals { slide.visual() } } } }
            }
        }
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() }
        for ((n, ms) in listOf(1 to 2600L, 2 to 2400L, 3 to 2400L, 4 to 3000L, 5 to 3000L, 6 to 4000L)) {
            rule.mainClock.advanceTimeBy(ms)
            repeat(if (id == "savers" || id == "lower") 12 else 1) { Thread.sleep(25); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            val full = io.github.zahakj.tandem.ui.SettingsClarityShot.picture(rule.activity)
            val w = (DesignW.value * 2).toInt()
            val h = (DesignH.value * 2).toInt()
            // The picture sits at the window's top start corner.
            val x = if (tag == "ar") full.width - w else 0
            val bmp = Bitmap.createBitmap(full, x.coerceAtLeast(0), 0, w, h)
            File(dir, "wn017-$id-$tag${if (still) "-still" else ""}-$n.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun setup() = shoot("setup")
    @Test fun setupStill() = shoot("setup", still = true)
    @Test fun setupArabic() = shoot("setup", "ar")
    @Test fun setupFrench() = shoot("setup", "fr")
    @Test fun lower() = shoot("lower")
    @Test fun lowerStill() = shoot("lower", still = true)
    @Test fun lowerArabic() = shoot("lower", "ar")
    @Test fun lowerFrench() = shoot("lower", "fr")
    @Test fun emu() = shoot("emu")
    @Test fun emuStill() = shoot("emu", still = true)
    @Test fun emuArabic() = shoot("emu", "ar")
    @Test fun emuFrench() = shoot("emu", "fr")
    @Test fun tools() = shoot("tools")
    @Test fun toolsStill() = shoot("tools", still = true)
    @Test fun toolsArabic() = shoot("tools", "ar")
    @Test fun toolsFrench() = shoot("tools", "fr")
    @Test fun savers() = shoot("savers")
    @Test fun saversStill() = shoot("savers", still = true)
    @Test fun saversArabic() = shoot("savers", "ar")
    @Test fun saversFrench() = shoot("savers", "fr")
    @Test fun share() = shoot("share")
    @Test fun shareStill() = shoot("share", still = true)
    @Test fun shareArabic() = shoot("share", "ar")
    @Test fun shareFrench() = shoot("share", "fr")
    @Test fun artplace() = shoot("artplace")
    @Test fun artplaceStill() = shoot("artplace", still = true)
    @Test fun artplaceArabic() = shoot("artplace", "ar")
    @Test fun artplaceFrench() = shoot("artplace", "fr")
}
