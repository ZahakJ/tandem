package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.CoverShape
import io.github.zahakj.tandem.data.DownloadList
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.ScrapeScope
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Cover shape on the scrape screen, for every system and for one, and on a system's page. Only with `-Ptandem.shots[=folder]`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class CoverShapeShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun over() { ScreenRoles.bottomShowing = false; ScrapeUi.scope = ScrapeScope.All; ScrapeConfig.update { it.copy(coverShape = CoverShape.Box, sgdbKey = "") }; SystemPrefs.updateSystem("gba") { it.copy(coverShape = null) } }

    private fun shoot(name: String, tag: String, shape: CoverShape, system: String? = null, own: CoverShape? = null, page: Boolean = false, density: Float = 369f / 160f, at: String = coverShapeKey(own)) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        // The library's covers, as if Tandem had downloaded them.
        Media.init(ctx)
        val list = Media::class.java.getDeclaredField("downloads").apply { isAccessible = true }.get(Media) as DownloadList
        Libraries.games.mapNotNull { it.meta.box }.map(::File).filter { it.isFile }.forEach(list::add)
        ScreenRoles.bottomShowing = true
        ScrapeConfig.update { it.copy(coverShape = shape, sgdbKey = "feedc0de00000000000000000000abcd") }
        if (system != null) SystemPrefs.updateSystem(system) { it.copy(coverShape = own?.name) }
        ScrapeUi.scope = if (system == null) ScrapeScope.All else ScrapeScope.System(system)
        if (system != null) FocusMemory.remember("system:$system", at)
        FocusMemory.remember(Route.Scrape.key, coverShapeKey(if (system == null) shape else own))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, 1f), LocalLayoutDirection provides if (tag == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                TandemTheme { PaddedScrolling {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF14122B)).padding(top = 52.dp), contentAlignment = Alignment.Center) {
                        if (!page) ScrapeScreen() else {
                            val lib = Libraries.byId(system!!)!!
                            SystemPage(SystemEntry(lib.platform, lib.games, null, null, null), 820.dp, if (density < 2.2f) 370.dp else 385.dp, {}, {})
                        }
                    }
                } }
            }
        }
        fun settle(n: Int) = repeat(n) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(60) }
        settle(12)
        // A system's page scrolls to its highlighted card by itself. The scrape screen goes straight to the art tiles:
        // looking for a row scrolls for ever while the clock stands still.
        if (!page) rule.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(5) }
        settle(12)
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "cover-shape").apply { mkdirs() }
        File(dir, "$name-$tag.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun everySystemAsTheBox() = shoot("all-box", "en", CoverShape.Box)
    @Test fun everySystemSquare() = shoot("all-square", "en", CoverShape.Square)
    @Test fun everySystemArabic() = shoot("all-square", "ar", CoverShape.Square)
    @Test fun everySystemFrench() = shoot("all-square", "fr", CoverShape.Square)
    @Test fun everySystemJapanese() = shoot("all-square", "ja", CoverShape.Square)
    @Test fun oneSystemTall() = shoot("one-tall", "en", CoverShape.Square, "gba", CoverShape.Tall)
    @Test fun oneSystemTallSpanish() = shoot("one-tall", "es", CoverShape.Square, "gba", CoverShape.Tall)
    @Test fun systemPage() = shoot("system-page", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true)
    @Test fun systemPageArabic() = shoot("system-page", "ar", CoverShape.Square, "gba", CoverShape.Tall, page = true)
    @Test fun systemPageStart() = shoot("system-page-start", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true, at = "screen:bottom")
    @Test fun systemPageBottom() = shoot("system-page-bottom", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true, at = "mode:dark")
    @Test fun systemPageFolders() = shoot("system-page-folders", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true, at = "add")
    @Test fun systemPageEmulators() = shoot("system-page-emulators", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true, at = "emu:3")
    @Test fun systemPageOther() = shoot("system-page-other", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true, at = "emu:other")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallSystemPage() = shoot("small-system-page", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true, density = 2f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallSystemPageArabic() = shoot("small-system-page", "ar", CoverShape.Square, "gba", CoverShape.Tall, page = true, density = 2f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallSystemPageBottom() = shoot("small-system-page-bottom", "en", CoverShape.Square, "gba", CoverShape.Tall, page = true, density = 2f, at = "mode:dark")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallScreen() = shoot("small", "en", CoverShape.Square, density = 2f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallScreenFrench() = shoot("small", "fr", CoverShape.Square, "gba", CoverShape.Tall, density = 2f)
}
