package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.ui.setup.NoGamesYet
import io.github.zahakj.tandem.ui.setup.Opening
import io.github.zahakj.tandem.ui.setup.Setup
import io.github.zahakj.tandem.ui.setup.quietInSetup
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.ActiveHost
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Capture
import io.github.zahakj.tandem.Command
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GroupTarget
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Prefs
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.data.Importer
import io.github.zahakj.tandem.data.ScanCache
import io.github.zahakj.tandem.data.SafeSave
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.text.DateFormat
import java.util.Date

/** Where the user is. Overlays (game menu, search) sit on top of a route. */
sealed interface Route {
    val key: String
    val depth: Int

    data object Home : Route { override val key = "home"; override val depth = 0 }
    data class System(val platformId: String, val folder: String? = null) : Route {
        override val key = "sys:$platformId/${folder.orEmpty()}"
        override val depth = if (folder == null) 1 else 2
    }
    data class Collection(val id: String) : Route { override val key = "col:$id"; override val depth = 1 }
    data object Genres : Route { override val key = "genres"; override val depth = 1 }
    data object Settings : Route { override val key = "settings"; override val depth = 1 }
    data object Systems : Route { override val key = "systems"; override val depth = 2 }
    data object Appearance : Route { override val key = "appearance"; override val depth = 2 }
    data object ThemePacks : Route { override val key = "themepacks"; override val depth = 3 }
    /** Settings › Look & feel › Share my look, and Get a look with the community gallery (LookScreens.kt). */
    data object ShareLook : Route { override val key = "sharelook"; override val depth = 3 }
    data object GetLook : Route { override val key = "getlook"; override val depth = 3 }
    /** Settings › Library & art › Game folders (GameFoldersScreen.kt). */
    data object GameFolders : Route { override val key = "gamefolders"; override val depth = 3 }
    data object Scrape : Route { override val key = "scrape"; override val depth = 2 }
    data object Widgets : Route { override val key = "widgets"; override val depth = 1 }
    /** A page of Settings (see SettingsCatalog.kt); Look & feel is [Appearance]. */
    data class SettingsPage(val id: String) : Route { override val key = "settings:$id"; override val depth = 2 }
    /** Settings › Controls › Buttons › Rebind buttons (RebindScreen.kt). */
    data object Rebind : Route { override val key = "rebind"; override val depth = 3 }
    /** Settings › Screens › Companion & captures › In game: the bottom screen during games (InGameStudio.kt). */
    data object InGame : Route { override val key = "ingame"; override val depth = 3 }
    /** One of the built-in apps (BuiltInApps.kt). */
    data class Tool(val id: String) : Route { override val key = "tool:$id"; override val depth = 1 }
    /** A game's manual or guide, read page by page (ManualReader.kt). */
    data class Manual(val gameKey: String) : Route { override val key = "manual:$gameKey"; override val depth = 2 }
}

object Nav {
    var route by mutableStateOf<Route>(Route.Home)
    private val stack = ArrayDeque<Route>()
    /** The screens B goes back through, and the one on show last. */
    internal val trail: List<Route> get() = stack + route
    var menuFor by mutableStateOf<Game?>(null)
    /** What that game stood on when its menu opened: the menu takes the highlight from it. */
    internal var menuOn = StudioPlan.On.Game
        private set
    var groupMenu by mutableStateOf(false)
    /** What the view menu is about (a system, folder, collection); null for just the view options. */
    var groupTarget by mutableStateOf<GroupTarget?>(null)
    private var searching by mutableStateOf(false)
    var search: Boolean
        get() = searching
        set(value) { if (value != searching) { searching = value; io.github.zahakj.tandem.Selection.popup("search", value) } }
    /** Bumped when an overlay closes, so the screen underneath takes focus back. */
    var focusTick by mutableIntStateOf(0)
    /** Popups owned by features (see PanelGuard); while one is open the app's own buttons stay quiet. */
    var openPanels by mutableIntStateOf(0)
    /** Which way the next same-level change slides: 1 from the right (R1), -1 from the left (L1). */
    var slide = 0
        private set
    /**
     * Which way the last route change moves (1: the new screen comes from the right, -1: from the left). Set before
     * [route] changes, so both the screen arriving and the one leaving read the same direction (see [routeMotion]).
     */
    var dir = 1
        private set
    private var lastGo = 0L

    private fun setRoute(r: Route, slideBy: Int) {
        slide = slideBy
        dir = when {
            r.depth != route.depth -> if (r.depth > route.depth) 1 else -1
            slideBy != 0 -> slideBy
            else -> 1
        }
        if (r != route) io.github.zahakj.tandem.Selection.pageLeaves()
        // The home is kept composed behind other screens, and what it shows behind and beside its highlight (the
        // hero wallpaper, the other screen) follows the selection, which the screen in front moves. Shown again, it
        // starts from what it had, so its first frame is its last one rather than the other screen's leftovers until
        // its highlight (maybe a system bar button, a few frames later) says it again.
        if (route == Route.Home && r != Route.Home) homeSelection = io.github.zahakj.tandem.Selection.keep()
        if (r != route) io.github.zahakj.tandem.Selection.pageOpens()
        if (r != route) Places.routeChanges()
        if (dir > 0) PageFrom.opens(r, route)
        if (r == Route.Home && route != Route.Home) homeSelection?.let { io.github.zahakj.tandem.Selection.restore(it) }
        route = r
    }
    private var homeSelection: io.github.zahakj.tandem.Selection.Kept? = null

    /**
     * Opens [r] on top of the current screen. A second press while the first screen is still sliding in (or a
     * press for the screen already showing) is ignored, so a double A never opens the same place twice.
     */
    fun go(r: Route) {
        val now = SystemClock.uptimeMillis()
        if (r == route || now - lastGo < 350) return
        lastGo = now
        stack.addLast(route)
        TopBarFocus.opened()
        setRoute(r, 0)
    }

    /** [go] without the double-press guard, for code that opens screens in a row (search opening a subpage over its page). */
    fun goNow(r: Route) {
        if (r == route) return
        lastGo = SystemClock.uptimeMillis()
        stack.addLast(route)
        TopBarFocus.opened()
        setRoute(r, 0)
    }

    fun back(): Boolean {
        val r = stack.removeLastOrNull() ?: return false
        // The guard in [go] is against a double A: a new A after going back opens again, however soon.
        lastGo = 0L
        TopBarFocus.wentBack()
        // Back to the Settings tiles from a page (maybe one reached with L1 / R1): that page's tile is highlighted.
        if (r == Route.Settings) SettingsCategories.idOf(route)?.let { FocusMemory.remember(r.key, "cat:" + (SettingsCategories.parentOf(it) ?: it)) }
        setRoute(r, 0)
        // The page left lets the highlight go before the one gone back to asks for it: Android gave it to that one's first item.
        FocusMemory.get(r.key)?.let { FocusMemory.promise(r.key, it, goes = true, here = { route == r && PageFocus.has(r.key, it) }) }
        return true
    }

    fun replace(r: Route, direction: Int = 0) = setRoute(r, direction)

    /** Start: open Settings, or go back to it when already somewhere inside it (Appearance, Systems...), or close it. */
    fun toggleSettings() {
        when {
            route == Route.Settings -> back()
            Route.Settings in stack -> { while (route != Route.Settings && back()) Unit }
            else -> go(Route.Settings)
        }
    }

    /** True inside Settings or a page reached from it (Start goes back there instead of opening the Start panel). */
    val inSettings: Boolean get() = route == Route.Settings || Route.Settings in stack || isSettingsRoute(route)

    fun openMenu(game: Game) {
        // Always open on Play, never on whatever was used last (Reset, Hide...).
        FocusMemory.forget("menu:${game.key}")
        menuOn = HomeExtras.under(game)
        menuFor = game
    }

    fun openGroupMenu(target: GroupTarget?) {
        FocusMemory.forget("groupmenu")
        groupTarget = target
        groupMenu = true
    }

    /** Closes the game and view menus only (search, if open underneath, stays). */
    fun closeMenus() { menuFor = null; groupMenu = false; focusTick++ }

    fun closeOverlays() { menuFor = null; groupMenu = false; search = false; focusTick++ }

    /** True while any popup is showing (game menu, view menu, search, keyboard, feature panels, a launch). */
    val overlayOpen: Boolean get() = hasOverlay()

    fun hasOverlay(ignoredPanels: Int = 0): Boolean =
        menuFor != null || groupMenu || search || TextEntry.request != null || GameEditor.isOpen ||
            Confirm.request != null || RowOffer.open || DeleteGame.request != null || ArchiveGame.open || Panels.anyOpen || openPanels > ignoredPanels || LaunchFx.busy || SettingsSearch.open || io.github.zahakj.tandem.ui.setup.Setup.open ||
            io.github.zahakj.tandem.ui.whatsnew.WhatsNew.open
}

