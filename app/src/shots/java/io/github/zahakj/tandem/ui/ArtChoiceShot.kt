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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.ArtGroup
import io.github.zahakj.tandem.data.CoverStyle
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.ScrapeScope
import io.github.zahakj.tandem.data.ScrapeSettings
import io.github.zahakj.tandem.data.ScrapeSource
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Cover style on the scrape screen, and the orders per kind of art in Set up sources. Made-up key. Only with `-Ptandem.shots[=folder]`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ArtChoiceShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun over() {
        ScreenRoles.bottomShowing = false; ScrapeUi.scope = ScrapeScope.All
        ArtSetup.wizard = false; ArtSetup.group = null
        ScrapeConfig.update { ScrapeSettings() }
    }

    private val top = 369f / 160f
    private val plain = ScrapeSettings(sgdbKey = "feedc0de00000000000000000000abcd")
    private val styled = plain.copy(coverStyle = CoverStyle.Material)
    private val own = plain.copy(orders = mapOf(ArtGroup.Covers.name to listOf(ScrapeSource.SteamGridDb, ScrapeSource.Iidb)))

    private fun shoot(name: String, tag: String, cfg: ScrapeSettings, density: Float = top, group: ArtGroup? = null, sources: Boolean = false, focus: String? = null, text: Float = 1f, at: Int = 6, scope: ScrapeScope = ScrapeScope.All) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        ScreenRoles.bottomShowing = density > 2.1f
        ScrapeConfig.update { cfg }
        ScrapeUi.scope = scope
        if (sources) {
            ArtSetup.openWizard(); ArtSetup.group = group
            focus?.let { FocusMemory.remember("artsetup", it) }
        } else FocusMemory.remember(Route.Scrape.key, coverStyleKey(cfg.coverStyle))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, text), LocalLayoutDirection provides if (tag == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                TandemTheme { PaddedScrolling {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF14122B)).padding(top = if (sources) 0.dp else 52.dp), contentAlignment = Alignment.Center) {
                        if (sources) ArtSetupOverlay() else ScrapeScreen()
                    }
                } }
            }
        }
        fun settle(n: Int) = repeat(n) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(60) }
        settle(12)
        if (at < 0) (4..14).first { i ->
            rule.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { runCatching { it(i) } }
            settle(1)
            rule.onAllNodes(hasText(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.scrape_setup_language))).fetchSemanticsNodes().isNotEmpty()
        }
        else if (!sources) rule.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { go -> (at downTo 0).any { i -> runCatching { go(i) }.isSuccess } }
        settle(12)
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "art-choice").apply { mkdirs() }
        File(dir, "$name-$tag.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun covers(tag: String) = shoot("order-covers", tag, own, group = ArtGroup.Covers, sources = true, focus = ScrapeSource.SteamGridDb.name)

    @Test fun styleEnglish() = shoot("style", "en", styled)
    private fun large(tag: String) = shoot("small-large", tag, styled, 2f, text = 1.3f)
    private fun small(tag: String) = shoot("small-order", tag, own, 2f, ArtGroup.Covers, sources = true, focus = ScrapeSource.SteamGridDb.name)

    @Test fun styleArabic() = shoot("style", "ar", styled)
    @Test fun styleJapanese() = shoot("style", "ja", styled)
    @Test fun styleFrench() = shoot("style", "fr", styled)
    @Test fun orderArabic() = covers("ar")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun largeEnglish() = large("en")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun largeArabic() = large("ar")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun largeSpanish() = large("es")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun largeFrench() = large("fr")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun largeJapanese() = large("ja")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun largePortuguese() = large("pt-BR")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun largeChinese() = large("zh-CN")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallOrderFrench() = small("fr")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallOrderSpanish() = small("es")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallOrderPortuguese() = small("pt-BR")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallOrderLarge() = shoot("small-order-large", "fr", own, 2f, ArtGroup.Covers, sources = true, focus = ScrapeSource.SteamGridDb.name, text = 1.3f)
    @Test fun styleNoKey() = shoot("style-no-key", "en", ScrapeSettings())
    @Test fun orderAll() = shoot("order-all", "en", own, sources = true)
    // The list of sources and the tabs over it where there is least room, and the cover styles in large Arabic words.
    private fun list(name: String, tag: String, density: Float, text: Float) = shoot(name, tag, own, density, sources = true, text = text)
    @Test fun listArabic() = list("order-all", "ar", top, 1f)
    @Test fun listLarge() = list("large-list", "en", top, 1.3f)
    @Test fun listLargeArabic() = list("large-list", "ar", top, 1.3f)
    @Test fun styleLargeArabic() = shoot("large-style", "ar", styled, text = 1.3f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallList() = list("small-list", "en", 2f, 1f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallListArabic() = list("small-list", "ar", 2f, 1.3f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallListFrench() = list("small-list", "fr", 2f, 1.3f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallOrderArabic() = shoot("small-order-large", "ar", own, 2f, ArtGroup.Covers, sources = true, focus = ScrapeSource.SteamGridDb.name, text = 1.3f)
    // The rows that open a choice, at the page's top and its end: their second line may take two.
    private fun rows(name: String, tag: String, density: Float, text: Float) = shoot(name, tag, styled, density, text = text, at = if (name.endsWith("top")) 0 else if (name.endsWith("lang")) -1 else 40, scope = ScrapeScope.System("snes"))
    @Test fun rowsTopFrench() = rows("rows-top", "fr", top, 1f)
    @Test fun rowsEndFrench() = rows("rows-end", "fr", top, 1f)
    @Test fun rowsLanguage() = rows("rows-lang", "fr", top, 1f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun rowsLanguageSmall() = rows("rows-small-lang", "fr", 2f, 1.3f)
    @Test fun rowsTopArabic() = rows("rows-large-top", "ar", top, 1.3f)
    @Test fun rowsEndArabic() = rows("rows-large-end", "ar", top, 1.3f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun rowsTopSmall() = rows("rows-small-top", "fr", 2f, 1.3f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun rowsEndSmall() = rows("rows-small-end", "fr", 2f, 1.3f)
    @Test fun orderUntouched() = shoot("order-untouched", "en", plain, sources = true)
    @Test fun orderCovers() = covers("en")
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallStyle() = shoot("small-style", "en", styled, 2f)
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test fun smallOrder() = small("en")
}
