package io.github.zahakj.tandem.ui.setup

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.LayoutDirection
import io.github.zahakj.tandem.BuildConfig
import io.github.zahakj.tandem.ControllerHomeService
import io.github.zahakj.tandem.EmulatorApp
import io.github.zahakj.tandem.EmulatorFiles
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Fit
import io.github.zahakj.tandem.GetItem
import io.github.zahakj.tandem.GetVia
import io.github.zahakj.tandem.Handheld
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Pick
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.Prefs
import io.github.zahakj.tandem.ScanWatch
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.WhatsNewRules
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.ScrapeMode
import io.github.zahakj.tandem.data.ScrapeScope
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.Maker
import io.github.zahakj.tandem.monitor.MonitorDevice
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.PanelChoice
import io.github.zahakj.tandem.monitor.PanelChoices
import io.github.zahakj.tandem.ui.EmulatorChoice
import io.github.zahakj.tandem.ui.emulatorChoices
import io.github.zahakj.tandem.ui.BuiltInThemes
import io.github.zahakj.tandem.ui.HomeMode
import io.github.zahakj.tandem.ui.LibraryScan
import io.github.zahakj.tandem.ui.LookPreset
import io.github.zahakj.tandem.ui.MonitorKeyPick
import io.github.zahakj.tandem.ui.FocusMemory
import io.github.zahakj.tandem.ui.Nav
import io.github.zahakj.tandem.ui.Presets
import io.github.zahakj.tandem.ui.Route
import io.github.zahakj.tandem.ui.Sounds
import io.github.zahakj.tandem.ui.ThemeFade
import io.github.zahakj.tandem.ui.ThemePacks
import io.github.zahakj.tandem.ui.ThemeSpec
import io.github.zahakj.tandem.ui.Themes
import io.github.zahakj.tandem.ui.applyTheme
import io.github.zahakj.tandem.ui.askShizuku
import io.github.zahakj.tandem.ui.handheld
import io.github.zahakj.tandem.ui.mayReadGames
import io.github.zahakj.tandem.ui.OneYesAsk
import io.github.zahakj.tandem.ui.openAccessibility
import io.github.zahakj.tandem.ui.panelNeeds
import io.github.zahakj.tandem.ui.seen
import io.github.zahakj.tandem.ui.themeWorn
import io.github.zahakj.tandem.ui.turnOnHandheld
import io.github.zahakj.tandem.ui.CocoonSetup
import io.github.zahakj.tandem.ui.Confirm
import io.github.zahakj.tandem.ui.ScreenRoles
import io.github.zahakj.tandem.ui.Toasts
import io.github.zahakj.tandem.R
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import io.github.zahakj.tandem.ui.LayoutWarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private typealias OwnAccess = io.github.zahakj.tandem.access.Handheld
private typealias HandheldState = io.github.zahakj.tandem.access.Handheld.State

/**
 * The first setup: one question at a time, beside the player's own home, which answers as they choose. This is what
 * it asks, in which order, and what an answer does; SetupPanel.kt draws it.
 *
 * It runs by itself for a new Tandem only (`welcomeDone` false), goes on at the same step after Tandem was closed
 * half way (`setupAt`), and can be put off (Start): then `welcomeDone` is set and `setupAt` keeps the step, for the
 * line on the home and in Start. Opened again from Settings it writes nothing until an answer is chosen.
 */
object Setup {
    enum class Step {
        /** Android's All files access. */ Files,
        /** The games folder, confirmed with Android's own picker. */ Folder,
        /** What Cocoon left, only where something of it is found. */ Cocoon,
        /** Layout and theme, tried on the home itself. */ Home,
        Covers, Emulators,
        /** Device access, to pause and resume games. */ Resume,
        /** Whose panel the handheld's button opens. */ Panel,
        /** Tandem as Android's Home app. */ HomeScreen;

        /** The two questions about the games count as one. */
        val dot: Int get() = if (this == Files) Folder.ordinal else ordinal
    }

    /** The step on show; null while the setup isn't open. */
    var step by mutableStateOf<Step?>(null)
        private set

    val open: Boolean get() = step != null

    /** The questions about the games have the shelf over the home (SetupShelf.kt). */
    val shelf: Boolean get() = step == Step.Files || step == Step.Folder

    /** What stands over the home. */
    internal enum class Above { None, Shelf, Consoles, Paused, Playing, HomeButton }
    internal val above: Above get() = when (step) {
        Step.Files, Step.Folder -> Above.Shelf
        Step.Emulators -> Above.Consoles
        Step.Resume -> Above.Paused
        Step.Panel -> Above.Playing
        Step.HomeScreen -> Above.HomeButton
        else -> Above.None
    }

    /** Tandem's tools and dock step back: the home is only looked at while something is asked. */
    val quiet: Boolean get() = open && (ScreenRoles.oneScreen || step != Step.Home)

    /** The highlighted answer. */
    var at by mutableIntStateOf(0)
        internal set

    /** A is held on it. */
    var pressed by mutableStateOf(false)
        private set

    /** 1 when the last change went on, -1 when it went back: the way the question slides. */
    var way = 1
        private set

    /** It is run again from Settings by someone who has been through it. */
    var again = false
        private set

