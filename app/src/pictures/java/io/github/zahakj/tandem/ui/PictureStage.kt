package io.github.zahakj.tandem.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.ui.platform.ComposeView
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Release
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Updates
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Handbook
import io.github.zahakj.tandem.data.HbLink
import io.github.zahakj.tandem.data.findRow
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemConfig
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcGames
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.concurrent.thread

/**
 * Tandem as the guide's pictures show it, in a build of its own (`-Ptandem.pictures`, "Tandem (Dev)" beside the real
 * one): a made-up library drawn here, in the app's own folder, and each page of `scripts/pictures.json` put on both
 * screens by name. That build never asks for All files access, so no game, picture or setting of the handheld's owner
 * can be in it. `scripts/pictures.mjs` asks for the pages and takes the pictures.
 */
internal object PictureStage {
    private class Made(val system: String, val title: String, val ending: String, val year: Int, val genre: String, val sky: Long, val glow: Long, val hours: Int = 0, val here: Boolean = true) {
        val file get() = "$title.$ending"
        val key get() = "$system/$file"
    }

    private val made = listOf(
        Made("switch", "Coral Quest", "xci", 2020, "Adventure", 0xFF0F4C75, 0xFF7FE7DC, 14),
        Made("switch", "Meadow Makers", "xci", 2019, "Simulation", 0xFF2C5B2E, 0xFFF6E27F, 32),
        Made("switch", "Thunder Pass", "xci", 2021, "Platform", 0xFF4A3A12, 0xFFFFD36E, 5),
        Made("switch", "Night Bloom", "xci", 2022, "Role-playing", 0xFF55203C, 0xFFFFA0C5),
        Made("snes", "Comet Courier", "sfc", 1994, "Platform", 0xFF3A1B55, 0xFFFFB86B, 7),
        Made("snes", "Lantern Bay", "sfc", 1995, "Role-playing", 0xFF0E2A44, 0xFF9BD8FF, 21),
        Made("snes", "Glass Garden", "sfc", 1997, "Simulation", 0xFF153A2A, 0xFF7BEFB5),
        Made("snes", "Star Kite Racing", "sfc", 1996, "Racing", 0xFF2A1B55, 0xFFEFC85B, 3),
        Made("snes", "Owl Lane", "sfc", 1992, "Action", 0xFF12304A, 0xFFB5A8FF),
        Made("gba", "Tiny Tactics", "gba", 2003, "Strategy", 0xFF103A30, 0xFF8FF0B0, 9),
        Made("gba", "Sky Relay", "gba", 2004, "Action", 0xFF22104A, 0xFFB79BFF),
        Made("gba", "Drift Island", "gba", 2002, "Adventure", 0xFF10224A, 0xFF7FD8FF, 4),
        Made("ps2", "Midnight Harbour", "iso", 2004, "Adventure", 0xFF0A0A2A, 0xFF8FA0FF, 11),
        Made("ps2", "Paper Lantern", "iso", 2006, "Puzzle", 0xFF3A200A, 0xFFFFC773),
        Made("ps2", "Echo Shrine", "iso", 2005, "Role-playing", 0xFF200A3A, 0xFFD9A0FF),
        // On the PC only: what the Shop offers.
        Made("snes", "Marble Garden", "sfc", 1992, "Puzzle", 0xFF1D5B4F, 0xFFF6E27F, here = false),
        Made("snes", "Signal Peak", "sfc", 1996, "Racing", 0xFF274B3A, 0xFFFF9E6D, here = false),
        Made("gba", "Paper Sky", "gba", 2002, "Role-playing", 0xFF7A3B69, 0xFFFFD1A9, here = false),
        Made("gba", "Velvet Run", "gba", 2005, "Racing", 0xFF55203C, 0xFFFFA0C5, here = false),
        Made("gb", "Tiny Tides", "gb", 1991, "Puzzle", 0xFF20504F, 0xFFCDEB8B, here = false),
        Made("gb", "Cloud Post", "gb", 1993, "Platform", 0xFF35507A, 0xFFF9C6D7, here = false),
        Made("nes", "Brick Harbor", "nes", 1988, "Action", 0xFF6B2D2D, 0xFFFFC773, here = false),
        Made("nes", "Moon Miner", "nes", 1989, "Action", 0xFF23284D, 0xFFE0E6FF, here = false),
    )