object Toasts {
    const val DEFAULT_MS = 2800L
    var message by mutableStateOf<String?>(null)
    // State, not a plain Int: the same text shown twice must still restart the timer that puts it away.
    private var serial by io.github.zahakj.tandem.data.mutableIntStateOf(0)
    /** How long the current message stays up. */
    var shownMs = DEFAULT_MS
        private set
    /** What Select (or a tap on the toast) does while it shows, like Undo; null for most toasts. */
    var action by mutableStateOf<Action?>(null)
        private set
    /** A picture shown beside Pip (an achievement's icon); null for most toasts. */
    var icon by mutableStateOf<String?>(null)
        private set

    class Action(val label: String, val run: () -> Unit)

    /** It says how big the icons are now: on the icon grid it stands where the highlighted one's name is, clear of the zoom's own buttons, and it goes as soon as something opens. */
    var zoom by mutableStateOf(false)
        private set

    /** The current toast makes no sound of its own: the action it reports already made its cue (SoundCues). */
    var quiet = false
        private set

    /**
     * [ms]: longer for a prompt that must stay up exactly as long as what it asks for (see PressTwice). [quiet]: the
     * action already made its sound when it was pressed (closing a game), so the toast saying it's done doesn't pop.
     */
    fun show(text: String, ms: Long = DEFAULT_MS, action: Action? = null, icon: String? = null, quiet: Boolean = false, zoom: Boolean = false) {
        message = text; shownMs = ms; this.action = action; this.icon = icon; this.quiet = quiet; this.zoom = zoom; serial++
    }

    /** Runs the toast's action once, and puts the toast away. */
    fun act() {
        val a = action ?: return
        action = null
        message = null
        a.run()
    }

    val id get() = serial
}

/** Bumped when Shizuku starts, stops or answers a permission request, so rows showing its state refresh. */
object ShizukuWatch {
    var version by mutableIntStateOf(0)
}

@Composable
fun TandemApp(activity: MainActivity) {
    GameSoundbiteEffect(activity)
    DisposableEffect(Unit) {
        val bump = { ShizukuWatch.version++ }
        val onResult = Shizuku.OnRequestPermissionResultListener { _, _ -> bump() }
        val onBinder = Shizuku.OnBinderReceivedListener { bump() }
        val onDead = Shizuku.OnBinderDeadListener { bump() }
        runCatching {
            Shizuku.addRequestPermissionResultListener(onResult)
            Shizuku.addBinderReceivedListenerSticky(onBinder)
            Shizuku.addBinderDeadListener(onDead)
        }
        onDispose {
            runCatching {
                Shizuku.removeRequestPermissionResultListener(onResult)
                Shizuku.removeBinderReceivedListener(onBinder)
                Shizuku.removeBinderDeadListener(onDead)
            }
        }
    }
    // Wi-Fi and Bluetooth at a glance (the status pills, the quick tiles): Android calls in while Tandem is started.
    DisposableEffect(activity) {
        var started = false
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> if (!started) { started = true; io.github.zahakj.tandem.RadioLinks.start(activity) }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> if (started) { started = false; io.github.zahakj.tandem.RadioLinks.stop() }
                else -> Unit
            }
        }
        activity.lifecycle.addObserver(obs)
        onDispose {
            activity.lifecycle.removeObserver(obs)
            if (started) io.github.zahakj.tandem.RadioLinks.stop()
        }
    }
    Themes.Driver()
    // Swapped screens: the library is drawn on the bottom screen (BottomScreen.kt) and this one shows the details.
    // The stage stays put through a swap (its wallpaper too); only what's on it changes, with SwapFx's choreography.
    OneHighlight.Rule(!ScreenRoles.libraryOnBottom)
    SwapStage(ScreenSlot.Top) {
        if (ScreenRoles.libraryOnBottom) TandemTheme { BottomContent() } else LibraryRoot(activity)
    }
}

/**
 * True inside the library the bottom-screen home borrows while another app has the top screen (LibraryGuest.kt):
 * the stopped top library still runs its watchers (rescans, Collections), so this copy starts none of its own.
 */
val LocalLibraryGuest = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The library UI: screens, popups, toasts. On the top screen normally, on the bottom one when the screens are swapped. */
@Composable
fun LibraryRoot(activity: MainActivity) {
    val resumes = activity.resumeCount.intValue
    val ctx = LocalContext.current
    val hasFiles = remember(resumes) { mayReadGames() }
    // The wallpaper belongs to the screen (SwapStage), so it doesn't restart when the library moves to the other one.
    TandemTheme {
        Box(Modifier.fillMaxSize()) {
            // Read while the setup still asks for the folder, so the home is there when its question is over.
            if (hasFiles) Main(resumes) else {
                if (!Setup.open && !Opening.on) NoGamesYet()
                // Nothing to load before setup: the startup sequence ends here (StartFlow).
                androidx.compose.runtime.SideEffect { StartFlow.ready() }
            }
            ToastHost()
            SoundCues()
            ThemeOverlay()
        }
    }
}

/** Android lets Tandem read the games: All files access, or a build whose games are all in its own folder (-Ptandem.pictures). */
internal fun mayReadGames(): Boolean = io.github.zahakj.tandem.BuildConfig.PICTURES && Setup.LOCKED !in Store.settings.setupPicks || Environment.isExternalStorageManager()

/** Whether a library scan is running; only one runs at a time, outside any screen (see [ScanRunner]). */
object LibraryScan {
    var scanning by mutableStateOf(false)
        private set
    private var app: Context? = null
    private val runner = ScanRunner(
        MainScope(),
        onScanning = { scanning = it },
        onError = { android.util.Log.w("Tandem", "Library scan failed", it) },
    ) { announce, onlyIfChanged -> app?.let {
        // A download service Android brought back asks for a scan with nothing read yet.
        withContext(Dispatchers.IO) { io.github.zahakj.tandem.data.Stores.ready(it) }
        scanOnce(it, announce, onlyIfChanged)
    } }

    /** Starts a rescan from anywhere (Settings, menus), with a toast when it's done. */
    fun rescan(ctx: Context) {
        request(ctx, announce = true, onlyIfChanged = false)
    }

    /**
     * Loads the library when nothing has and nothing is loading it (a cold start whose first scan never finished).
     * Safe to call any time (Home, a dead key, the swap check): it does nothing once the library is there.
     */
    fun ensureLoaded(ctx: Context) {
        if (Libraries.all == null && !runner.running) request(ctx, announce = false, onlyIfChanged = false)
    }

    /**
     * Cold start, from MainActivity.onCreate: starts loading the library before the first frame is composed (the
     * work runs on Dispatchers.IO). True when a scan cache from an earlier run exists, so the library from it is
     * expected within a moment and the first frame can wait for it (StartFlow).
     */
    fun startEarly(ctx: Context): Boolean {
        if (Libraries.all != null || !mayReadGames() || !Prefs.hasGamesFolder(ctx)) return false
        ensureLoaded(ctx)
        return Store.settings.autoImportDone && java.io.File(ctx.filesDir, "scan-cache.json").isFile
    }

    /** The library from the scan cache with its systems, read on a thread of its own since [prefetch]. */
    @Volatile private var early: java.util.concurrent.FutureTask<Pair<List<io.github.zahakj.tandem.Platform>, List<io.github.zahakj.tandem.PlatformLibrary>>>? = null

    /** What [prefetch] reads, while a pass waits for it. */
    private var awaited: java.util.concurrent.FutureTask<*>? = null

    /** The library [prefetch] put up itself, for the scan's first pass ([scanOnce]) to take as the one shown. */
    private var adopted: List<io.github.zahakj.tandem.PlatformLibrary>? = null

    /**
     * Cold start, first thing in MainActivity.onCreate after the stores it needs: reads the library from the scan cache
     * (the systems list, then the cached folders) on a thread of its own, so it is ready by the time the first frame
     * is composed instead of starting after it, and puts it up at once with an asynchronous message: the held first
     * frame (StartFlow) keeps a traversal pending, whose sync barrier would hold an ordinary message (a coroutine
     * resuming, say) for up to a frame. The first pass of the scan ([scanOnce]) takes it from there.
     */
    fun prefetch(ctx: Context) {
        if (early != null || Libraries.all != null || !mayReadGames() || !Prefs.hasGamesFolder(ctx)) return
        if (!Store.settings.autoImportDone || !java.io.File(ctx.filesDir, "scan-cache.json").isFile) return
        val app = ctx.applicationContext
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        // Beside the scan, on a thread of its own: the library shows with the covers it had, and its presents in their paper.
        val covers = Thread({ io.github.zahakj.tandem.inside.GamePictures.load(app); CoverArts.load(app); NewWrap.load(app) }, "tandem-covers").apply { start() }
        val task = java.util.concurrent.FutureTask {
            io.github.zahakj.tandem.FileChecks.load(app)
            val platforms = io.github.zahakj.tandem.Platforms.load(app)
            platforms to io.github.zahakj.tandem.Library.scan(platforms, quick = true)
        }
        early = task
        Thread({
            task.run()
            val libs = runCatching { task.get().second }.getOrNull() ?: return@Thread
            covers.join()
            main.sendMessageAtFrontOfQueue(android.os.Message.obtain(main) {
                if (libs.isEmpty() || Libraries.all != null || early !== task) return@obtain
                io.github.zahakj.tandem.HiddenFolders.follow(libs)
                Libraries.all = libs
                adopted = libs
            }.apply { isAsynchronous = true })
        }, "tandem-library").start()
    }

