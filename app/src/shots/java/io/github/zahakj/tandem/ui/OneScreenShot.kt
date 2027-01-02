package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.DeleteFile
import io.github.zahakj.tandem.FilePlan
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GroupTarget
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGame
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Archived
import io.github.zahakj.tandem.data.ArchivedFile
import io.github.zahakj.tandem.data.GalleryTimeline
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.Part
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.ui.setup.Setup
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The whole app on a handheld with one screen, page by page, at the sizes there are: what the other screen would hold
 * has to be here, and every page shows its buttons. Contact sheets of every page. Only with `-Ptandem.shots`.
 * A class for each size and one for the buttons: classes run side by side, the tests in one of them after each other.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1720dp-h1000dp-land-mdpi")
abstract class OneScreenPages {
    @get:Rule(order = 0) val awake = io.github.zahakj.tandem.MainAwake()
    @get:Rule(order = 1) val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen").apply { mkdirs() } }

    /** A screen in dp at two pixels each, and the text size. A 4:3 panel of 1280 x 960 at 360 dpi is the smallest. */
    protected data class Size(val w: Int, val h: Int, val font: Float = 1f) { override fun toString() = "${w}x$h" + if (font == 1f) "" else "-large" }
    protected val nova = Size(569, 427)
    protected var size by mutableStateOf(nova)
    /** The other screen beside it, for the pages' look on two screens. */
    protected var other by mutableStateOf<Size?>(null)
    private var drawing = 0L
    /** Pixels to a dp. */
    protected var dot = 2f
    private val sheet = ArrayList<Pair<String, Bitmap>>()