    /** Every title a picture may show. */
    val titles: Set<String> get() = made.mapTo(HashSet()) { it.title }

    private fun folder(ctx: Context) = File(ctx.filesDir, "games")

    /**
     * Tandem always looks in ROMs on internal storage too, whose folders any app can see by name: here that is a
     * folder of this app's own, so nothing of the handheld's comes into a picture. A test's folder ([dir]) is made up
     * already: a constant can be set anew on Android, never on a computer's Java.
     */
    fun ownFolder(ctx: Context, dir: File = File(ctx.filesDir, "ROMs")) {
        dir.mkdirs()
        // Asked of the field itself: a shrunk build reads a constant once and takes it for good.
        val field = io.github.zahakj.tandem.Library::class.java.getDeclaredField("romsDir").apply { isAccessible = true }
        if (field.get(null) != dir) field.set(null, dir)
        check(field.get(null) == dir) { "the ROMs folder is still the handheld's" }
        // Nor does it ask for root: the question would lie over the pictures.
        io.github.zahakj.tandem.monitor.RootShell.there = { false }
    }

    /**
     * Draws the games and writes the settings the pictures share, before Tandem is opened. Blocking. With [more], that
     * many further games with a box of their own each: a library of a real size, for measuring (`--ei more 1000`).
     */
    fun prepare(ctx: Context, more: Int = 0, roms: File = File(ctx.filesDir, "ROMs")) {
        ownFolder(ctx, roms)
        // One minute for every picture, from the first frame: the clocks look again only once a minute.
        val at = GregorianCalendar(2026, Calendar.DECEMBER, 20, 19, 41).timeInMillis
        WallClock.now = { at }
        // Just looked for a new version: no row about one, and no request.
        ctx.getSharedPreferences("updates", Context.MODE_PRIVATE).edit().putLong("checked_at", System.currentTimeMillis()).commit()
        Store.init(ctx); HomeStore.init(ctx); SystemPrefs.init(ctx)
        val art = File(ctx.filesDir, "pictures")
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val meta = made.withIndex().associate { (i, g) ->
            if (g.here) File(folder(ctx), "${g.system}/${g.file}").apply { parentFile!!.mkdirs() }.writeBytes(ByteArray(64 * 1024))
            val tint = ShotArt.Tint(g.sky.toInt(), g.glow.toInt())
            val slug = g.title.replace(' ', '-')
            val name = g.title.uppercase(java.util.Locale.ROOT)
            val box = ShotArt.draw(File(art, "$slug-box.png"), 600, 840, ShotArt.Kind.Box, tint, name, i + 3)
            val hero = ShotArt.draw(File(art, "$slug-key.png"), 1920, 1080, ShotArt.Kind.Key, tint, name, i + 3)
            val logo = ShotArt.draw(File(art, "$slug-logo.png"), 900, 260, ShotArt.Kind.Logo, tint, name, i + 3)
            g.key to { m: GameMeta ->
                m.copy(
                    box = box, hero = hero, logo = logo, year = g.year, genres = listOf(g.genre), developer = "Kite Works", players = "1",
                    description = "A small courier with a big map sets out across floating islands, delivering letters and mending bridges.",
                    playSeconds = g.hours * 3600L, playCount = g.hours, lastPlayed = if (g.hours > 0) now - (i + 1) * day / 2 else 0,
                )
            }
        }
        val here = made.filter { it.here }
        val further = (1..more).associate { n ->
            val like = here[n % here.size]
            val file = "${like.title} $n.${like.ending}"
            File(folder(ctx), "${like.system}/$file").writeBytes(ByteArray(1024))
            val box = File(art, "more-$n.png")
            File(art, "${like.title.replace(' ', '-')}-box.png").copyTo(box, overwrite = true)
            "${like.system}/$file" to { m: GameMeta -> m.copy(box = box.path, year = like.year, genres = listOf(like.genre), players = "1") }
        }
        Store.updateAll(meta + further)
        Store.updateSettings { Settings(autoImportDone = true, welcomeDone = true, whatsNew = false, cocoonSetupDone = true, look = look()) }
        HomeStore.updateSettings { it.copy(dock = listOf("tandem:files", "tandem:notes", "tandem:themes", "tandem:handbook"), privateMode = false) }
        SystemPrefs.update {
            it.copy(
                roots = listOf(folder(ctx).path), droidDeck = false, gameNative = false, keepRotationOff = false,
                // The handheld's own Android games are its owner's.
                systems = mapOf("android" to SystemConfig(enabled = false)),
            )
        }
        val played = made.filter { it.hours > 0 }
        for (d in 6 downTo 0) HomeStore.addSession(played[d % played.size].key, now - d * day - 3 * 3_600_000L, 1500L + 900L * ((d * 5) % 7))
    }