    /** Put off, or left before all was asked: the home and Start offer to go on. */
    val waiting: Boolean get() = !open && Store.settings.welcomeDone && Store.settings.setupAt != null

    private val scope: CoroutineScope by lazy { MainScope() }

    /** Set by the activity's side of the setup (SetupHost): Android's folder picker and its Home question. */
    internal var pickFolder: ((named: Boolean) -> Unit)? = null
    internal var askHome: ((Intent) -> Unit)? = null

    /** Something of Android's (or Shizuku's) was opened for this step: the next question comes with Tandem's return. */
    private var away = false

    /** Emulators that are here may be asked about now: a question was just answered. */
    internal var installs by mutableStateOf(false)

    /** What the steps go by, looked up when the setup opens and when Tandem comes back to the front. */
    private class Facts(val files: Boolean, val folder: Boolean, val access: Boolean, val maker: Maker?, val home: Boolean, val cocoon: Boolean, val shizuku: Boolean = false)
    private var facts by mutableStateOf<Facts?>(null)

    /** Another handheld to ask for (the pictures and tests). */
    internal class Like(val files: Boolean = true, val folder: Boolean = true, val access: Boolean = true, val maker: Maker? = Maker.Ayn, val home: Boolean = false, val cocoon: Cocoon? = null, /** Nothing here plays a game yet. */ val bare: Boolean = false, /** Shizuku runs here. */ val shizuku: Boolean = false)
    internal var like: Like? = null
        set(v) { field = v; need = null }

    /**
     * Asked before a yes reaches out of Tandem (a download, a maker's page, an access, one of Android's questions):
     * true keeps it from happening. The build for pictures never downloads anything or changes the handheld.
     */
    internal var keep: ((String) -> Boolean)? = if (BuildConfig.PICTURES) { what -> what in OUTSIDE } else null
    private val OUTSIDE = setOf("covers", "emulators", "page", "access", "panel") // tx-ok: ids
    private fun kept(what: String) = keep?.invoke(what) == true

    private fun look(ctx: Context) {
        val shizuku = like == null && runCatching { rikka.shizuku.Shizuku.pingBinder() }.getOrDefault(false)
        facts = like?.let { Facts(it.files, it.folder, it.access || it.shizuku, it.maker, it.home, it.cocoon != null, it.shizuku) } ?: Facts(
            mayReadGames(), BuildConfig.PICTURES && FOLDERLESS !in Store.settings.setupPicks || Prefs.hasGamesFolder(ctx),
            !Shell.ready() && (OwnAccess.offered == true || shizuku),
            MonitorDevice.maker(ctx), HomeMode.isDefault(ctx), cocoon != null, shizuku,
        )
        like?.let { cocoon = it.cocoon } ?: findCocoon()
    }

    private var answered by mutableStateOf<Set<Step>>(emptySet())

    /** The steps there are for this handheld now. One already answered stays while the setup is open. */
    val steps: List<Step> get() = facts?.let { f -> stepsFor(f.files, f.folder, f.access, f.maker != null, f.home, answered, f.cocoon) }.orEmpty()
        .filter { it != Step.Emulators || step == it || !nothingToGet }

    internal fun stepsFor(files: Boolean, folder: Boolean, access: Boolean, panel: Boolean, home: Boolean, answered: Set<Step> = emptySet(), cocoon: Boolean = false): List<Step> = Step.entries.filter { s ->
        s in answered || when (s) {
            Step.Files -> !files
            Step.Folder -> files && !folder
            // There is no home to dress and nothing to fetch for before Tandem may read the games.
            Step.Home, Step.Covers, Step.Emulators -> files
            Step.Cocoon -> files && cocoon
            Step.Resume -> access
            Step.Panel -> panel
            Step.HomeScreen -> !home
        }
    }

    /** The questions as the row of dashes counts them, and where the one on show is in it. */
    val dots: List<Int> get() = (steps + listOfNotNull(step)).map { it.dot }.distinct().sorted()

    /** How many questions are left from where it was put off. */
    fun left(ctx: Context): Int {
        if (facts == null) look(ctx)
        val from = Store.settings.setupAt?.let(::stepOf) ?: return 0
        return steps.filter { it >= from }.distinctBy { it.dot }.size.coerceAtLeast(1)
    }

    internal fun stepOf(name: String): Step? = Step.entries.firstOrNull { it.name == name }

    // ---- opening and leaving

    /** As Tandem starts: a new one gets the opening first; one closed half way goes on where it was. */
    fun start(ctx: Context) {
        val s = Store.settings
        if (!s.welcomeDone) ScanWatch.on = true
        // The pictures build started again after it was killed: still the handheld it was asked to be.
        if (BuildConfig.PICTURES && BARE in s.setupPicks) like = Like(bare = true, maker = MonitorDevice.maker(ctx))
        if (COVERS in s.setupPicks && mayReadGames()) covers()
        when {
            !s.welcomeDone && s.setupAt == null -> first(ctx)
            !s.welcomeDone -> begin(ctx, stepOf(s.setupAt.orEmpty()))
            // Set up long ago, but Android took the access away (or a backup came to a new handheld): only that is asked.
            s.setupAt == null && (!mayReadGames() || !Prefs.hasGamesFolder(ctx) && !BuildConfig.PICTURES) -> { gamesOnly = true; begin(ctx, null) }
        }
    }