    protected fun settle(ms: Int) {
        repeat(ms / 100) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(8)
        }
    }

    /** The library on the lower screen, its details on the upper one. */
    protected var swap by mutableStateOf(false)
    /** Messages show, as they do in the app. */
    protected var toasts = false

    /** False: as on the handheld, where Start, Settings and more are composed ahead while nobody presses anything. */
    protected var guest = true

    /** What a test found, beside its pictures. */
    protected fun note(name: String, lines: List<String>) = File(dir, "$name.txt").writeText(lines.joinToString("\n"))

    /** The picture of now, kept for the sheet; given to [look] first, so one picture does for both. */
    protected fun shoot(name: String, look: (Bitmap) -> Unit = {}) {
        val at = System.nanoTime()
        val full = SettingsClarityShot.picture(rule.activity)
        sheet += name to Bitmap.createBitmap(full, 0, 0, Math.round((size.w + (other?.w ?: 0)) * dot), Math.round(size.h * dot))
        look(full)
        full.recycle()
        drawing += System.nanoTime() - at
    }

    /** The picture of now by itself, as large as it is drawn. */
    protected fun keep(name: String, look: (Bitmap) -> Unit = {}) {
        val full = SettingsClarityShot.picture(rule.activity)
        look(full)
        val b = Bitmap.createBitmap(full, 0, 0, Math.round((size.w + (other?.w ?: 0)) * dot), Math.round(size.h * dot))
        File(dir, "$name.jpg").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        b.recycle(); full.recycle()
    }

    /** [code] pressed and let go, then [frames] of them at 60 a second; [each] after every one. */
    protected fun pressed(code: Int, frames: Int, each: (Int) -> Unit = {}) {
        // The way up into the bar is open only during an Up press, which the app's own window says (MainActivity).
        fun key(action: Int) = rule.runOnUiThread { val now = android.os.SystemClock.uptimeMillis(); val e = android.view.KeyEvent(now, now, action, code, 0); if (code == android.view.KeyEvent.KEYCODE_DPAD_UP) TopBarFocus.byUp { rule.activity.dispatchKeyEvent(e) } else rule.activity.dispatchKeyEvent(e) }
        key(android.view.KeyEvent.ACTION_DOWN)
        this.frames(frames) { f -> if (f == 2) key(android.view.KeyEvent.ACTION_UP); each(f) }
    }

    /** [n] frames at 60 a second; [each] after every one. */
    protected fun frames(n: Int, each: (Int) -> Unit) {
        for (f in 0 until n) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(16); rule.waitForIdle()
            each(f)
        }
    }

    /** One page from a clean home: [then] is for what the page needs besides, such as an app on the other screen. */
    protected fun go(layout: String, lang: String, then: () -> Unit = {}, open: () -> Unit) {
        rule.runOnUiThread { fresh(layout, lang); then() }
        settle(700)
        rule.runOnUiThread(open)
        settle(2000)
    }

    protected fun game(title: String): Game = Libraries.all.orEmpty().flatMap { it.games }.first { it.title == title }
    protected fun sys(id: String) = Libraries.byId(id)!!

    private fun fresh(layout: String, lang: String) {
        if (Setup.open) { Setup.later(); Store.updateSettings { it.copy(setupAt = null) } }
        Setup.like = null
        PictureStage.home(rule.activity, lang)
        ScreenRoles.hasBottom = other != null; ScreenRoles.bottomTaken = false
        StartMenu.close()
        GameEditor.close(); StoryReader.close(); Panels.close(); SaveUi.close(); EmulatorPicker.close(); RadioPanel.close(); SmartFolderForm.close(); TileEditor.close(); if (LayoutSwitch.open) LayoutSwitch.cancel(); if (RatingUi.edit != null) RatingUi.cancel(); repeat(2) { if (StatusEditor.open) StatusEditor.back() }
        ArchiveGame.close(); ShopGet.close(); Library.romsDir.deleteRecursively()
        PlayNextUi.close(); AchievementsUi.close(); JournalUi.close(); JournalData.clock = null
        IconGrid.openFolder = null; IconGrid.menu = null; IconGrid.adding = false; IconGrid.selecting = null; FolderPopup.close(); Confirm.request = null; TextEntry.request = null
        LaunchFx.endCloseAsk(); LaunchFx.endPlayerAsk(); UpdatePopup.close(); DeleteGame.close(); BackupUi.close(); PinPad.close(); NotesMenu.close()
        PlaySessions.menuFor = null; PlaySessions.lengthFor = null; PlaySessions.dateFor = null; PassPrimer.open = false; PassPrivacy.open = false
        if (RowOffer.open) RowOffer.close(take = false)
        io.github.zahakj.tandem.ui.whatsnew.WhatsNew.close()
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout, swapScreens = swap)) }
    }

    /** Every page there is to look at: its name, the layout it is seen from, and how to get there. */
    protected fun pages(): List<Triple<String, String, () -> Unit>> = buildList {
        fun on(name: String, layout: String = "carousel", go: () -> Unit) { add(Triple(name, layout, go)) }
        val ctx = rule.activity
        for ((id, _) in HomeLayouts) on("home $id", id) {}
        on("system page") { Nav.goNow(Route.System("snes")) }
        on("collection page") { Nav.goNow(Route.Collection("fav")) }
        on("genres") { Nav.goNow(Route.Genres) }
        on("folder popup", "grid") { FolderPopup.open(Route.System("snes")) }
        on("system folder", "grid") { SystemFolders.open("snes") }
        on("system folder menu", "grid") { SystemFolders.open("snes"); IconGrid.openMenu("game:" + game("Comet Courier").key, IconGrid.openFolder) }
        on("system folder marking", "grid") { SystemFolders.open("snes"); GridSelect.start(IconGrid.openFolder!!, "game:" + sys("snes").games.first().key) }
        on("week popup", "grid") { FolderPopup.open(Route.Collection(io.github.zahakj.tandem.ThisWeek.ID)) }
        on("week page") { Nav.goNow(Route.Collection(io.github.zahakj.tandem.ThisWeek.ID)) }
        on("genres popup", "grid") { FolderPopup.open(Route.Genres) }
        on("grid add", "grid") { IconGrid.addFilter = null; IconGrid.adding = true }
        on("game menu") { Nav.openMenu(game("Coral Quest")) }
        on("system menu") { Nav.openGroupMenu(GroupTarget.System("snes")) }
        on("search empty") { Nav.search = true }
        on("search found") { Nav.search = true; SearchState.query = "la" }
        on("search results") { Nav.search = true; SearchState.query = "la"; android.os.Handler(ctx.mainLooper).postDelayed({ SearchState.inResults = true }, 900) }
        on("start") { StartMenu.show() }
        on("start tools") { StartMenu.show(); StartMenu.page = "tools" }
        on("layout try-on") { LayoutSwitch.show(LayoutSwitch.Kind.Home) }
        on("settings") { Nav.goNow(Route.Settings) }
        for (id in SettingsPlan.pages.keys - SettingsPlan.twoScreens) on("settings $id") { Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route(id)) }
        on("settings search") { Nav.goNow(Route.Settings); SettingsSearch.show() }
        on("game edit") { GameEditor.edit(game("Coral Quest")) }
        on("game edit page") { GameEditor.edit(game("Coral Quest")); ScreenArtUi.openScreen(game("Coral Quest"), io.github.zahakj.tandem.data.ArtScreen.Top) }
        on("tile edit") { TileEditor.open("s:snes", null) }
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
        on("system storage") { SystemUi.open(SystemUi.STORAGE) }
        on("system monitor") { SystemUi.open(SystemUi.MONITOR) }
        on("system memory") { SystemUi.open(SystemUi.MEMORY) }
        on("wifi") { RadioPanel.show(RadioPanel.Kind.Wifi) }
        on("bluetooth") { RadioPanel.show(RadioPanel.Kind.Bluetooth) }
        on("systems") { Nav.goNow(Route.Systems) }
        on("systems open") { SystemsReturn.open = "snes"; Nav.goNow(Route.Systems) }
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
                // Written once and moved into place: the page before may still be reading one.
                val at = File(to, "${g.title}.png")
                if (!at.exists()) g.meta.hero?.let { h ->
                    val half = File(to.parentFile, "half.tmp")
                    File(h).copyTo(half, overwrite = true).setLastModified(1_760_000_000_000L - i * 86_400_000L)
                    half.renameTo(at)
                }
            }
            go()
        }
        on("gallery pictures", go = pictured { Nav.goNow(Route.Tool("gallery")) })
        on("gallery pictures albums", go = pictured { Nav.goNow(Route.Tool("gallery")); GalleryUi.openAlbums() })
        on("gallery pictures all", go = pictured { Nav.goNow(Route.Tool("gallery")); GalleryUi.openAlbum(GalleryTimeline.ALL) })
        // The four places with something in them.
        fun played(now: java.time.LocalDateTime = java.time.LocalDateTime.now(), go: () -> Unit): () -> Unit = {
            val names = listOf("Coral Quest", "Comet Courier", "Star Kite Racing", "Drift Island")
            val hour = 3600_000L
            io.github.zahakj.tandem.data.HomeStore.editSessions {
                (0 until 12).map { io.github.zahakj.tandem.data.PlaySession(game(names[it % 4]).key, now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() - (it * 13L + 2) * hour, 1800L + it * 420L) }
            }
            go()
        }
        on("play next") { PlayNextUi.show() }
        on("achievements played", go = played { AchievementsUi.show() })
        // Two screens, an app on the other one: the buttons are here all the same.
        fun taken(go: () -> Unit): () -> Unit = { ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = true; go() }
        on("taken home", "shelves", taken {})
        on("taken system", go = taken { Nav.goNow(Route.System("snes")) })
        on("taken settings", go = taken { Nav.goNow(Route.Settings) })
        on("taken screens", go = taken { Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route("screens")) })
        on("taken play next", go = taken { PlayNextUi.show() })
        on("taken achievements", go = taken { AchievementsUi.show() })
        // The Journal on fixed days, whenever the test runs: what a day adds up to decides how wide it is and what it says.
        for ((name, now) in listOf("evening" to java.time.LocalDateTime.of(2026, 12, 20, 21, 41), "morning" to java.time.LocalDateTime.of(2026, 12, 23, 10, 5), "new year" to java.time.LocalDateTime.of(2027, 1, 1, 0, 30))) for (span in io.github.zahakj.tandem.data.StatSpan.entries) {
            fun dated(go: () -> Unit) = played(now) { JournalData.clock = { now.toLocalDate() }; go() }
            on("journal $span $name", go = dated { JournalUi.show(span) })
            on("taken journal $span $name", go = dated(taken { JournalUi.show(span) }))
        }
        addAll(questions())
        on("shop connected") { PictureStage.show(rule.activity, "shop", Lang.locale.toLanguageTag()) }
    }

    /** Every question of the first setup, on a handheld that needs them all. */
    protected fun questions(): List<Triple<String, String, () -> Unit>> = Setup.Step.entries.map { s -> Triple("setup $s", "carousel") {
        val backup = File(System.getProperty("java.io.tmpdir"), "cocoon_backup_2026-03-12_09-01-59").apply { mkdirs() }
        Setup.like = Setup.Like(files = s != Setup.Step.Files, folder = s > Setup.Step.Folder, access = s == Setup.Step.Resume, cocoon = Setup.Cocoon(backup, null).takeIf { s == Setup.Step.Cocoon })
        Setup.begin(rule.activity, s)
        check(Setup.step == s) { "${Setup.step} instead" }
    } }

    /** The questions, menus and pages that have buttons to press: the ones [pages] has and the ones only something else opens. */
    protected fun buttons(): List<Triple<String, String, () -> Unit>> {
        val here = listOf(
            "game menu", "start", "game edit Danger", "emulator picker", "confirm", "app monitor", "app backup", "me", "sources", "scrape", "rebind", "share look",
            "smart folder", "status editor", "choices", "rating", "saves", "downloads", "archive pc", "archive own", "archive back found", "archive back pc", "shop get away",
            "layout try-on", "widgets", "search found", "handbook page", "wifi", "settings", "home grid", "home shelves", "system page", "game folders", "theme packs", "app notes", "app gallery", "shop connected",
        )
        // The PC's games last: they are the only ones there from then on.
        return (pages().filter { it.first in here } + asks()).sortedBy { it.first == "shop connected" }
    }

    /** What only something else opens: the questions and small menus. */
    protected fun asks(): List<Triple<String, String, () -> Unit>> {
        val ctx = rule.activity
        // Both taken now: the last pages leave only the PC's games in the library.
        val g = game("Coral Quest"); val next = game("Star Kite Racing")
        val at = System.currentTimeMillis() - 7_200_000L
        val run = io.github.zahakj.tandem.data.PlaySession(g.key, at, 5400L)
        fun one(name: String, go: () -> Unit) = Triple(name, "carousel", go)
        val spec = g.platform.playerFor(g) ?: g.platform.allPlayers.first()
        return listOf(
            one("ask close") {
                LaunchFx.askToClose(ctx, io.github.zahakj.tandem.Launcher.Plan(next, spec, null, null, false), listOf(io.github.zahakj.tandem.RunningGame("one.player", "Player", g, at)))
            },
            one("ask player") { LaunchFx.askPlayer(ctx, g, false, spec) },
            one("ask hold") { Confirm.hold({ "Delete Coral Quest?" }, { "It can't be brought back." }, { "Delete" }) {} },
            one("ask three") { Confirm.ask("Keep the new look?", "You can change it back in Settings.", "Keep it", "Look again") {} },
            one("update") { PictureStage.show(ctx, "start-update", Lang.locale.toLanguageTag()); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ StartMenu.close(); UpdatePopup.show() }, 1500) },
            one("delete game") { DeleteGame.ask(ctx, g) },
            one("back up") { BackupUi.openBackUp() },
            one("session menu") { JournalUi.show(); PlaySessions.menuFor = run },
            one("session length") { JournalUi.show(); PlaySessions.lengthFor = run },
            one("session date") { JournalUi.show(); PlaySessions.dateFor = run },
            one("pin") { PinPad.create("Private games") {} },
            Triple("one row offer", "grid") { RowOffer.show() },
            one("home app") { Panels.homeExplainer = true },
            one("plaza primer") { PassPrimer.open = true },
            one("plaza privacy") { PassPrivacy.open = true },
            one("notes menu") { Nav.goNow(Route.Tool("notes")); NotesMenu.show("Coral Quest", listOf(NotesMenuRow("open", "Open") {}, NotesMenuRow("rename", "Rename", color = Palette.Butter) {}, NotesMenuRow("delete", "Delete", color = Palette.Peach, hold = true) {})) },
            one("clear art") { GameEditor.edit(g); GameEditor.confirmClear(4 to 5_400_000L) },
        )
    }

    /** The widest a clock and a battery get, today: at 9:58 a clock too tight for 12:58 looked fine. */
    private fun widest() {
        WallClock.now = { java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 58); set(java.util.Calendar.SECOND, 0) }.timeInMillis }
        Charge.sample = Charge(100, false)
    }

    protected fun open() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        widest()
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(watchFolders = false, welcomeDone = true, whatsNew = false, autoImportDone = true) }
        ScreenRoles.hasBottom = other != null
        ScreenRoles.plainSecond = false
        rule.mainClock.autoAdvance = false
        rule.setContent {
            // The handheld's own size, not the wide window the picture is taken in: pages choose their layout by it.
            val here = android.content.res.Configuration(androidx.compose.ui.platform.LocalConfiguration.current)
                .apply { screenWidthDp = size.w; screenHeightDp = size.h; fontScale = size.font }
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalConfiguration provides here,
                LocalDensity provides Density(dot, size.font), LocalLibraryGuest provides guest,
            ) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size(size.w.dp, size.h.dp).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { if (swap) BottomContent() else Box(Modifier.fillMaxSize()) { Main(1); if (toasts) ToastCard() } } }
                    }
                    other?.let { o ->
                        val there = android.content.res.Configuration(here).apply { screenWidthDp = o.w; screenHeightDp = o.h }
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides there) {
                            Box(Modifier.absoluteOffset(size.w.dp).size(o.w.dp, o.h.dp).clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swap) Box(Modifier.fillMaxSize()) { Main(1); if (toasts) ToastCard() } else BottomContent() } } }
                        }
                    }
                }
            }
        }
        settle(4000)
    }

    protected fun walk(s: Size, lang: String, name: String = "", with: Size? = null, all: () -> List<Triple<String, String, () -> Unit>> = ::pages) {
        size = s; other = with
        val began = System.nanoTime()
        open()
        val gone = ArrayList<String>()
        for ((page, layout, open) in all()) {
            runCatching { go(layout, lang, open = open) }.onFailure { gone += "$page: ${it.javaClass.simpleName} ${it.message}"; settle(2000) }
            // These come up a moment after what they stand on.
            if (page in setOf("search results", "update", "shop connected")) settle(900)
            runCatching { shoot(page) }.onFailure { gone += "$page: no picture, $it" }
        }
        val shown = sheet.size
        val sheets = System.nanoTime().also { sheetOut("$name$s-$lang") }
        File(dir, "$name$s-$lang-gone.txt").writeText((gone + "$shown pages in ${(System.nanoTime() - began) / 1_000_000_000} s: ${drawing / 1_000_000_000} s taking pictures, ${(System.nanoTime() - sheets) / 1_000_000_000} s writing them").joinToString("\n"))
    }

    protected fun sheetOut(name: String) {
        val cols = 6
        val cw = 520
        val ch = cw * size.h / (size.w + (other?.w ?: 0))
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
                File(dir, "$name-${label.replace(' ', '-').replace('/', '-')}.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                b.recycle()
            }
            File(dir, "$name-sheet$n.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }
        sheet.clear()
    }

    @After fun over() {
        WallClock.now = { System.currentTimeMillis() }; Charge.sample = null
        rule.runOnUiThread { fresh("carousel", "en") }
        settle(500)
        while (Nav.back()) Unit
        ScreenRoles.hasBottom = true
        SettingsClarityShot.twoScreens()
        SettingsClarityShot.fresh()
    }

    /** What is drawn in [r] stands out from what is round it: a button's badge that has not faded away. */
    protected fun drawn(b: Bitmap, r: androidx.compose.ui.geometry.Rect): Boolean {
        val x0 = r.left.toInt().coerceAtLeast(0); val x1 = r.right.toInt().coerceAtMost(b.width - 1); val y0 = r.top.toInt().coerceAtLeast(0); val y1 = r.bottom.toInt().coerceAtMost(b.height - 1)
        if (x1 - x0 < 4 || y1 - y0 < 4) return false
        var least = 255; var most = 0
        for (y in y0..y1) for (x in x0..x1) { val p = b.getPixel(x, y); val l = ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10; least = minOf(least, l); most = maxOf(most, l) }
        return most - least > 90
    }
}