    private fun look(layout: String = "carousel") = Look(theme = "pastel-night", iconPack = ThemePacks.ICONS_DRAWN, homeLayout = layout)

    /** What is wrong for a picture right now, or null: anything but the made-up games, or a page still on its way. */
    fun wrong(): String? {
        if (MainActivity.live?.get() == null) return "Tandem is not open"
        if (!ScreenRoles.bottomShowing) return "the bottom screen is not showing"
        return wrongGames()
    }

    fun wrongGames(): String? {
        val libs = Libraries.all ?: return "the library is not read yet"
        val strangers = libs.flatMap { it.games }.map { it.title }.filter { it !in titles }
        if (strangers.isNotEmpty()) return "${strangers.size} games that are not made up"
        if (libs.sumOf { it.games.size } < made.count { it.here }) return "games are missing"
        Toasts.message?.let { return "a message is showing" }
        return null
    }

    private val main = Handler(Looper.getMainLooper())

    // The rows of Settings, as the pages have them: made by a view of no size, for the cards a row opens.
    private var rows: List<SettingsCategory> = emptyList()
    private var rowsFor: Any? = null
    private fun watchRows(a: ComponentActivity) {
        if (rowsFor === a) return
        rowsFor = a
        a.addContentView(ComposeView(a).apply { setContent { TandemTheme { rows = settingsCatalog() } } }, ViewGroup.LayoutParams(0, 0))
    }

    internal fun row(page: String, key: String): SettingRow? =
        rows.firstOrNull { it.id == page }?.sections?.firstNotNullOfOrNull { s -> s.rows.firstOrNull { rowKey(s.en, it.en) == key } }

    /** Back on the home with nothing open. */
    private fun clear(tag: String, layout: String) {
        Lang.choose(tag)
        ChoicePicker.close(); SettingsSearch.close(); StartMenu.close(); FolderPopup.close()
        ArtSetup.sheet = null; ArtSetup.wizard = false
        TextEntry.request = null
        Welcome.step = 0
        if (Studio.open) { Studio.close(); if (Studio.open) Studio.leaveWith(1) }
        GameEditor.close(); Nav.closeMenus(); SystemsReturn.open = null
        Nav.closeOverlays()
        SearchState.query = ""; SearchState.reset()
        while (Nav.back()) Unit
        if (Nav.route != Route.Home) Nav.replace(Route.Home)
        FocusMemory.forget(Route.Home.key); FocusMemory.forget(Route.Settings.key)
        setFound(null)
        if (PcGames.on) { PcGames.disconnect(); Libraries.all = here ?: Libraries.all }
        Toasts.message = null
        Store.updateSettings { it.copy(welcomeDone = true, look = look(layout)) }
    }