    /** It stands ready under the opening, and nobody has seen it yet. */
    private var unseen = false

    /** The opening, and the first question put together under it. */
    internal fun first(ctx: Context) = Opening.begin(ctx, ready = { under(ctx) }) { uncover(ctx) }

    internal fun under(ctx: Context) { unseen = true; begin(ctx, null) }

    internal fun uncover(ctx: Context) {
        val s = step.takeIf { unseen }
        unseen = false
        // Written down only now: closed on the opening, Tandem begins with it again.
        if (s != null) note(s) else begin(ctx, null)
    }

    /** Only the questions about the games. */
    private var gamesOnly = false

    /** Goes on from [from], or the first step there is. */
    fun begin(ctx: Context, from: Step?) {
        if (!Opening.on) unseen = false
        ScanWatch.on = true
        look(ctx)
        // What the handheld has of its own is asked off the main thread; its step is there by the time it is its turn.
        if (like == null) Thread({
            runCatching { OwnAccess.look() }
            runCatching { picks() }
            runCatching { known = io.github.zahakj.tandem.Platforms.all(ctx) }
            android.os.Handler(android.os.Looper.getMainLooper()).post { Opening.afterLight { if (open) look(ctx) } }
        }, "tandem-setup-look").start()
        answered = emptySet()
        chosen = if (again) emptyMap() else Store.settings.setupPicks - COVERS - BARE - LOCKED - FOLDERLESS
        way = 1
        val first = steps.firstOrNull { from == null || it >= from || it.dot == from.dot }
        if (first == null) finish() else show(first)
    }

    /** From Settings: its questions once more. */
    fun runAgain(ctx: Context) { again = true; gamesOnly = false; home(); begin(ctx, null) }

    /** From the home's line or Start. */
    fun goOn(ctx: Context) { again = false; gamesOnly = Store.settings.setupAt == null; home(); begin(ctx, Store.settings.setupAt?.let(::stepOf)) }

    private fun home() { while (Nav.back()) Unit; if (Nav.route != Route.Home) Nav.replace(Route.Home) }

    private fun show(s: Step) {
        if (s != Step.Home) dropTry()
        // The covers come in on the home's own games: where they lie is still asked.
        HomeTravel.watching = s == Step.Home || s == Step.Covers
        if (!HomeTravel.watching) HomeTravel.spots.clear()
        choosing = null
        others = emptyList()
        reading = null
        pressed = false
        step = s
        away = false
        allowing = false
        installs = true
        at = when (s) {
            Step.Emulators -> (count - 1).coerceAtLeast(0).also { early = it == 0 }
            // The panel that opens now, so A changes nothing.
            Step.Panel -> panels().indexOf(PanelChoices.of(MonitorLink.settings, kind, maker)).coerceAtLeast(0)
            else -> 0
        }
        if (s == Step.Home) beginTry()
        if (s == Step.Folder) { ScanWatch.on = true; LibraryScan.ensureLoaded(Tx.context) }
        if (!unseen) note(s)
    }

    /** Where it is. Only a setup that was never finished is written down: run again, it leaves no trace. */
    private fun note(s: Step) {
        if (!again && !gamesOnly && Store.settings.setupAt != s.name) Store.updateSettings { it.copy(setupAt = s.name) }
    }

    /** On to the next question, or the end. */
    fun next() {
        val s = step ?: return
        // Asked and answered: it never comes over by itself afterwards.
        if (s == Step.Cocoon) Store.updateSettings { it.copy(cocoonSetupDone = true) }
        answered = answered + s
        look(Tx.context)
        way = 1
        val to = steps.firstOrNull { it > s && (!gamesOnly || it <= Step.Folder) }
        if (to == null) finish() else show(to)
    }

    /** B: out of a system's list, the question before, or (on the first) out for now. */
    fun back() {
        val s = step ?: return
        Sounds.back()
        if (reading != null) { reading = null; way = -1; return }
        if (allowing) { allowing = false; at = count - 1; return }
        choosing?.let { c -> choosing = null; at = c.coerceIn(0, rows().size); return }
        if (others.isNotEmpty()) { others = emptyList(); at = 0; return }
        // Access that was given isn't asked for again.
        val to = steps.lastOrNull { it < s && !(it == Step.Files && facts?.files == true) }
        way = -1
        if (to != null) show(to) else if (again) leave() else later()
    }

    /** Start: out for now. The home says how much is left. */
    fun later() {
        val s = step ?: return
        if (!again && !gamesOnly) {
            over(s.name)
            val ctx = Tx.context
            Toasts.show(Tx.s(R.string.start_finish) + " · " + Tx.p(R.plurals.start_left, left(ctx)), 6000, Toasts.Action(Tx.s(R.string.start_go_on)) { goOn(ctx) })
        }
        leave()
    }

    private fun finish() {
        Sounds.confirm()
        // Without the games there is still something to ask.
        if (!again && !gamesOnly) over(if (facts?.files != true) Step.Files.name else if (facts?.folder != true) Step.Folder.name else null)
        leave()
    }

