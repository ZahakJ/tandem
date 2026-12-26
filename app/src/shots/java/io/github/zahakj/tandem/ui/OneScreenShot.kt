package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GroupTarget
import io.github.zahakj.tandem.DeleteFile
import io.github.zahakj.tandem.FilePlan
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Archived
import io.github.zahakj.tandem.data.ArchivedFile
import io.github.zahakj.tandem.data.GalleryTimeline
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.Part
import io.github.zahakj.tandem.remote.PcGames
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The whole app on a handheld with one screen, page by page, at the sizes there are: what the other screen would hold
 * has to be here, and every page shows its buttons. Contact sheets of every page. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1720dp-h1000dp-land-mdpi")
class OneScreenShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen").apply { mkdirs() } }

    /** A screen in dp at two pixels each, and the text size. A 4:3 panel of 1280 x 960 at 360 dpi is the smallest. */
    private data class Size(val w: Int, val h: Int, val font: Float = 1f) { override fun toString() = "${w}x$h" + if (font == 1f) "" else "-large" }
    private val nova = Size(569, 427)
    private var size by mutableStateOf(nova)
    private val sheet = ArrayList<Pair<String, Bitmap>>()

    private fun settle(ms: Int) {
        repeat(ms / 100) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8)
        }
    }

    private fun shoot(name: String) {
        val full = SettingsClarityShot.picture(rule.activity)
        sheet += name to Bitmap.createBitmap(full, 0, 0, size.w * 2, size.h * 2)
        full.recycle()
    }

    private fun game(title: String): Game = Libraries.all.orEmpty().flatMap { it.games }.first { it.title == title }
    private fun sys(id: String) = Libraries.byId(id)!!

    private fun fresh(layout: String, lang: String) {
        PictureStage.show(rule.activity, "start", lang)
        ScreenRoles.hasBottom = false; ScreenRoles.bottomTaken = false
        StartMenu.close()
        GameEditor.close(); StoryReader.close(); Panels.close(); SaveUi.close(); EmulatorPicker.close(); RadioPanel.close(); SmartFolderForm.close(); if (LayoutSwitch.open) LayoutSwitch.cancel(); if (RatingUi.edit != null) RatingUi.cancel(); repeat(2) { if (StatusEditor.open) StatusEditor.back() }
        ArchiveGame.close(); ShopGet.close(); Library.romsDir.deleteRecursively()
        PlayNextUi.close(); TrophiesUi.close(); JournalUi.close(); StatsUi.close()
        IconGrid.openFolder = null; Confirm.request = null; TextEntry.request = null
        io.github.zahakj.tandem.ui.whatsnew.WhatsNew.close()
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }
    }

    /** Every page there is to look at: its name, the layout it is seen from, and how to get there. */
    private fun pages(): List<Triple<String, String, () -> Unit>> = buildList {
        fun on(name: String, layout: String = "carousel", go: () -> Unit) { add(Triple(name, layout, go)) }
        val ctx = rule.activity
        for ((id, _) in HomeLayouts) on("home $id", id) {}
        on("system page") { Nav.goNow(Route.System("snes")) }
        on("collection page") { Nav.goNow(Route.Collection("fav")) }
        on("genres") { Nav.goNow(Route.Genres) }
        on("folder popup", "grid") { FolderPopup.open(Route.System("snes")) }
        on("game menu") { Nav.openMenu(game("Coral Quest")) }
        on("system menu") { Nav.openGroupMenu(GroupTarget.System("snes")) }
        on("search empty") { Nav.search = true }
        on("search found") { Nav.search = true; SearchState.query = "la" }
        on("start") { StartMenu.show() }
        on("start tools") { StartMenu.show(); StartMenu.page = "tools" }
        on("layout try-on") { LayoutSwitch.show(LayoutSwitch.Kind.Home) }
        on("settings") { Nav.goNow(Route.Settings) }
        for (id in SettingsPlan.pages.keys - SettingsPlan.twoScreens) on("settings $id") { Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route(id)) }
        on("settings search") { Nav.goNow(Route.Settings); SettingsSearch.show() }
        on("game edit") { GameEditor.edit(game("Coral Quest")) }
        for (s in GameEditSection.entries.drop(1)) on("game edit ${s.name}") { GameEditor.edit(game("Coral Quest")); GameEditor.section = s }
        on("choose art") { GameEditor.chooseArt(game("Coral Quest")) }
        on("story") { StoryReader.open(game("Coral Quest")) }
        on("emulator picker") { EmulatorPicker.open(game("Coral Quest")) }
        on("keyboard") { TextEntry.ask({ "Name" }, "Coral") {} }
        on("confirm") { Confirm.ask("Delete this?", "It can't be brought back.", "Delete") {} }
        on("apps") { Panels.openApps() }
        on("side panel") { Panels.toggleSide() }
        on("whats new") { io.github.zahakj.tandem.ui.whatsnew.WhatsNew.show() }
        for (a in BuiltInApps.all) on("app ${a.id}") { a.open(ctx) }
        on("gallery albums") { Nav.goNow(Route.Tool("gallery")); GalleryUi.openAlbums() }
        on("me") { MeEditor.open() }
        on("handbook page") { io.github.zahakj.tandem.data.Handbook.init(ctx); HandbookUi.open(io.github.zahakj.tandem.data.HbLink.Page("settings", "")) }
        on("wifi") { RadioPanel.show(RadioPanel.Kind.Wifi) }
        on("bluetooth") { RadioPanel.show(RadioPanel.Kind.Bluetooth) }
        on("systems") { Nav.goNow(Route.Systems) }
        on("game folders") { Nav.goNow(Route.GameFolders) }
        on("scrape") { Nav.goNow(Route.Scrape) }
        on("sources") { ArtSetup.openWizard() }
        on("widgets") { Nav.goNow(Route.Widgets) }
        on("rebind") { Nav.goNow(Route.Rebind) }
        on("theme packs") { Nav.goNow(Route.ThemePacks) }
        on("share look") { Nav.goNow(Route.ShareLook) }
        on("get look") { Nav.goNow(Route.GetLook) }
        on("smart folder", "grid") { SmartFolderForm.openNew() }
        on("status editor") { StatusEditor.create(game("Coral Quest")) }
        on("choices") { Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route("sound")); PictureStage.row("sound", "Sounds/UI sounds")?.let(ChoicePicker::open) }
        on("downloads") { Nav.goNow(Route.Tool(ShopUi.DOWNLOADS)) }
        on("rating") { RatingUi.open(game("Coral Quest")) }
        on("saves") { SaveUi.open(game("Coral Quest")) }
        // Archiving: the row, the popup with a PC and without one, and getting a game back. Nothing is read or deleted.
        on("archive row") {
            GameEditor.edit(game("Coral Quest")); GameEditor.section = GameEditSection.Danger
            FocusMemory.remember(GameEditor.routeOf(game("Coral Quest"), GameEditSection.Danger) + ":section", "archive"); Nav.focusTick++
        }
        val snes = sys("snes").platform
        val short = game("Coral Quest")
        val long = Game(snes, File(Library.romsDir, "snes/The Long Voyage of the Paper Lantern (World) (En,Fr,De,Es,It) (Rev 2).sfc"), "The Long Voyage of the Paper Lantern", null)
        fun kept(g: Game) = Archived(g.key, "snes", g.title, listOf(ArchivedFile(g.file.path, 734_003_200, 0)))
        fun put(of: Any, name: String, value: Any?) {
            val f = of.javaClass.getDeclaredField("$name\$delegate").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST") (f.get(null) as androidx.compose.runtime.MutableState<Any?>).value = value
            Nav.focusTick++
        }
        for ((n, g) in listOf("" to short, " long" to long)) {
            val files = FilePlan(listOf(DeleteFile(g.file, 734_003_200)))
            on("archive pc$n") { FocusMemory.remember(ArchiveGame.ROUTE, "no"); put(ArchiveGame, "asked", ArchiveGame.Asked(g, files, pc = true)) }
            on("archive own$n") { ArchiveGame.mine = false; FocusMemory.remember(ArchiveGame.ROUTE, "mine"); put(ArchiveGame, "asked", ArchiveGame.Asked(g, files)) }
            on("archive back$n") { put(ArchiveGame, "back", ArchiveGame.Back(g, kept(g), listOf(g.file), null, looked = true)) }
            on("archive back found$n") { put(ArchiveGame, "back", ArchiveGame.Back(g, kept(g), listOf(g.file), File(g.file.parentFile, "Another name.sfc"))) }
            on("archive back pc$n") {
                val o = PcGames.Offer(g, listOf(Part("a", 734_003_200, to = "a")), 734_003_200, Library.romsDir.apply { mkdirs() }, g.file.parentFile!!, 64_000_000_000)
                FocusMemory.remember(ShopGet.ROUTE, "yes"); put(ShopGet, "asked", ShopGet.Asked(g, o))
            }
        }
        on("shop get away") { put(ShopGet, "asked", ShopGet.Asked(short, problem = Tx.s(R.string.shop_away_title) to Tx.s(R.string.shop_away_detail), again = true)) }
        // The Gallery with pictures in it: the shelf, an album, a picture by itself.
        fun pictured(go: () -> Unit): () -> Unit = {
            val to = File(android.os.Environment.getExternalStorageDirectory(), "ROMs/screenshots").apply { mkdirs() }
            Libraries.all.orEmpty().take(3).flatMap { it.games.take(3) }.forEachIndexed { i, g ->
                g.meta.hero?.let { File(it).copyTo(File(to, "${g.title}.png"), overwrite = true).setLastModified(1_760_000_000_000L - i * 86_400_000L) }
            }
            go()
        }
        on("gallery pictures", go = pictured { Nav.goNow(Route.Tool("gallery")) })
        on("gallery pictures albums", go = pictured { Nav.goNow(Route.Tool("gallery")); GalleryUi.openAlbums() })
        on("gallery pictures all", go = pictured { Nav.goNow(Route.Tool("gallery")); GalleryUi.openAlbum(GalleryTimeline.ALL) })
        // The four places with something in them.
        fun played(go: () -> Unit): () -> Unit = {
            val names = listOf("Coral Quest", "Comet Courier", "Star Kite Racing", "Drift Island")
            val hour = 3600_000L
            io.github.zahakj.tandem.data.HomeStore.editSessions {
                (0 until 12).map { io.github.zahakj.tandem.data.PlaySession(game(names[it % 4]).key, System.currentTimeMillis() - (it * 13L + 2) * hour, 1800L + it * 420L) }
            }
            go()
        }
        on("play next") { PlayNextUi.show() }
        on("journal played", go = played { JournalUi.show() })
        on("trophies played", go = played { TrophiesUi.show() })
        on("stats played", go = played { StatsUi.show() })
        // Two screens, an app on the other one: the buttons are here all the same.
        fun taken(go: () -> Unit): () -> Unit = { ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = true; go() }
        on("taken home", "shelves", taken {})
        on("taken system", go = taken { Nav.goNow(Route.System("snes")) })
        on("taken settings", go = taken { Nav.goNow(Route.Settings) })
        on("taken screens", go = taken { Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route("screens")) })
        on("taken play next", go = taken { PlayNextUi.show() })
        on("taken journal", go = taken { JournalUi.show() })
        on("taken trophies", go = taken { TrophiesUi.show() })
        on("taken stats", go = taken { StatsUi.show() })
        for (i in 0..7) on("welcome $i") { Store.updateSettings { it.copy(welcomeDone = false) }; Welcome.step = i }
        on("shop connected") { PictureStage.show(rule.activity, "shop", Lang.locale.toLanguageTag()) }
    }

    private fun open() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true) }
        ScreenRoles.hasBottom = false
        ScreenRoles.plainSecond = false
        rule.mainClock.autoAdvance = false
        rule.setContent {
            // The handheld's own size, not the wide window the picture is taken in: pages choose their layout by it.
            val here = android.content.res.Configuration(androidx.compose.ui.platform.LocalConfiguration.current)
                .apply { screenWidthDp = size.w; screenHeightDp = size.h; fontScale = size.font }
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalConfiguration provides here,
                LocalDensity provides Density(2f, size.font), LocalLibraryGuest provides true,
            ) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size(size.w.dp, size.h.dp).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                }
            }
        }
        settle(4000)
    }

    private fun walk(s: Size, lang: String, only: (String) -> Boolean = { true }) {
        size = s
        open()
        val gone = ArrayList<String>()
        for ((name, layout, go) in pages().filter { only(it.first) }) {
            rule.runOnUiThread { fresh(layout, lang) }
            // The stage opens its page (the Start panel) a moment later: away with it, then this one.
            settle(1200)
            rule.runOnUiThread { StartMenu.close() }
            settle(700)
            runCatching { rule.runOnUiThread(go) }.onFailure { gone += "$name: ${it.javaClass.simpleName} ${it.message}" }
            settle(2600)
            runCatching { shoot(name) }.onFailure { gone += "$name: no picture, $it" }
        }
        sheetOut("$s-$lang")
        File(dir, "$s-$lang-gone.txt").writeText(gone.joinToString("\n"))
    }

    private fun sheetOut(name: String) {
        val cols = 6
        val cw = 520
        val ch = cw * size.h / size.w
        sheet.chunked(30).forEachIndexed { n, part ->
            val rows = (part.size + cols - 1) / cols
            val out = Bitmap.createBitmap(cols * (cw + 8) + 8, rows * (ch + 30) + 8, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(out)
            c.drawColor(0xFF101014.toInt())
            val text = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 17f; isAntiAlias = true }
            val smooth = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            part.forEachIndexed { i, (label, b) ->
                val x = 8 + (i % cols) * (cw + 8); val y = 8 + (i / cols) * (ch + 30)
                c.drawBitmap(b, null, android.graphics.Rect(x, y, x + cw, y + ch), smooth)
                c.drawText(label, x.toFloat(), (y + ch + 19).toFloat(), text)
                File(dir, "$name-${label.replace(' ', '-').replace('/', '-')}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                b.recycle()
            }
            File(dir, "$name-sheet$n.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        sheet.clear()
    }

    @After fun over() {
        rule.runOnUiThread { fresh("carousel", "en") }
        settle(500)
        while (Nav.back()) Unit
        ScreenRoles.hasBottom = true
        SettingsClarityShot.twoScreens()
        SettingsClarityShot.fresh()
    }

    @Test fun nova() = walk(nova, "en")
    @Test fun novaArabicLarge() = walk(nova.copy(font = 1.3f), "ar")
    @Test fun small() = walk(Size(640, 480), "en")
    @Test fun wide() = walk(Size(854, 480), "en")
    @Test fun smallArabicLarge() = walk(Size(640, 480, 1.3f), "ar")
    @Test fun wideArabicLarge() = walk(Size(854, 480, 1.3f), "ar")
}