    private var here: List<PlatformLibrary>? = null

    @Suppress("UNCHECKED_CAST")
    private fun setFound(r: Release?) {
        (Updates::class.java.getDeclaredField("found\$delegate").apply { isAccessible = true }.get(Updates) as MutableState<Release?>).value = r
    }

    private fun page(id: String, row: String) {
        FocusMemory.remember(SettingsCategories.route(id).key, row)
        Nav.goNow(Route.Settings)
        Nav.goNow(SettingsCategories.route(id))
    }

    private fun cards(id: String, row: String) { page(id, row); main.postDelayed({ row(id, row)?.let(ChoicePicker::open) }, 1200) }

    /** The welcome's steps without anything of Cocoon's to offer, as on a new handheld: language, home, art. */
    private fun welcome(step: String) { Store.updateSettings { it.copy(welcomeDone = false) }; Welcome.step = if (step == "home") 1 else 2 }

    private fun handbook(ctx: Context, link: HbLink.Page) { Handbook.init(ctx); HandbookUi.open(link) }

    /** The pages there are, by the names scripts/pictures.json gives them. Main thread, on a home with nothing open. */
    private val pages: Map<String, (Context) -> Unit> = mapOf(
        "settings-home" to { _ -> FocusMemory.remember(Route.Settings.key, STUDIO_KEY); Nav.goNow(Route.Settings) },
        "settings-choices" to { _ -> page("controls", "Buttons/Button prompts") },
        "settings-cards" to { _ -> cards("sound", "Sounds/UI sounds") },
        "settings-calendar" to { _ -> cards("tandem", "Language/Calendar") },
        "settings-library" to { _ -> page("library", "Games & systems/PC games") },
        "settings-updates" to { _ -> page("play/updates", "Updates/Updates") },
        "monitor-button" to { _ -> cards("controls/middle", "Middle button & Monitor/Monitor panel") },
        "sources" to { _ -> page("library", "Artwork & accounts/Set up sources"); main.postDelayed({ ArtSetup.openWizard() }, 1200) },
        "emulators" to { _ -> EmulatorsUi.open() },
        "start" to { _ -> StartMenu.show() },
        "start-tools" to { _ -> StartMenu.show(); StartMenu.page = "tools" },
        "start-update" to { _ ->
            setFound(Release(version = Updates.current.split('.').map { it.toIntOrNull() ?: 0 }.let { v -> (v.dropLast(1) + (v.last() + 1)).joinToString(".") }, notes = "", apkName = "", apkUrl = "", sumsUrl = ""))
            StartMenu.show()
        },
        "search" to { _ -> Nav.search = true; SearchState.query = "la" },
        "stage-find" to { _ ->
            Libraries.all.orEmpty().firstOrNull { it.platform.id == "snes" }?.let { l -> SearchState.find(l.platform.name, l.games) {}; SearchState.query = "la" }
        },
        "system-bar" to { _ -> TopBarFocus.returnTo = "stats" },
        "handbook-row" to { ctx ->
            Handbook.init(ctx)
            val (b, r) = Handbook.page("settings", "en")!!.findRow("Swap A and B")!!
            handbook(ctx, HbLink.Page("settings", "row:$b:$r"))
        },
        "handbook-own" to { ctx -> handbook(ctx, HbLink.Page("handbook", "")) },
        "studio" to { _ -> Studio.show() },
        "studio-discover" to { _ -> Studio.show(tab = Studio.Tab.Discover, card = "theme:coral") },
        "studio-setups" to { _ -> Studio.show(tab = Studio.Tab.Setups) },
        "studio-tune" to { _ -> Studio.show(tab = Studio.Tab.Tune) },
        "studio-share" to { _ -> Studio.show(tab = Studio.Tab.Share) },
        "studio-part" to { _ -> Studio.show(spot = "tiles", knob = "Icon art") },
        "studio-number" to { _ -> Studio.show(spot = "tiles", knob = "Icon roundness"); main.postDelayed({ Studio.tapKnob("Icon roundness") }, 1500) },
        // The homes themselves, with the made-up library.
        "home-grid" to { _ -> onTile("s:snes") },
        "home-one-row" to { _ -> onTile("s:snes") },
        // Nothing chosen: the lake runs over both screens.
        "home-coral" to { _ -> main.postDelayed({ Selection.current = Selected.Home }, 1500) },
        "game-menu" to { _ -> game()?.let(Nav::openMenu) },
        "spotlight-menu" to { _ -> (Selection.current as? Selected.GameItem)?.let { Nav.openMenu(it.game) } },
        "game-edit" to { _ -> game()?.let { GameEditor.edit(it) } },
        "game-edit-screen" to { _ -> game()?.let { GameEditor.edit(it); ScreenArtUi.openScreen(it, io.github.zahakj.tandem.data.ArtScreen.Top) } },
        "game-archive" to { _ ->
            game()?.let { g ->
                GameEditor.edit(g); GameEditor.section = GameEditSection.Danger
                FocusMemory.remember(GameEditor.routeOf(g, GameEditSection.Danger) + ":section", "archive")
            }
        },
        // A system of no games yet has its page all the same: the Nintendo DS, with what plays it.
        "system-page" to { _ -> SystemsReturn.open = "nds"; Nav.goNow(Route.Systems) },
        "systems" to { _ -> Nav.goNow(Route.Systems) },
        "art-sets" to { _ -> Studio.show(knob = "Icon art"); main.postDelayed({ Studio.tapKnob("Icon art") }, 1500) },
        "art-set-system" to { _ ->
            Store.updateSettings { it.copy(look = look("grid").copy(artSet = io.github.zahakj.tandem.data.ArtSets.NEON)) }
            main.postDelayed({ onTile("s:snes") }, 600)
        },
        "shop" to { ctx -> shop(ctx) },
        "welcome-home" to { _ -> welcome("home") },
        "welcome-art" to { _ -> welcome("art") },
    )