    /**
     * What [prefetch] read, as (systems, library, whether [prefetch] already put that library up), once, waiting for
     * it if need be; null when nothing was prefetched or it failed. Main thread.
     */
    internal suspend fun takeEarly(): Triple<List<io.github.zahakj.tandem.Platform>, List<io.github.zahakj.tandem.PlatformLibrary>, Boolean>? {
        val task = early ?: return null
        // A pass before this one waits for it still, and was given up ([ScanRunner]): this one reads for itself, or it and
        // every pass after it would wait too, and no new game would show until Tandem starts again.
        if (awaited === task) { early = null; awaited = null; return null }
        awaited = task
        val read = withContext(Dispatchers.IO) { runCatching { task.get() }.getOrNull() }
        // Given up meanwhile: what is read ahead now, if anything, is another pass's.
        if (awaited !== task) return null
        early = null
        awaited = null
        val up = adopted
        adopted = null
        return read?.let { (p, libs) -> Triple(p, libs, up != null && up === libs && Libraries.all === libs) }
    }

    /** Starts a scan, or queues one more pass after the running one (then null). Main thread. */
    internal fun request(ctx: Context, announce: Boolean, onlyIfChanged: Boolean): kotlinx.coroutines.Job? {
        app = ctx.applicationContext
        val job = runner.request(announce, onlyIfChanged)
        if (job == null && announce) Toasts.show(Tx.s(R.string.home_scan_already))
        return job
    }
}

/**
 * Loads (or reloads) the library, importing existing metadata the first time. With [onlyIfChanged] (coming back to
 * Tandem), the library is only replaced when a folder's contents changed. The scan runs outside the caller
 * ([LibraryScan]): cancelling the caller (its screen went away) only stops the wait, never the scan.
 */
suspend fun reloadLibrary(ctx: Context, announce: Boolean = false, onlyIfChanged: Boolean = false) {
    LibraryScan.request(ctx, announce, onlyIfChanged)?.join()
}

/** The library as the last scan left it, when nothing has read it yet: Android can start Tandem for its screensaver alone. */
internal suspend fun cachedLibrary(ctx: Context) {
    if (Libraries.all != null || !Store.settings.autoImportDone) return
    val cached = withContext(Dispatchers.IO) { io.github.zahakj.tandem.inside.GamePictures.load(ctx); CoverArts.load(ctx); NewWrap.load(ctx); Library.scan(Platforms.load(ctx), quick = true) }
    if (cached.isEmpty() || Libraries.all != null) return
    io.github.zahakj.tandem.HiddenFolders.follow(cached)
    Libraries.all = cached
}

private suspend fun scanOnce(ctx: Context, announce: Boolean, onlyIfChanged: Boolean) {
    if (announce) Toasts.show(Tx.s(R.string.home_scan_looking))
    withContext(Dispatchers.IO) { io.github.zahakj.tandem.inside.GamePictures.load(ctx); CoverArts.load(ctx); NewWrap.load(ctx) }
    // The systems list, loaded once for both passes at startup.
    var platforms: List<io.github.zahakj.tandem.Platform>? = null
    var shown: List<io.github.zahakj.tandem.PlatformLibrary>? = null
    // The library from the scan cache, read since onCreate (LibraryScan.prefetch) and maybe already up.
    val early = LibraryScan.takeEarly()
    if (early != null && early.third) {
        platforms = early.first
        shown = early.second
        // Let the home's arrival play before the scan below competes with it.
        delay(1200)
    } else if (Libraries.all == null && Store.settings.autoImportDone) {
        // Show the library from the last scan straight away; the real scan below then only re-reads changed folders.
        val cached = early?.let { (p, libs) -> platforms = p; libs }
            ?: withContext(Dispatchers.IO) { Library.scan(Platforms.load(ctx).also { platforms = it }, quick = true) }
        if (cached.isNotEmpty() && Libraries.all == null) {
            io.github.zahakj.tandem.HiddenFolders.follow(cached)
            Libraries.all = cached
            shown = cached
            // Let the home's arrival play before the scan below competes with it.
            delay(1200)
        }
    }
    // The games Tandem knew before this scan, for which of its games are new (NewWrap.kt).
    val known = Store.meta
    // While the setup is still open its folders are being chosen: whatever they bring is the first library, not presents.
    val settled = Store.settings.welcomeDone
    val before = ScanCache.generation
    val taking = io.github.zahakj.tandem.data.Taking.turn
    val began = SystemClock.uptimeMillis()
    val libs = withContext(Dispatchers.IO) {
        io.github.zahakj.tandem.FileChecks.load(ctx)
        val all = platforms ?: Platforms.load(ctx)
        // DroidDeck's and GameNative's installed games first (cheap when nothing changed; a change counts as a changed folder).
        io.github.zahakj.tandem.AppLibraries.sync(ctx, all, force = !onlyIfChanged)
        // Over the library just read from the cache, or when a folder changed: what didn't change stays.
        Library.scan(all, keep = onlyIfChanged || shown != null && Libraries.all === shown)
    }
    // How long a scan takes (tools/perf.sh reads it).
    android.util.Log.i("TandemPerf", "scan ${SystemClock.uptimeMillis() - began} ms, changed=${ScanCache.generation != before}")
    if (onlyIfChanged && Libraries.all != null && ScanCache.generation == before) {
        // Back from a game: the ones it stopped short of.
        io.github.zahakj.tandem.inside.GamePictures.request()
        return
    }
    if (shown != null && Libraries.all === shown && ScanCache.generation == before) {
        // No folder changed since the cached library went up: it is the same library, so the home isn't rebuilt.
        io.github.zahakj.tandem.FileChecks.clear()
        io.github.zahakj.tandem.data.DetailsFill.request()
        io.github.zahakj.tandem.data.Taking.resume(ctx)
        io.github.zahakj.tandem.AppLibraries.fillShortcutArt()
        io.github.zahakj.tandem.data.SteamArt.request()
        io.github.zahakj.tandem.inside.GamePictures.request()
        if (announce) Toasts.show(Tx.p(R.plurals.home_scan_found, Collections.visible(shown.flatMap { it.games }).size))
        return
    }
    if (!Store.settings.autoImportDone) {
        val result = withContext(Dispatchers.IO) { Importer.importAll(libs, firstTime = true) }
        Store.updateSettings { it.copy(autoImportDone = true) }
        if (result.games > 0) Toasts.show(Tx.p(R.plurals.home_scan_imported, result.games))
    }
    io.github.zahakj.tandem.FileChecks.clear()
    // A hidden folder that was renamed stays hidden: found again before the new scan is shown.
    io.github.zahakj.tandem.HiddenFolders.follow(libs)
    // Games that weren't there before (not the first library of all, nor a card put back in): the short tune for good news.
    val had = Libraries.all?.flatMapTo(HashSet()) { l -> l.games.filter { it.remote == null }.map { it.key } }
    val seen = known.filterValues { it.firstSeen > 0L }.keys
    if (had != null && libs.any { l -> l.games.any { it.remote == null && it.key !in had && it.key !in seen } }) Music.jingle()
    // In before the library, so a new game is never seen bare first.
    if (had != null) NewWrap.arrived(ctx, libs, had, seen, first = !settled || Libraries.all.orEmpty().none { l -> !l.platform.isApps && l.games.any { it.remote == null } })
    Libraries.all = Library.told(libs)
    io.github.zahakj.tandem.data.Taking.landed(taking)
    // New games (and ones a scrape never reached) get their description from the LaunchBox database on the device.
    io.github.zahakj.tandem.data.DetailsFill.request()
    io.github.zahakj.tandem.data.Taking.resume(ctx)
    io.github.zahakj.tandem.AppLibraries.fillShortcutArt()
    io.github.zahakj.tandem.data.SteamArt.request()
    io.github.zahakj.tandem.inside.GamePictures.request()
    if (announce) Toasts.show(Tx.p(R.plurals.home_scan_found, Collections.visible(libs.flatMap { it.games }).size))
}

/**
 * The commands that mean the same on every screen and in every popup with games in it: what the highlighted game's
 * details offer on the other screen (Read more), and those with no button until the user binds one (Rebind buttons).
 * False for any other.
 */
internal fun itemCommand(b: Button): Boolean {
    when (b) {
        Button.Favourite -> (Selection.current as? Selected.GameItem)?.game?.let { toggleFavorite(it) }
            ?: run { Sounds.error(); Toasts.show(Tx.s(R.string.home_favourite_needs_game)) }
        Button.Screenshot -> Capture.screenshot()
        Button.Clip -> Capture.clip()
        // The highlighted game's whole story, wherever it shows clipped (StoryBox.kt).
        Button.Story -> StoryReader.openSelected()
        else -> return false
    }
    return true
}

