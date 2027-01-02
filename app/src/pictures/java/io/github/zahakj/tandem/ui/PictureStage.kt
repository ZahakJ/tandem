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
import io.github.zahakj.tandem.ui.setup.Setup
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
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlaySession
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
import java.time.LocalDate
import java.time.ZoneId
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
    /** What [timed] wrote down, for a handheld whose log keeps nothing. */
    val presses = java.util.concurrent.ConcurrentLinkedQueue<String>()

    /** Presses [key] and writes down when it was pressed, when Tandem came to it and when it was done with it (logcat, TandemPress). */
    fun timed(a: MainActivity, key: Int) {
        val main = Handler(Looper.getMainLooper())
        val t = android.os.SystemClock.uptimeMillis()
        for (up in 0..1) main.postAtTime({
            val got = android.os.SystemClock.uptimeMillis()
            a.dispatchKeyEvent(android.view.KeyEvent(t + up * 50, t + up * 50, up, key, 0))
            "$key ${if (up == 0) "down" else "up"} ${t + up * 50} $got ${android.os.SystemClock.uptimeMillis()}".let { presses += it; android.util.Log.i("TandemPress", it) }
        }, t + up * 50)
    }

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

    /** Writes what 0.17 kept, in its own words, as text: nothing of today's code has a say in it. */
    fun old(ctx: Context) {
        fun file(name: String) = File(ctx.filesDir, name)
        fun read(name: String) = file(name).takeIf { it.isFile }?.let { org.json.JSONObject(it.readText()) } ?: org.json.JSONObject()
        Store.flush(); HomeStore.flush(); io.github.zahakj.tandem.data.IconGridStore.flush()
        val settings = read("settings.json")
        val look = settings.optJSONObject("look") ?: org.json.JSONObject()
        look.remove("barIcons")
        settings.put("look", look.put("homeLayout", "grid").put("barHidden", org.json.JSONArray(listOf("journal", "gallery"))))
        val grid = read("icon-grid.json")
        val order = grid.optJSONArray("order")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty().filter { "tandem:" !in it }
        grid.put("own", 1).put("version", grid.optInt("version", 1)).put("added", org.json.JSONArray(listOf("tandem:stats"))).put("order", org.json.JSONArray(listOf("tandem:stats") + order))
        file("settings.json").writeText(settings.toString())
        file("icon-grid.json").writeText(grid.toString())
        file("tools.json").writeText("""{"format":"tandem-tools","version":1,"trophies":{"layout":"tandem/latest","shelvesBy":"earned","secrets":true},"stats":{"layout":"tandem/hills","opensOn":"year","before":false},"journal":{"layout":"tandem/played","dayShows":"all"}}""")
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
        // No apps of the device in the companion's row: a picture shows only what is made up.
        HomeStore.updateSettings { it.copy(dock = listOf("tandem:files", "tandem:notes", "tandem:themes", "tandem:handbook"), privateMode = false, companionApps = emptyList()) }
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

    /**
     * [prepare] with a library as large as the largest beside it: [games] in 62 systems, each with five pictures and a clip's
     * name in the art folders and all a scrape brings in its details. For measuring memory; Tandem is started anew after it.
     */
    fun large(ctx: Context, games: Int) {
        prepare(ctx)
        val art = File(ctx.filesDir, "pictures")
        val words = listOf("Moon", "Harbour", "Lantern", "Kite", "Glass", "Echo", "Paper", "Signal", "Velvet", "Marble", "Drift", "Orchard", "Comet", "Willow")
        val kinds = listOf("covers" to "box.png", "fanart" to "key.png", "marquees" to "logo.png", "screenshots" to "key.png", "titlescreens" to "key.png", "videos" to null)
        val some = io.github.zahakj.tandem.Platforms.all(ctx).filter { it.source == null && it.extensions.isNotEmpty() && it.folders.any { f -> !f.startsWith("/") } }.take(62)
        val sum = some.indices.sumOf { 1.0 / (it + 2) }
        val meta = HashMap<String, (GameMeta) -> GameMeta>()
        some.forEachIndexed { i, p ->
            val dir = File(folder(ctx), p.folders.first { !it.startsWith("/") }).apply { mkdirs() }
            val media = kinds.map { (k, _) -> File(io.github.zahakj.tandem.Library.romsDir, "downloaded_media/${p.artIds.first()}/$k").apply { mkdirs() } }
            repeat(maxOf(5, (games / (i + 2) / sum).toInt())) { n ->
                val name = "${words[n % 14]} ${words[n / 14 % 14]} $n - The ${words[n * 5 % 14]} of ${words[n * 3 % 14]} (USA)"
                val slug = made[n % made.size].title.replace(' ', '-')
                val file = "$name.${p.extensions.first()}"
                File(dir, file).createNewFile()
                val at = kinds.mapIndexed { j, (_, like) ->
                    File(media[j], name + if (like == null) ".mp4" else ".png").also { f -> if (!f.exists()) { if (like == null) f.createNewFile() else android.system.Os.link(File(art, "$slug-$like").path, f.path) } }.path
                }
                meta["${p.id}/$file"] = { m: GameMeta ->
                    m.copy(
                        title = "$name ", description = ("The harbour has been dark since the lantern went out, and only the kite maker's youngest remembers the way. ".repeat(6) + n).takeLast(600),
                        genres = listOf("Action ${n % 9}"), developer = "Maker ${n % 400}", publisher = "House ${n % 200}", year = 1980 + n % 40, players = "1-${n % 4}", rating = n % 10 / 10f,
                        box = at[0], hero = at[1], logo = at[2], screenshot = at[3], titleScreen = at[4], video = at[5], firstSeen = 1_700_000_000_000 + n,
                    )
                }
            }
        }
        Store.updateAll(meta)
    }

    /**
     * From now on ES-DE is looked for under [top] alone. Every reading of the systems names the handheld's storages anew
     * and then goes through Tandem's own list of systems, always before the library is scanned: that list is given one
     * that puts the made-up place back whenever it is read. False when it doesn't hold.
     */
    private fun ownEsDe(ctx: Context, top: File): Boolean {
        val all = io.github.zahakj.tandem.Platforms
        val esDe = io.github.zahakj.tandem.data.EsDe
        val storages = { listOf(top) }
        all.all(ctx)
        val field = all::class.java.getDeclaredField("builtIn").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val (stamp, list) = field.get(all) as Pair<Long, List<io.github.zahakj.tandem.Platform>>
        field.set(all, stamp to object : AbstractList<io.github.zahakj.tandem.Platform>() {
            override val size: Int get() = list.size
            override fun get(index: Int): io.github.zahakj.tandem.Platform { esDe.storages = storages; return list[index] }
        })
        all.all(ctx)
        return esDe.homes() == listOf(File(top, "ES-DE"))
    }

    /**
     * An ES-DE folder of this app's own, with the made-up games' pictures, a clip ([clip], a file this app can read) and
     * their details, which Tandem then has from nowhere else. After every start again: the place is only told, not kept.
     */
    fun esde(ctx: Context, clip: String?): String {
        val top = File(ctx.filesDir, "taken").apply { mkdirs() }
        if (!ownEsDe(ctx, top)) return "the made-up folder does not hold"
        val home = File(top, "ES-DE")
        if (!home.isDirectory) {
            fun xml(t: String) = t.replace("&", "&amp;").replace("<", "&lt;")
            val meta = HashMap<String, (GameMeta) -> GameMeta>()
            for ((p, games) in Libraries.games.filter { it.remote == null && it.meta.box?.startsWith(ctx.filesDir.path) == true }.groupBy { it.platform }) {
                val id = p.artIds.first()
                val list = StringBuilder("<gameList>")
                for (g in games) {
                    val m = g.meta
                    fun give(kind: String, from: String?, type: String) {
                        val file = from?.let(::File)?.takeIf { it.isFile } ?: return
                        file.copyTo(File(home, "downloaded_media/$id/$kind/${g.stem}.$type").apply { parentFile!!.mkdirs() }, overwrite = true)
                    }
                    give("covers", m.box, "png"); give("fanart", m.hero, "png"); give("marquees", m.logo, "png"); give("videos", clip, "mp4")
                    list.append("<game><path>./${xml(g.file.name)}</path><name>${xml(g.title)} (ES-DE)</name><desc>This came from ES-DE.</desc><developer>ES-DE</developer></game>")
                    meta[g.key] = { GameMeta(firstSeen = it.firstSeen) }
                }
                File(home, "gamelists/$id/gamelist.xml").apply { parentFile!!.mkdirs() }.writeText(list.append("</gameList>").toString())
            }
            if (meta.isEmpty()) { top.deleteRecursively(); return "no made-up games" }
            Store.updateAll(meta)
            io.github.zahakj.tandem.data.Importer.importAll(Libraries.all.orEmpty(), firstTime = true)
            Store.flush()
        }
        io.github.zahakj.tandem.data.ScanCache.bump()
        main.post { LibraryScan.request(ctx, announce = false, onlyIfChanged = false) }
        return "ok"
    }

    /** A box picture ([like], by its number) chosen for the [n]th game of [system], or for the one the screens show ("shown"), as its art page does it. */
    suspend fun choose(system: String, n: Int, like: Int = n) {
        val g = if (system == "shown") (Selection.current as Selected.GameItem).game else Libraries.byId(system)!!.games[n]
        val from = File(MainActivity.live!!.get()!!.filesDir, "pictures/${made[(like + 1) % made.size].title.replace(' ', '-')}-box.png")
        io.github.zahakj.tandem.data.Scraper.useLocal(g, io.github.zahakj.tandem.data.MediaKind.Box, from.readBytes())
    }

    /** What the app's memory holds, in MB, once what is let go of is gone. */
    fun heap(): String { repeat(3) { System.gc(); System.runFinalization(); Thread.sleep(150) }; return Runtime.getRuntime().let { "%.1f of %d MB".format(java.util.Locale.ROOT, (it.totalMemory() - it.freeMemory()) / 1048576f, it.maxMemory() shr 20) } }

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
        Places.closeAll()
        TextEntry.request = null
        Setup.like = null; if (Setup.open) Setup.later()
        if (Studio.open) { Studio.close(); if (Studio.open) Studio.leaveWith(1) }
        GameEditor.close(); Nav.closeMenus(); SystemsReturn.open = null
        Nav.closeOverlays()
        SearchState.query = ""; SearchState.reset()
        while (Nav.back()) Unit
        if (Nav.route != Route.Home) Nav.replace(Route.Home)
        FocusMemory.forget(Route.Home.key); FocusMemory.forget(Route.Settings.key)
        io.github.zahakj.tandem.data.IconGridStore.systemFolder("snes")?.let { f -> io.github.zahakj.tandem.data.IconGridStore.update { c -> c.copy(folders = c.folders.filter { it.id != f.id && it.id !in f.items.map { k -> k.substringAfter(':') } }) } }
        setFound(null); held(io.github.zahakj.tandem.data.Scraper, "run", null)
        if (PcGames.on) { PcGames.disconnect(); Libraries.all = here ?: Libraries.all }
        Toasts.message = null
        Store.updateSettings { it.copy(welcomeDone = true, look = look(layout)) }
    }

    private var here: List<PlatformLibrary>? = null

    /**
     * Tandem on the one screen of another handheld, in the middle of this one: "16x9", "4x3" (640 x 480 dp) or "640"
     * (569 x 427 dp), drawn as large as this screen allows; anything else puts both screens back.
     */
    @Suppress("DEPRECATION")
    internal fun screen(a: ComponentActivity, size: String, text: Float = 0f) {
        val real = android.content.res.Resources.getSystem().displayMetrics
        val full = a.window.decorView
        val (w, h, dp) = when (size) {
            "4x3" -> Triple(full.height * 4 / 3, full.height, 480)
            "640" -> Triple(full.height * 4 / 3, full.height, 427)
            else -> Triple(full.width, full.height, 0)
        }
        val c = android.content.res.Configuration(a.resources.configuration)
        c.densityDpi = if (dp == 0) real.densityDpi else h * 160 / dp
        c.screenWidthDp = w * 160 / c.densityDpi; c.screenHeightDp = h * 160 / c.densityDpi
        // Large text, for this app alone; 0 is the handheld's own.
        c.fontScale = if (text > 0f) text else android.content.res.Resources.getSystem().configuration.fontScale
        a.resources.updateConfiguration(c, a.resources.displayMetrics)
        val content = a.findViewById<android.view.View>(android.R.id.content)
        content.layoutParams = (content.layoutParams as android.view.ViewGroup.MarginLayoutParams).apply {
            width = if (dp == 0) ViewGroup.LayoutParams.MATCH_PARENT else w
            leftMargin = (full.width - w) / 2
        }
        full.dispatchConfigurationChanged(c)
        io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = size != "two") }
    }

    private fun nextVersion() = Updates.current.split('.').map { it.toIntOrNull() ?: 0 }.let { v -> (v.dropLast(1) + (v.last() + 1)).joinToString(".") }

    @Suppress("UNCHECKED_CAST")
    private fun setFound(r: Release?) {
        (Updates::class.java.getDeclaredField("found\$delegate").apply { isAccessible = true }.get(Updates) as MutableState<Release?>).value = r
    }

    /** System [id] with a folder for each kind of game. */
    private fun folders(id: String) {
        val games = system(id)?.games.orEmpty()
        SystemFolders.open(id)
        io.github.zahakj.tandem.data.IconGridStore.groupSystem(id, made.filter { it.system == id && it.here }.groupBy { it.genre }.map { (kind, l) -> kind to games.filter { g -> l.any { it.title == g.title } }.map { "game:${it.key}" } }, SystemFolders::genreLook)
    }

    /** The scrape page with a scrape of the whole library half way, or done: nothing is asked of anybody. */
    private fun scraping(done: Boolean) {
        ScrapeUi.open()
        val s = io.github.zahakj.tandem.data.Scraper
        val n = Libraries.games.size
        held(s, "run", io.github.zahakj.tandem.data.ScrapeRun(io.github.zahakj.tandem.data.ScrapeScope.All, s.options(io.github.zahakj.tandem.data.ScrapeMode.Missing), n).also {
            it.asked = listOf("LaunchBox", "libretro")
            it.done = if (done) n else 9; it.withArt = if (done) 12 else 7; it.withDetails = if (done) n else 8; it.bytes = 21_000_000L
            if (done) it.state = io.github.zahakj.tandem.data.RunState.Done else { it.current = "Lantern Bay"; it.source = "LaunchBox"; it.eta = 20 }
        })
    }

    private fun held(owner: Any, field: String, value: Any?) {
        @Suppress("UNCHECKED_CAST")
        (owner.javaClass.getDeclaredField("$field\$delegate").apply { isAccessible = true }.get(owner) as MutableState<Any?>).value = value
    }

    private fun page(id: String, row: String) {
        FocusMemory.remember(SettingsCategories.route(id).key, row)
        Nav.goNow(Route.Settings)
        Nav.goNow(SettingsCategories.route(id))
    }

    private fun cards(id: String, row: String) { page(id, row); main.postDelayed({ row(id, row)?.let(ChoicePicker::open) }, 1200) }

    /** The welcome's steps without anything of Cocoon's to offer, as on a new handheld: language, home, art. */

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
        "home-carousel" to { _ -> },
        "home-spotlight" to { _ -> },
        "folders" to { _ -> folders("snes") },
        "scrape" to { _ -> ScrapeUi.open() },
        "scrape-running" to { _ -> scraping(done = false) },
        "scrape-done" to { _ -> scraping(done = true) },
        "launchbox" to { _ -> page("library", "Artwork & accounts/Set up sources"); main.postDelayed({ ArtSetup.open(io.github.zahakj.tandem.data.ScrapeSource.LaunchBox) }, 1200) },
        "handbook-home" to { ctx -> Handbook.init(ctx); held(HandbookUi, "slug", null); Nav.goNow(Route.Tool(HandbookUi.ID)) },
        // Their figures are put there by the picture test: a handheld has its own.
        "system-memory" to { _ -> SystemUi.tab = SystemUi.MEMORY; Nav.goNow(Route.Tool(SystemUi.ID)) },
        "system-storage" to { _ -> SystemUi.tab = SystemUi.STORAGE; Nav.goNow(Route.Tool(SystemUi.ID)) },
        "start" to { _ -> StartMenu.show() },
        "start-tools" to { _ -> StartMenu.show(); StartMenu.page = "tools" },
        "start-update" to { _ ->
            setFound(Release(version = nextVersion(), notes = "", apkName = "", apkUrl = "", sumsUrl = ""))
            StartMenu.show()
        },
        "search" to { _ -> Nav.search = true; SearchState.query = "la" },
        "stage-find" to { _ ->
            Libraries.all.orEmpty().firstOrNull { it.platform.id == "snes" }?.let { l -> SearchState.find(l.platform.name, l.games) {}; SearchState.query = "la" }
        },
        "system-bar" to { _ -> onAFriday(); TopBarFocus.returnTo = "journal" },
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
        "studio-bar-colors" to { _ -> Studio.show(spot = "topbar", knob = BarPicker.ROW); main.postDelayed({ Studio.tapKnob(BarPicker.ROW); Studio.paintBarIcon(); BarPicker.shade(10) }, 1500) },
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
    )

    /** Pages for trying out on a handheld, which no picture of the guide shows. */
    private val trials: Map<String, (Context) -> Unit> = mapOf(
        "emulators" to { _ -> EmulatorsUi.open() },
        "home-marquee" to { _ -> onTile("s:snes") },
        "home-panorama" to { _ -> onTile("s:snes") },
        "home-one-row-full" to { _ -> onTile("s:snes") },
        "gallery" to { _ -> Nav.go(Route.Tool(GalleryUi.ID)) },
        "achievements" to { ctx -> achievements(ctx) },
        "achievements-long" to { ctx -> achievements(ctx, long = true) },
    )

    /** Pages for a film on a handheld, not for the guide's list. */
    private val films: Map<String, (Context) -> Unit> = mapOf("play-next" to { _ ->
            val list = made.filter { it.here && it.hours <= 0 }.take(3)
            io.github.zahakj.tandem.data.PlayNextStore.updateList { list.mapIndexed { i, g -> io.github.zahakj.tandem.data.UpNextEntry(g.key, null, System.currentTimeMillis() + i) } }
            PlayNextUi.show()
        }, "studio-tools" to { _ -> Studio.show(tab = Studio.Tab.Tools) },
        // The screensaver's page as it comes; its cards by day, by night and as on a device with one screen.
        "saver-page" to { _ -> page("play/saver", "Screensaver/Screensaver") },
        "saver-cards" to { _ -> saver(22, one = false) },
        "saver-day" to { _ -> saver(13, one = false) },
        "saver-one" to { _ -> saver(18, one = true) },
        "journal" to { _ -> journal(io.github.zahakj.tandem.data.StatSpan.Week) }, "journal-month" to { _ -> journal(io.github.zahakj.tandem.data.StatSpan.Month) }, "journal-year" to { _ -> journal(io.github.zahakj.tandem.data.StatSpan.Year) })

    private fun saver(hour: Int, one: Boolean) {
        val at = GregorianCalendar(2026, Calendar.DECEMBER, 20, hour, 41).timeInMillis
        WallClock.now = { at }
        SystemPrefs.update { it.copy(singleScreen = one) }
        HomeStore.updateSettings { it.copy(screensaverMinutes = 2) }
        cards("play/saver", "Screensaver/Screensaver style")
    }


    /** The Journal's week on a Friday, whatever day the picture is taken on: on the week's first day there is little to see. */
    private fun onAFriday() {
        val now = LocalDate.now()
        val friday = generateSequence(now) { it.minusDays(1) }.first { it.dayOfWeek == java.time.DayOfWeek.FRIDAY }
        val back = (now.toEpochDay() - friday.toEpochDay()) * 86_400_000L
        if (back > 0 && JournalData.clock == null) HomeStore.editSessions { l -> l.map { it.copy(s = it.s - back) } }
        JournalData.clock = { friday }
    }

    /** Three months of evenings, so every span of the Journal has something in it. */
    private fun months() {
        if (HomeStore.sessions.size > 60) return
        val played = made.filter { it.here && it.hours > 0 }
        val now = System.currentTimeMillis()
        for (d in 95 downTo 1) if (d % 6 != 2) for (n in 0..d % 2) HomeStore.addSession(played[(d / 9 + n * 3 + d % 2) % played.size].key, now - d * 86_400_000L - n * 5_400_000L, 900L + 700L * ((d * 5 + n * 3) % 9))
    }

    private val layouts = mapOf("home-spotlight" to "spotlight", "folders" to "grid", "system-bar" to "spotlight", "spotlight-menu" to "spotlight", "stage-find" to "stage", "home-grid" to "grid", "home-one-row" to "grid", "home-marquee" to "grid", "home-panorama" to "grid", "home-one-row-full" to "grid", "home-coral" to "grid", "studio-number" to "grid", "studio-bar-colors" to "grid")

    /** The look a page has beside its layout. */
    private val looks: Map<String, (Look) -> Look> = mapOf(
        "home-one-row" to { it.copy(gridScroll = "horizontal", gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow()) },
        "home-marquee" to { it.copy(gridScroll = "horizontal", gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow.MARQUEE) },
        "home-panorama" to { it.copy(gridScroll = "horizontal", gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow.PANORAMA) },
        "home-one-row-full" to { it.copy(gridScroll = "horizontal", gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow(above = "banner", under = "inside")) },
        "home-coral" to { it.copy(theme = "coral") },
    )

    /** The highlight on the home's tile [key], as the D-pad would put it there: both screens follow. */
    private fun onTile(key: String) { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }

    private fun system(id: String) = Libraries.all.orEmpty().firstOrNull { it.platform.id == id }
    private fun game() = system("switch")?.games?.firstOrNull { it.title == "Coral Quest" }

    val names: Set<String> get() = pages.keys

    /** Puts [page] on the screens in the language [tag]. Main thread. */
    fun show(a: ComponentActivity, page: String, tag: String) {
        // In game (the bottom screen's setups) and What's new are no pages of the guide: put up for looking at only.
        val go = pages[page] ?: plays[page]?.let { how -> { ctx: Context -> playPage(ctx, how) } } ?: trials[page] ?: films[page] ?: measured[page]?.let { monitor -> { ctx: Context -> play(ctx, monitor, bare = page == "play-bare") } }
            ?: (if (page == "ingame") { _: Context -> Nav.go(Route.InGame) } else if (page == "whatsnew") { _: Context -> io.github.zahakj.tandem.ui.whatsnew.WhatsNew.show(io.github.zahakj.tandem.ui.whatsnew.Decks.all.last()) } else null) ?: error("no page called $page")
        if (here == null) here = Libraries.all
        clear(tag, layouts[page] ?: "carousel")
        looks[page]?.let { change -> Store.updateSettings { it.copy(look = change(it.look)) } }
        watchRows(a)
        main.postDelayed({ go(a.applicationContext) }, 900)
    }

    /** The home in [tag]'s language with nothing open, at once. */
    fun home(a: ComponentActivity, tag: String) {
        if (here == null) here = Libraries.all
        clear(tag, "carousel")
        watchRows(a)
    }

    /** The Journal over a made-up autumn: about two days in three played, some by two or three games, a few with a note. */
    private fun journal(span: io.github.zahakj.tandem.data.StatSpan) {
        val today = LocalDate.of(2026, 12, 20)
        val zone = ZoneId.systemDefault()
        val games = made.filter { it.here }
        val sessions = (0L..110L).flatMap { back ->
            val d = today.minusDays(back)
            val n = (back * 7 + back / 5).toInt()
            if (n % 3 == 1) emptyList() else (0..(if (n % 5 == 0) 2 else if (n % 4 == 0) 1 else 0)).map { i ->
                // The same game some days in a row, as people play.
                val g = games[((back / 3 + i * 5) % games.size).toInt()]
                PlaySession(g.key, d.atTime(17 + i, 10 * (n % 6)).atZone(zone).toInstant().toEpochMilli(), 60L * (25 + (n * 13 + i * 17) % 65))
            }
        }.sortedBy { it.s }
        HomeStore.editSessions { sessions }
        ExtrasStore.updateNotes { it.copy(sessions = sessions.filterIndexed { i, _ -> i % 9 == 4 }.associate { s -> "${s.k}@${s.s}" to "Found the lighthouse at last." }) }
        JournalData.clock = { today }
        JournalUi.close()
        JournalUi.show(span)
    }

    /** One game's own page, over made-up play: by the usual time, by the steps of its story, with a mark, finished, or played once. */
    private val plays = listOf("time", "story", "mark", "done", "once").associateBy { "playpage-$it" }
    private fun playPage(ctx: Context, how: String) {
        val today = LocalDate.of(2026, 12, 27)
        val zone = ZoneId.systemDefault()
        val g = game() ?: return
        fun at(back: Long, hour: Int = 20) = today.minusDays(back).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val days = if (how == "once") listOf(24L) else (0L..84L).filter { (it * 7 + it / 9) % 5 < 2 && it / 12 % 3 != 1L } + 85L
        HomeStore.editSessions { days.map { PlaySession(g.key, at(it), 60L * (35 + it * 17 % 95)) }.sortedBy { it.s } }
        val seconds = HomeStore.sessions.filter { it.k == g.key }.sumOf { it.d }
        val usual = (seconds * 1.45).toInt() / 3600 * 3600
        Store.update(g.key) { it.copy(playSeconds = seconds, playCount = days.size, lastPlayed = at(days.min()), finishedAt = if (how == "done") at(0) else 0, status = null,
            timeToBeat = io.github.zahakj.tandem.data.TimeToBeat(usual, usual * 5 / 4, usual * 2)) }
        ExtrasStore.updateNotes { it.copy(sessions = mapOf("${g.key}@${at(days[days.size / 2])}" to "The key is under the third boat."), games = emptyMap()) }
        io.github.zahakj.tandem.data.OwnStore.mark(g.key, if (how == "mark") io.github.zahakj.tandem.data.OwnMark("Chapter 5", at = at(1)) else null)
        GameFeats.extraStories = if (how != "story") emptyMap() else mapOf(g.key to GameFeats.Story(io.github.zahakj.tandem.data.HowFar.Steps(9, 14), listOf(80L, 71, 60, 47, 40, 28, 14, 7, 2).map { at(it) }))
        JournalData.clock = { today }
        thread {
            val set = MadeFeats.set(ctx, g, if (how == "once") 0 else 12, 30, io.github.zahakj.tandem.data.FeatFrom.Retro)
            GameFeats.extra = set
            kotlinx.coroutines.runBlocking { GameFeats.load() }
            main.postDelayed({ PlayPageUi.show(g) }, 1500)
        }
    }

    /** Achievements over every made-up game, up to sixty of them; [long]: two hundred in the first. */
    private fun achievements(ctx: Context, long: Boolean = false) = thread {
        val sets = Libraries.games.sortedByDescending { PlayFacts.lastPlayed(it) }.take(60).flatMapIndexed { i, g ->
            val total = if (long && i == 0) 200 else 6 + i * 37 % 60
            MadeFeats.set(ctx, g, when (i % 6) { 4 -> total; 5 -> 0; else -> total * (2 + i % 5) / 7 }, total, if (i % 3 == 2) io.github.zahakj.tandem.data.FeatFrom.Steam else io.github.zahakj.tandem.data.FeatFrom.Retro)
        }
        main.post { Places.closeAll(); GameFeats.extra = sets; AchievementsUi.show() }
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

    /** The clock, the storage and the memory widget, two spots wide each, in the first column of the grid; [hover]: how much a highlighted card grows. */
    fun widgets(hover: Float) {
        Store.updateSettings { it.copy(look = it.look.copy(focusScale = hover)) }
        val ids = listOf("clock", "storage", "memory").mapNotNull { WidgetKinds.byId(it) }.map { k ->
            val w = io.github.zahakj.tandem.data.Widget(io.github.zahakj.tandem.data.WidgetStore.newId(k.id), k.id, place = io.github.zahakj.tandem.data.WidgetPlace.Grid)
            io.github.zahakj.tandem.data.WidgetStore.updateWidgets { it + w }
            GridWidgets.key(w.id)
        }
        val lanes = IconGrid.home?.lanes ?: 3
        val rest = IconGrid.home?.slots.orEmpty().filter { !isGapKey(it) && !isCoveredKey(it) }
        // Every tile in the first place left for it: empty slots written here count as gaps somebody made, and stayed.
        val spans = ids.associateWith { io.github.zahakj.tandem.data.GridSpan(2, 1) }
        val vertical = Store.settings.look.gridScroll == "vertical"
        io.github.zahakj.tandem.data.IconGridStore.update { c ->
            val ext = (c.spans + spans).mapValues { io.github.zahakj.tandem.data.GridSlots.extent(it.value, vertical) }
            c.copy(order = io.github.zahakj.tandem.data.GridSlots.tidy(ids + rest, lanes = lanes, ext = ext), lanes = lanes, added = c.added + ids, spans = c.spans + spans)
        }
    }

    /** The clock on the grid stays as large as a row of one had it, as if that had never been let go of; the rows change once, so it is drawn again. */
    fun wrongSize() {
        val clock = SizeWatch.there.first { it.kind == SizeWatch.WIDGET + "clock" }
        val row = clock.grid!!.row!!
        RowGlide::class.java.getDeclaredField("was").apply { isAccessible = true }.set(row, mapOf(clock.key to (1.3f to 1f)))
        (RowGlide::class.java.getDeclaredField("gone\$delegate").apply { isAccessible = true }.get(row) as androidx.compose.runtime.MutableFloatState).floatValue = 1f
        val had = Store.settings.look.gridRows
        fun rows(n: Int) = Store.updateSettings { it.copy(look = it.look.copy(gridRows = n)) }
        rows(if (had > 2) had - 1 else had + 1)
        Handler(Looper.getMainLooper()).postDelayed({ rows(had) }, 1500)
    }

    /** What the home's window and room were, each time one of them changed since [cover]. */
    val rooms = java.util.concurrent.CopyOnWriteArrayList<String>()
    private var watched: android.view.View? = null

    /** A made-up game over Tandem, the home left as it is: what opening something from it does. */
    fun cover(a: ComponentActivity) {
        rooms.clear()
        val v = a.window.decorView
        val began = android.os.SystemClock.uptimeMillis()
        fun note(why: String) {
            val i = v.rootWindowInsets?.getInsets(android.view.WindowInsets.Type.systemBars())
            val now = "${v.width}x${v.height} bars $i tile ${IconGrid.tileDp} below ${IconGrid.onBottom} zooming ${IconGrid.zooming} ${a.lifecycle.currentState} display ${v.display?.displayId}"
            if (rooms.lastOrNull()?.substringAfter(": ") != now) rooms += "${android.os.SystemClock.uptimeMillis() - began} $why: $now"
        }
        note("before")
        if (watched !== v) {
            watched = v
            v.viewTreeObserver.addOnPreDrawListener { note("drawn"); true }
            v.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> note("laid out") }
        }
        for (ms in 0L..6000L step 50L) main.postDelayed({ note("seen") }, ms)
        a.startActivity(Intent(a, MadeUpGame::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
        val open = Nav.route != Route.Home || Nav.overlayOpen || Layers.top != null || StartMenu.open || Studio.open || FolderPopup.route != null || IconGrid.openFolder != null || Places.open
        if (open) held(a, android.view.KeyEvent.KEYCODE_BACK, 0)
        return open
    }

    /** One screen of [wide] by [high] dp in the middle of this one; nothing for both screens as they are. Main thread. */
    fun one(a: ComponentActivity, wide: Int, high: Int) {
        val single = wide > 0
        io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = single) }
        // Never past this screen's own edge: there it is as much smaller as it has to be, in the same shape.
        val m = a.resources.displayMetrics
        val d = if (single) minOf(m.density, a.window.decorView.rootView.display.let { s -> android.graphics.Point().also { s.getRealSize(it) } }.let { minOf(it.x / wide.toFloat(), it.y / high.toFloat()) }) else m.density
        if (single) a.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        else a.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        // The device's own bar never stands over the page, whatever size it has.
        a.window.insetsController?.hide(android.view.WindowInsets.Type.statusBars())
        val fill = android.view.ViewGroup.LayoutParams.MATCH_PARENT
        a.window.setLayout(if (single) (wide * d).toInt() else fill, if (single) (high * d).toInt() else fill)
        a.window.setGravity(android.view.Gravity.CENTER)
        // The pages ask how wide the screen is, not the window.
        val now = android.content.res.Configuration(a.resources.configuration)
        if (single) { now.screenWidthDp = wide; now.screenHeightDp = high }
        a.window.decorView.dispatchConfigurationChanged(now)
    }

    private var pc: MadeUpPc? = null

    /** Pages for measuring, no picture of the guide: a game playing over its companion, or (true) over its Monitor view. */
    private val measured = mapOf("play" to false, "play-monitor" to true, "play-bare" to false)

    /** A made-up game on the top screen and its companion below, as when a game is started; [monitor]: on its Monitor view. */
    private fun play(ctx: Context, monitor: Boolean, bare: Boolean = false) {
        // [bare]: the made-up game loses its art until the stage is prepared again, for the setups as they are without a picture.
        if (bare) game()?.let { x -> Store.update(x.key) { it.copy(box = null, hero = null, logo = null, screenshot = null, bottomArt = null) } }
        val g = game() ?: return
        // The Monitor's process hears the middle button: up, and the button Tandem's though this app is not Home.
        io.github.zahakj.tandem.monitor.MonitorLink.update(ctx) { it.copy(middle = io.github.zahakj.tandem.monitor.MiddleMode.Monitor.id, middleAway = true, shortcut = "device", ownButton = true) }
        io.github.zahakj.tandem.monitor.MonitorLink.connect(ctx)
        Store.update(g.key) { it.copy(companion = io.github.zahakj.tandem.GameCompanion.TANDEM) }
        io.github.zahakj.tandem.GameResume.madeUp = Intent(ctx, MadeUpGame::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        io.github.zahakj.tandem.GameCompanion.show(ctx, g, ctx.packageName, bottom = false)
        ctx.startActivity(
            Intent(ctx, MadeUpGame::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.ActivityOptions.makeBasic().setLaunchDisplayId(android.view.Display.DEFAULT_DISPLAY).toBundle(),
        )
        if (monitor) main.postDelayed({ io.github.zahakj.tandem.GameCompanion.current()?.showMonitor() }, 3000)
    }

    private fun shop(ctx: Context) {
        val server = pc ?: MadeUpPc(made.associate { "${it.system}/${it.file}" to 1024L * 1024 * (2 + it.title.length % 7) }, made.filter { !it.here }.mapTo(HashSet()) { "${it.system}/${it.file}" }).also { pc = it }
        PcGames.init(ctx)
        PcGames.connect(PcConfig(PcConfig.FOLDER, "127.0.0.1:${server.port}", "tandem", "made-up"))
        ShopUi.fresh()
        Nav.goNow(ShopUi.route)
    }
}

/** A made-up game: a few lights drifting over a dark sea, drawn anew on every frame of the screen. */
class MadeUpGame : android.app.Activity() {
    override fun onCreate(saved: android.os.Bundle?) {
        super.onCreate(saved)
        io.github.zahakj.tandem.ui.InGameMenuTrial.game(this)
        setContentView(object : android.view.View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = InGameMenuTrial.size(w, h)
            override fun onDraw(c: android.graphics.Canvas) {
                val t = InGameMenuTrial.played()
                c.drawColor(0xFF0F4C75.toInt())
                for (i in 0 until 40) {
                    paint.color = if (i % 3 == 0) 0xFF7FE7DC.toInt() else 0x667FE7DC
                    val x = ((i * 97f + t * (40 + i * 7)) % (width + 200f)) - 100f
                    val y = height * (0.1f + 0.8f * ((i * 0.37f) % 1f)) + 30f * kotlin.math.sin(t * 1.3f + i)
                    c.drawCircle(x, y, 12f + i % 5 * 9f, paint)
                }
                InGameMenuTrial.walk()
                paint.color = 0xFFFFB25E.toInt()
                c.drawCircle(width * (0.62f + InGameMenuTrial.walkX), height * (0.5f + InGameMenuTrial.walkY), 34f, paint)
                postInvalidateOnAnimation()
            }
        })
        // Full screen as most emulators, or with the system's bars as some keep them.
        if (!intent.getBooleanExtra("bars", false)) window.decorView.windowInsetsController?.let {
            it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(android.view.WindowInsets.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); InGameMenuTrial.focus(has) }
    override fun onPause() { super.onPause(); InGameMenuTrial.front(false) }
    override fun onResume() { super.onResume(); InGameMenuTrial.front(true) }
    override fun dispatchGenericMotionEvent(e: android.view.MotionEvent): Boolean { InGameMenuTrial.stick(e); return super.dispatchGenericMotionEvent(e) }
    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean { InGameMenuTrial.key(e); return super.dispatchKeyEvent(e) }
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
open class StageFolder : android.content.ContentProvider() {
    override fun onCreate(): Boolean { PictureStage.ownFolder(context!!); return true }
    override fun query(u: android.net.Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): android.database.Cursor? = null
    override fun getType(u: android.net.Uri): String? = null
    override fun insert(u: android.net.Uri, v: android.content.ContentValues?): android.net.Uri? = null
    override fun delete(u: android.net.Uri, s: String?, a: Array<String>?): Int = 0
    override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<String>?): Int = 0
}

/** The same for the Monitor, which runs in a process of its own: on a rooted handheld it would ask its owner for root. */
class StageMonitor : StageFolder() {
    override fun onCreate(): Boolean { io.github.zahakj.tandem.monitor.RootShell.there = { false }; return true }
}

@Volatile private var stageSaid = ""
@Volatile private var strictWhat = ""
private val strictSeen = java.util.concurrent.atomic.AtomicInteger()

/** `adb shell am broadcast` with `do`: "prepare", "show" (`page`, `lang`), "wear" (`set`) or "check"; the answer is the broadcast's data. */
@OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
private object ComposeNames : androidx.compose.runtime.CompositionTracer {
    fun on() = androidx.compose.runtime.Composer.setTracer(this)
    override fun isTraceInProgress() = android.os.Trace.isEnabled()
    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) = android.os.Trace.beginSection(info.substringBefore(" (").takeLast(120))
    override fun traceEventEnd() = android.os.Trace.endSection()
}