    private val layouts = mapOf("system-bar" to "spotlight", "spotlight-menu" to "spotlight", "stage-find" to "stage", "home-grid" to "grid", "home-one-row" to "grid", "home-coral" to "grid", "studio-number" to "grid")

    /** The look a page has beside its layout. */
    private val looks: Map<String, (Look) -> Look> = mapOf(
        "home-one-row" to { it.copy(gridScroll = "horizontal", gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow()) },
        "home-coral" to { it.copy(theme = "coral") },
    )

    /** The highlight on the home's tile [key], as the D-pad would put it there: both screens follow. */
    private fun onTile(key: String) { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }

    private fun system(id: String) = Libraries.all.orEmpty().firstOrNull { it.platform.id == id }
    private fun game() = system("switch")?.games?.firstOrNull { it.title == "Coral Quest" }

    val names: Set<String> get() = pages.keys

    /** Puts [page] on the screens in the language [tag]. Main thread. */
    fun show(a: ComponentActivity, page: String, tag: String) {
        val go = pages[page] ?: error("no page called $page")
        if (here == null) here = Libraries.all
        clear(tag, layouts[page] ?: "carousel")
        looks[page]?.let { change -> Store.updateSettings { it.copy(look = change(it.look)) } }
        watchRows(a)
        main.postDelayed({ go(a.applicationContext) }, 900)
    }