    /** The setup is over ([left] null) or put off. What's new counts as read: this was a new Tandem's tour. */
    private fun over(left: String?) = Store.updateSettings {
        it.copy(welcomeDone = true, setupAt = left, setupPicks = if (left == null) it.setupPicks.filterKeys { k -> k == COVERS } else it.setupPicks, whatsNewSeen = it.whatsNewSeen ?: WhatsNewRules.minorOf(BuildConfig.VERSION_NAME))
    }

    private fun leave() {
        val end: () -> Unit = {
            dropTry()
            ScanWatch.on = false; ScanWatch.clear()
            HomeTravel.watching = false; HomeTravel.spots.clear()
            step = null
            again = false
            gamesOnly = false
            answered = emptySet()
            chosen = emptyMap()
            had = null
            Nav.focusTick++
        }
        // On one screen the home takes all of it again: that is a new arrangement, faded to once it is drawn.
        if (!ScreenRoles.oneScreen || Opening.still) { end(); return }
        if (leaving) return
        leaving = true
        scope.launch(AndroidUiDispatcher.Main) { try { if (!ThemeFade.run(end, 360, art = false, through = true)) end() } finally { leaving = false } }
    }
    private var leaving = false

    /** Tandem is in front again, perhaps from Android's own question. */
    internal fun resumed(ctx: Context) {
        if (!open) return
        val had = facts
        look(ctx)
        if (step == Step.Files && facts?.files == true && had?.files != true) next()
        else if (step == Step.HomeScreen && facts?.home == true && had?.home != true) next()
        else if (away) { away = false; next() }
        else if (allowing && ctx.packageManager.canRequestPackageInstalls()) { allowing = false; get(ctx, wanted()) }
    }

    /** Android's Home question was answered, either way. */
    internal fun homeAnswered() { look(Tx.context); if (step == Step.HomeScreen) next() }

    /** The folder was confirmed. */
    internal fun folderIn(ctx: Context) { look(ctx); if (step == Step.Folder) next() }

    // ---- the answers

    /** How many answers there are under each other now. */
    internal val count: Int
        get() = when (step) {
            Step.Panel -> panels().size
            Step.Emulators -> if (allowing) 2 else choosing?.let { options(it).size + 1 } ?: if (others.isNotEmpty()) others.size + 1 else rows().size + 1
            null, Step.Home -> 0
            Step.Resume -> if (shizukuToo) 3 else 2
            Step.Folder -> if (hasRoms) 2 else 1
            else -> 2
        }

    /** Y goes on without an answer where "Not now" isn't one of them. */
    internal val canSkip: Boolean get() = when (step) {
        Step.Folder, Step.Panel -> true
        Step.Emulators -> !allowing && choosing == null && others.isEmpty() && rows().isNotEmpty()
        else -> false
    }

    /** All that the handheld's own access allows is read in place of the question: how far down it. Null while it isn't. */
    internal var reading by mutableStateOf<Int?>(null)
        private set
    /** Y has that list where the handheld's own access is what is asked about. */
    internal val canRead: Boolean get() = step == Step.Resume && ownAccess && reading == null
    internal fun read() { if (canRead) { Sounds.page(); pressed = false; way = 1; reading = 0 } }

    /** The answer [i] is taken. */
    fun take(ctx: Context, i: Int = at) {
        // Over the list there is no answer to give.
        if (reading != null) { back(); return }
        at = i
        when (step) {
            Step.Files -> if (i == 0) allowFiles(ctx) else skip()
            Step.Cocoon -> if (i == 0) bringCocoon(ctx) else skip()
            Step.Folder -> { Sounds.confirm(); pickFolder?.invoke(i == 0 && hasRoms) }
            Step.Home -> keepTry(ctx)
            Step.Covers -> if (i == 0) { Sounds.confirm(); covers(); next() } else skip()
            Step.Emulators -> emulators(ctx, i)
            Step.Resume -> {
                // Asked here with what it gives: What's new doesn't tell it again.
                if (ownAccess) io.github.zahakj.tandem.ui.AccessOffer.done(ctx)
                if (i < count - 1) { Sounds.confirm(); allowAccess(ctx, shizuku = i == 1 || !ownAccess) } else skip()
            }
            Step.Panel -> panel(ctx, panels().getOrNull(i) ?: return)
            Step.HomeScreen -> if (i == 0) { Sounds.confirm(); askHome(ctx) } else skip()
            null -> Unit
        }
    }

    /** There is a folder named ROMs to offer; without one the player picks. */
    internal val hasRoms: Boolean get() = like != null || io.github.zahakj.tandem.Library.romsDir.isDirectory

    /** Y or "Not now". */
    fun skip() { if (!open) return; Sounds.page(); next() }

    private fun allowFiles(ctx: Context) {
        Sounds.confirm()
        if (kept("files")) return // tx-ok: an id
        val own = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        if (runCatching { ctx.startActivity(own) }.isFailure) runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
    }