/** Tandem's windows on show, with something of Compose's in them. */
private fun litWindows(): List<android.view.View> = android.view.inspector.WindowInspector.getGlobalWindowViews().filter { it.isShown && composeIn(it) != null }

private fun composeIn(v: android.view.View): android.view.View? =
    if (v.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") v
    else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { composeIn(g.getChildAt(it)) } }

class StageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val out = goAsync()
        fun answer(what: () -> String) {
            out.resultData = runCatching(what).getOrElse { "failed: ${it.javaClass.simpleName} ${it.message}" }
            out.finish()
        }
        when (intent.getStringExtra("do")) {
            "saver" -> answer { SaverTrial.act(intent) }
            // A setup as 0.17 left it, for the next start: a layout of the trophies, Stats on the bar and on the home, the Journal on neither.
            "old" -> thread { answer { PictureStage.old(ctx); Handler(Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 400); "ok" } }
            "prepare" -> thread { answer { PictureStage.prepare(ctx, intent.getIntExtra("more", 0)); "ok" } }
            // A library as large as the largest (`games`), one picture chosen in it (`system`, `n`), and what the memory holds.
            "large" -> thread { answer { PictureStage.large(ctx, intent.getIntExtra("games", 16_000)); Store.flush(); "ok" } }
            "choose" -> thread { answer { kotlinx.coroutines.runBlocking { PictureStage.choose(intent.getStringExtra("system") ?: "ps2", intent.getIntExtra("n", 0), intent.getIntExtra("like", intent.getIntExtra("n", 0))) }; "ok" } }
            // What ES-DE gives, made up in this app's own folder (`clip`: a film for its games).
            "esde" -> thread { answer { PictureStage.esde(ctx, intent.getStringExtra("clip")) } }
            // Every file of it with its size and when it was written: Tandem only ever reads there.
            "esdefiles" -> thread { answer {
                val top = File(ctx.filesDir, "taken")
                top.walk().filter { it.isFile }.map { "${it.relativeTo(top).path} ${it.length()} ${it.lastModified()}" }.sorted().joinToString("|")
            } }
            // As when Android tells of a file that came: this app's own folder is not one it tells of. The library is read again a little later.
            "noticed" -> { Handler(Looper.getMainLooper()).post { answer { io.github.zahakj.tandem.FolderWatch::class.java.getDeclaredMethod("noticed").apply { isAccessible = true }.invoke(io.github.zahakj.tandem.FolderWatch); "ok" } } }
            // What the memory holds this moment, with what nobody needs any more; and how large the library is.
            "used" -> answer { Runtime.getRuntime().let { "${(it.totalMemory() - it.freeMemory()) shr 20} MB" } }
            "size" -> answer { "${Libraries.games.size} games, ${Libraries.all.orEmpty().size} systems, ${Store.meta.size} with details, showing ${(Selection.current as? Selected.GameItem)?.game?.title}" }
            "heap" -> thread { answer { PictureStage.heap() } }
            // That system's games on show; the scrape page for the `n`th of them, and then its scrape as Start begins it (LaunchBox's
            // list of 100 MB left out); and how it went.
            "folder" -> answer { SystemFolders.open(intent.getStringExtra("system") ?: "ps2"); "ok" }
            "scrape" -> answer {
                val scope = io.github.zahakj.tandem.data.ScrapeScope.One(Libraries.byId(intent.getStringExtra("system") ?: "ps2")!!.games[intent.getIntExtra("n", 0)].key)
                ScrapeUi.open(scope, now = true)
                val o = io.github.zahakj.tandem.data.Scraper.options(io.github.zahakj.tandem.data.ScrapeMode.Refresh)
                if (intent.getBooleanExtra("go", false)) ScrapeUi.start(scope, o.copy(sources = o.sources - io.github.zahakj.tandem.data.ScrapeSource.LaunchBox))
                "ok"
            }
            "scraped" -> answer { io.github.zahakj.tandem.data.Scraper.run?.let { "${it.state} ${it.done} done, ${it.withArt} with art, ${it.failed} failed, ${it.missedCount} not found, ${it.bytes} bytes" } ?: "no scrape" }
            "show" -> answer { PictureStage.show(MainActivity.live?.get() ?: error("Tandem is not open"), intent.getStringExtra("page").orEmpty(), intent.getStringExtra("lang") ?: "en"); "ok" }
            // One screen in use, as large as a wide, a square-ish or a small handheld's; "two" for both again.
            "screen" -> answer { PictureStage.screen(MainActivity.live?.get() ?: error("Tandem is not open"), intent.getStringExtra("size") ?: "two", intent.getFloatExtra("text", 0f)); "ok" }
            // A library of a real size on one home, for measuring (`layout`, `scroll`).
            "wall" -> answer { PictureStage.wall(intent.getStringExtra("layout") ?: "grid", intent.getStringExtra("scroll") ?: "horizontal"); "ok ${Libraries.games.size}" }
            // The clock and two more widgets first on that grid (`hover`: the highlight's growth), and something opened over it.
            "widgets" -> answer { PictureStage.widgets(intent.getFloatExtra("hover", 1.1f)); "ok" }
            // The home's window and room as they changed since "cover".
            "rooms" -> answer { PictureStage.rooms.joinToString(" | ") }
            // The real scale of every tile and widget that isn't drawn at its own size, and of the slots.
            "sizes" -> answer {
                SwapFx.tiles.toMap().filterValues { it.isAttached }.mapValues { (_, c) -> (c.localToRoot(androidx.compose.ui.geometry.Offset(1f, 0f)) - c.localToRoot(androidx.compose.ui.geometry.Offset.Zero)).x }
                    .let { all -> "${all.size} tiles, not at their size: ${all.filterValues { kotlin.math.abs(it - 1f) > 0.005f }}" }
            }
            // What the size check says of the home now, and what it wrote down (SizeWatch.kt).
            "sizenotes" -> { val now = SizeWatch.now(); thread { answer { SizeWatch.report(now) } } }
            // A clock widget left at 1.30 of its size on purpose, so the check has something to notice.
            "wrongsize" -> answer { PictureStage.wrongSize(); "ok" }
            // A question that is held, about nothing: its ring, by a short press ("press"), a long one ("hold") and a finger.
            "asking" -> answer { Confirm.hold({ "Clear all play sessions?" }, { "This can not be undone." }, { io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.common_clear) }) { stageSaid = "cleared" }; "ok" }
            "cover" -> answer { PictureStage.cover(MainActivity.live?.get() ?: error("Tandem is not open")); "ok" }
            // The Gallery with `many` made-up screenshots in the test app's own folder, for measuring.
            "gallery" -> thread { answer {
                val root = File(ctx.getExternalFilesDir(null), "made")
                val dir = File(root, "ROMs/screenshots").apply { mkdirs() }
                val many = intent.getIntExtra("many", 5000)
                val made = (0 until 20).map { n ->
                    val b = android.graphics.Bitmap.createBitmap(1920, 1080, android.graphics.Bitmap.Config.ARGB_8888)
                    val c = android.graphics.Canvas(b); c.drawColor(android.graphics.Color.HSVToColor(floatArrayOf(n * 18f, 0.6f, 0.5f)))
                    val p = android.graphics.Paint().apply { color = android.graphics.Color.WHITE }
                    for (i in 0..n) c.drawCircle(90f + i * 90f, 540f, 40f, p)
                    java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it); b.recycle() }.toByteArray()
                }
                for (i in 0 until many) File(dir, "Made ${i + 1}.jpg").let { f -> if (!f.exists()) f.writeBytes(made[i % 20]); f.setLastModified(1_760_000_000_000L + i * 3_600_000L) }
                Gallery.storage = { root }
                Handler(Looper.getMainLooper()).post { Gallery.version++ }
                "${Gallery.scan().size} pictures"
            } }
            // A file of our own as the top screen's wallpaper.
            "wallfile" -> answer { Store.updateSettings { it.copy(look = it.look.copy(wallTop = "file:" + (intent.getStringExtra("file") ?: error("no file")))) }; "ok" }
            // The D-pad held down as Android repeats it: `key`, `times`.
            "held" -> answer { PictureStage.held(MainActivity.live?.get() ?: error("Tandem is not open"), intent.getIntExtra("key", android.view.KeyEvent.KEYCODE_DPAD_RIGHT), intent.getIntExtra("times", 60)); "ok" }
            // While away: the hidden bottom screen goes, as it does by itself after five minutes in a game.
            "longgame" -> answer {
                val a = MainActivity.live?.get() ?: error("Tandem is not open")
                if (a.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) error("Tandem is in front")
                a.dropParked.run(); "ok"
            }
            // Getting a real emulator as far as Android's question ([EmulatorTrial]).
            "emu" -> answer { EmulatorTrial.act(ctx, intent) }
            // For looking after the highlight by hand: a page whose other screen has something to light, one screen and
            // back, the library on the other screen, the companion, and what is typed on.
            "lit" -> answer {
                val a = MainActivity.live?.get() ?: error("Tandem is not open")
                fun beside() = io.github.zahakj.tandem.GameCompanion.shown() ?: error("no companion")
                when (val what = intent.getStringExtra("what").orEmpty()) {
                    "hold" -> "held ${beside().panelPress()}"
                    "notes" -> { CompanionNotes.show(beside().info.value?.key ?: error("no game")); "ok" }
                    "notesoff" -> { CompanionNotes.hide(); "ok" }
                    "look" -> { Nav.go(Route.GetLook); "ok" }
                    "one", "two" -> { SystemPrefs.update { it.copy(singleScreen = what == "one") }; a.showDetails(); "ok" }
                    "below", "above" -> { Store.updateSettings { it.copy(look = it.look.copy(swapScreens = what == "below")) }; "ok" }
                    "keyboard" -> { stageSaid = ""; TextEntry.ask({ "Find" }) { stageSaid = "typed '$it'" }; "ok" }
                    "typed" -> stageSaid
                    "pin" -> { PinPad.create("A PIN") { }; "ok" }
                    "pinoff" -> { PinPad.close(); "ok" }
                    "yours" -> { Studio.show(tab = Studio.Tab.Parts); "ok" }
                    // Start › Layout, then the real buttons; and which windows have a highlight.
                    "layout" -> { LayoutSwitch.show(LayoutSwitch.Kind.Home); "at " + LayoutSwitch.inUse() }
                    "count" -> litWindows().joinToString("; ") { r -> "display ${r.display?.displayId} card ${FocusCards.holds(r)} focus ${r.hasFocus()}" } + "; layout ${Store.settings.look.homeLayout} swapped ${ScreenRoles.libraryOnBottom} on ${FocusMemory.get(Nav.route.key)}"
                    // The same app without the rule, until the screens change places again: both windows may have the focus.
                    "ruleoff" -> { for (r in litWindows()) (composeIn(r)?.parent as? android.view.ViewGroup)?.descendantFocusability = android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS; "ok" }
                    else -> error("what?")
                }
            }
            // The menu over a made-up game ([InGameMenuTrial]).
            "menu" -> answer { InGameMenuTrial.act(ctx, intent) }
            // A press of the middle button, as the accessibility service hands it on: this app has no such service, and the
            // real button would open the installed Tandem too. "ready" first; then "tap", "hold"; "state" says what is below.
            "middle" -> answer {
                val link = io.github.zahakj.tandem.monitor.MonitorLink; val service = io.github.zahakj.tandem.monitor.MonitorService
                when (val what = intent.getStringExtra("what") ?: "tap") {
                    "ready" -> { link.update(ctx) { it.copy(middle = io.github.zahakj.tandem.monitor.MiddleMode.Monitor.id, middleAway = true, shortcut = "device", ownButton = true) }; link.connect(ctx); "ok" }
                    "state" -> io.github.zahakj.tandem.GameCompanion.shown()?.let { c ->
                        "face ${c.face.value} page ${c.bottomPage.intValue} apps ${c.picker.mode} panel ${c.panel.up} keys ${c.panel.keys} menu ${io.github.zahakj.tandem.InGameMenu.shown}"
                    } ?: "no companion"
                    "apps" -> { val c = io.github.zahakj.tandem.GameCompanion.shown() ?: error("no companion"); c.picker.open(CompanionPicker.Mode.Open, pencil = true); "ok" }
                    "tap", "hold" -> {
                        link.javaClass.getDeclaredMethod("send", Context::class.java, Int::class.javaPrimitiveType, android.os.Bundle::class.java).apply { isAccessible = true }
                            .invoke(link, ctx, service.MSG_PRESS, android.os.Bundle().apply { putBoolean(service.X_HOLD, what == "hold"); putLong(service.X_AT, android.os.SystemClock.uptimeMillis()) })
                        "ok"
                    }
                    else -> error("what?")
                }
            }
            "back" -> answer { if (PictureStage.back(MainActivity.live?.get() ?: error("Tandem is not open"))) "ok" else "home: not sent" }
            // The music at a volume of zero: "rest" false keeps it at work as before, for measuring one against the other.
            // The player's album, with songs put in this app's own folder.
            "album" -> answer { AlbumTrial.act(ctx, intent) }
            "music" -> answer { if (intent.hasExtra("rest")) SynthEngine.rest(intent.getBooleanExtra("rest", true)); "running ${SynthEngine.running} asleep ${SynthEngine.asleep} at ${SynthEngine.player?.seconds}" }
            // Every composable by name in a system trace, for finding what a slow frame composes.
            // The first setup from the opening, or at `step`; `one`: as on a handheld with one screen; `open`: this home, but its folder is still asked for.
            "first" -> answer {
                val a = MainActivity.live?.get() ?: error("Tandem is not open")
                if (intent.hasExtra("one")) SystemPrefs.update { it.copy(singleScreen = intent.getBooleanExtra("one", false)) }
                // As after a press: the pictures move.
                io.github.zahakj.tandem.Idle.poke()
                val step = intent.getStringExtra("step")?.let(Setup::stepOf)
                Setup.like = Setup.Like(files = step != Setup.Step.Files && step != null, folder = step != null && step > Setup.Step.Folder, bare = intent.getBooleanExtra("bare", false), maker = io.github.zahakj.tandem.monitor.MonitorDevice.maker(a))
                Store.updateSettings { it.copy(welcomeDone = false, setupAt = null, setupPicks = if (intent.getBooleanExtra("bare", false)) mapOf(Setup.BARE to "") else emptyMap(), look = Look(theme = "pastel-night", iconPack = ThemePacks.ICONS_DRAWN)) }
                val opening = io.github.zahakj.tandem.ui.setup.Opening
                opening.off()
                if (step != null) Setup.begin(a, step)
                // The one before is gone from both screens by then.
                else android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ Setup.first(a) }, 400)
                "ok"
            }
            // The opening's stars, `at` seconds on their way.
            "stars" -> answer { io.github.zahakj.tandem.ui.setup.Opening.sky.doubleValue = intent.getFloatExtra("at", 0f).toDouble(); "ok" }
            // Asked for the folder, and nothing but what is kept says so: as after Android has closed Tandem.
            "folderless" -> answer { Store.updateSettings { it.copy(welcomeDone = false, setupAt = Setup.Step.Folder.name, setupPicks = mapOf(Setup.FOLDERLESS to "")) }; "ok" }
            // From its next start this app may not read the games, as when it is new: the opening, then the question for them.
            "locked" -> answer { Store.updateSettings { it.copy(welcomeDone = false, setupAt = null, setupPicks = mapOf(Setup.LOCKED to "")) }; "ok" }
            // A, `at` ms after the opening's light has settled, timed off the main thread as a real button is.
            "settledpress" -> answer {
                val a = MainActivity.live?.get() ?: error("Tandem is not open")
                val at = intent.getIntExtra("at", 0).toLong(); val key = intent.getIntExtra("key", android.view.KeyEvent.KEYCODE_BUTTON_A)
                thread {
                    val o = io.github.zahakj.tandem.ui.setup.Opening
                    while (o.alone) Thread.sleep(1)
                    Thread.sleep(at)
                    PictureStage.timed(a, key)
                }
                "ok"
            }
            // The same for one or more keys now, `every` ms apart.
            "timed" -> answer {
                val a = MainActivity.live?.get() ?: error("Tandem is not open")
                val keys = intent.getStringExtra("keys").orEmpty().split(',').map { it.toInt() }; val every = intent.getIntExtra("every", 700).toLong()
                thread { for (k in keys) { PictureStage.timed(a, k); Thread.sleep(every) } }
                "ok"
            }
            "presses" -> answer { generateSequence { PictureStage.presses.poll() }.joinToString("|") }
            // As when Android closes Tandem for its memory.
            "die" -> android.os.Process.killProcess(android.os.Process.myPid())
            // As if RetroArch had been got for `systems`: its steps come by themselves on the home, or before a `game` of the first.
            "cores" -> answer {
                val ids = intent.getStringExtra("systems").orEmpty().split(',').filter(String::isNotEmpty)
                io.github.zahakj.tandem.CoreSteps.done(ctx); io.github.zahakj.tandem.CoreSteps.got(ctx, ids)
                if (intent.getBooleanExtra("game", false)) {
                    val g = Libraries.games.first { it.platform.id == ids.first() }
                    val spec = g.platform.allPlayers.first { io.github.zahakj.tandem.RetroArchCores.core(it) != null }
                    io.github.zahakj.tandem.CoreSteps.held(ctx)
                    CoreStepsPanel.before(io.github.zahakj.tandem.Launcher.Plan(g, spec, null, null, false), null)
                }
                "${CoreStepsPanel.names}"
            }
            "names" -> answer { ComposeNames.on(); "ok" }
            // For moving art (ArtMove): what the made-up games have, as Tandem's own downloads, and moving them.
            "artput" -> { thread {
                var n = 0
                for (g in Libraries.games.take(intent.getIntExtra("most", 9999))) {
                    val f = g.meta.box?.let(::File)?.takeIf { it.isFile } ?: continue
                    val out = io.github.zahakj.tandem.data.Media.save(g, io.github.zahakj.tandem.data.MediaKind.Box, f.readBytes(), "made up") ?: continue
                    n++
                    Store.update(g.key) { it.copy(box = out.path) }
                }
                stageSaid = "put $n of ${Libraries.games.size}"
            }; answer { "putting" } }
            "artplace" -> answer {
                val id = intent.getStringExtra("at").orEmpty()
                SystemPrefs.update { it.copy(artPlace = id, artPlaces = (it.artPlaces + it.artPlace).filter(String::isNotEmpty).distinct() - id) }
                io.github.zahakj.tandem.data.Media.forgetFolders()
                "place '$id'"
            }
            // As if this folder had been picked in Android's own picker (`at`).
            "artpick" -> answer { ArtPlaceUi.chooseNew(intent.getStringExtra("at")); "picked" }
            "artmove" -> answer {
                val t = System.nanoTime()
                io.github.zahakj.tandem.data.ArtMove.start { e, s, m -> stageSaid = ("end $e $s missing $m in ${(System.nanoTime() - t) / 1_000_000} ms") }
                "moving"
            }
            // One game's details changed, as reading its description does: what every screen looking again costs by itself.
            "artone" -> answer { Store.update(Libraries.games.last().key) { it.copy(description = it.description.orEmpty() + " ") }; "one" }
            // The same game's other details: half a minute more played, another picture of it.
            "playone" -> answer { Store.update(Libraries.games.last().key) { it.copy(playSeconds = it.playSeconds + 30) }; "one" }
            "picone" -> answer { Store.update(Libraries.games.last().key) { it.copy(screenshot = "/nowhere/${System.nanoTime()}.png") }; "one" }
            // What a person changes about the game last played, a folder and the apps on the home (`what`), through the same doors as the menus.
            "follow" -> answer {
                val g = io.github.zahakj.tandem.Collections.continuePlaying().first()
                val now = System.currentTimeMillis()
                when (val what = intent.getStringExtra("what")) {
                    "rate" -> io.github.zahakj.tandem.data.OwnStore.update { it.rated(g.key, (it.rating(g.key) ?: 5) % 10 + 1) }
                    "status" -> Store.update(g.key) { it.copy(status = if (it.status == "finished") "playing" else "finished", statusAt = now) }
                    "rename" -> Store.update(g.key) { it.copy(title = "Renamed " + now % 1000) }
                    // Another game played for an hour: it is the last one now.
                    "played" -> Libraries.games.first { it.key != g.key && it.meta.lastPlayed == 0L }.let { o ->
                        Store.update(o.key) { it.copy(playSeconds = it.playSeconds + 3600, playCount = it.playCount + 1, lastPlayed = now) }
                        io.github.zahakj.tandem.data.HomeStore.addSession(o.key, now - 3_600_000, 3600)
                    }
                    "folder" -> io.github.zahakj.tandem.data.IconGridStore.let { s ->
                        if (s.folder("made") == null) s.update { c -> c.copy(folders = c.folders + io.github.zahakj.tandem.data.HomeFolder("made", "Evenings", listOf("game:" + g.key, "s:" + g.platform.id))) }
                        else s.renameFolder("made", "Weekend " + now % 1000)
                    }
                    "app" -> {
                        val pkg = intent.getStringExtra("pkg")!!
                        io.github.zahakj.tandem.data.IconGridStore.update { it.copy(added = (it.added + "app:$pkg").distinct()) }
                        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(dock = (it.dock.orEmpty() + pkg).distinct()) }
                    }
                    // All apps as a tile of the home, first in it, and in a folder of its own.
                    "allapps" -> io.github.zahakj.tandem.data.IconGridStore.update { c ->
                        c.copy(added = (c.added + "allapps").distinct(), folders = c.folders.filter { it.id != "made" } + io.github.zahakj.tandem.data.HomeFolder("made", "Evenings", listOf("allapps", "s:" + g.platform.id)))
                    }
                    else -> error("no change called $what")
                }
                "ok"
            }
            "artstrict" -> answer { android.os.StrictMode.setThreadPolicy(android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().penaltyListener({ it.run() }) { v -> strictSeen.incrementAndGet(); strictWhat = v.stackTrace.filter { "tandem" in it.className }.take(3).joinToString(" < ") }.build()); "strict" }
            "artcheck" -> thread { answer {
                val g = Libraries.games
                "games ${g.size}, with a cover ${g.count { x -> Libraries.of(x)?.box(x)?.isFile == true }}, on the place ${g.count { x -> x.meta.box.orEmpty().startsWith(intent.getStringExtra("at").orEmpty()) }}, moving ${io.github.zahakj.tandem.data.ArtMove.running}, waiting ${io.github.zahakj.tandem.data.ArtMove.waiting()}, allfiles ${android.os.Environment.isExternalStorageManager()}, strict $strictSeen $strictWhat, said $stageSaid"
            } }
            // The screens change places, as X does on the grid; "wall" and "show" put them back first.
            "swap" -> answer { ScreenRoles.toggle(ctx); "ok" }
            // As a handheld with one screen, `wide` by `high` dp: this app's own setting and window, nothing of the device's.
            "one" -> answer { PictureStage.one(MainActivity.live?.get() ?: error("Tandem is not open"), intent.getIntExtra("wide", 0), intent.getIntExtra("high", 0)); "ok" }
            "check" -> answer { PictureStage.wrong() ?: "ok" }
            // A theme by its id, to see a page in a light look and a dark one.
            "look" -> answer { val id = intent.getStringExtra("theme").orEmpty(); Store.updateSettings { it.copy(look = it.look.copy(theme = id)) }; "ok" }
            // Test setups and pictures laid in this app's own outer folder (bottom/setups, bottom/pictures) are taken in.
            "bring" -> answer {
                val from = File(ctx.getExternalFilesDir(null) ?: error("no outer folder"), "bottom")
                var n = 0
                for (kind in listOf("setups", "pictures")) for (x in File(from, kind).listFiles().orEmpty()) {
                    if (!io.github.zahakj.tandem.bottom.BottomIds.fileSafe(x.nameWithoutExtension)) continue
                    x.copyTo(File(ctx.filesDir, "bottom/$kind/${x.name}").also { it.parentFile?.mkdirs() }, overwrite = true); n++
                }
                "ok $n"
            }
            // One of the bottom screen's setups, for every game.
            "setup" -> answer { if (io.github.zahakj.tandem.bottom.BottomStore.choose(intent.getStringExtra("set").orEmpty())) "ok" else "failed: not saved" }
            // The In game editor, where keys alone would be a long way: a tab, a new page, the mix, or a piece to make.
            "studio" -> answer {
                val s = io.github.zahakj.tandem.ui.InGameStudio
                when (val what = intent.getStringExtra("what").orEmpty()) {
                    "setups" -> s.tab = 0; "pieces" -> s.tab = 1; "looks" -> s.tab = 2; "motion" -> s.tab = 3; "mine" -> s.tab = 4
                    "page" -> if (!s.addPage()) error("no more pages")
                    "mix" -> s.openMix(s.worn)
                    "maker" -> s.openMaker()
                    "close" -> s.closeMaker()
                    "group" -> if (!s.startTicking()) error("nothing to group")
                    // A kept group goes on the page again; a kept piece takes the highlight in My things.
                    "place" -> s.ownOffers().firstOrNull { o -> io.github.zahakj.tandem.bottom.OwnMake.group(io.github.zahakj.tandem.bottom.BottomStore.piece(io.github.zahakj.tandem.bottom.OwnMake.idOf(o.kind)!!)!!).isNotEmpty() }?.let { s.addOwn(it) } ?: error("no group, or no room")
                    "focuspiece" -> { s.tab = 4; io.github.zahakj.tandem.ui.FocusMemory.remember(io.github.zahakj.tandem.ui.InGameStudio.ROUTE, "mine:piece:" + (s.ownOffers().firstOrNull { o -> io.github.zahakj.tandem.bottom.OwnMake.group(io.github.zahakj.tandem.bottom.BottomStore.piece(io.github.zahakj.tandem.bottom.OwnMake.idOf(o.kind)!!)!!).isEmpty() }?.id?.removePrefix("own:") ?: error("no kept piece"))); io.github.zahakj.tandem.ui.Nav.focusTick++ }
                    else -> if (!s.make(what)) error("no room")
                }
                "ok"
            }
            // Sharing what the bottom screen shows (ShareStage.kt).
            "share" -> answer { ShareStage.run(ctx, intent.getStringExtra("what").orEmpty(), intent.getStringExtra("gif")) }
            // The companion beside the made-up game, as a swipe or the middle button would change it: the next page, the
            // game's face, the companion's, the Monitor's. And the In game editor's move on a moment, written at once.
            "companion" -> answer {
                val c = io.github.zahakj.tandem.GameCompanion.shown() ?: error("no companion")
                when (intent.getStringExtra("what").orEmpty()) {
                    "next" -> c.bottomPage.intValue = c.bottomPage.intValue + 1
                    "prev" -> c.bottomPage.intValue = (c.bottomPage.intValue - 1).coerceAtLeast(0)
                    "first" -> c.bottomPage.intValue = 0
                    // The faces themselves: the made-up game has no window of its own to hand the screen to.
                    "game" -> c.face.value = io.github.zahakj.tandem.GameCompanion.ART
                    "companion" -> c.face.value = io.github.zahakj.tandem.GameCompanion.TANDEM
                    "monitor" -> c.showMonitor()
                    // Screen off and a touch, as the middle button held and any press give them.
                    "off" -> { c.info.value = c.info.value?.copy(mode = io.github.zahakj.tandem.GameCompanion.DARK); c.touchedAt.value = null }
                    "wake" -> c.wake()
                    // Close game shows, as where Tandem may close games: from the next page on. Here it only asks, there is nothing to close with.
                    "closeable" -> c.closeDemo = true
                    else -> error("what?")
                }
                // With the clock, so the frames of this change can be told from the rest.
                "ok " + System.nanoTime()
            }
            "move" -> answer {
                val store = io.github.zahakj.tandem.bottom.BottomStore
                val on = store.on()
                val to = io.github.zahakj.tandem.bottom.Moves.put(io.github.zahakj.tandem.bottom.Whole.of(on).motion, intent.getStringExtra("moment").orEmpty(), intent.getStringExtra("move").orEmpty())
                if (on.id.startsWith("tandem/")) error("one of Tandem's setups") else if (store.put(on.copy(motion = to))) "ok" else "failed: not saved"
            }
            // Another art set on the page that shows, as someone browsing the sets puts one on after another.
            "wear" -> answer { val set = intent.getStringExtra("set").orEmpty(); Store.updateSettings { it.copy(look = it.look.copy(artSet = set)) }; "ok" }
            // Presses one after another, [every] ms apart, made here: "input" starts a program for each, which takes the time it measures.
            "press" -> answer {
                val a = MainActivity.live?.get() ?: error("Tandem is not open")
                val main = Handler(Looper.getMainLooper()); val every = intent.getIntExtra("every", 150).toLong(); val t = android.os.SystemClock.uptimeMillis()
                intent.getStringExtra("keys").orEmpty().split(',').map { it.toInt() }.forEachIndexed { i, code ->
                    for (up in 0..1) main.postAtTime({ val now = android.os.SystemClock.uptimeMillis(); a.dispatchKeyEvent(android.view.KeyEvent(now, now, up, code, 0)) }, t + i * every + up * 50)
                }
                "ok"
            }
            // A button held down, as Android repeats one: after 400 ms, then every 50.
            "hold" -> answer {
                val a = MainActivity.live?.get() ?: error("Tandem is not open")
                val code = intent.getIntExtra("key", 0); val times = intent.getIntExtra("times", 20)
                val main = Handler(Looper.getMainLooper()); val down = android.os.SystemClock.uptimeMillis()
                for (i in 0..times) main.postAtTime({ a.dispatchKeyEvent(android.view.KeyEvent(down, android.os.SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_DOWN, code, i)) }, down + if (i == 0) 0 else 350L + 50L * i)
                main.postAtTime({ a.dispatchKeyEvent(android.view.KeyEvent(down, android.os.SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_UP, code, 0)) }, down + 400L + 50L * times)
                "ok"
            }
            else -> answer { "failed: do what?" }
        }
    }
}