    /**
     * The home in [layout] with every made-up game on it, for measuring: on the icon grid each game is a tile of its own,
     * scrolled as [scroll] says. Main thread.
     */
    fun wall(layout: String, scroll: String) {
        clear("en", layout)
        Store.updateSettings { it.copy(look = it.look.copy(gridScroll = scroll)) }
        val tiles = Libraries.all.orEmpty().flatMap { it.games }.map { "game:${it.key}" }
        io.github.zahakj.tandem.data.IconGridStore.update { it.copy(added = if (layout == "grid") tiles else emptyList()) }
    }

    /** [key] pressed, held for [times] repeats 50 ms apart, and let go. Main thread. */
    fun held(a: MainActivity, key: Int, times: Int) {
        val down = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, n: Int) = a.dispatchKeyEvent(android.view.KeyEvent(down, android.os.SystemClock.uptimeMillis(), action, key, n, 0, 0, 0, 0, android.view.InputDevice.SOURCE_GAMEPAD))
        send(android.view.KeyEvent.ACTION_DOWN, 0)
        for (i in 1..times) main.postDelayed({ send(android.view.KeyEvent.ACTION_DOWN, i) }, 400L + i * 50L)
        main.postDelayed({ send(android.view.KeyEvent.ACTION_UP, 0) }, if (times == 0) 40L else 400L + times * 50L + 40L)
    }

    /** B, but never on the home with nothing open: there it could bring whatever is behind Tandem to the front. Main thread. */
    fun back(a: MainActivity): Boolean {
        val open = Nav.route != Route.Home || Nav.overlayOpen || Layers.top != null || StartMenu.open || Studio.open || FolderPopup.route != null || IconGrid.openFolder != null
        if (open) held(a, android.view.KeyEvent.KEYCODE_BACK, 0)
        return open
    }

    private var pc: MadeUpPc? = null

    private fun shop(ctx: Context) {
        val server = pc ?: MadeUpPc(made.associate { "${it.system}/${it.file}" to 1024L * 1024 * (2 + it.title.length % 7) }, made.filter { !it.here }.mapTo(HashSet()) { "${it.system}/${it.file}" }).also { pc = it }
        PcGames.init(ctx)
        PcGames.connect(PcConfig(PcConfig.FOLDER, "127.0.0.1:${server.port}", "tandem", "made-up"))
        ShopUi.fresh()
        Nav.goNow(ShopUi.route)
    }
}

/** The folder of a made-up PC, on this device alone: it lists its games and gives none. */
private class MadeUpPc(private val files: Map<String, Long>, private val newer: Set<String>) {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = server.localPort

    init { thread(isDaemon = true) { while (true) { val s = runCatching { server.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { s.use(::serve) } } } } }

    private fun line(i: InputStream): String? {
        val b = StringBuilder()
        while (true) { val c = i.read(); if (c < 0) return null; if (c == '\n'.code) return b.toString().trimEnd('\r'); b.append(c.toChar()) }
    }