/** Says once that the library isn't being saved (its file can neither be read nor moved aside), or that saving goes on failing. */
@Composable
private fun LibraryHeld() {
    if (LocalLibraryGuest.current) return
    if (Store.held) LaunchedEffect(Unit) { Toasts.show(Tx.s(R.string.library_held), 8000) }
    else SafeSave.trouble?.let { why -> LaunchedEffect(Unit) { Toasts.show(saveTrouble(why), 8000) } }
}

/** What a save that goes on failing ([SafeSave.trouble]) says to the player. */
internal fun saveTrouble(why: SafeSave.Trouble): String =
    Tx.s(if (why == SafeSave.Trouble.Full) R.string.library_save_no_room else R.string.library_save_not_written)

@Composable
internal fun Main(resumes: Int) {
    val ctx = LocalContext.current
    // Usually already loading since MainActivity.onCreate (LibraryScan.startEarly); never a second pass on top.
    LaunchedEffect(Unit) { LibraryScan.ensureLoaded(ctx) }
    LibraryHeld()
    // Games added or removed while Tandem was in the background show up when it comes back. The scan cache makes
    // this cheap: only folders whose modification time changed are listed again.
    // It waits a moment, so coming back from a game draws and settles before any scan work or its results arrive.
    val guest = LocalLibraryGuest.current
    LaunchedEffect(resumes) {
        // Back with no library at all (a cold start whose first scan never finished): load it now.
        if (Libraries.all == null) LibraryScan.ensureLoaded(ctx)
        if (guest) return@LaunchedEffect
        if (resumes > 1) DeleteGame.afterResume(ctx)
        if (resumes > 1 && Libraries.all != null) {
            delay(700)
            reloadLibrary(ctx, onlyIfChanged = true)
        }
    }
    // Collections, genres and Recently played are worked out in the background whenever the library or its
    // details change, so the screens that show them find them ready instead of sorting the library mid-transition.
    if (!guest) LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { Triple(Libraries.all, Store.meta, io.github.zahakj.tandem.Privacy.view) }
            .collectLatest {
                withContext(Dispatchers.Default) { Collections.warm() }
                // The Shelf's remembered cover shapes, read once in the background, so the first shelf opened finds them.
                CoverShapes.load(ctx)
            }
    }
    // A finished scrape may have put covers of another shape where the old ones were.
    val scraped = io.github.zahakj.tandem.data.Scraper.run?.finished == true
    if (!guest) LaunchedEffect(scraped) { if (scraped) CoverShapes.recheck(ctx) }
    // Other apps' art switched on or off: the covers may be others, of another shape.
    val taken = io.github.zahakj.tandem.data.Taking.seen
    if (!guest) LaunchedEffect(taken) { if (taken > 0) CoverShapes.follow(ctx) }
    // Games copied in while Tandem is on screen show up by themselves (FolderWatch.kt); the guest copy watches nothing.
    if (!guest) io.github.zahakj.tandem.FolderWatchHost()
    // The first start that finds a Cocoon backup brings that backup's setup over by itself (undo in Settings).
    val libraryReady = Libraries.all != null
    LaunchedEffect(libraryReady) { if (libraryReady) CocoonSetup.autoImport(ctx) }
    // Nothing on a new screen took focus (it is empty, say): don't keep showing the old screen's item below.
    LaunchedEffect(Nav.route) {
        val opened = SystemClock.uptimeMillis()
        delay(600)
        if (Selection.unsaid && Selection.setAt <= opened && !Nav.overlayOpen) Selection.letGo()
        // Its content may still be on the way: the other screen waits a little longer before it says so.
        delay(600)
        Selection.answered()
    }

    HomeBackGuard()
    // Back on Home never leaves Tandem, whatever the layout. Layouts with their own Home Back action (scroll to top) win.
    BackHandler(enabled = Nav.route == Route.Home && !Nav.overlayOpen) { HomeBump.bump() }
    BackHandler(enabled = Nav.route != Route.Home && !Nav.overlayOpen) { Nav.back() }
    LaunchedEffect(Unit) {
        Buttons.events.collect { b ->
            // Only the Tandem on screen acts (another copy may linger in a second task).
            if (ActiveHost.token !== activityOf(ctx)) return@collect
            if (Nav.overlayOpen) return@collect
            // Home itself only: a system or folder open on top of it (a popup) is somewhere else.
            val onHome = Nav.route == Route.Home && FolderPopup.route == null && !IconGrid.folderStands
            when (b) {
                // Y on a game that is still open closes it (press twice), as on the icon grid's Resume card; the
                // grid handles its own Y before this.
                // Grab: Y held where nothing could be picked up after all; it is the menu, as a tap would be.
                Button.Y, Button.Grab -> {
                    val running = RunningClose.byY((Selection.current as? Selected.GameItem)?.game)
                    if (running != null) resumePageClose(ctx, running) else openMenuFor(Selection.current)
                }
                // On the icon grid (or everywhere, if chosen) X swaps the two screens.
                // In Settings, X searches the settings.
                Button.X -> if (isSettingsRoute(Nav.route)) SettingsSearch.show() else if (!ScreenRoles.onX(ctx)) Nav.search = true
                // Start: the Start panel (StartPanel.kt), or inside Settings back to its first screen and out.
                Button.Start -> if (Nav.inSettings) Nav.toggleSettings() else StartMenu.show()
                // Select: Play next, where Select again is Surprise me (the reel of covers).
                Button.Select -> PlayNextUi.show()
                // Inside a system, collection or genre, as a popup or a page: bigger or smaller cards in the grid view, a
                // long jump in the others (ShoulderJump.kt), the same wherever it was opened from. In Settings the page
                // before or after. On Home itself each layout steps through its own pages or sections (GroupPaging.kt), so
                // it is no business of this.
                Button.L1, Button.R1 -> {
                    val by = if (b == Button.R1) 1 else -1
                    val inGames = (Nav.route == Route.Home && FolderPopup.route != null) || Nav.route is Route.System || (Nav.route as? Route.Collection)?.id.let { it != null && it != io.github.zahakj.tandem.ThisWeek.ID }
                    if (inGames) {
                        if (!ShoulderJump.run(ctx, Store.settings.look.openView, by)) {
                            if (Nav.route == Route.Home) IconGrid.zoomTap(by) else IconGrid.zoomGames(by)
                        }
                    } else cycle(by)
                }
                // L2 / R2: in a list of games, the previous or next letter (or year, rating); elsewhere a page up or down.
                // On home itself (any layout) the Side panel command opens the side panel (SidePanel.kt); it shares R2
                // with Page down unless rebound, so the press says which it means (Buttons.has).
                Button.R2, Button.SidePanel -> if (onHome) { if (Buttons.has(Command.SidePanel)) Panels.toggleSide() }
                    else if (Buttons.has(Command.PageDown) && !QuickJump.jump(1)) (ctx as? MainActivity)?.pageJump(android.view.KeyEvent.KEYCODE_DPAD_DOWN, 5)
                Button.L2 -> if (!QuickJump.jump(-1)) {
                    (ctx as? MainActivity)?.pageJump(android.view.KeyEvent.KEYCODE_DPAD_UP, 5)
                }
                Button.Favourite, Button.Screenshot, Button.Clip, Button.Story -> itemCommand(b)
                // Search on a button of its own (the left stick's click unless rebound): what X opens wherever X searches,
                // and the same where X is the screens' or the layout's.
                Button.Search -> if (isSettingsRoute(Nav.route)) SettingsSearch.show() else Nav.search = true
            }
        }
    }

    val libs = Libraries.all
    if (libs == null) {
        // At startup the splash is drawn over the stage instead (StartSplash), so it can fade while the home arrives.
        if (!StartFlow.waiting) Splash()
        return
    }
    // The home is composed: a held first frame may draw, the splash fades and the screens arrive (StartFlow).
    androidx.compose.runtime.SideEffect { StartFlow.ready() }
    val iconGrid = IconGrid.enabled
    val fullscreen = isFullscreen(shownRoute(), iconGrid)
    PaddedScrolling {
        // While a popup is open the screen keeps its focus but ignores the D-pad and A, so nothing behind the
        // popup can be moved to or started.
        // (Trying layouts, A and B never get here: MainActivity hands them to LayoutSwitch.onKey first.)
        // Y menus are composed below, outside this box: anything inside blurs while one is open (LocalBehindMenus).
        Box(Modifier.fillMaxSize().closesMusicPanel().underPlaces().awayForPlace().studioShrink().menuBackdrop(root = true).onPreviewKeyEvent { (Nav.overlayOpen || Layers.top != null) && !Layers.focusInPopup && it.isNavKey() }) {
          val turn = rememberPageTurn()
          CompositionLocalProvider(LocalBehindMenus provides true, LocalPageTurn provides turn) {
            // The top bar lies over the screens instead of pushing them down: each screen keeps a fixed room for it
            // (none on fullscreen ones), and the bar only fades and slides in its layer. Resizing the screen area
            // during a transition would re-lay out Home's grid (sized from its height) and Settings on every frame.
            // Left and Right never leave the screen for the top bar.
            Box(Modifier.fillMaxSize().screenContent()) {
                // Home and the first Settings screen stay composed (hidden, paused and out of focus's reach while
                // another screen shows), so opening or closing Settings starts moving on the very next frame instead
                // of first building a whole screen. Settings is composed ahead once Tandem has been idle a moment,
                // or as soon as the Start panel opens (its Settings page leads there), then measured ahead too.
                // Each home layout leaves its own room for the top bar (HomeSlots), so one composed ahead fits as it will.
                KeptScreen(Route.Home, turn) { HomeSlots(libs) }
                var settingsWarm by remember { mutableStateOf(false) }
                // Not in the copy the bottom-screen home borrows (LibraryGuest): that one is made afresh every time an
                // app comes up on the top screen, and built all of Settings (about 20 ms) while the app was starting.
                // Settings there is still composed when opened, or when its Start panel opens.
                if (!LocalLibraryGuest.current) LaunchedEffect(Unit) {
                    while (true) {
                        delay(1500)
                        if (SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last > 1500 && !Nav.overlayOpen) break
                    }
                    settingsWarm = true
                }
                if (StartMenu.open && !settingsWarm) LaunchedEffect(Unit) {
                    // Once the panel has slid out and unfolded, and after its other pages (one a frame): built at
                    // 260 ms it landed mid-unfold, a 20 to 30 ms frame there. Choosing Settings sooner composes it then.
                    androidx.compose.runtime.snapshotFlow { StartMenu.settled }.first { it }
                    delay(120)
                    settingsWarm = true
                }
                // Hidden Settings sits out a layout try-on (Start › Layout): every layout put on is a new look, and
                // Settings rebuilt all its pages for each one (about as long as composing the new layout, in that same
                // frame). It is composed again once Tandem is idle after the try-on.
                var sittingOut by remember { mutableStateOf(false) }
                LaunchedEffect(LayoutSwitch.open) {
                    if (LayoutSwitch.open) sittingOut = true
                    else if (sittingOut) {
                        do delay(1500) while (SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last <= 1500 || Nav.overlayOpen)
                        sittingOut = false
                    }
                }
                KeptScreen(Route.Settings, turn, warm = settingsWarm, topRoom = TopBarHeight, pause = LayoutSwitch.open || sittingOut || Studio.open) { SettingsScreen() }
                // The page in front and, while a change runs, the one coming: composed and laid out at once, seen only
                // once the other has gone (PageTurn.kt).
                TurningPages(turn, shownRoute(), KeptRoutes) { route ->
                    // Leaving once the route moved on: its items stop asking for focus (LocalScreenLeaving).
                    val leaving = remember(route) { { shownRoute() != route } }
                    CompositionLocalProvider(LocalScreenLeaving provides leaving) {
                        Box(Modifier.fillMaxSize().then(remember(turn, route) { turn.layer(route) }).padding(top = if (isFullscreen(route, iconGrid)) 0.dp else TopBarHeight)) {
                            // The home's buttons are the lower screen's own row; another page's are said there for it, while it is the one that shows.
                            // One that only stands in for the home (StudioPlace) says none: the Studio has that screen.
                            KeyHints.Scope(KeyHints.PAGE, open = turn.front == route && StudioPlace.page() == null && !goesHome(route), quiet = route == Route.Home, withDetails = route !is Route.Tool, fallback = { AskHints() }) {
                                OneFootPage(OneFoot.hasOwn(route) || route == Route.Home && HomeHints.off, { Nav.route == route }) { RouteContent(route, libs) }
                            }
                        }
                    }
                }
            }
            // Trying layouts the bar steps aside: the try-on pill takes its place (LayoutSwitchHost).
            // The Gallery's picture zoomed in, a clip playing or a slideshow: the bar steps away too (GalleryApp.kt).
            TopBarOverlay(coming = !fullscreen, front = !isFullscreen(turn.front, iconGrid), clear = !LayoutSwitch.open && !GalleryUi.immersive && Sheet.open == 0)
          }
        }
        // Under a new Tandem's opening, a few frames after the home itself.
        if (!Opening.part(1)) return@PaddedScrolling
        HomeCorners.Draw()
        // Everything that opens over a page: its buttons are said by the lower screen too, in front of the page's.
        Over { ScrapeBadge(fullscreen) }
        Over { QuickJumpBubble() }
        Over { FolderPopupHost() }
        Over { IconGridMenuHost() }
        // Y › Edit: over the lift, under the artwork studio and the smart folder form it opens.
        Over { TileEditorHost() }
        Over { FolderDesignHost() }
        Over { SmartFolderFormHost() }
        // Start › Layout: the home layouts along the bottom, tried live behind it.
        Over { LayoutSwitchHost() }
        Over { PlayNextPreview() }
        Over { JournalPreview() }
        Over { AchievementsPreview() }
        // Make it yours: the parts of the home marked on it, the deck on the other screen.
        Over { StudioHost() }
        // Play next: one idea for what to play now, its choices on the other screen (PlayNextUi.kt).
        Over { PlayNextHost() }
        // One game's play, its achievements and its days opened over it (PlayPageUi.kt).
        Over { PlayPageHost() }
        // Achievements: the games and what each has to earn, the list on the other screen (AchievementsNow.kt).
        Over { AchievementsHost() }
        // Journal: a week, a month or a year, the day on the other screen (JournalUi.kt).
        Over { JournalHost() }
        Over { StartPanelHost() }
        // Search sits below the menus, so Y on a result opens the game menu on top of it.
        Over { SearchOverlay() }
        Over { SettingsSearchOverlay() }
        Over { ChoicePickerOverlay() }
        Over { GroupMenu() }
        Over { GameMenu() }
        // System › Storage's Y menu: here, not in the System screen, or it blurs with the screen behind it.
        Over { StorageMenu() }
        // The Gallery's Y menu, for the same reason.
        Over { GalleryMenu() }
        Over { InGameMenu() }
        Over { BottomSharePanel() }
        Over { GameEditorOverlays() }
        Over { DeleteGameOverlay() }
        // A game's Emulator row (its Y card or Edit) opens the picker over both.
        Over { EmulatorPickerOverlay() }
        // Other app… opens over the picker and over a system's page.
        Over { OtherAppPickerOverlay() }
        Over { ScrapeHost() }
        Over { HomeHost() }
        // A game's whole story (the Read button, or a tap on a clipped story): over every screen and popup above.
        Over { StoryReaderHost() }
        // The welcome and the artwork setup can ask questions and take typed keys, so the confirm popup and the
        // keyboard are drawn above them.
        Over { ArtSetupOverlay() }
        Over { BackupUi.Host() }
        Over { UpdateOverlay() }
        // The music that is on, from its small cover or from Start (MusicSign.kt).
        Over { MusicPanelHost() }
        // What's new after an update (ui/whatsnew): opens by itself once per new version, over the home.
        Over { io.github.zahakj.tandem.ui.whatsnew.WhatsNewOverlay() }
        Over { io.github.zahakj.tandem.ui.whatsnew.WhatsNewHost() }
        // Surprise me's reel of covers, over the screen it lands on (SlotSpin.kt).
        Over { SlotSpinOverlay() }
        // Tandem Pass: the permission primer, What others see, and newcomers greeted anywhere (PassSettings.kt, PlazaScreen.kt).
        Over { PassOverlays() }
        Over { PlazaArrivals() }
        // Settings › Tandem Monitor › Pick a button…: waits for the next key (MonitorSettingsRows.kt).
        Over { MonitorKeyPickOverlay() }
        // Menu rows: which rows the menu over a game has (MenuLookSettings.kt).
        Over { MenuRowsPickOverlay() }
        // Settings › While playing › Companion apps (CompanionAppsSettings.kt).
        Over { CompanionAppsPickOverlay() }
        // Choosing a picture from the handheld (PictureBrowser.kt): over the editors that open it.
        Over { PictureBrowserHost() }
        Over { ShopConnectOverlay() }
        Over { DownloadMenu() }
        Over { ShopGetOverlay() }
        Over { ArchiveOverlays() }
        // A game's own status and rating, from any menu (StatusEditor.kt, RatingUi.kt).
        Over { StatusEditorOverlay() }
        Over { RatingOverlay() }
        Over { SaveOverlay() }
        // Custom colour, from every place a colour is picked (ColourPicker.kt): over them, under the keyboard.
        Over { ColourPickerOverlay() }
        // Popups say their own in front of these (PanelSurface), so the last ones share.
        Over {
        RowOfferOverlay()
        // Adjust, for a screen's picture (ArtFraming.kt): its buttons; each screen draws its own share (SwapStage).
        ArtFramingHost()
        CoreStepsOverlay()
        ConfirmOverlay()
        TextEntryOverlay()
        // Over everything that can ask for it, the keyboard too.
        PinPadOverlay()
        LaunchOverlay()
        FrameTimingOverlay()
        }
    }
}

