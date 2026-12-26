package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.Region
import io.github.zahakj.tandem.data.ScrapeMode
import io.github.zahakj.tandem.data.ScrapeOptions
import io.github.zahakj.tandem.data.ScrapeRun
import io.github.zahakj.tandem.data.ScrapeScope
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A scrape while it reads the lists of pictures, before its first game: the page and the card on the other screen, at
 * the Thor's two sizes and the Pocket Duo's. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ScrapeListsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun over() { put(null); ScreenRoles.bottomShowing = false }

    /** Shows [run] without starting one. */
    @Suppress("UNCHECKED_CAST")
    private fun put(run: ScrapeRun?) {
        val state = Scraper::class.java.getDeclaredField("run\$delegate").apply { isAccessible = true }.get(Scraper)
        (state as MutableState<ScrapeRun?>).value = run
    }

    private fun shoot(name: String, tag: String, page: Boolean) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        ScreenRoles.bottomShowing = true
        val options = ScrapeOptions(setOf(MediaKind.Box, MediaKind.Title), true, ScrapeMode.entries.first(), Region.entries.first(), listOf(tag))
        put(ScrapeRun(ScrapeScope.All, options, 1248).apply { current = Tx.s(R.string.scrape_now_lists); source = "libretro" })
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val way = if (tag == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLayoutDirection provides way) {
                TandemTheme {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF14122B))) { if (page) Box(Modifier.padding(top = 52.dp)) { ScrapeScreen() } else ScrapeCard() }
                }
            }
        }
        repeat(10) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "scrape-lists-$name-$tag.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun thorPageEnglish() = shoot("thor-page", "en", true)
    @Test fun thorPageArabic() = shoot("thor-page", "ar", true)
    @Test fun thorPageSpanish() = shoot("thor-page", "es", true)
    @Config(qualifiers = THOR_BOTTOM) @Test fun thorCardEnglish() = shoot("thor-card", "en", false)
    @Config(qualifiers = THOR_BOTTOM) @Test fun thorCardArabic() = shoot("thor-card", "ar", false)
    @Config(qualifiers = THOR_BOTTOM) @Test fun thorCardSpanish() = shoot("thor-card", "es", false)
    @Config(qualifiers = DUO) @Test fun duoPageEnglish() = shoot("duo-page", "en", true)
    @Config(qualifiers = DUO) @Test fun duoPageArabic() = shoot("duo-page", "ar", true)
    @Config(qualifiers = DUO) @Test fun duoPageSpanish() = shoot("duo-page", "es", true)
    @Config(qualifiers = DUO) @Test fun duoCardEnglish() = shoot("duo-card", "en", false)
    @Config(qualifiers = DUO) @Test fun duoCardArabic() = shoot("duo-card", "ar", false)
    @Config(qualifiers = DUO) @Test fun duoCardSpanish() = shoot("duo-card", "es", false)

    private companion object {
        const val THOR_BOTTOM = "w1080dp-h1240dp-port-mdpi"
        const val DUO = "w1240dp-h1080dp-land-mdpi"
    }
}