    private fun serve(s: Socket) {
        val i = s.getInputStream().buffered()
        while (true) {
            val first = line(i)?.split(' ') ?: return
            var length = 0L
            while (true) { val l = line(i) ?: return; if (l.isEmpty()) break; if (l.startsWith("content-length:", true)) length = l.substringAfter(':').trim().toLong() }
            repeat(length.toInt()) { i.read() }
            val path = java.net.URLDecoder.decode(first[1].replace("+", "%2B"), "UTF-8").trim('/')
            val within = if (path.isEmpty()) "" else "$path/"
            val names = files.keys.filter { it.startsWith(within) }
            val body = if (first[0] == "PROPFIND" && names.isNotEmpty()) list(path, within, names).toByteArray() else ByteArray(0)
            val status = if (body.isNotEmpty()) "207 Multi-Status" else "404 Not Found"
            s.getOutputStream().apply { write("HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray()); write(body); flush() }
        }
    }

    private fun list(path: String, within: String, names: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><D:multistatus xmlns:D="DAV:">""")
        fun entry(p: String, size: Long?) {
            val href = p.split('/').joinToString("/") { android.net.Uri.encode(it) }
            append("<D:response><D:href>/$href${if (size == null && p.isNotEmpty()) "/" else ""}</D:href><D:propstat><D:prop><D:resourcetype>${if (size == null) "<D:collection/>" else ""}</D:resourcetype>")
            if (size != null) append("<D:getcontentlength>$size</D:getcontentlength>")
            append("<D:getlastmodified>${if (p in newer) "Thu, 10" else "Tue, 01"} Dec 2026 10:00:00 GMT</D:getlastmodified></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>")
        }
        entry(path, null)
        val rest = names.map { it.removePrefix(within) }
        rest.filter { '/' in it }.map { it.substringBefore('/') }.distinct().forEach { entry(within + it, null) }
        rest.filter { '/' !in it }.forEach { entry(within + it, files.getValue(within + it)) }
        append("</D:multistatus>")
    }
}

/** Tandem started again by itself or by adb still has the made-up games only ([PictureStage.ownFolder]). */
class StageFolder : android.content.ContentProvider() {
    override fun onCreate(): Boolean { PictureStage.ownFolder(context!!); return true }
    override fun query(u: android.net.Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): android.database.Cursor? = null
    override fun getType(u: android.net.Uri): String? = null
    override fun insert(u: android.net.Uri, v: android.content.ContentValues?): android.net.Uri? = null
    override fun delete(u: android.net.Uri, s: String?, a: Array<String>?): Int = 0
    override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<String>?): Int = 0
}

/** `adb shell am broadcast` with `do`: "prepare", "show" (`page`, `lang`), "wear" (`set`) or "check"; the answer is the broadcast's data. */
@OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
private object ComposeNames : androidx.compose.runtime.CompositionTracer {
    fun on() = androidx.compose.runtime.Composer.setTracer(this)
    override fun isTraceInProgress() = android.os.Trace.isEnabled()
    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) = android.os.Trace.beginSection(info.substringBefore(" (").takeLast(120))
    override fun traceEventEnd() = android.os.Trace.endSection()
}

class StageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val out = goAsync()
        fun answer(what: () -> String) {
            out.resultData = runCatching(what).getOrElse { "failed: ${it.javaClass.simpleName} ${it.message}" }
            out.finish()
        }
        when (intent.getStringExtra("do")) {
            "prepare" -> thread { answer { PictureStage.prepare(ctx, intent.getIntExtra("more", 0)); "ok" } }
            "show" -> answer { PictureStage.show(MainActivity.live?.get() ?: error("Tandem is not open"), intent.getStringExtra("page").orEmpty(), intent.getStringExtra("lang") ?: "en"); "ok" }
            // A library of a real size on one home, for measuring (`layout`, `scroll`).
            "wall" -> answer { PictureStage.wall(intent.getStringExtra("layout") ?: "grid", intent.getStringExtra("scroll") ?: "horizontal"); "ok ${Libraries.games.size}" }
            // The D-pad held down as Android repeats it: `key`, `times`.
            "held" -> answer { PictureStage.held(MainActivity.live?.get() ?: error("Tandem is not open"), intent.getIntExtra("key", android.view.KeyEvent.KEYCODE_DPAD_RIGHT), intent.getIntExtra("times", 60)); "ok" }
            "back" -> answer { if (PictureStage.back(MainActivity.live?.get() ?: error("Tandem is not open"))) "ok" else "home: not sent" }
            // Every composable by name in a system trace, for finding what a slow frame composes.
            "names" -> answer { ComposeNames.on(); "ok" }
            "check" -> answer { PictureStage.wrong() ?: "ok" }
            // Another art set on the page that shows, as someone browsing the sets puts one on after another.
            "wear" -> answer { val set = intent.getStringExtra("set").orEmpty(); Store.updateSettings { it.copy(look = it.look.copy(artSet = set)) }; "ok" }
            else -> answer { "failed: do what?" }
        }
    }
}
