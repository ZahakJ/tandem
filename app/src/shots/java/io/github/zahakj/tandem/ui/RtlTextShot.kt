package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.PlazaStore
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Text in right to left, where Arabic showed English or scrambled it: Latin game titles on cards (one starting with a
 * number, long ones cut by an ellipsis), the game count on system and folder cards, how long ago and dates in every
 * language, the Plaza's empty note, and System › Monitor's last-crash line. At the Thor's top-screen size. Only with
 * `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class RtlTextShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun content(screen: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { screen() } }
            }
        }
        repeat(8) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(30)
        }
    }

    private fun shoot(name: String) {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val titles = listOf(
        "10-in-1: Arcade Collection", "The Legend of Zelda: Link's Awakening DX", "Zelda II - The Adventure of Link",
        "Mario & Luigi: Superstar Saga", "ليلى والذئب", "Tetris",
    )

    private fun library(): PlatformLibrary {
        Store.init(ctx)
        val gba = Platforms.all(ctx).first { it.id == "gba" }
        val games = titles.map { Game(gba, File(Library.romsDir, "gba/$it.gba"), it, null) }
        return PlatformLibrary(gba, games, ArtIndex(emptyList(), true, emptyList())).also { Libraries.all = listOf(it) }
    }

    private fun cards(tag: String) {
        val lib = library()
        Lang.choose(tag)
        content {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (g in lib.games) GameCard(g, Modifier.width(110.dp).height(150.dp), onFocus = {}, onClick = {}, showTitle = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SystemCard(lib, Modifier.width(220.dp).height(84.dp), onFocus = {}, onClick = {})
                    GroupCard("Racing, Sports & Fighting", lib.games.take(3), Palette.Mint, Modifier.size(150.dp), onFocus = {}, onClick = {})
                    GroupCard("Puzzle", lib.games.take(1), Palette.Peach, Modifier.size(150.dp), onFocus = {}, onClick = {})
                    GroupCard("10-in-1 favourites", lib.games.take(2), Palette.Sky, Modifier.size(150.dp), onFocus = {}, onClick = {})
                }
            }
        }
        shoot("rtl-cards-$tag")
    }

    @Test fun cardsArabic() = cards("ar")
    @Test fun cardsEnglish() = cards("en")

    /** How long ago and dates, in every language, beside each other. */
    @Test fun times() {
        val now = System.currentTimeMillis()
        val agos = listOf(0L, 1, 2, 5, 11, 23, 60, 120, 300, 24 * 60 + 5, 3 * 24 * 60, 11 * 24 * 60, 400L * 24 * 60).map { now - it * 60_000 }
        val rows = Lang.offered.map { o ->
            Lang.choose(o.tag)
            o.name to (agos.map { Dates.relative(it, now) } + Dates.text(now - 40L * 86_400_000, DateKind.Added) + Dates.text(now, DateKind.Installed))
        }
        Lang.choose("ar")
        content {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((name, texts) in rows) {
                    Text(name, style = MaterialTheme.typography.titleSmall, color = Palette.Mint)
                    Text(texts.joinParts(), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = Color.White)
                }
            }
        }
        shoot("rtl-times")
    }

    private fun plaza(tag: String) {
        PlazaStore.init(ctx)
        Lang.choose(tag)
        content { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { PlazaScreen() } }
        shoot("rtl-plaza-$tag")
    }

    @Test fun plazaArabic() = plaza("ar")
    @Test fun plazaEnglish() = plaza("en")

    /**
     * Counts and sizes inside a line (Stage's footer, System's bottom screen), folder tiles' names under the icon,
     * and a folder's first few games as the bottom screen lists them.
     */
    @Test fun countsAndSizesArabic() {
        val lib = library()
        Lang.choose("ar")
        val stage = listOf("Nintendo 3DS", Tx.p(R.plurals.home_games_count, 129)).joinParts()
        val share = Tx.s(R.string.system_mem_share, Tx.s(R.string.common_percent, 23), size(16L shl 30))
        val blurb = Tx.names(listOf("Captain Toad: Treasure Tracker", "Cave Story", "Cave Story 3D")) + "…"
        fun tile(title: String) = GridItem("f:$title", TileKind.Folder, title, "", "", Palette.Mint, TileArt.Symbol(Glyph.Memory, Palette.Mint), lib.games, Selected.Home, false, {})
        content {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stage, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge.onArt(), color = Color.White)
                Text(share, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium, color = Color.White)
                Text(blurb, Modifier.width(300.dp), style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    for (t in listOf("Mystery & Visual Novels", "Racing, Sports & Fighting", "Puzzle")) IconTile(tile(t), 90.dp, 20.dp, label = true, onFocus = {}, onClick = {})
                }
                Box(Modifier.width(468.dp).height(300.dp)) { MonitorBottom() }
            }
        }
        shoot("rtl-counts-ar")
    }

    @Test fun monitorCrashArabic() {
        // A crash as the monitor process writes it: when, then the Throwable's toString(), whose message has dots.
        val f = File(ctx.filesDir, "monitor/crash.txt")
        io.github.zahakj.tandem.monitor.MonitorPrefs.writeCrash(ctx, IllegalStateException("Rect(0.0, 0.0 - 0.0, 0.0) is empty"))
        check(io.github.zahakj.tandem.monitor.MonitorPrefs.lastCrash(ctx) != null) { "no crash file near $f" }
        Lang.choose("ar")
        io.github.zahakj.tandem.monitor.MonitorLink::class.java.getDeclaredField("binder").apply { isAccessible = true }
            .set(io.github.zahakj.tandem.monitor.MonitorLink, android.os.Binder())
        SystemUi.tab = SystemUi.MONITOR
        content { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen() } }
        shoot("rtl-monitor-crash-ar")
    }
}