    private fun askHome(ctx: Context) {
        if (kept("home")) { next(); return } // tx-ok: an id
        val roles = ctx.getSystemService(RoleManager::class.java)
        val ask = roles?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) }?.createRequestRoleIntent(RoleManager.ROLE_HOME)
        val asked = ask != null && runCatching { askHome!!(ask) }.isSuccess
        if (!asked) { HomeMode.openHomeSettings(ctx); next() }
    }

    /** The handheld's own access is what would be turned on (else Shizuku's). */
    internal val ownAccess: Boolean get() = like?.access ?: (OwnAccess.offered == true && OwnAccess.state != HandheldState.Silent && OwnAccess.state != HandheldState.Refused)

    /** Both are there: Shizuku is an answer of its own. */
    internal val shizukuToo: Boolean get() = ownAccess && facts?.shizuku == true

    private fun allowAccess(ctx: Context, shizuku: Boolean) {
        if (kept("access")) { next(); return } // tx-ok: an id
        if (!shizuku) { turnOnHandheld(ctx); next(); return }
        if (Access.way(ctx) != null) Access.choose(ctx, Access.Way.Shizuku)
        away = runCatching { rikka.shizuku.Shizuku.pingBinder() }.getOrDefault(false) && !Shell.shizuku()
        askShizuku()
        if (!away) next()
    }

    // ---- Cocoon

    /** What Cocoon left: its newest backup, or the theme pack put in last. */
    class Cocoon(val backup: java.io.File?, val pack: ThemeSpec?)

    /** Null while nothing is found. */
    internal var cocoon by mutableStateOf<Cocoon?>(null)
        private set
    private var searching = false

    private fun findCocoon() {
        if (cocoon != null || searching || !mayReadGames() || (Store.settings.cocoonSetupDone && !again)) return
        searching = true
        scope.launch {
            val backup = withContext(Dispatchers.IO) { runCatching { CocoonSetup.newestBackup() }.getOrNull() }
            val pack = ThemePacks.newestCocoonPack()?.spec
            searching = false
            if (backup != null || pack != null) { cocoon = Cocoon(backup, pack); if (open) look(Tx.context) }
        }
    }

    private fun bringCocoon(ctx: Context) {
        val c = cocoon ?: return
        Sounds.confirm()
        if (c.backup == null) { c.pack?.let { applyTheme(it.id) }; next(); return }
        if (CocoonSetup.busy) return
        CocoonSetup.run(ctx, quiet = true) { if (step == Step.Cocoon) next() }
    }

    // ---- covers

    private var covering: Job? = null

    /** The covers were asked for and wait for the games to be read. */
    internal var coversDue by mutableStateOf(false)
        private set

    /** Written down until they are in: Tandem closed on the way goes on with those still missing as it starts again. */
    private fun covers() {
        if (kept("covers")) return // tx-ok: an id
        if (Scraper.running || covering?.isActive == true) return
        coversDue = true
        noteCovers(true)
        covering = scope.launch {
            snapshotFlow { Libraries.all != null && !LibraryScan.scanning }.first { it }
            Scraper.start(ScrapeScope.All, Scraper.options(ScrapeMode.Missing).copy(downloadLaunchBox = true))
            coversDue = false
            snapshotFlow { Scraper.running }.first { !it }
            noteCovers(false)
        }
    }

    private fun noteCovers(due: Boolean) {
        if (due != COVERS in Store.settings.setupPicks) Store.updateSettings { it.copy(setupPicks = if (due) it.setupPicks + (COVERS to "due") else it.setupPicks - COVERS) }
    }
    private const val COVERS = "covers:" // tx-ok: not a system

    // ---- emulators

    /** The row whose emulators are listed. */
    var choosing by mutableStateOf<Int?>(null)
        private set

    /** What [system]'s tile says under it while the emulators are asked about: the one it would get. */
    internal fun captionOf(system: String): String? = rows().firstOrNull { r -> r.systems.any { it.id == system } }?.let { chosenFor(it)?.name ?: Tx.s(R.string.start_none) }

    /** The emulator chosen here for a system ([EmulatorPicks.NONE]: none). */
    private var chosen by mutableStateOf<Map<String, String>>(emptyMap())

    /** Android has yet to be asked whether Tandem may install apps. */
    var allowing by mutableStateOf(false)
        private set

    /** Those Tandem can't fetch itself, each to be opened where it is. */
    var others by mutableStateOf<List<GetItem>>(emptyList())
        private set

    private var picks: Pair<EmulatorPicks, Handheld>? = null
    private var need: Pair<Any?, List<Platform>>? = null
    private var grouped: Pair<List<Platform>, List<EmulatorChoice>>? = null

    /** The games are read and each system has what plays it. */
    internal val nothingToGet: Boolean get() = picks != null && Libraries.all != null && !LibraryScan.scanning && systems().isEmpty()

    @Synchronized private fun picks(): Pair<EmulatorPicks, Handheld> = picks ?: Tx.context.let { ctx -> (EmulatorPicks.load(ctx) to handheld(ctx)).also { picks = it } }

    /** Every system there is, read off the main thread; and those the scan has found games of so far. */
    private var known: List<Platform> = emptyList()
    private var heard by mutableStateOf<List<Platform>>(emptyList())
    private var had: Pair<Any?, List<Platform>>? = null

    /** The player's systems with games: as they are found, then the library's own. */
    internal fun withGames(): List<Platform> {
        val libs = Libraries.all
        if (libs == null || LibraryScan.scanning && heard.size > libs.count { it.games.isNotEmpty() }) return heard
        had?.let { if (it.first === libs) return it.second }
        return libs.filter { it.games.isNotEmpty() }.map { it.platform }.also { had = libs to it }
    }

    /** Follows a running scan while the setup is open. */
    internal suspend fun follow() {
        while (true) {
            if (LibraryScan.scanning || Libraries.all == null) {
                val now = ScanWatch.now()
                if (now.size != heard.size) heard = known.filter { now[it.id] != null }
            }
            delay(300)
        }
    }

    /** More rows came in over the last one: whoever stood on it still does. */
    internal fun grown(was: Int, now: Int) {
        if (step == Step.Emulators && choosing == null && !allowing && others.isEmpty() && (at == was - 1 || early) && now > 1) { at = now - 1; early = false }
    }
    /** The emulators were asked about before any system was known: the highlight goes to the last row once there are some. */
    private var early = false

    private fun asked(p: Platform) = seen(p)?.let { if (like?.bare == true) it.copy(ready = false) else it }

    /** The player's systems nothing installed plays and Tandem knows an emulator for. */
    fun systems(): List<Platform> {
        val key = withGames() to Emulators.installed
        need?.let { if (it.first == key) return it.second }
        val (p, on) = picks()
        return key.first
            .filter { s -> asked(s)?.let { !it.ready && p.options(it, on).isNotEmpty() } == true }.also { need = key to it }
    }

    /** The rows, in the order of the player's library. */
    internal fun rows(): List<EmulatorChoice> {
        val all = systems()
        grouped?.let { if (it.first === all) return it.second }
        val (p, on) = picks()
        val out = emulatorChoices(all.map { s -> s to asked(s)?.let { p.options(it, on) }.orEmpty() })
        grouped = all to out
        return out
    }

    internal fun options(row: Int): List<EmulatorApp> = rows().getOrNull(row)?.options.orEmpty()

    fun fit(a: EmulatorApp): Fit = picks().let { (p, on) -> p.fit(a, on) }

    /** What [system] would get now; null for none. One too heavy for the handheld is never chosen for the player. */
    internal fun chosenFor(r: EmulatorChoice): EmulatorApp? {
        val id = chosen[r.systems.first().id] ?: return r.options.firstOrNull { fit(it) != Fit.Heavy }
        return r.options.firstOrNull { it.id == id }
    }

    /** [row] gets its [i]th emulator, or none past the last. */
    internal fun choose(row: Int, i: Int) {
        val r = rows().getOrNull(row) ?: return
        val id = r.options.getOrNull(i)?.id ?: EmulatorPicks.NONE
        chosen = chosen + r.systems.map { it.id to id }
        if (!again && !gamesOnly) Store.updateSettings { it.copy(setupPicks = it.setupPicks.filterKeys { k -> k == COVERS || k == BARE } + chosen) }
    }

    /** The place of [row]'s choice in its list; None is the last. */
    internal fun placeOf(row: Int): Int = rows().getOrNull(row)?.let { r -> r.options.indexOf(chosenFor(r)).let { if (it < 0) r.options.size else it } } ?: 0

    /** The size of its file as it was last checked; 0 where Tandem doesn't fetch it. */
    fun bytes(a: EmulatorApp): Long = if (EmulatorGets.via(a) != GetVia.Tandem) 0 else EmulatorFiles.checked(a.from, picks().second)?.size ?: 0

    /** One entry for each emulator, with the systems it is for. */
    fun wanted(): List<Pick> = rows().mapNotNull { r -> chosenFor(r)?.let { it to r.systems.map { s -> s.id } } }.groupBy({ it.first }, { it.second }).map { (a, ids) -> Pick(a, ids.flatten()) }

    private fun emulators(ctx: Context, i: Int) {
        val c = choosing
        when {
            allowing -> if (i == 0) { Sounds.confirm(); if (!kept("installs")) EmulatorGets.allow(ctx) } else skip() // tx-ok: an id
            c != null -> { Sounds.confirm(); choose(c, i); choosing = null; at = c }
            others.isNotEmpty() -> others.getOrNull(i)?.let { Sounds.confirm(); if (!kept("page")) EmulatorGets.openPlace(ctx, it) } ?: skip() // tx-ok: an id
            // Download, under the systems; the only answer while there is nothing to get.
            i >= rows().size -> { val w = wanted(); if (w.isEmpty()) skip() else { Sounds.confirm(); get(ctx, w) } }
            else -> { Sounds.confirm(); choosing = i; at = placeOf(i) }
        }
    }

    /** Asked for: the newest files are looked up and fetched behind the questions that follow. */
    private fun get(ctx: Context, w: List<Pick>) {
        val app = ctx.applicationContext
        if (w.any { EmulatorGets.via(it.app) == GetVia.Tandem } && !app.packageManager.canRequestPackageInstalls()) { allowing = true; at = 0; return }
        if (kept("emulators")) { next(); return } // tx-ok: an id
        val (mine, elsewhere) = w.partition { EmulatorGets.via(it.app) == GetVia.Tandem }
        if (mine.isNotEmpty()) scope.launch {
            EmulatorGets.look(app, mine)
            // Yes was said to these, by name and size, with the press: nothing is asked twice.
            withTimeoutOrNull(60_000) { snapshotFlow { EmulatorGets.offer != null || !EmulatorGets.looking }.first { it } }
            if (EmulatorGets.offer != null) EmulatorGets.start(app, anyway = false)
        }
        if (elsewhere.isEmpty()) next()
        else { others = elsewhere.map { GetItem(it.app, it.systems, EmulatorGets.via(it.app), null) }; at = 0 }
    }

    /** An emulator's name by its id. */
    internal fun nameOf(id: String): String = picks().first.app(id)?.name.orEmpty()

    /** Shown asleep on the home: a system with games and nothing installed to play them. It wakes once Android has put one in. */
    fun asleep(system: String): Boolean = step.let { it != null && it >= Step.Emulators } && systems().any { it.id == system }

    // ---- the panel

    val maker: Maker? get() = facts?.maker

    private val kind: DeviceKind get() = if (maker == Maker.Ayn) DeviceKind.Thor else DeviceKind.Retroid

    fun panels(): List<PanelChoice> {
        val m = maker ?: return emptyList()
        return PanelChoices.offered(m, own = m == Maker.Ayn || Shell.ready())
    }

    private fun panel(ctx: Context, c: PanelChoice) {
        // The button just picked is still being switched on.
        if (OneYesAsk.waits()) return
        Sounds.confirm()
        if (kept("panel")) { next(); return } // tx-ok: an id
        if (PanelChoices.choose(MonitorLink.settings, c, kind) != null) { MonitorLink.update(ctx) { PanelChoices.choose(it, c, kind) ?: it }; OneYesAsk.quiet(ctx, *panelNeeds(kind)); next(); return }
        // A handheld whose own button isn't Tandem's to have: the next button pressed is the one.
        MonitorKeyPick.open { key ->
            MonitorLink.update(ctx) { PanelChoices.picked(it, c, key) }
            // A picked button needs Tandem's accessibility service to work in games; the handheld's own doesn't.
            // With device access it is on by the time the next question is read; else Android's page, and on from there.
            if (key == null || ControllerHomeService.enabled(ctx)) { OneYesAsk.quiet(ctx, *panelNeeds(kind)); next() }
            else OneYesAsk.go(ctx, *panelNeeds(kind), page = { if (step == Step.Panel) { away = true; openAccessibility(ctx) } }) { if (step == Step.Panel) next() }
        }
    }

    // ---- layout and theme

    /** 0: the layouts are being gone through, 1: the themes. */
    var row by mutableIntStateOf(0)
        private set
    var layout by mutableIntStateOf(0)
        private set
    var theme by mutableIntStateOf(0)
        private set

    val layouts: List<LookPreset> get() = listOf("cocoon", "cozy", "orbit", "minimal").mapNotNull(Presets::byId)

    /** Tandem's own themes, with the player's newest theme pack before them. */
    val themes: List<ThemeSpec> get() = listOfNotNull(ThemePacks.newestCocoonPack()?.spec) + BuiltInThemes.list

    /** What the home was before anything was tried on it, and what was highlighted for it. */
    private class Before(val look: Look, val layout: Int, val theme: Int)
    private var before: Before? = null
    private var trying: Job? = null
    private var tick by mutableIntStateOf(0)

    private var lettingGo: Job? = null

    private fun beginTry() {
        val look = Store.allSettings.look
        row = 0
        // One the row doesn't have (Stage, say, set up again) leaves the home as it is until another is highlighted.
        layout = layouts.indexOfFirst { it.layout == look.homeLayout }.coerceAtLeast(0)
        theme = themes.indexOfFirst { it.id == Themes.live.id }.coerceAtLeast(0)
        before = Before(look, layout, theme)
        // The home is looked at from its start.
        FocusMemory.forget(Route.Home.key)
        Nav.focusTick++
        themeShown = theme
        HomeTravel.watching = true
        trying?.cancel()
        lettingGo?.cancel()
        trying = scope.launch(AndroidUiDispatcher.Main) {
            var last = tick
            var going: Job? = null
            // Once the home has come to rest, the other layouts are composed ahead one by one: putting one on then only places it.
            launch {
                delay(700)
                val all = layouts.map { it.layout }.toSet()
                for (id in all) if (id != Store.settings.look.homeLayout) { while (HomeTravel.on || ThemeFade.busy) delay(100); LayoutWarm.warm(id, all); delay(350) }
            }
            while (true) {
                snapshotFlow { tick }.first { it != last }
                // Once the highlight has rested a moment: holding the D-pad only moves it.
                do { last = tick; delay(REST) } while (last != tick)
                going?.cancelAndJoin()
                going = launch(start = CoroutineStart.UNDISPATCHED) { put() }
            }
        }
    }

    /** By then the highlight stands still too: what a new home needs in its first frame is never seen as a hitch. */
    private const val REST = 130L
    internal const val BARE = "bare:"
    /** The pictures build without access to the games, as Tandem is when it is new. */
    internal const val LOCKED = "locked:"
    internal const val FOLDERLESS = "folderless:"

    private fun tried(b: Before): Look {
        val l = if (layout == b.layout) b.look else b.look.copy(homeLayout = layouts[layout].layout)
        return if (theme == b.theme) l else themeWorn(l, themes[theme].id)
    }

    /** The highlighted layout and theme on the home, in one fade between two finished pictures. Nothing is saved. */
    private suspend fun put() {
        val b = before ?: return
        while (ThemeFade.busy) delay(16)
        if (before !== b || tried(b) == Store.allSettings.look) return
        val other = layout != layouts.indexOfFirst { it.layout == Store.allSettings.look.homeLayout }
        val change = {
            if (before === b) {
                // Another layout is seen from its start, not from wherever the highlight fell.
                if (other) FocusMemory.forget(Route.Home.key)
                Store.previewSettings { it.copy(look = tried(b)) }
            }
        }
        when {
            Opening.still -> change()
            // Another layout: its tiles go to their places. Another theme: both screens fade into it.
            theme == themeShown -> { layoutOff(); if (!HomeTravel.run(change)) change() }
            else -> { HomeTravel.stop(); themeShown = theme; if (!ThemeFade.run(change, 280, art = true)) change() }
        }
    }

    /** The theme on the home now. */
    private var themeShown = 0
    /** The one going off stays composed too, for the way back. */
    private fun layoutOff() = LayoutWarm.keep(Store.settings.look.homeLayout)

    /** Everything as it was before the tries. */
    private fun dropTry() {
        trying?.cancel(); trying = null
        HomeTravel.stop()
        lettingGo?.cancel()
        lettingGo = scope.launch(AndroidUiDispatcher.Main) { LayoutWarm.letGo() }
        val b = before ?: return
        before = null
        if (Store.allSettings.look != b.look) Store.previewSettings { it.copy(look = b.look) }
    }

    /** A: what is highlighted stays. A layout comes with what suits it; what wasn't changed is left as the player has it. */
    private fun keepTry(ctx: Context) {
        val b = before ?: return
        Sounds.confirm()
        val p = layouts[layout].takeIf { layout != b.layout }
        val t = themes[theme].id.takeIf { theme != b.theme }
        dropTry()
        if (p != null) Presets.applyQuietly(ctx, p)
        if (t != null) applyTheme(t)
        next()
    }

    /** How many cards stand beside each other: all of them, or a block beside the home on one screen. */
    internal var acrossLayouts = 4
    internal var acrossThemes = 6

    /** A layout ([r] 0) or theme is highlighted. */
    internal fun pick(r: Int, i: Int) {
        val moved = r != row || i != (if (r == 0) layout else theme)
        row = r
        if (r == 0) layout = i else theme = i
        if (moved) { Sounds.move(); tick++ }
    }

    // ---- the buttons

    /** Something of Tandem's own lies over the setup and has the buttons. */
    internal val aside: Boolean get() = MonitorKeyPick.showing || Opening.on || leaving || Confirm.request != null

    private var taken = 0

    /** Every key while a question is up, in the frame of the press, whatever still moves. */
    fun onKey(ctx: Context, code: Int, down: Boolean, repeat: Int): Boolean {
        // The end of the press that closed the setup is not the home's.
        if (!down && code == taken) { taken = 0; if (!open) return true }
        if (!open || aside) return false
        if (down) taken = code
        when (code) {
            // Taken as it is let go, so the row is seen pressed; an A held since the question before does nothing.
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE ->
                if (down) { if (repeat == 0) pressed = true } else if (pressed) { pressed = false; take(ctx) }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (down && repeat == 0) back()
            KeyEvent.KEYCODE_DPAD_UP -> if (down) move(0, -1)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) move(0, 1)
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) move(-1, 0)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) move(1, 0)
            else -> return false
        }
        return true
    }

    private fun move(x: Int, y: Int) {
        pressed = false
        reading?.let { reading = (it + y).coerceIn(0, io.github.zahakj.tandem.ui.allows.lastIndex); return }
        val dx = if (Lang.layoutDirection == LayoutDirection.Rtl) -x else x
        if (step == Step.Home) {
            val i = if (row == 0) layout else theme
            val n = if (row == 0) layouts.size else themes.size
            val across = if (row == 0) acrossLayouts else acrossThemes
            when {
                y == 0 -> pick(row, (i + dx).coerceIn(0, n - 1))
                // Within a block of cards first (one screen), then to the other one.
                i + y * across in 0 until n -> pick(row, i + y * across)
                y > 0 && i / across < (n - 1) / across -> pick(row, n - 1)
                (row + y) in 0..1 -> { row += y; Sounds.move() }
            }
            return
        }
        // Left and right change a row's emulator where it stands.
        if (step == Step.Emulators && dx != 0) {
            if (choosing == null && others.isEmpty() && at < rows().size && rows()[at].options.size > 1) {
                val i = (placeOf(at) + dx).coerceIn(0, rows()[at].options.size)
                if (i != placeOf(at)) { choose(at, i); Sounds.move() }
            }
            return
        }
        val to = (at + y).coerceIn(0, (count - 1).coerceAtLeast(0))
        if (to != at) { at = to; Sounds.move() }
    }
}