/** 569 x 427, the narrowest there is. */
class OneScreenShot : OneScreenPages() {
    @Test fun nova() = walk(nova, "en")
    @Test fun novaArabicLarge() = walk(nova.copy(font = 1.3f), "ar")
    // The questions besides the pages. The pages with buttons are in the walks above already.
    @Test fun buttonsNova() = walk(nova, "en", "buttons-", all = ::asks)
    @Test fun buttonsArabicLarge() = walk(nova.copy(font = 1.3f), "ar", "buttons-", all = ::asks)
}

/** The first setup alone, on small ones. */
class OneScreenSetupShot : OneScreenPages() {
    @Test fun nova() = walk(nova, "en", "setup-", all = ::questions)
    @Test fun novaArabicLarge() = walk(nova.copy(font = 1.3f), "ar", "setup-", all = ::questions)
    @Test fun novaFrenchLarge() = walk(nova.copy(font = 1.3f), "fr", "setup-", all = ::questions)
    @Test fun smallArabicLarge() = walk(Size(640, 480, 1.3f), "ar", "setup-", all = ::questions)
    @Test fun wideArabicLarge() = walk(Size(854, 480, 1.3f), "ar", "setup-", all = ::questions)
}

/** 640 x 480. */
class OneScreenSmallShot : OneScreenPages() {
    @Test fun small() = walk(Size(640, 480), "en")
    @Test fun smallArabicLarge() = walk(Size(640, 480, 1.3f), "ar")
    @Test fun buttonsSmall() = walk(Size(640, 480), "en", "buttons-", all = ::asks)
}

/** 16:9. */
class OneScreenWideShot : OneScreenPages() {
    @Test fun wide() = walk(Size(854, 480), "en")
    @Test fun wideArabicLarge() = walk(Size(854, 480, 1.3f), "ar")
    @Test fun buttonsWide() = walk(Size(854, 480), "en", "buttons-", all = ::asks)
}

/** How things look on the small ones: covers keep their shape, a row's words their size, and nothing speaks of a second screen. */
class OneScreenLooksShot : OneScreenPages() {
    private fun nodes(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }

    /** A box is taller than wide, however little room is left for it, and still large enough to know the game by. */
    @Test fun coversKeepTheirShape() {
        open()
        val wrong = ArrayList<String>()
        for (s in listOf(nova, nova.copy(font = 1.3f), Size(640, 480), Size(640, 480, 1.3f))) {
            size = s
            val lang = if (s.font > 1f) "ar" else "en"
            for ((name, what) in listOf<Pair<String, () -> Unit>>("home" to {}, "try-on" to { LayoutSwitch.show(LayoutSwitch.Kind.Home) })) {
                go("carousel", lang, open = what)
                shoot("covers $s $name")
                val box = nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused)).map { it.boundsInRoot }
                    .filter { it.center.y in s.h * 2 * 0.18f..s.h * 2 * 0.62f && it.width > 60 }.maxByOrNull { it.width * it.height }
                if (box == null) wrong += "$s $name: no box"
                else if (box.height < box.width * 1.25f || box.height < 65 * 2) wrong += "$s $name: a box of ${box.width / 2} by ${box.height / 2} dp"
            }
        }
        sheetOut("covers")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** What a settings row says at its end is on one line and as large in every row; the row's name is whole. */
    @Test fun settingsRowsKeepOneTextSize() {
        open()
        size = nova
        val wrong = ArrayList<String>(); val seen = HashSet<String>()
        val values = listOf("Auto", "Top", "Bottom", "Needs device access", "AYN devices only", "Tandem's panel", "Hold Back to move", "Performance & sleep", "Close previous game")
        for ((page, taken) in listOf("screens" to true, "screens" to false, "play" to false)) {
            go("shelves", "en", then = { if (taken) { ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = true } }) { Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route(page)) }
            shoot("rows $page${if (taken) " taken" else ""}")
            for (word in values) for (n in nodes(hasText(word)).filter { it.boundsInRoot.right < s0() && it.boundsInRoot.top > 120 && it.boundsInRoot.bottom < size.h * 2 * 0.85f }) {
                seen += word
                val l = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }.firstOrNull() ?: continue
                if (l.lineCount > 1) wrong += "$page: \"$word\" on ${l.lineCount} lines"
                if (n.boundsInRoot.height < n.size.height * 0.97f) wrong += "$page: \"$word\" at ${n.boundsInRoot.height / n.size.height} of its size"
            }
        }
        sheetOut("rows")
        if (!seen.containsAll(listOf("Auto", "Bottom", "Needs device access", "Hold Back to move"))) wrong += "only seen: $seen"
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Where the list of settings ends and the panel beside it begins. */
    private fun s0() = size.w * 2 * 0.63f

    /** With no second screen at all, the settings have no words or rows for one. */
    @Test fun nothingSpeaksOfASecondScreen() {
        open()
        val wrong = ArrayList<String>()
        for (s in listOf(nova, Size(640, 480))) {
            size = s
            for (page in listOf(null, "screens")) {
                go("shelves", "en") { Nav.goNow(Route.Settings); if (page != null) Nav.goNow(SettingsCategories.route(page)) }
                for (word in listOf("Two screens", "Apps open on", "Other screen", "Bottom")) if (nodes(hasText(word)).isNotEmpty()) wrong += "$s ${page ?: "settings"}: \"$word\""
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}

/** The buttons: said once, at the foot, whole; and everything that has some on two screens, where the other one says them. */
class OneScreenButtonsShot : OneScreenPages() {
    /** A folder, a system arranged as one and the other panels of the grid: B is said once, at the foot, with nothing under it. */
    @Test @Config(qualifiers = "w1720dp-h1100dp-land-mdpi") fun panelsSayTheirButtonsOnceAtTheFoot() {
        open()
        val wrong = ArrayList<String>()
        val panels = setOf("systems open", "folder popup", "system folder", "system folder marking", "week popup", "genres popup", "grid add", "apps", "smart folder", "gallery pictures", "system memory", "system storage", "system monitor", "game edit", "game edit Details", "game edit page", "tile edit")
        // Cards of their own size, not down to the edge.
        val cards = setOf("choices", "emulator picker", "archive pc", "archive back", "back up", "home app", "plaza primer", "plaza privacy", "notes menu", "clear art", "one row offer", "update")
        // Pages of the built-in apps, and the search: along the foot too, not in a card at the side or under the keys.
        val tools = setOf("widgets", "app handbook", "app notes", "app files", "app pad", "handbook page", "search found", "settings search")
        for (s in listOf(Size(854, 480), Size(720, 540), Size(640, 480), nova)) {
            size = s
            for ((name, layout, open) in (pages() + asks()).filter { it.first in panels || it.first in cards || it.first in tools }) {
                go(layout, "en", open = open)
                if (name == "update") settle(900)
                var b = emptyList<androidx.compose.ui.geometry.Rect>()
                var y = 0
                shoot(name) { now -> b = rule.onAllNodes(hasText("B"), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { drawn(now, it) }; y = rule.onAllNodes(hasText("Y"), useUnmergedTree = true).fetchSemanticsNodes().count { it.layoutInfo.isPlaced && it.boundsInRoot.top > s.h * 2 * 0.82f && drawn(now, it.boundsInRoot) } }
                // A keyboard has a B of its own, higher up.
                if (name.endsWith("search") || name == "search found") b = b.filter { it.top > s.h * 2 * 0.82f }
                if (y > 1) wrong += "$s $name: Y $y times"
                if (b.size != 1) wrong += "$s $name: B ${b.size} times" else if (b[0].top < s.h * 2 * (if (name in cards) 0.6f else if (name in tools) 0.82f else 0.85f)) wrong += "$s $name: B at ${b[0].top / 2} of ${s.h}"
            }
            sheetOut("panels-$s")
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** A finger on the window itself, as a device sends it: whatever lies on top there takes it. */
    private fun tap(x: Float, y: Float) {
        rule.runOnUiThread {
            val content = rule.activity.findViewById<android.view.View>(android.R.id.content)
            val at = android.os.SystemClock.uptimeMillis()
            for ((what, after) in listOf(android.view.MotionEvent.ACTION_DOWN to 0L, android.view.MotionEvent.ACTION_UP to 40L)) {
                val e = android.view.MotionEvent.obtain(at, at + after, what, x, y, 0)
                e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                content.dispatchTouchEvent(e); e.recycle()
            }
        }
    }

    /** An empty folder in Files has nothing to open or delete, and its buttons say neither. */
    @Test fun anEmptyFolderOffersNothingToOpenOrDelete() {
        open()
        fun said(id: Int) = rule.onAllNodesWithText(Tx.s(id), useUnmergedTree = true).fetchSemanticsNodes().count { it.layoutInfo.isPlaced }
        go("carousel", "en", then = { File(Library.romsDir, "snes").mkdirs() }) { FilesState.stack.clear(); FilesState.version++; Nav.goNow(Route.Tool("files")) }
        assertEquals("a folder with something in it", listOf(1, 1), listOf(said(R.string.apps_files_open), said(R.string.apps_files_delete)))
        rule.runOnUiThread { FilesState.stack.add(File(Library.romsDir, "snes")); Nav.focusTick++ }; settle(1500)
        shoot("files empty"); sheetOut("files-empty")
        assertEquals("an empty one", listOf(0, 0, 1), listOf(said(R.string.apps_files_open), said(R.string.apps_files_delete), said(R.string.apps_files_up)))
        rule.runOnUiThread { FilesState.stack.clear() }
    }

    /** What can't be deleted in Files is said, on one screen and on two: a folder that went in part, and one that didn't. */
    @Test fun whatCouldNotBeDeletedIsSaid() = stays("one", "en", "ar")
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun whatCouldNotBeDeletedIsSaidOnTwo() { size = Size(832, 468); other = Size(538, 468); stays("two", "en") }

    private fun stays(screens: String, vararg langs: String) {
        open()
        val locked = File(Library.romsDir, "snes/locked")
        for (lang in langs) {
            go("carousel", lang, then = {
                locked.mkdirs(); File(locked, "Stays.sfc").writeBytes(ByteArray(2_000_000)); File(locked.parentFile, "Goes.sfc").writeBytes(ByteArray(3_000_000))
                assertTrue("it can be locked here", locked.setWritable(false) && !locked.canWrite())
            }) { FilesState.stack.clear(); FilesState.sizes.clear(); FilesState.version++; Nav.goNow(Route.Tool("files")) }
            try {
                fun delete(f: File) {
                    rule.runOnUiThread { FocusMemory.remember("${Route.Tool("files").key}:${FilesState.current.path}", f.path); Nav.focusTick++ }; settle(800)
                    rule.runOnUiThread { io.github.zahakj.tandem.Buttons.press(io.github.zahakj.tandem.Button.Y) }; settle(600)
                    rule.runOnUiThread { val r = Confirm.request!!; assertEquals(Tx.s(R.string.apps_files_delete_ask, f.name), r.title()); Confirm.close(); r.action() }; settle(1500)
                }
                val on = "$lang $screens"
                delete(locked.parentFile!!)
                assertEquals(Tx.s(R.string.apps_files_deleted_part, "snes"), Toasts.message)
                assertTrue(File(locked, "Stays.sfc").exists()); assertTrue(!File(locked.parentFile, "Goes.sfc").exists())
                assertEquals("its size is what is left", 2_000_000L, FilesState.sizes[locked.parentFile!!.path])
                shoot("$on part")
                rule.runOnUiThread { FilesState.stack.add(locked.parentFile!!); Nav.focusTick++ }; settle(1500)
                delete(locked)
                assertEquals(Tx.s(R.string.apps_files_not_deleted, "locked"), Toasts.message)
                shoot("$on nothing")
            } finally { locked.setWritable(true) }
            rule.runOnUiThread { FilesState.stack.clear() }
        }
        sheetOut("files-stays-$screens")
    }

    /** Button hints that stand aside while a layout is tried take no finger there, and do again after. */
    @Test fun hintsAwayWhileTryingTakeNoFinger() {
        var pressed = 0
        open()
        rule.runOnUiThread { rule.activity.setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { TandemTheme { Box(Modifier.size(200.dp, 60.dp).awayWhileTrying().clickable { pressed++ }) } } } }
        settle(500)
        tap(200f, 60f); settle(300); assertEquals(1, pressed)
        rule.runOnUiThread { LayoutSwitch.show(LayoutSwitch.Kind.Home) }; settle(1000)
        tap(200f, 60f); settle(300); assertEquals("while trying", 1, pressed)
        rule.runOnUiThread { LayoutSwitch.cancel() }; settle(1000)
        tap(200f, 60f); settle(300); assertEquals("after", 2, pressed)
    }

    /** An opened system reaches down over the foot's room: a finger on the dim there closes it like anywhere else. */
    @Test fun theDimOverTheFootTakesAFinger() {
        open()
        val wrong = ArrayList<String>()
        for (s in listOf(Size(640, 480), Size(854, 480))) {
            size = s
            go("grid", "en") { SystemsReturn.open = "snes"; Nav.goNow(Route.Systems) }
            fun there() = rule.onAllNodes(hasText(Tx.s(R.string.library_system_show)), useUnmergedTree = true).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
            if (!there()) wrong += "$s: it did not open"
            tap(s.w.toFloat(), s.h * 2 - 8f)
            settle(1000)
            if (there()) wrong += "$s: still open"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** A game's, a folder's and an app's menu end above their own buttons, wherever they open; every row is whole when the highlight is on it, and one that isn't drawn takes no finger. */
    @Test fun menusEndAboveTheirButtons() {
        size = nova; open()
        val g = game("Coral Quest"); val c = game("Comet Courier")
        fun one(name: String, layout: String, go: () -> Unit) = Triple(name, layout, go)
        fun after(go: () -> Unit) { android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(go, 1200) }
        val places = HomeLayouts.map { it.first }.filter { it != "grid" }.map { one("home $it", it) { Nav.openMenu(g) } } + listOf(
            one("grid tile", "grid") { val k = "game:" + g.key; FocusMemory.remember(Route.Home.key, k); Nav.focusTick++; after { IconGrid.openMenu(k, null) } },
            one("grid gap", "grid") { IconGrid.openMenu("gap:0", null) },
            one("grid app", "grid") { Panels.openAppMenu("tandem:notes") },
            one("grid folder", "grid") { SystemFolders.open("snes"); after { IconGrid.openMenu("game:" + c.key, IconGrid.openFolder) } },
            one("folder popup", "grid") { FolderPopup.open(Route.System("snes")); after { Nav.openMenu(c) } },
            one("system page", "carousel") { Nav.goNow(Route.System("snes")); after { Nav.openMenu(c) } },
            one("system", "shelves") { Nav.openGroupMenu(GroupTarget.System("snes")) },
            one("systems open", "carousel") { SystemsReturn.open = "snes"; Nav.goNow(Route.Systems); after { Nav.openMenu(c) } },
            one("search", "carousel") { Nav.search = true; SearchState.query = "la"; after { SearchState.inResults = true; Nav.openMenu(g) } },
            one("journal", "carousel") { JournalUi.show(); after { Nav.openMenu(g) } },
            one("statuses", "carousel") { Nav.openMenu(g); after { ActionMenu.group = "status" } },
        )
        val wrong = ArrayList<String>()
        fun nodes(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        fun whole(n: SemanticsNode) = n.positionInRoot.let { androidx.compose.ui.geometry.Rect(it.x, it.y, it.x + n.size.width, it.y + n.size.height) }
        for ((s, lang) in listOf(nova to "en", nova to "fr", nova.copy(font = 1.3f) to "ar", Size(640, 480) to "en", Size(640, 480, 1.3f) to "fr", Size(854, 480) to "en")) {
            size = s
            for ((name, layout, go) in places) {
                val what = "$s $lang $name"
                runCatching { go(layout, lang, open = go) }.onFailure { wrong += "$what: $it" }
                settle(800)
                val card = nodes(hasTestTag(LIFT_CARD_TAG)).singleOrNull()?.boundsInRoot
                val pills = nodes(hasTestTag("hint-pill") and hasAnyAncestor(hasTestTag(LIFT_FOOT_TAG))).map { it.boundsInRoot }
                shoot(what) { b ->
                    if (card == null) { wrong += "$what: no menu"; return@shoot }
                    val pill = pills.singleOrNull()
                    if (pill == null) { wrong += "$what: ${pills.size} rows of buttons"; return@shoot }
                    if (card.bottom > pill.top - 4) wrong += "$what: the menu ends at ${card.bottom}, its buttons begin at ${pill.top}"
                    if (card.top < 8 || pill.bottom > s.h * 2 || pill.left < 0 || pill.right > s.w * 2) wrong += "$what: off the screen: $card $pill"
                    if (!drawn(b, pill)) wrong += "$what: its buttons can't be seen"
                }
                if (card == null) continue
                fun rows() = nodes(hasAnyAncestor(hasTestTag(LIFT_CARD_TAG)) and SemanticsMatcher("a row") { it.config.contains(SemanticsProperties.Focused) })
                val n = rows().size
                if (n == 0) wrong += "$what: no rows"
                // A finger on the strip of a row that is cut, and so not drawn.
                rows().map(::whole).firstOrNull { r -> r.top < card.bottom - 6 && r.bottom > card.bottom + r.height * 0.4f }?.let { r ->
                    val group = ActionMenu.group; val menu = Nav.menuFor
                    tap(r.center.x, (r.top + card.bottom) / 2); settle(500)
                    if (ActionMenu.group != group || Nav.menuFor != menu || ActionMenu.choosing != null) wrong += "$what: a finger on a row nobody sees chose it"
                }
                repeat(n) { i ->
                    val r = rows().singleOrNull { it.config[SemanticsProperties.Focused] }?.let(::whole)
                    if (r == null) wrong += "$what, row $i: no highlight"
                    else if (r.top < card.top - 1 || r.bottom > card.bottom + 1) wrong += "$what, row $i: $r in $card"
                    rule.runOnUiThread { for (a in 0..1) rule.activity.dispatchKeyEvent(android.view.KeyEvent(a, android.view.KeyEvent.KEYCODE_DPAD_DOWN)) }
                    settle(400)
                    if (i == n - 2) shoot("$what end")
                }
                rule.runOnUiThread { ActionMenu.dismiss() }; settle(300)
            }
            sheetOut("menus-$s-$lang")
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The last row of a popup as tall as the screen stands in the foot's room, and takes a finger there. */
    @Test fun theLastRowOverTheFootTakesAFinger() {
        ScreenRoles.hasBottom = false; ScreenRoles.bottomTaken = false
        size = Size(640, 480)
        var up by mutableStateOf(false); var row = 0; var beside = 0
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f)) {
                Box(Modifier.size(size.w.dp, size.h.dp)) {
                    TandemTheme {
                        OneFootPage(own = false, active = { true }) {
                            Box(Modifier.fillMaxSize()) {
                                OverlayPanel(up, onClose = { beside++ }) {
                                    Box(Modifier.width(300.dp).height(900.dp)) { Box(Modifier.align(Alignment.BottomCenter).size(300.dp, 20.dp).background(Color.Red).clickable { row++ }) }
                                }
                            }
                        }
                    }
                }
            }
        }
        val wrong = ArrayList<String>()
        for (s in listOf(Size(640, 480), Size(854, 480))) {
            size = s; row = 0; beside = 0
            up = false; settle(1000); up = true; settle(1500)
            // The panel ends its margin above the screen's edge; the middle of its last row, inside the foot's 42 dp.
            val y = (s.h.dp - PanelMargin - 10.dp).value * 2
            tap(s.w.toFloat(), y)
            settle(300)
            if (row != 1 || beside != 0) wrong += "$s: the row took $row, the dim $beside"
            tap(40f, y)
            settle(300)
            if (row != 1 || beside != 1) wrong += "$s beside: the row took $row, the dim $beside"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Stage, Carousel and Spotlight say their buttons once, at the foot under the dock, as the pages do. */
    @Test fun homesSayTheirButtonsAtTheFoot() {
        open()
        val wrong = ArrayList<String>()
        for ((s, lang) in listOf(nova to "en", Size(640, 480) to "en", Size(854, 480) to "en", nova.copy(font = 1.3f) to "ar", Size(854, 480, 1.3f) to "ar")) {
            size = s
            for (layout in HomeLayouts.map { it.first }) {
                go(layout, lang) {}
                var a = emptyList<androidx.compose.ui.geometry.Rect>()
                shoot(layout) { now ->
                    a = rule.onAllNodes(hasText("A"), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { drawn(now, it) }
                    // What is said of the game stands whole, or not at all: never the tops of its letters, nor a heading alone.
                    val said = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
                    if (layout in setOf("stage", "spotlight")) for (n in said) {
                        val l = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }.firstOrNull() ?: continue
                        if (n.config[SemanticsProperties.Text].any { it.text == "♥" }) continue // a mark on a cover, in a box of its own
                        if (l.lineCount == 1 && l.size.height < l.multiParagraph.height - 2) wrong += "$s $lang $layout: \"${n.config[SemanticsProperties.Text].joinToString(" ")}\" is cut through"
                    }
                    val play = formatPlayLong(3600)
                    if (layout == "stage" && s.font == 1f && said.none { n -> n.config[SemanticsProperties.Text].any { play in it.text } }) wrong += "$s $lang stage: no play time"
                }
                if (layout !in setOf("stage", "carousel", "spotlight")) continue
                if (a.size != 1) wrong += "$s $lang $layout: A ${a.size} times" else if (a[0].top / 2 < s.h - 50) wrong += "$s $lang $layout: A at ${a[0].top / 2} of ${s.h}"
            }
            sheetOut("homes-foot-$s-$lang")
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The buttons a home says itself, in every language, also beside the setup and with games running: a word is whole or not there. */
    @Test fun homesNeverCutAButtonsWord() {
        open()
        // Every hint a word: the longest the rows get.
        Store.updateSettings { it.copy(look = it.look.copy(hintStyle = "words")) }
        size = nova
        val wrong = ArrayList<String>(); val seen = HashSet<String>()
        val running = RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        fun run(vararg g: Game) { (running.get(RunningGames) as androidx.compose.runtime.MutableState<List<RunningGame>>).value = g.mapIndexed { i, it -> RunningGame("one.player$i", "Player", it, System.currentTimeMillis() - 600_000) } }
        for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            val homes = (if (lang == "fr") HomeLayouts.map { it.first } else listOf("grid", "carousel", "stage", "spotlight")).map { Triple(it, it, {}) }
            val more = listOf<Triple<String, String, () -> Unit>>(
                Triple("setup", "grid") { Setup.begin(rule.activity, Setup.Step.Home) },
                Triple("two running", "grid") { run(game("Coral Quest"), game("Star Kite Racing")) },
            )
            for ((name, layout, open) in homes + more) {
                go(layout, lang, open = open)
                val words = listOf(
                    R.string.home_continue_hint_play, R.string.home_continue_hint_options, R.string.screens_hint_play, R.string.screens_hint_options, R.string.screens_hint_open,
                    R.string.home_resume_hint_resume, R.string.home_resume_hint_switch, R.string.common_close, R.string.home_carousel_back, R.string.screens_hint_search,
                    R.string.home_spotlight_hint_more,
                ).map { Tx.s(it) }
                shoot("$lang $name") { now ->
                    for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && drawn(now, it.boundsInRoot) }) {
                        val said = n.config[SemanticsProperties.Text].joinToString(" ")
                        if (said !in words) continue
                        seen += name
                        val l = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }.firstOrNull() ?: continue
                        if (l.isLineEllipsized(0) || l.multiParagraph.maxIntrinsicWidth - l.size.width > 1) wrong += "$lang $name: \"$said\" is cut"
                    }
                }
                rule.runOnUiThread { run(); if (Setup.open) Setup.later() }
            }
        }
        sheetOut("home-hints")
        if (!seen.containsAll(listOf("grid", "carousel", "stage", "spotlight", "two running"))) wrong += "buttons only seen on $seen"
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /**
     * A header and a row of buttons that don't fit give way instead of cutting: the names, the clock and every button's
     * word are whole, at the narrowest width there is, in long words and right to left; also while another app has the
     * other screen, which leaves the library no more room than one screen does.
     */
    @Test fun narrowHeadersAndHintsAreWhole() {
        open()
        val wrong = ArrayList<String>()
        val named = mapOf("game edit" to "Coral Quest", "game edit Danger" to "Coral Quest")
        val looked = setOf("game edit", "game edit Danger", "search found", "search results", "home grid", "sources")
        for ((s, lang) in listOf(nova to "en", nova to "es", nova to "ar", Size(640, 480) to "fr")) for (taken in listOf(false, true)) {
            size = s
            for ((name, layout, open) in pages().filter { it.first in looked }) {
                go(layout, lang, then = { if (taken) { ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = true } }, open = open)
                if (name == "search results") settle(900)
                val at = "$s $lang${if (taken) " taken" else ""} $name"
                shoot(name) { now ->
                    // Every text really drawn that ends in an ellipsis, needs more room than it has, or is clipped at a side.
                    // (didOverflowWidth is true for whole words too: it goes by the room the text was offered. So do the ends
                    // of a line from right to left; what the text needs is the same in every direction.)
                    fun lines(n: SemanticsNode) = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }
                    val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && drawn(now, it.boundsInRoot) }
                    val words = listOf(R.string.common_back, R.string.menus_search_keys, R.string.menus_search_options, R.string.menus_search_play, R.string.grid_edit_done, R.string.scrape_setup_hint_set_up, R.string.scrape_setup_hint_order, R.string.scrape_order_hint_kind, R.string.scrape_setup_hint_done).map { Tx.s(it) }
                    for (n in texts) {
                        val said = n.config[SemanticsProperties.Text].joinToString(" ")
                        val needs = lines(n).maxOfOrNull { if (it.lineCount == 1) it.multiParagraph.maxIntrinsicWidth - it.size.width else 0f } ?: 0f
                        val hidden = n.size.width - n.boundsInRoot.width
                        val cut = needs > 1 || hidden > 1 || lines(n).any { l -> (0 until l.lineCount).any(l::isLineEllipsized) }
                        val clock = Regex("\\d{1,2}:\\d\\d.{0,4}").matches(said)
                        if ((said in words || clock || said == named[name]) && (cut || n.boundsInRoot.right > s.w * 2 + 1 || n.boundsInRoot.left < -1)) wrong += "$at: \"$said\" is cut: needs $needs px more than its ${n.size.width}, $hidden hidden, at ${n.boundsInRoot}"
                    }
                    named[name]?.let { title -> if (texts.none { it.config[SemanticsProperties.Text].joinToString(" ") == title && it.boundsInRoot.top < s.h * 2 * 0.2f }) wrong += "$at: no name at the top" }
                }
            }
            sheetOut("narrow-$s-$lang" + if (taken) "-taken" else "")
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The pages whose words had no room: the smallest screen in four languages and with large text, and one a little larger. */
    @Test fun smallWords() {
        open()
        val looked = setOf(
            "app handbook", "home list", "search results", "system memory", "system storage", "system monitor", "share look", "theme packs", "grid add",
            "systems", "systems open", "game edit", "me", "game folders", "session menu", "session length", "session date", "back up", "plaza privacy", "gallery pictures",
        )
        for ((s, lang) in listOf(nova to "en", nova to "es", nova to "fr", nova.copy(font = 1.3f) to "ar", Size(640, 480) to "en")) {
            size = s
            for (taken in listOf(false, true)) {
                val all = if (taken) pages().filter { it.first == "game edit" } else (pages() + asks()).filter { it.first in looked }
                for ((name, layout, open) in all) {
                    go(layout, lang, then = { if (taken) { ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = true } }, open = open)
                    if (name == "search results") settle(900)
                    shoot(if (taken) "taken $name" else name)
                }
            }
            sheetOut("words-$s-$lang")
        }
    }

    /** Get a look never ends in a thin strip of the next cards above its buttons: enough of them shows, or none; and at the usual heights enough to see that there is more. */
    @Test fun getALookEndsWithoutAStrip() {
        open()
        val wrong = ArrayList<String>(); var strips = 0
        val unseen = ArrayList<androidx.compose.ui.geometry.Offset>(); var first = androidx.compose.ui.geometry.Offset.Zero
        for (s in listOf(nova, Size(640, 480)) + (400..500 step 10).map { Size(854, it) }) {
            size = s
            go("carousel", "en") { Nav.goNow(Route.GetLook) }
            shoot("get look $s") { now ->
                val edge = (s.h.dp - 36.dp - 6.dp).value * 2
                first = rule.onAllNodes(hasTestTag("look-card"), useUnmergedTree = true).fetchSemanticsNodes().first { it.layoutInfo.isPlaced }.boundsInRoot.center
                for (r in rule.onAllNodes(hasTestTag("look-card"), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }) {
                    val high = (edge - r.top) / 2
                    if (high <= 0f) continue
                    if (s.h >= 450 && high < 40f) wrong += "$s: only ${high.toInt()} dp of the next row"
                    if (high < 6f || high > 35f) continue
                    strips++
                    // Its left corner on: a card's own edge against the ground, whatever its picture.
                    if (differs(now, r.center.x.toInt(), r.top.toInt() - 6, r.top.toInt() + minOf(high, 12f).toInt())) wrong += "$s: a strip of ${high.toInt()} dp"
                    unseen += androidx.compose.ui.geometry.Offset(r.center.x, r.top + minOf(high, 12f))
                }
            }
            // The side's words are whole for every look, the longest too, with the highlight on it.
            if (s.h >= 480 || s == nova) for (id in StarterLooks.all) {
                rule.runOnUiThread { FocusMemory.remember(Route.GetLook.key, "starter:${id.id}"); Nav.focusTick++ }
                settle(600)
                shoot("get look $s ${id.id}") {
                    for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }) {
                        val l = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }.firstOrNull() ?: continue
                        val said = n.config[SemanticsProperties.Text].joinToString(" ")
                        if (l.lineCount > 1 && l.size.height < l.multiParagraph.height - 2) wrong += "$s ${id.id}: \"$said\" is cut through"
                    }
                }
            }
            // And a finger there opens nothing; on a card that is there it does, so the finger is a real one.
            fun opens(at: androidx.compose.ui.geometry.Offset): Boolean {
                rule.onAllNodes(isRoot()).onFirst().performTouchInput { click(at) }
                settle(900)
                val on = StarterLooks.wearing
                return (on != null || LookShare.staged != null).also { rule.runOnUiThread { StarterLooks.all.firstOrNull { it.id == on }?.let(StarterLooks::press); LookShare.discard() }; settle(400) }
            }
            for (at in unseen) if (opens(at)) wrong += "$s: a tap at ${at.y / 2} opens a look nobody sees"
            if (unseen.isNotEmpty() && !opens(first)) wrong += "$s: a tap on the first look opens nothing"
            unseen.clear()
        }
        sheetOut("get-look-foot")
        assertTrue("no size has a strip: the test looks at nothing", strips > 0)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The color of the picture at [x] is another at [y1] than at [y0]. */
    private fun differs(b: Bitmap, x: Int, y0: Int, y1: Int): Boolean {
        val p = b.getPixel(x, y0); val q = b.getPixel(x, y1.coerceAtMost(b.height - 1))
        return listOf(16, 8, 0).sumOf { kotlin.math.abs((p shr it and 255) - (q shr it and 255)) } > 9
    }

    /** What one screen changed in shared places, on two screens: a week's cards, the edit pages with a short and a long name, a picker. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() = walk(Size(832, 468), "en", "two-", Size(538, 468), all = {
        fun one(name: String, layout: String = "grid", go: () -> Unit) = Triple(name, layout, go)
        // A game of the library under a long name: one that is not in it closes the page by itself.
        val long = game("Coral Quest").let { Game(it.platform, it.file, "The Long Voyage of the Paper Lantern and the Lighthouse Keeper", null) }
        listOf(
            one("week popup") { FolderPopup.open(Route.Collection(io.github.zahakj.tandem.ThisWeek.ID)) },
            one("week page", "carousel") { Nav.goNow(Route.Collection(io.github.zahakj.tandem.ThisWeek.ID)) },
            one("game edit") { GameEditor.edit(game("Coral Quest")) },
            one("game edit long") { GameEditor.edit(long) },
            one("tile edit") { TileEditor.open("s:snes", null) },
            one("grid add") { IconGrid.addFilter = null; IconGrid.adding = true },
            one("back up") { BackupUi.openBackUp() },
            one("what others see") { PassPrivacy.open = true },
        )
    })

    /** Back up's cards say what they hold on two lines, whole, in every language and in one size: the words are short enough. */
    @Test fun backUpSaysItsWordsWhole() {
        open()
        val wrong = ArrayList<String>()
        for (s in listOf(nova, Size(854, 480))) for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            size = s
            go("carousel", lang) { BackupUi.openBackUp() }
            shoot("$s $lang") {
                for (words in io.github.zahakj.tandem.data.BackupCategory.entries.map { it.blurb } + Tx.s(R.string.data_backup_keys_detail)) {
                    val found = rule.onAllNodes(hasText(words), useUnmergedTree = true).fetchSemanticsNodes()
                    if (found.isEmpty()) wrong += "$s $lang: no \"$words\""
                    for (n in found) for (l in ArrayList<TextLayoutResult>().also { r -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r) })
                        if (l.isLineEllipsized(l.lineCount - 1) || l.didOverflowHeight) wrong += "$s $lang: \"$words\" is cut"
                }
            }
        }
        sheetOut("backup")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The update's buttons are on the other screen while it is open, and leave it as it begins to close. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun theUpdatesButtonsLeaveWithIt() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        val (_, layout, update) = asks().first { it.first == "update" }
        go(layout, "en", open = update); settle(900)
        assertTrue("no buttons on the other screen", KeyHints.row != null)
        rule.runOnUiThread { UpdatePopup.close() }
        settle(100)
        assertTrue("its buttons stay behind", KeyHints.row == null)
    }

    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun buttonsTwo() = walk(Size(832, 468), "en", "buttons-two-", Size(538, 468), ::buttons)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun buttonsTwoArabicLarge() = walk(Size(832, 468, 1.3f), "ar", "buttons-two-", Size(538, 468), ::buttons)
}

/** Every word on every page of the smallest screen: whole, and large enough to read. What isn't is written down beside the pictures. */
class OneScreenCutShot : OneScreenPages() {
    @Test fun english() = look("en", 1f)
    @Test fun french() = look("fr", 1f)
    @Test fun arabicLarge() = look("ar", 1.3f)
    /** Large English on the pages whose names have to give way: the Console home and Edit game. */
    @Test fun englishLarge() = look("en", 1.3f, "cut-en-large") {
        val long = game("Coral Quest").let { Game(it.platform, it.file, "Coral Quest and the Lantern Harbor", null) }
        pages().filter { it.first == "home console" || it.first.startsWith("game edit") } + Triple("game edit long", "grid") { GameEditor.edit(long) }
    }

    /** The pages that say Bump's and Pip's names in Arabic: a whole sentence stands where English has one word. */
    @Test fun namesArabic() = look("ar", 1f, "names-ar", ::named)
    @Test fun namesArabicLarge() = look("ar", 1.3f, "names-ar-large", ::named)

    private fun named(): List<Triple<String, String, () -> Unit>> {
        fun plaza(on: Boolean, go: () -> Unit): () -> Unit = { io.github.zahakj.tandem.data.PlazaStore.update { it.copy(made = true, on = on) }; go() }
        return (pages() + asks()).filter { it.first in setOf("side panel", "me", "widgets", "plaza primer", "settings sound", "settings play/pass", "choose art") } + listOf(
            Triple("bump off", "carousel", plaza(false) { PlazaUi.open() }),
            Triple("bump off start", "carousel", plaza(false) { StartMenu.show(); FocusMemory.remember(StartMenu.ROUTE + ":main", "plaza"); Nav.focusTick++ }),
        )
    }

    /** Every language's clock at its widest, whole on the homes, beside the first setup's questions and in Settings. */
    @Test fun clocks() = clocks("one", nova, null)
    @Test fun clocksLarge() = clocks("one-large", nova.copy(font = 1.3f), null)
    /** The 12-hour clock chosen where the language writes 24: "12:58 p. m." is the widest there is. */
    @Test fun clocksTwelve() = clocks("one-twelve", nova, null, twelve = true)
    @Test fun clocksTwelveLarge() = clocks("one-twelve-large", nova.copy(font = 1.3f), null, twelve = true)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun clocksTwoScreens() = clocks("two", Size(832, 468), Size(537, 468))
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun clocksSwapped() { swap = true; clocks("swapped", Size(537, 468), Size(832, 468)) }

    private fun clocks(name: String, s: Size, with: Size?, twelve: Boolean = false) {
        size = s; other = with
        open()
        val cut = LinkedHashSet<String>()
        val time = Regex(".*\\b(12|0):58.*|.*(12|0):58.*")
        for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            val asked = questions().filter { q -> listOf("Cocoon", "Home", "Covers", "HomeScreen").any { q.first == "setup $it" } }
            for ((page, layout, open) in asked + pages().filter { it.first.startsWith("home ") || it.first in setOf("settings", "system page", "start", "side panel", "app monitor") }) {
                val failed = runCatching { go(layout, lang, then = { if (twelve) Store.updateSettings { it.copy(look = it.look.copy(clock = "12")) } }, open = open) }.exceptionOrNull()
                if (failed != null) { cut += "$lang $page: doesn't open: $failed"; settle(2000); continue }
                var seen = 0
                shoot("$lang $page") { now ->
                    for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                        if (!n.layoutInfo.isPlaced || !drawn(now, n.boundsInRoot)) continue
                        val said = n.config[SemanticsProperties.Text].joinToString(" ")
                        if (!time.matches(said)) continue
                        seen++
                        val lines = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }
                        val short = lines.maxOfOrNull { it.multiParagraph.maxIntrinsicWidth - it.size.width } ?: 0f
                        val whole = n.layoutInfo.coordinates.run { (localToRoot(androidx.compose.ui.geometry.Offset(size.width.toFloat(), 0f)) - localToRoot(androidx.compose.ui.geometry.Offset.Zero)).getDistance() }
                        val off = whole - n.boundsInRoot.width
                        if (short > 1 || off > 1.5f) cut += "$lang $page: \"$said\" lacks ${"%.0f".format(java.util.Locale.ROOT, maxOf(short, off) / 2)} dp"
                    }
                }
                if (seen == 0 && page.startsWith("setup ") && with == null) cut += "$lang $page: no clock"
            }
        }
        sheetOut("clocks-$name")
        File(File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen"), "clocks-$name.txt").writeText(cut.joinToString("\n"))
        assertTrue(cut.joinToString("\n"), cut.isEmpty())
    }

    /** The names under the dock's apps are whole in every language, in tiles of one height, and no tile is past the screen: with the two of a new Tandem and with all nine. */
    @Test fun dockNames() = dock("one", nova)
    @Test fun dockNamesLarge() = dock("one-large", nova.copy(font = 1.3f))
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun dockNamesTwoScreensLarge() = dock("two-large", Size(832, 468, 1.3f), Size(537, 468))

    private fun dock(name: String, s: Size, with: Size? = null) {
        size = s; other = with
        open()
        val cut = LinkedHashSet<String>()
        val seen = LinkedHashSet<String>()
        val full = listOf("achievements", "upnext", "pad", "gallery", "journal", "files", "notes", "themes").map { "tandem:$it" }
        fun placed(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (layout in listOf("carousel", "console", "stage", "shelves", "spotlight", "list")) for (apps in listOf(null, full)) {
            val page = "$lang $layout ${if (apps == null) "new" else "full"}"
            go(layout, lang, then = { io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(dock = apps) } }) { FocusMemory.remember(Route.Home.key, "app:*"); Nav.focusTick++ }
            val tiles = placed(hasTestTag(DOCK_APP_TAG))
            if (tiles.isEmpty()) continue
            seen += "$layout ${if (apps == null) "new" else "full"}: ${tiles.size} tiles"
            shoot(page)
            if (apps != null && tiles.size != 9) cut += "$page: ${tiles.size} tiles"
            if (tiles.map { it.size.height }.distinct().size > 1) cut += "$page: tiles of ${tiles.map { it.size.height / 2 }.distinct()} dp"
            for (t in tiles) { val x = t.positionInRoot.x; if (x < 0 || x + t.size.width > s.w * 2) cut += "$page: a tile at ${(x / 2).toInt()} to ${((x + t.size.width) / 2).toInt()} dp" }
            for (n in placed(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and hasAnyAncestor(hasTestTag(DOCK_TAG)))) {
                val lines = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }
                if (lines.any { l -> l.isLineEllipsized(0) || l.multiParagraph.maxIntrinsicWidth - l.size.width > 1 }) cut += "$page: \"${n.config[SemanticsProperties.Text].joinToString(" ")}\" is cut"
            }
        }
        rule.runOnUiThread { io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(dock = null) } }
        sheetOut("dock-$name")
        File(File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen"), "dock-$name.txt").writeText((seen + "" + cut).joinToString("\n"))
        assertTrue("no dock seen", seen.isNotEmpty())
        assertTrue(cut.joinToString("\n"), cut.isEmpty())
    }

    /** Every system's name on its own page, whole and clear of the layout's button, with a full battery at 12:58. */
    @Test fun systemNames() = names("normal", nova)
    @Test fun systemNamesLarge() = names("large", nova.copy(font = 1.3f))
    @Test fun systemNamesRunning() = names("running", nova, running = true)
    @Test fun systemNamesSquare() = names("square", Size(640, 480), few = true)
    @Test fun systemNamesWide() = names("wide", Size(854, 480), few = true)
    @Test fun systemNamesWideLarge() = names("wide-large", Size(854, 480, 1.3f), few = true)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun systemNamesTwoScreens() = names("two", Size(832, 468), few = true, with = Size(537, 468))
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun systemNamesSwapped() { swap = true; names("swapped", Size(537, 468), few = true, with = Size(832, 468)) }

    private fun names(name: String, s: Size, running: Boolean = false, few: Boolean = false, with: Size? = null) {
        size = s; other = with
        val main = if (swap) (s.w * 2f)..((s.w + with!!.w) * 2f) else 0f..(s.w * 2f)
        val slim = with == null && s.w < 700
        open()
        val all = io.github.zahakj.tandem.Platforms.all(rule.activity)
        // A game of its own for each: two with the same key can't stand in one list.
        val art = Libraries.byId("snes")!!.art
        val libraries = all.map { io.github.zahakj.tandem.PlatformLibrary(it, listOf(Game(it, File("/sdcard/ROMs/${it.id}/Comet Courier.bin"), "Comet Courier", null)), art) }
        val open = RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        fun play(on: Boolean) { @Suppress("UNCHECKED_CAST") (open.get(RunningGames) as androidx.compose.runtime.MutableState<List<io.github.zahakj.tandem.RunningGame>>).value = if (on) listOf(io.github.zahakj.tandem.RunningGame("one.player", "Player", libraries.first().games.first(), System.currentTimeMillis())) else emptyList() }
        val cut = LinkedHashSet<String>(); var seen = 0
        try { for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            go("carousel", lang) { Libraries.all = libraries; play(running) }
            val starts = LinkedHashSet<Int>()
            for (p in all.filter { it.name.length > (if (slim) 0 else 12) }.sortedByDescending { it.name.length }.let { l -> if (few) l.take(10) + l.filter { it.name in listOf("Super Nintendo", "Nintendo Switch") } else l }.distinct()) {
                rule.runOnUiThread { while (Nav.back()) Unit; Nav.goNow(Route.System(p.id)); play(running) }
                settle(900)
                // Tandem looks for itself now and then, and finds none.
                if (running) for (i in 1..5) { rule.runOnUiThread { play(true) }; settle(200); if (RunningGames.list.isNotEmpty()) break }
                val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && it.boundsInRoot.top < 40 * 2 && it.boundsInRoot.center.x in main }
                val title = texts.firstOrNull { n -> "›" in n.config[SemanticsProperties.Text].joinToString("") && p.name in n.config[SemanticsProperties.Text].joinToString("") }
                if (title == null) { cut += "$lang ${p.name}: no title"; continue }
                if (running && RunningGames.list.isEmpty()) { cut += "$lang ${p.name}: no game running"; continue }
                seen++
                if (slim) {
                    // Where the name itself starts, not the arrow before it.
                    val laid = ArrayList<TextLayoutResult>().also { title.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.first()
                    val from = laid.layoutInput.text.text.indexOf(p.name)
                    val letters = (from until from + p.name.length).map(laid::getBoundingBox)
                    starts += (title.positionInRoot.x + if (lang == "ar") letters.maxOf { it.right } else letters.minOf { it.left }).toInt()
                    if (texts.any { it.config[SemanticsProperties.Text].joinToString("") == "Tandem" }) cut += "$lang ${p.name}: the word Tandem"
                }
                val l = ArrayList<TextLayoutResult>().also { title.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.first()
                // The nearest words after it are a button's, which stand 12 dp inside it, or 24 with the live dot.
                val mid = title.boundsInRoot.center.x
                val gap = texts.filter { it !== title && if (lang == "ar") it.boundsInRoot.center.x < mid else it.boundsInRoot.center.x > mid }.minOf { if (lang == "ar") title.boundsInRoot.left - it.boundsInRoot.right else it.boundsInRoot.left - title.boundsInRoot.right }
                val side = if (running) 24 else 12
                if (l.isLineEllipsized(0)) cut += "$lang ${p.name}: cut" else if (gap / 2 - side < 6) cut += "$lang ${p.name}: ${(gap / 2 - side).toInt()} dp from the button"
                if (p.name in listOf("Super Nintendo", "Game Boy Advance", "PlayStation Portable", "Nintendo Entertainment System")) shoot("$lang ${p.name}")
            }
            if (slim && starts.max() - starts.min() > 2) cut += "$lang: the names start at $starts"
        } } finally { rule.runOnUiThread { play(false) } }
        sheetOut("names-$name")
        File(File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen"), "names-$name.txt").writeText("$seen names\n" + cut.joinToString("\n"))
        assertTrue(cut.joinToString("\n"), cut.isEmpty())
    }

    /** What may be cut or small, and only on these pages: the page, the words, and why. */
    private class Let(val page: String, val words: Regex, val why: String)
    private val let = listOf<Let>(
        Let("home prism|settings|app settings|taken settings|settings search|app themes", Regex("SNES|Switch|GBA|PS2"), "written on the picture of a console"),
        Let("app themes", Regex("[LR]1|[AXY]|Recent|Récents|الأحدث|All games|Tous les jeux|كل الألعاب|.*Kite Works.*|Play|Jouer|العب|Back of the box|Dos de la boîte|ظهر العلبة|Options|خيارات|Handbook|Guide|الدليل|All apps|Applis|كل التطبيقات|\\d+:\\d\\d.*"), "the home itself, shown small over the choices"),
        Let("app themes", Regex("\\W*100\\W*"), "the battery in the small picture of the home"),
        Let("whats new", Regex("Discover|Découvrir|The lake after sunset|Le lac après le coucher du soleil"), "a drawing of the Studio"),
        Let("settings play/pass", Regex("WHAT OTHERS SEE|CE QUE LES AUTRES VOIENT|ما يراه الآخرون|Hi there!|Coucou !|أهلًا وسهلًا!|Friend|Ami·e|صديق|Has bumped into 0 Tandems|A croisé 0 Tandem|لم يصادف أي جهاز Tandem بعد"), "your card shown small; What others see has it large"),
        Let("plaza privacy", Regex("CE QUE LES AUTRES VOIENT"), "the card's own heading, which stands large beside it"),
        Let("settings library/sort", Regex("Comet Run|Island Days|Night Garden|Paper Kingdom|[CINP]"), "made-up games in the picture of a sorted list"),
        Let("settings controls/middle", Regex("Panneau de Tandem|لوحة Tandem"), "under the picture, and large at the top of the same panel"),
        Let("setup Folder|setup Home|setup Emulators|setup Panel", Regex("Start"), "still to do: the key's own word in a full row of buttons"),
        Let("home grid", Regex("Comet Courier"), "still to do: a game's name over the grid, in Arabic's large letters"),
        Let("archive pc long|archive own long|archive back long|archive back found long|archive back pc long", Regex("The Long Voyage of the Paper Lantern.*"), "a file's own name, longer than any row"),
        Let("ask player", Regex("io\\.github\\..*Activity"), "an app's own address"),
    )

    /** A handheld with performance modes has rows and values the others don't: "Default · Don't change" was cut on one. */
    private fun modes(on: Boolean?) = io.github.zahakj.tandem.Performance::class.java.getDeclaredField("ayn").run { isAccessible = true; set(io.github.zahakj.tandem.Performance, on) }
    @org.junit.After fun noModes() = modes(null)

    private fun look(lang: String, font: Float, name: String = "cut-$lang", all: () -> List<Triple<String, String, () -> Unit>> = { pages() + asks() }) {
        open()
        modes(true)
        size = nova.copy(font = font)
        val cut = LinkedHashSet<String>()
        for ((page, layout, open) in all()) {
            val failed = runCatching { go(layout, lang, open = open) }.exceptionOrNull()
            if (failed != null) { cut += "$page: doesn't open: $failed"; settle(2000); continue }
            if (page in setOf("search results", "update", "shop connected")) settle(900)
            shoot(page) { now ->
                for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                    if (!n.layoutInfo.isPlaced || !drawn(now, n.boundsInRoot)) continue
                    val said = n.config[SemanticsProperties.Text].joinToString(" ")
                    val lines = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }
                    val ends = lines.any { l -> (0 until l.lineCount).any(l::isLineEllipsized) }
                    val needs = lines.maxOfOrNull { if (it.lineCount == 1) it.multiParagraph.maxIntrinsicWidth - it.size.width else 0f } ?: 0f
                    // The letters' height as drawn, whatever scaled them, in dp.
                    val whole = n.layoutInfo.coordinates.run { (localToRoot(androidx.compose.ui.geometry.Offset(0f, size.height.toFloat())) - localToRoot(androidx.compose.ui.geometry.Offset.Zero)).getDistance() / size.height.coerceAtLeast(1) }
                    val high = lines.maxOfOrNull { it.layoutInput.style.fontSize.value * font * whole } ?: 99f
                    val tiny = high < 7.5f
                    val short = ends || needs > 1
                    if (said.isBlank() || !tiny && !short || let.any { (it.page == "*" || page in it.page.split('|')) && it.words.matches(said) }) continue
                    cut += "$page: \"$said\"" + (if (short) " is cut" else "") + if (tiny) " is ${"%.1f".format(java.util.Locale.ROOT, high)} dp" else ""
                }
            }
        }
        sheetOut(name)
        File(File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen"), "$name.txt").writeText(cut.joinToString("\n"))
        assertTrue(cut.joinToString("\n"), cut.isEmpty())
    }
}
