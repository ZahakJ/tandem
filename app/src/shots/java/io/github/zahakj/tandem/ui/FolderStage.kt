package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import java.io.File

/** A folder of the icon grid standing open in Tandem itself, both screens side by side, for the tests about folders. */
internal class FolderStage(private val rule: AndroidComposeTestRule<*, ComponentActivity>, sub: String) {
    val dir = File(System.getProperty("tandem.shots") ?: "build/shots", sub).apply { mkdirs() }
    val id = "stagefolder"
    lateinit var games: List<Game>

    fun settle(ms: Int = 1500, step: Long = 100) {
        Snapshot.sendApplyNotifications()
        repeat((ms / step).toInt()) { rule.mainClock.advanceTimeBy(step); rule.waitForIdle(); Thread.sleep(8) }
    }

    fun look(save: String? = null): Bitmap = SettingsClarityShot.picture(rule.activity).also { b ->
        if (save != null) File(dir, "$save.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun open(view: String, lang: String = "en", top: Int = 960, name: String = "Favourites of mine", font: Float = 1f, above: List<String> = emptyList(), alone: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        ScreenRoles.hasBottom = !alone
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "grid").withView(view)) }
        games = Libraries.all.orEmpty().flatMap { it.games }.take(9)
        // The folders above it, each holding the next.
        val outer = above.mapIndexed { n, t -> HomeFolder("above$n", t, listOf("folder:" + if (n == above.lastIndex) id else "above${n + 1}")) }
        IconGridStore.update { c -> c.copy(folders = outer + HomeFolder(id, name, games.map { "game:${it.key}" })) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.menuFor = null
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, font), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { top.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (!alone) Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
        rule.runOnUiThread { IconGrid.openFolder = id }
        settle(2500)
    }

    /** The highlight goes to [at], and has: the first ask can fall on a folder still on its way open. */
    fun rest(at: Game) {
        repeat(3) { rule.runOnUiThread { FocusMemory.remember(IconGrid.folderRoute(id), "game:${at.key}"); Nav.focusTick++ }; settle(1200) }
        check((io.github.zahakj.tandem.Selection.current as? io.github.zahakj.tandem.Selected.GameItem)?.game?.key == at.key) { "the highlight is on ${io.github.zahakj.tandem.Selection.current}" }
    }

    fun close() { rule.runOnUiThread { IconGrid.menu = null; IconGrid.openFolder = null }; settle(600); ScreenRoles.hasBottom = true; Lang.choose("en") }
}