/** What opens over a page: the lower screen says its buttons in front of the page's, each opened one's in front of the last's. */
@Composable
private fun Over(host: @Composable () -> Unit) = KeyHints.Scope(KeyHints.OVERLAY, content = host)

/** [route] is leaving for the home, which has no row of its own there: what its buttons do goes as the page does, not after it. */
private fun goesHome(route: Route): Boolean = route != Route.Home && shownRoute() == Route.Home

/** Screens kept composed between visits (see [KeptScreen]). */
private val KeptRoutes = setOf<Route>(Route.Home, Route.Settings)

/** The room every screen with the top bar leaves above itself (the bar lies over the screens, see [TopBarOverlay]). */
val TopBarHeight = 52.dp

/** Screens without the top bar: the icon grid home, and folders when they open fullscreen. */
private fun isFullscreen(route: Route, iconGrid: Boolean): Boolean =
    // Fullscreen folders: inside a system or collection the top bar slides away and the grid gets the whole screen.
    (Store.settings.look.fullscreenFolders || (iconGrid && Store.settings.look.gridFolders == "fullscreen")) &&
        (route is Route.System || route is Route.Collection || route == Route.Genres) ||
        // The icon grid has no top bar: the icons get the whole screen.
        (iconGrid && route == Route.Home)

