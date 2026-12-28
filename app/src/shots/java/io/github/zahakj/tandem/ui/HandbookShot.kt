package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Handbook
import io.github.zahakj.tandem.data.HbLink
import io.github.zahakj.tandem.data.findRow
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The Handbook (HandbookScreen.kt) on the real guide, packed into the assets by packHandbook: its home, a long page (its side: four hints, 10 dp apart)
 * (Every setting: a table with keys, then its pictures), search, the contents (the rest of the buttons under them), its tile in the dock, and the bottom
 * screen while reading (the contents, the picture), in English and Arabic. At the Thor's top screen (1920×1080 px at
 * 369 dpi, under the top bar's 52 dp) and bottom screen (1080×1240 px). Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class HandbookShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun setUp(tag: String) {
        Store.init(ctx)
        HomeStore.init(ctx)
        Handbook.init(ctx)
        Lang.choose(tag)
        Nav.route = HandbookUi.route
        HandbookUi.open()
        HandbookUi.query = ""
        HandbookUi.bottomPicture = false
    }

    private fun content(screen: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { screen() } }
            }
        }
        // Pages and pictures load off the main thread: real time to read them, frames to show them.
        repeat(24) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(80)
        }
    }

    private fun shoot(name: String) {
        val bmp = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun top(tag: String, name: String, setup: () -> Unit = {}) {
        setUp(tag)
        setup()
        content { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { HandbookScreen() } }
        shoot("handbook-$name-$tag")
    }

    private fun home(tag: String) = top(tag, "home") { Handbook.Places.set("controls", Handbook.Place(6, 0)) }
    private fun pageTop(tag: String) = top(tag, "page") { HandbookUi.open(HbLink.Page("settings", "")) }
    /** Every setting's row [id] as Learn more names it ("row:<block>:<row>"), found on the English page. */
    private fun row(id: String): String = Handbook.page("settings", "en")!!.findRow(id)!!.let { (b, r) -> "row:$b:$r" }

    private fun pageTable(tag: String) = top(tag, "table") { HandbookUi.open(HbLink.Page("settings", row("Swap A and B"))) }
    private fun pagePictures(tag: String) = top(tag, "pictures") { HandbookUi.open(HbLink.Page("settings", row("Reset look"))) }
    private fun search(tag: String) = top(tag, "search") { HandbookUi.search(start = false); HandbookUi.query = "swap screens" }
    private fun contents(tag: String) = top(tag, "contents") { HandbookUi.open(HbLink.Page("controls", "")); HandbookUi.contents = true }

    @Test fun homeEnglish() = home("en")
    @Test fun homeArabic() = home("ar")
    @Test fun pageEnglish() = pageTop("en")
    @Test fun pageArabic() = pageTop("ar")
    @Test fun tableEnglish() = pageTable("en")
    @Test fun tableArabic() = pageTable("ar")
    @Test fun picturesEnglish() = pagePictures("en")
    @Test fun searchEnglish() = search("en")
    @Test fun searchArabic() = search("ar")
    @Test fun contentsEnglish() = contents("en")
    @Test fun contentsArabic() = contents("ar")
    /** The Handbook's own page, translated: Arabic reads from the right. */
    @Test fun translatedArabic() = top("ar", "translated") { HandbookUi.open(HbLink.Page("handbook", "")) }

    /** A translated page comes with its English one, by which links name its headings: a jump is made as the page shows, with nothing left to load. */
    @Test fun translatedJumpsAtOnce() {
        setUp("ar")
        val anchor = Handbook.page("settings", "en")!!.headings.last { it.level == 2 }.id
        @Suppress("UNCHECKED_CAST")
        val parsed = Handbook::class.java.getDeclaredField("parsed").apply { isAccessible = true }.get(Handbook) as MutableMap<String, *>
        synchronized(parsed) { parsed.clear() }
        HandbookUi.page = null
        HandbookUi.open(HbLink.Page("settings", anchor))
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) { TandemTheme { Box(Modifier.fillMaxSize()) { HandbookScreen() } } } }
        var there = false
        for (i in 0 until 600) {
            rule.mainClock.advanceTimeByFrame()
            if (HandbookUi.page?.slug == "settings") { there = synchronized(parsed) { "en/settings" in parsed }; break }
            Thread.sleep(5)
        }
        org.junit.Assert.assertEquals("ar", HandbookUi.page?.lang)
        org.junit.Assert.assertTrue("the English page is there with it", there)
        repeat(20) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        org.junit.Assert.assertNull("the jump is made", HandbookUi.pending)
        org.junit.Assert.assertTrue("to its place", (HandbookUi.placeNow()?.item ?: 0) > 0)
        shoot("handbook-jump-ar")
    }

    /** Settings › Play & system › Updates: the Handbook's row, and Y Learn more beside every row. */
    private fun settings(tag: String) {
        setUp(tag)
        Nav.route = Route.SettingsPage("play/updates")
        content { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SettingsPage("play/updates") } }
        shoot("handbook-settings-$tag")
    }

    @Test fun settingsEnglish() = settings("en")
    @Test fun settingsArabic() = settings("ar")

    /** The Handbook's tile, big, and in a dock beside Tandem's other apps. */
    private fun dock(tag: String) {
        setUp(tag)
        Nav.route = Route.Home
        val app = BuiltInApps.byId(HandbookUi.ID)!!
        content {
            Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(150.dp).clip(RoundedCornerShape(36.dp))) { TandemIconTile(app.icon, app.color) }
                    Spacer(Modifier.width(24.dp))
                    Column {
                        Text(app.title, style = MaterialTheme.typography.displaySmall)
                        Text(app.blurb, style = MaterialTheme.typography.titleMedium, color = Palette.Muted)
                    }
                    Spacer(Modifier.width(24.dp))
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))) { TandemIconTile(app.icon, app.color) }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(40.dp)) { GlyphChip(Glyph.Handbook, Palette.Mint, 40.dp) }
                }
                DockRow(listOf("tandem:handbook", "tandem:gallery", "tandem:notes", "tandem:files", "tandem:settings"), "app:tandem:handbook", rememberLazyListState())
            }
        }
        shoot("handbook-dock-$tag")
    }

    @Test fun dockEnglish() = dock("en")
    @Test fun dockArabic() = dock("ar")

    /** The bottom screen while a page is read: its contents (the part being read lit), or the picture. */
    private fun bottom(tag: String, picture: Boolean) {
        setUp(tag)
        val page = Handbook.page("settings", Handbook.langFor(Lang.locale))!!
        HandbookUi.open(HbLink.Page("settings", row("Reset look")))
        HandbookUi.page = page
        // Found on the English page (a translation keeps its ids and pictures, not its words).
        val en = Handbook.page("settings", "en")!!
        fun shots(p: io.github.zahakj.tandem.data.HbPage) = p.blocks.flatMap { (it as? io.github.zahakj.tandem.data.HbBlock.Shots)?.images.orEmpty() }
        val asset = shots(en).first { it.alt.startsWith("Settings in Arabic") }.asset
        HandbookUi.heading = en.headings.firstOrNull { it.text == "Look & feel" }?.id?.let { page.localAnchor(it, en) }
        HandbookUi.picture = shots(page).first { it.asset == asset }
        HandbookUi.bottomPicture = picture
        content { HandbookBottomView() }
        shoot("handbook-bottom-${if (picture) "picture" else "contents"}-$tag")
    }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun bottomContents() = bottom("en", false)

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun bottomContentsArabic() = bottom("ar", false)

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun bottomPicture() = bottom("en", true)
}