/**
 * Whether the top bar is up with the battery and the clock: not on the icon grid's home or a fullscreen folder, not
 * on Prism (its bar is the system bar alone), not while trying layouts. The other screen's status pill stands in
 * for it otherwise.
 */
fun topBarShowsStatus(): Boolean =
    shownRoute().let { r -> !isFullscreen(r, IconGrid.enabled) && !LayoutSwitch.open && !(r == Route.Home && Store.settings.look.homeLayout == "prism") }

/** Whether the icon grid shows the battery and the clock itself, in its caption strip: at home on the top screen. */
fun gridShowsStatus(): Boolean =
    IconGrid.enabled && Nav.route == Route.Home && !IconGrid.onBottom && !LayoutSwitch.open &&
        !(FolderPopup.route != null && Store.settings.look.gridFolders == "fullscreen")

/**
 * The top bar over the screens: fades in or out in its layer only (the screens below never change size). Between two
 * pages that both have it ([front], the one showing, and [coming]) it stays, and only what differs in it changes; else
 * it goes with the page that has it, or comes with it. [clear]: nothing asks it to step aside.
 * While hidden it stays composed but isn't placed (focus can't reach it) and its lifecycle rests, like [KeptScreen].
 */
@Composable
private fun TopBarOverlay(coming: Boolean, front: Boolean, clear: Boolean) {
    // Prism's bar is the system bar alone: another bar, not this one with other contents.
    val other = Store.settings.look.homeLayout == "prism" && (shownRoute() == Route.Home) != (frontRoute() == Route.Home)
    val shown = coming && front && clear && !other
    // The home's system bar is composed here only when the home it belongs to is one with this bar.
    val away = if (shownRoute() == Route.Home) !(coming && clear) else frontRoute() == Route.Home && !front
    androidx.compose.runtime.SideEffect { StudioAnchors.barShown = shown }
    val state = remember { androidx.compose.animation.core.MutableTransitionState(shown) }
    state.targetState = shown
    @Suppress("DEPRECATION")
    val transition = androidx.compose.animation.core.updateTransition(state, label = "top-bar")
    val p = transition.animateFloat(
        transitionSpec = { Motion.fade(if (targetState) Motion.turnInMs else Motion.turnOutMs) }, label = "top-bar-p",
    ) { if (it) 1f else 0f }
    val drawn = shown || transition.isRunning || transition.currentState
    val parent = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val owner = remember(parent) { CappedLifecycleOwner(parent) }
    DisposableEffect(owner) { owner.attach(); onDispose { owner.detach() } }
    androidx.compose.runtime.SideEffect {
        owner.cap = if (drawn) androidx.lifecycle.Lifecycle.State.RESUMED else androidx.lifecycle.Lifecycle.State.CREATED
    }
    @Suppress("DEPRECATION")
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.lifecycle.compose.LocalLifecycleOwner provides owner,
        androidx.compose.ui.platform.LocalLifecycleOwner provides owner,
        LocalBarAway provides away,
    ) {
        androidx.compose.ui.layout.Layout(
            content = {
                Box(
                    Modifier.fillMaxWidth().height(TopBarHeight).graphicsLayer { alpha = p.value.coerceIn(0f, 1f) },
                ) {
                    if (frontRoute() == Route.Home && Store.settings.look.homeLayout == "prism") {
                        Row(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) { BarMusicSign(); HeaderSystemBar() }
                    } else TopBar()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { measurables, c ->
            val placeables = measurables.map { it.measure(c.copy(minHeight = 0)) }
            val h = placeables.maxOfOrNull { it.height } ?: 0
            layout(c.maxWidth, h) { if (drawn) placeables.forEach { it.place(0, 0) } }
        }
    }
}

/**
 * A screen that stays composed once it has been shown (or [warm]ed). While another screen is in front it is not
 * placed or drawn, its items can't take focus (its [KeptLayer] is dormant, and focus search skips unplaced items),
 * and its lifecycle is held at CREATED, so videos, floating motion and polling inside it stop. It is still measured
 * (once ahead after warming, then only when something in it changes), so showing it again doesn't lay out a whole
 * screen in the first frame. Showing it is only its layer's change ([PageTurn]): no composition or layout in the frame that starts the transition. [topRoom] is the room it leaves for the top bar.
 */
@Composable
private fun KeptScreen(
    route: Route, turn: PageTurn, warm: Boolean = false, topRoom: androidx.compose.ui.unit.Dp = 0.dp, pause: Boolean = false, content: @Composable () -> Unit,
) {
    val shown = shownRoute() == route
    // Placed while it is the page to be, and until it has left.
    val drawn = shown || turn.front == route
    val alive = remember { booleanArrayOf(false) }
    if (shown || warm) alive[0] = true
    if (!alive[0]) return
    // [pause]: while hidden it is let go, and composed afresh when the pause ends (or it is opened).
    if (pause && !drawn) return
    // Measured ahead from the frame after it is first composed, so composing and measuring land in different frames.
    var measureAhead by remember { mutableStateOf(shown) }
    if (!measureAhead) LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos { }; measureAhead = true }
    val layer = remember { KeptLayer(route = route).apply { dormant = !shown } }
    androidx.compose.runtime.SideEffect {
        // Shown again: focus is handed back, so the target is worked out afresh from the item remembered (it kept
        // the one from its last hand back, often the first tile, which then took the focus back from a page).
        if (layer.dormant && shown) Nav.focusTick++
        layer.dormant = !shown
    }
    val parent = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val owner = remember(parent) { CappedLifecycleOwner(parent) }
    DisposableEffect(owner) { owner.attach(); onDispose { owner.detach() } }
    androidx.compose.runtime.SideEffect {
        owner.cap = if (drawn) androidx.lifecycle.Lifecycle.State.RESUMED else androidx.lifecycle.Lifecycle.State.CREATED
    }
    @Suppress("DEPRECATION")
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.lifecycle.compose.LocalLifecycleOwner provides owner,
        androidx.compose.ui.platform.LocalLifecycleOwner provides owner,
        LocalLayer provides layer,
    ) {
        androidx.compose.ui.layout.Layout(
            content = {
                Box(Modifier.fillMaxSize().testTag("kept:${route.key}").then(remember(turn) { turn.layer(route) }).padding(top = topRoom)) { 
                    // The home's buttons are the lower screen's own row; Settings' are said there for it.
                    KeyHints.Scope(KeyHints.PAGE, open = turn.front == route && !goesHome(route), quiet = route == Route.Home, withDetails = true, fallback = { AskHints() }) {
                        if (route == Route.Home) content() else OneFootPage(OneFoot.hasOwn(route), { Nav.route == route }, content)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, c ->
            // Hidden: measured (ahead) but not placed, so it isn't drawn and focus search can't reach it.
            if (!drawn) {
                if (measureAhead) measurables.forEach { it.measure(c) }
                layout(c.maxWidth, c.maxHeight) {}
            } else {
                val placeables = measurables.map { it.measure(c) }
                layout(c.maxWidth, c.maxHeight) { placeables.forEach { it.place(0, 0) } }
            }
        }
    }
}

@Composable
private fun RouteContent(route: Route, libs: List<io.github.zahakj.tandem.PlatformLibrary>) {
    when (route) {
        Route.Home -> Box(Modifier.fillMaxSize().homeBump()) { HomeScreen(libs) }
        is Route.System -> SystemScreen(route)
        is Route.Collection -> CollectionScreen(route)
        Route.Genres -> GenresScreen()
        Route.Settings -> SettingsScreen()
        is Route.SettingsPage -> SettingsPage(route.id)
        Route.Systems -> SystemsScreen()
        // The old Look & feel page: a link kept from before opens the Studio's looks instead.
        Route.Appearance -> LaunchedEffect(Unit) { Studio.show(tab = Studio.Tab.Discover) }
        Route.ThemePacks -> ThemePacksScreen()
        Route.ShareLook -> ShareLookScreen()
        Route.GetLook -> GetLookScreen()
        Route.GameFolders -> GameFoldersScreen()
        Route.Scrape -> ScrapeScreen()
        Route.Widgets -> WidgetsScreen()
        Route.Rebind -> RebindScreen()
        Route.InGame -> InGameScreen()
        is Route.Tool -> ToolScreen(route)
        is Route.Manual -> ManualScreen(route)
    }
}

/** Y: the game menu for a game, or a menu for the system, folder or collection that is highlighted. */
private fun openMenuFor(s: Selected) {
    when (s) {
        is Selected.GameItem -> Nav.openMenu(s.game)
        is Selected.System -> Nav.openGroupMenu(GroupTarget.System(s.library.platform.id))
        is Selected.Group -> (s.target ?: routeTarget())?.let { Nav.openGroupMenu(it) }
        // On Home, Y on a dock app is handled by HomeHost.
        else -> if (Nav.route != Route.Home) routeTarget()?.let { Nav.openGroupMenu(it) }
    }
}

/** The group the current screen shows, for the view menu. */
fun routeTarget(): GroupTarget? = targetOf(Nav.route)

/** The group the page [r] shows. */
internal fun targetOf(r: Route?): GroupTarget? = when (r) {
    is Route.System -> GroupTarget.System(r.platformId, r.folder)
    is Route.Collection -> GroupTarget.Collection(r.id)
    Route.Genres -> GroupTarget.Genres
    else -> null
}

/** L1 / R1 in Settings: the page before or after. (Inside a system or collection they zoom or jump instead: ShoulderJump.kt.) */
private fun cycle(by: Int) {
    when (val r = Nav.route) {
        // Settings pages: L1 and R1 flip to the page before or after, like turning pages; a subpage first goes back to its page.
        is Route.SettingsPage -> SettingsCategories.idOf(r)?.let {
            // One subpage may have opened another (the Monitor's, its button's).
            while (SettingsCategories.idOf(Nav.route)?.let(SettingsCategories::parentOf) != null && Nav.back()) Unit
            Nav.replace(SettingsCategories.route(SettingsCategories.step(it, by)), by)
            Sounds.page()
        }
        else -> Unit
    }
}

/** Settings and its pages (where X searches settings). */
fun isSettingsRoute(r: Route): Boolean = r == Route.Settings || SettingsCategories.idOf(r) != null

@Composable
internal fun TopBar() {
    // Page names joined with " › " (the arrow needs no translating: it mirrors itself in a right-to-left line).
    // In right to left each name is isolated, so a Latin system or game name keeps its place in the path.
    val rtl = isRtl
    fun path(vararg parts: String?) = parts.filterNotNull().joinToString("  ›  ") { if (rtl) "\u2068$it\u2069" else it }
    // The page that shows: the old page's path leaves with it, and the new one's comes with the new page.
    val page = frontRoute()
    val turn = LocalPageTurn.current
    val crumb = when (val r = page) {
        // On the home screen the path names the highlighted system bar button (SystemBar.kt), and nothing else.
        Route.Home -> barCrumb()
        is Route.System -> path(Libraries.byId(r.platformId)?.platform?.name ?: Tx.s(R.string.home_crumb_games), r.folder)
        is Route.Collection -> if (r.id.startsWith("genre:")) path(Tx.s(R.string.home_crumb_genres), r.id.removePrefix("genre:")) else Collections.byId(r.id)?.title
        Route.Genres -> Tx.s(R.string.home_crumb_genres)
        Route.Settings -> Tx.s(R.string.home_crumb_settings)
        Route.Systems -> Tx.s(R.string.home_crumb_systems)
        Route.Appearance -> Tx.s(R.string.studio_title)
        // A subpage names its page instead of Settings, as Theme packs does.
        is Route.SettingsPage -> path(SettingsCategories.parentOf(r.id)?.let(SettingsCategories::title) ?: Tx.s(R.string.home_crumb_settings), SettingsCategories.title(r.id))
        Route.ThemePacks -> path(Tx.s(R.string.studio_title), Tx.s(R.string.home_crumb_theme_packs))
        Route.ShareLook -> path(Tx.s(R.string.studio_title), Tx.s(R.string.share_title))
        Route.GetLook -> path(Tx.s(R.string.studio_title), Tx.s(R.string.share_get_title))
        Route.GameFolders -> path(Tx.s(R.string.home_crumb_library), Tx.s(R.string.home_crumb_game_folders))
        Route.Scrape -> Tx.s(R.string.home_crumb_scrape)
        Route.Widgets -> Tx.s(R.string.home_crumb_widgets)
        Route.Rebind -> path(Tx.s(R.string.home_crumb_controls), Tx.s(R.string.home_crumb_rebind))
        Route.InGame -> Tx.s(R.string.bottom_ingame_title)
        is Route.Tool -> BuiltInApps.byId(r.id)?.title ?: ShopUi.crumb(r.id) ?: EmulatorsUi.crumb(r.id) ?: PlazaUi.crumb(r.id)
        is Route.Manual -> Libraries.byKey(r.gameKey)?.title?.let { path(it, Tx.s(R.string.home_crumb_manual)) } ?: Tx.s(R.string.home_crumb_manual)
    }
    // On the home screen the bar's buttons sit on the art: a soft shade from the top edge keeps them (and the clock) legible.
    // Deeper than it was and on every home layout (not only with the bar), since the clock and status icons sit on
    // bright key art there too.
    val shade = page == Route.Home
    // The system bar (SystemBar.kt) is centred on the screen, not squeezed between the title and the status icons;
    // the path beside the title ends short of it (with an ellipsis) so the two never meet.
    val bar = headerSystemBarWidth()
    // Over bright art (measured, ArtSpot) the shade deepens in the art's own dark colour and reaches a little further
    // down, and the words' shadows grow; over dark art it is the shade above, unchanged.
    val spot = rememberArtSpot()
    val need = if (shade) spot.textNeed else 0f
    val glowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 11.dp.toPx() }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().height(TopBarHeight).placeArtSpot(spot)
            .then(if (shade) Modifier.topBarShade(spot, turn) else Modifier)
            .topBarFocus(),
    ) {
        // Each side gets the room up to the bar's edge less a fixed gap, never more, so nothing ever runs into it:
        // on the start side the path gives way first, on the end side the running-games chip folds to its count.
        val centred = if (bar > 0.dp) ((maxWidth - bar) / 2 - BarGap - 22.dp) else maxWidth
        // Too narrow for that (the 1240 px screen, or the home moved there by X), the wordmark goes first, then the
        // bar slides off the centre into the room between Pip and the readouts, shrinking only if it still has to,
        // so the battery and the clock are always whole.
        val tight = bar > 0.dp && centred < TightSide
        val pad = if (tight) 14.dp else 22.dp
        val density = androidx.compose.ui.platform.LocalDensity.current
        var endWidth by remember { io.github.zahakj.tandem.data.mutableStateOf(TightSide) }
        // Nobody sees the bar while the first setup asks, and its home may stand in half a screen: the clock gets that room.
        val side = if (!tight) centred.coerceAtLeast(0.dp) else if (io.github.zahakj.tandem.ui.setup.Setup.quiet) maxWidth - (pad + 26.dp + 12.dp) - pad else maxWidth * 0.45f
        // The page's title goes before the buttons' words: these fold to their symbol and count where it wouldn't fit beside them.
        var readouts by remember { io.github.zahakj.tandem.data.mutableStateOf(TightSide) }
        val titled = page != Route.Home && crumb != null
        // On a small handheld with one screen these pages have Pip's mark and the name alone: the word Tandem would stay
        // beside a short name and go beside a long one, and the name would jump from system to system.
        val slim = ScreenRoles.alone && viewShown(page) && maxWidth < SlimBar
        val short = titled && maxWidth - pad * 2 - 26.dp - titleWidth(crumb.orEmpty()) - 8.dp - topButtonsWidth(page) - 12.dp - readouts < 0.dp
        val barRoom = maxWidth - (pad + 26.dp + 12.dp) - (endWidth + pad + 12.dp)
        val barScale = if (tight) (barRoom / bar).coerceIn(0.6f, 1f) else 1f
        val barShift = if (tight) pad + 26.dp + 12.dp + barRoom / 2 - maxWidth / 2 else 0.dp
        Row(Modifier.fillMaxSize().padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { Row(Modifier.widthIn(max = side).studioAnchor("topbar"), verticalAlignment = Alignment.CenterVertically) {
                Pip(26.dp, bounce = false)
                if (titled && !tight) PageTitle(crumb.orEmpty(), crumb?.substringAfterLast("  ›  ")?.takeIf { it != crumb }, !slim, Modifier.weight(1f, fill = false)) { turn?.fade ?: 1f }
                else if (!tight) {
                    Spacer(Modifier.width(8.dp))
                    Text(Tx.s(R.string.app_name), style = MaterialTheme.typography.headlineSmall.let { if (need > 0f) it.copy(shadow = wordShadow(need, null, glowPx)) else it }, maxLines = 1)
                    // The crumb gives way (with an ellipsis, then altogether) to the clock and buttons, and to the bar.
                    androidx.compose.runtime.key(page) { Crumb(crumb, if (page == Route.Home) barName() else null, Modifier.weight(1f, fill = false).graphicsLayer { alpha = turn?.fade ?: 1f }, need, glowPx) }
                }
            } }
            Row(Modifier.widthIn(max = side).onSizeChanged { endWidth = with(density) { it.width.toDp() } }.studioAnchor("topbar").yieldsToToast(), verticalAlignment = Alignment.CenterVertically) {
                // What is left after the device's readouts goes to Tandem's chips, which fit themselves to it.
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f, fill = false), contentAlignment = Alignment.CenterEnd) {
                    val room = maxWidth
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (room >= TopChipsRoom + 170.dp) ScrapePill()
                        TopBarButtons(room, short)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Row(Modifier.onSizeChanged { readouts = with(density) { it.width.toDp() } }, verticalAlignment = Alignment.CenterVertically) {
                BarMusicSign()
                RadioStatusIcons(20.dp)
                // The device's own readouts stay plain and neutral (the coloured buttons are Tandem's), with a soft shadow
                // so they hold on bright art; the battery only takes a colour when it runs low.
                val lift = wordShadow(need, TopBarLift, glowPx)
                if (statusWanted()) Spacer(Modifier.width(12.dp))
                StatusThatFits(shadow = lift)
                }
            }
        }
        HeaderSystemBar(Modifier.align(Alignment.Center).offset(x = barShift).withHome().quietInSetup().graphicsLayer { scaleX = barScale; scaleY = barScale })
    }
}

/** The top bar's part that belongs to the home: it comes and goes with it. */
@Composable
private fun Modifier.withHome(): Modifier {
    val turn = LocalPageTurn.current ?: return this
    return graphicsLayer { alpha = turn.shownOf(Route.Home) }
}

/** The readouts' own shadow, on any art (TopBar). */
private val TopBarLift = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(0f, 1.5f), 6f)

/**
 * The home's shade under the top bar (polish 24): the theme's deepest night from the top edge, and over bright art a
 * second fall of the art's own dark colour, reaching under the bar's lower edge, at [ArtSpot.need]. Both brushes are
 * cached; per frame only the second one's alpha changes.
 */
@Composable
private fun Modifier.topBarShade(spot: ArtSpot, turn: PageTurn?): Modifier {
    val deep = Palette.NightDeep
    val step = StudioStep.of[LocalScreenSlot.current.ordinal]
    return this.then(remember(spot, deep, turn, step) { Modifier.drawWithCache {
        val base = androidx.compose.ui.graphics.Brush.verticalGradient(0f to deep.copy(alpha = 0.72f), 0.6f to deep.copy(alpha = 0.4f), 1f to androidx.compose.ui.graphics.Color.Transparent)
        // Under a light look's dark words the look's own ground, not the art's dark.
        val ink = if (spot.lightText) spot.shade ?: androidx.compose.ui.graphics.Color.Black else deep
        val (most, half) = if (spot.lightText) 0.5f to 0.34f else 0.8f to 0.66f
        val reach = size.height * 1.8f
        val extra = androidx.compose.ui.graphics.Brush.verticalGradient(0f to ink.copy(alpha = most), 0.55f to ink.copy(alpha = half), 1f to ink.copy(alpha = 0f), startY = 0f, endY = reach)
        onDrawWithContent {
            // The shade is part of what lies behind the bar: with the home drawn smaller (beside the Studio) it still
            // runs from the screen's top edge and to both its sides.
            val v = step.scale()
            val side = if (v < 0.9995f) size.width * (1f / v - 1f) / 2f + 1f else 0f
            val up = if (v < 0.9995f) step.shift() / v + 1f else 0f
            val from = androidx.compose.ui.geometry.Offset(-side, -up)
            val with = turn?.shownOf(Route.Home) ?: 1f
            drawRect(base, from, androidx.compose.ui.geometry.Size(size.width + side * 2f, size.height + up), alpha = with)
            val a = spot.need * with
            if (a > 0.004f) drawRect(extra, from, androidx.compose.ui.geometry.Size(size.width + side * 2f, reach + up), alpha = a)
            drawContent()
        }
    } })
}

/** Narrower than this, one screen's bar has no room for the word Tandem beside a system's name and its buttons. */
private val SlimBar = 700.dp

/** The least room kept clear between the centred system bar and whatever sits either side of it. */
private val BarGap = 20.dp

/** Less room than this either side of a centred bar and the top bar packs tighter (no wordmark, the bar off centre). */
private val TightSide = 190.dp

/** The arrow and the name as the top bar writes them. */
@Composable
private fun titleStyle() = MaterialTheme.typography.titleMedium.let { if (isRtl) it.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl) else it }

@Composable
private fun titleWidth(path: String): androidx.compose.ui.unit.Dp {
    val wide = androidx.compose.ui.text.rememberTextMeasurer().measure("  ›  $path", titleStyle(), maxLines = 1, softWrap = false).size.width
    return with(androidx.compose.ui.platform.LocalDensity.current) { wide.toDp() }
}

/**
 * A page's [path] beside Pip, whole: where it doesn't fit, its last [name] alone, then without the word Tandem, then
 * smaller, and only then with an end of "…". [mark]: false where the word Tandem is never there.
 */
@Composable
private fun PageTitle(path: String, name: String?, mark: Boolean, modifier: Modifier, fade: () -> Float) {
    val style = titleStyle()
    @Composable fun at(words: String, mark: Boolean, by: Float = 1f) = Row(verticalAlignment = Alignment.CenterVertically) {
        if (mark) { Spacer(Modifier.width(8.dp)); Text(Tx.s(R.string.app_name), style = MaterialTheme.typography.headlineSmall, maxLines = 1, softWrap = false) }
        // Only the words get smaller: the arrow and the room round it stay, so every name starts at the same place.
        val line = androidx.compose.ui.text.buildAnnotatedString {
            append("  ›  ")
            pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = style.fontSize * by)); append(words); pop()
        }
        Text(line, Modifier.graphicsLayer { alpha = fade() }, style = style, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val end = name ?: path
    // Clear of the button beside it.
    FirstThatFits(modifier.padding(end = 8.dp), { at(path, mark) }, { at(end, mark) }, { at(end, false) }, { at(end, false, 0.85f) }, { at(end, false, 0.66f) })
}

/** [short]: what stands there instead of [crumb] where it doesn't fit whole; without one it ends in "…". */
@Composable
private fun Crumb(crumb: String?, short: String?, modifier: Modifier, need: Float = 0f, glowPx: Float = 0f) {
    val shown = rememberLatest(crumb?.let { it to short })
    // Too narrow for a word or two (beside the centred system bar), it goes altogether rather than show only "…".
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        if (maxWidth < 64.dp) return@BoxWithConstraints
        val rtl = isRtl
        AnimatedVisibility(crumb != null, enter = fadeIn() + slideInHorizontally { if (rtl) it / 12 else -it / 12 }, exit = fadeOut()) {
            val path: @Composable (String) -> Unit = { Text(
                // A right-to-left line even when the name is Latin, so the arrow points the way the path reads.
                "  ›  $it", style = MaterialTheme.typography.titleMedium.let { if (rtl) it.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl) else it }.let { if (need > 0f) it.copy(shadow = wordShadow(need, null, glowPx)) else it }, color = Palette.Muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            ) }
            val (whole, name) = shown ?: return@AnimatedVisibility
            if (name == null) path(whole) else FirstThatFits(Modifier, { path(whole) }, { path(name) }, {})
        }
    }
}

@Composable
private fun Splash() {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Pip(96.dp, mood = 1)
        Spacer(Modifier.height(14.dp))
        Text(Tx.s(R.string.app_name), style = MaterialTheme.typography.displaySmall)
        Text(Tx.s(R.string.home_splash_gathering), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
    }
}

@Composable
private fun ToastHost() = ToastCard()

/** A side panel (SidePanel) gliding in from the end edge (the right; the left in right to left) and back out. */
fun sideIn(rtl: Boolean) = androidx.compose.animation.slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 520f)) { if (rtl) -it else it } + fadeIn(Motion.timed(120))
fun sideOut(rtl: Boolean) = androidx.compose.animation.slideOutHorizontally(Motion.timed(180)) { if (rtl) -it else it } + fadeOut(Motion.timed(160))

/** The MainActivity behind a context (Compose may wrap it). */
fun activityOf(ctx: android.content.Context): MainActivity? {
    var c: android.content.Context? = ctx
    while (c is android.content.ContextWrapper) { if (c is MainActivity) return c; c = c.baseContext }
    return null
}
