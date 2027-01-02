package io.github.zahakj.tandem

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.util.Log
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.ui.LaunchFx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.io.File

/**
 * Starts games, and brings a game back instead of restarting it when it is still running in its emulator.
 *
 * Android does not tell apps which other apps are running, so the resume check goes through Shizuku when it is
 * available. Without Shizuku every launch starts the game fresh, like other frontends do.
 */
object Launcher {
    private const val TAG = "Tandem"
    private const val PREFS = "last_played"
    private val scope = MainScope()

    /** Everything needed to start one game, worked out before the launch animation plays. */
    class Plan(val game: Game, val spec: LaunchSpec, val intent: Intent?, val uri: Uri?, val bottom: Boolean, /** The player starts it on a save left half moved, knowing that. */ val halfSave: Boolean = false) {
        fun onHalfSave() = Plan(game, spec, intent, uri, bottom, halfSave = true)
    }

    /** True while [launch] asks Shizuku whether the launch would close a running game; further presses wait. */
    private var checking = false
    /** The "can't check for running games" note shows once per run of Tandem, not on every launch. */
    private var toldCantSee = false

    /**
     * Starts [game]: checks it can start, plays the launch animation (when the UI is showing and motion is on), then
     * opens the emulator. Problems are explained by Pip instead of a bare toast.
     *
     * Every launch in Tandem comes through here (grids, lists, search, collections, Up next, the switcher, the Start
     * panel, widgets). When starting [game] would close a game still running, Tandem asks first (ui/CloseAsk.kt);
     * the answer starts it with [proceed] or resumes the running one instead. The same game still running resumes
     * without asking, as does everything when Tandem can't see other apps (no Shizuku).
     */
    fun launch(ctx: Context, game: Game, bottom: Boolean? = null) {
        // The test app with the made-up library never opens somebody's real emulators, nor closes what runs in them.
        if (BuildConfig.PICTURES) { Log.i(TAG, "Not started: a made-up library starts nothing"); return }
        // A game that is still on the PC is offered for download instead (ui/ShopGet.kt).
        if (game.remote != null) { io.github.zahakj.tandem.ui.ShopGet.ask(game); return }
        SystemPrefs.init(ctx)
        when (val prepared = prepare(ctx, game)) {
            is LaunchProblem -> { Log.i(TAG, "Not started ${LogSafe.game(game.key)}: ${prepared.javaClass.simpleName}"); LaunchFx.problem = prepared }
            is Plan -> {
                // The emulator it was set to went from ES-DE's lists: said once, as it plays in another now.
                io.github.zahakj.tandem.ui.EsDeText.goneOnce(game, prepared.spec)?.let { io.github.zahakj.tandem.ui.Toasts.show(it) }
                // The game takes the screens: Play next, the Journal and Achievements are put away under it.
                io.github.zahakj.tandem.ui.StartMenu.forgetTool()
                io.github.zahakj.tandem.ui.Places.closeAll()
                // [bottom]: this once on the bottom (true) or top screen, whatever the game's own choice.
                val p = if (bottom == null || bottom == prepared.bottom) prepared
                else Plan(prepared.game, prepared.spec, prepared.intent, prepared.uri, bottom)
                // Never silent: a launch that waits says why (a test launch from the shell sees only the log).
                if (LaunchFx.busy || LaunchFx.closeAsk != null || LaunchFx.playerAsk != null || checking) {
                    Log.i(TAG, "Not started ${LogSafe.game(game.key)}: another launch is under way or waiting for an answer")
                    return
                }
                // A player from a platform file in ROMs/ that hasn't started a game before: the user says yes first (once).
                if (!game.platform.isApps && PlayerTrust.needsAsk(ctx, p.spec)) { LaunchFx.askPlayer(ctx, game, bottom, p.spec); return }
                begin(ctx, p, bottom)
            }
        }
    }

    /**
     * Starts [p], or brings its game back. The press is answered at once: what runs is looked at under the zoom, which the
     * look may hold on its last picture ([LaunchFx.run]). Only where another game is known to be open, and so may have to
     * be asked about, does the zoom itself wait. Where a game may be open the start waits for the answer as long as that
     * takes ([Processes.asked] gives up after 15 s); B calls it off meanwhile.
     */
    internal fun begin(ctx: Context, p: Plan, bottom: Boolean?) {
        val game = p.game
        val open = RunningGames.list.any { it.game?.key == game.key }
        // Already running: it comes back (open() resumes it, closing nothing), so there is nothing to ask and no reason for
        // the whole launch zoom. Said to run a while ago, it may have ended since: then it starts anew under the same zoom.
        if (!open) {
            // RetroArch came without the core this one needs: how to get it, instead of a black screen (once).
            if (CoreSteps.holds(ctx, p)) { steps(ctx, p, bottom); return }
            // Android apps never close anything (Tandem only brings them up), and asking may be switched off.
            if (game.platform.isApps || !RunningGames.askBeforeClosingOn()) { proceed(ctx, p); return }
        }
        io.github.zahakj.tandem.access.Access.ahead()
        io.github.zahakj.tandem.ui.Feel.thump()
        // Before the first look anything may be open.
        val held = !open && (RunningGames.list.isNotEmpty() || RunningGames.lookedAt == 0L)
        val wait = LaunchWait(ctx)
        val seen = scope.async(Dispatchers.IO) {
            runCatching { instead(ctx, p, bottom, open, wait) { isActive } }.getOrElse { Log.w(TAG, "What runs couldn't be looked at", it); null }
        }
        val look = scope.async {
            if (RunningGames.somethingMayRun()) return@async seen.await()
            val answer = withTimeoutOrNull(LOOK_MS) { listOf(seen.await()) }
            if (answer != null) return@async answer[0]
            Log.w(TAG, "What runs took too long to look at, and nothing was open: starting without it")
            seen.cancel(); wait.unseen = true
            null
        }
        if (!held) cue()
        if (LaunchFx.canAnimate()) { LaunchFx.play(ctx, p, quick = open, look = look, held = held, wait = wait); return }
        checking = true
        scope.launch {
            try {
                wait.until {
                    val other = look.await()
                    if (other != null) { if (wait.claim()) other(); return@until }
                    if (held) cue()
                    scope.async(Dispatchers.IO) { start(ctx, p, wait) }.await()?.let { LaunchFx.problem = it }
                }
            } finally { checking = false }
        }
    }

    /** The longest a launch waits for the look at what runs where nothing speaks for an open game. */
    private const val LOOK_MS = 1_500L

    /**
     * What comes instead of starting [p], for the main thread; null: it starts. [open]: its game was open when last looked,
     * [waited]: somebody still waits for the answer. What was seen stays with [wait]. Blocking.
     */
    private fun instead(ctx: Context, p: Plan, bottom: Boolean?, open: Boolean, wait: LaunchWait, waited: () -> Boolean): (() -> Unit)? {
        val game = p.game
        // One look for all of it, also where the list is only a moment old: open() goes by it.
        val snap = Processes.snapshot(maxAgeMs = 1500)
        wait.seen = snap
        if (open) {
            if (RunningGames.openNow(ctx, game.key) { snap }) return null
            if (CoreSteps.holds(ctx, p)) return { steps(ctx, p, bottom) }
            if (game.platform.isApps || !RunningGames.askBeforeClosingOn()) return null
        }
        val closing = RunningGames.wouldClose(ctx, p.spec.packageName, game.file.path, p.spec.component == LaunchSpec.ANY_APP, snap)
        if (closing == null && waited()) onMain { if (!toldCantSee) { toldCantSee = true; io.github.zahakj.tandem.ui.Toasts.show(Tx.s(R.string.play_cant_see_running)) } }
        if (closing.isNullOrEmpty()) return null
        return ask(ctx, p, closing)
    }

    private fun ask(ctx: Context, p: Plan, closing: List<RunningGame>): () -> Unit = {
        Log.i(TAG, "Waiting to start ${LogSafe.game(p.game.key)}: asking before closing ${closing.joinToString { it.pkg }}")
        LaunchFx.askToClose(ctx, p, closing)
    }

    private fun steps(ctx: Context, p: Plan, bottom: Boolean?) { CoreSteps.held(ctx); io.github.zahakj.tandem.ui.CoreStepsPanel.before(p, bottom) }

    /** What a launch sounds like. */
    internal fun cue() {
        io.github.zahakj.tandem.ui.GameSoundbites.stop()
        io.github.zahakj.tandem.ui.Sounds.launch()
    }

    /** Starts [p] without asking: the launch sound, then the animation (or straight away with motion off). */
    fun proceed(ctx: Context, p: Plan, quick: Boolean = false) {
        if (LaunchFx.busy) return
        io.github.zahakj.tandem.access.Access.ahead()
        cue()
        io.github.zahakj.tandem.ui.Feel.thump()
        if (LaunchFx.canAnimate()) { LaunchFx.play(ctx, p, quick); return }
        // No animation: still keep the Shizuku checks off the main thread.
        val wait = LaunchWait(ctx)
        checking = true
        scope.launch { try { wait.until { scope.async(Dispatchers.IO) { start(ctx, p, wait) }.await()?.let { LaunchFx.problem = it } } } finally { checking = false } }
    }

    /** A [Plan], or the [LaunchProblem] that stops [game] from starting. */
    fun prepare(ctx: Context, game: Game): Any {
        val bottom = LaunchDisplay.wantsBottom(game)
        if (game.platform.isApps) {
            val pkg = AndroidApps.packageOf(game)
            if (!AndroidApps.isLaunchable(ctx, pkg)) return LaunchProblem.AppMissing(game)
            return Plan(game, game.platform.allPlayers.first(), null, null, bottom)
        }
        // Peanuts' library not read yet (Tandem only just started): read it before deciding where a Switch game plays.
        if (game.platform.id in GameFinder.NATIVE && PeanutsNative.libraries.isEmpty() && android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            PeanutsNative.refreshNow()
        }
        // A launch line of the game's own that doesn't read stops here, rather than falling back to an emulator that
        // would be handed a .launch file (CustomLaunch.kt).
        (CustomLaunch.parsedFor(game, ctx.packageName) as? CustomLaunch.Parsed.Bad)?.let { bad ->
            return LaunchProblem.WontOpen(game, CustomLaunch.placeholder(), CustomLaunch.explain(bad))
        }
        val chosen = game.platform.playerFor(game)
            ?: return LaunchProblem.NoEmulator(game, game.platform.playersFor(game, game.platform.allPlayers).firstOrNull())
        if (!game.file.exists()) return LaunchProblem.FileMissing(game)
        // A shortcut of the user's for a DroidDeck or GameNative game starts from Tandem's file, which has every app's id.
        // A multi-disc game's playlist, or disc 1 for an emulator that can't open one (Discs.kt).
        val disc = Discs.launchFile(game, chosen)?.takeIf { it.exists() }
        // Asterwake and Banana Native read the .nup Peanuts made of a dump: they get that, not the dump.
        val file = AppLibraries.launchFile(game, chosen) ?: BananaNative.launchFile(game, chosen) ?: disc ?: game.file
        val spec = chosen.forFile(file)
        val shared = disc ?: game.file
        val uri = documentUri(ctx, shared) ?: Uri.fromFile(shared)
        val intent = try {
            if (OtherApps.isOther(spec)) OtherApps.intent(ctx, spec.packageName, uri, file) ?: return LaunchProblem.WontOpen(game, spec, null)
            else LaunchIntents.build(spec, game, uri, file)
        } catch (e: BadShortcutException) {
            return LaunchProblem.BadShortcut(game, e.message.orEmpty())
        } catch (e: IllegalArgumentException) {
            return LaunchProblem.WontOpen(game, spec, e.message)
        }
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        // Never Tandem itself, its own files, or (for a player from a file in ROMs/) any content but the game.
        LaunchGuard.refusal(ctx, spec, intent, uri)?.let { why ->
            Log.w(TAG, "Not started with ${spec.component}: $why")
            return LaunchProblem.WontOpen(game, spec, why)
        }
        return Plan(game, spec, intent, uri, bottom)
    }

    /**
     * Opens the emulator for [plan]. Returns a problem if it couldn't. Blocking (asks Shizuku): call off the main
     * thread. A hidden game in private mode may first take the handheld offline (Offline.kt). [wait]: until the game
     * opens it can still be called off.
     */
    fun start(ctx: Context, plan: Plan, wait: LaunchWait? = null): LaunchProblem? =
        // Stopped by something before it opened, it is over as well: B is the home's own again.
        try { startNow(ctx, plan, wait) } finally { wait?.claim() }

    private fun startNow(ctx: Context, plan: Plan, wait: LaunchWait?): LaunchProblem? {
        // Called off: no further step begins. One under way ends by itself, never half done.
        fun off() = wait?.dropped?.isCompleted == true
        if (off()) return LaunchProblem.Left(plan.game)
        // What this start changes of the radios is its own: one called off late leaves the next one's alone.
        val by = Any()
        fun failed(p: LaunchProblem): LaunchProblem { Offline.launchFailed(ctx, by); return p }
        onMain { io.github.zahakj.tandem.ui.GameSoundbites.stop() }
        val pkg = if (plan.game.platform.isApps) AndroidApps.packageOf(plan.game) else plan.spec.packageName
        if (!Offline.beforeLaunch(ctx, plan.game, pkg, by)) return failed(LaunchProblem.NotOffline(plan.game, plan))
        if (off()) return failed(LaunchProblem.Left(plan.game))
        // A save left half moved is put right first, or the game doesn't start on it.
        if (!plan.halfSave) io.github.zahakj.tandem.saves.SaveLink.beforeLaunch(plan.game, plan.spec)?.let { return failed(LaunchProblem.HalfSave(plan.game, plan, it == io.github.zahakj.tandem.saves.SaveLink.Half.Access)) }
        if (off()) return failed(LaunchProblem.Left(plan.game))
        // A Switch game in both Eden Duo and Peanuts Native carries on from whichever save is newer.
        // In the saves' own line: nothing syncs a save while this copies one.
        if (plan.game.platform.id == "switch" && !plan.halfSave) io.github.zahakj.tandem.saves.SaveLink.alone { if (off()) null else SaveSync.beforeLaunch(ctx, plan.game, pkg) }?.let { said -> onMain { io.github.zahakj.tandem.ui.Toasts.show(said) } }
        if (off()) return failed(LaunchProblem.Left(plan.game))
        // Then a newer save on the player's PC, if it answers in a moment.
        if (!plan.halfSave && !io.github.zahakj.tandem.saves.SaveLink.fetch(plan.game, plan.spec, ::off)) return failed(LaunchProblem.Left(plan.game))
        // What runs, seen while B still calls it off. A look that fails now doesn't undo the one before: a game seen open
        // is brought back, never started over.
        val snap = if (wait?.unseen == true) null else Processes.snapshot(maxAgeMs = 1500) ?: wait?.seen
        if (wait?.claim() == false) return failed(LaunchProblem.Left(plan.game))
        val problem = try { open(ctx, plan, snap) } catch (e: Exception) { Offline.launchFailed(ctx, by); throw e }
        return problem?.let(::failed)
    }

    private fun open(ctx: Context, plan: Plan, snap: Processes.Snapshot?): LaunchProblem? {
        val game = plan.game
        val options = LaunchDisplay.optionsFor(ctx, plan.bottom)
        // The bottom screen's details panel would sit on top of a game started down there.
        if (options != null) (ctx as? MainActivity)?.let { a -> a.runOnUiThread { a.hideBottomScreen(game = true) } }
        // A game left running on the other screen never sent Tandem to the background, so close its session here.
        onMain { Sessions.finish(ctx) }

        if (game.platform.isApps) {
            val pkg = AndroidApps.packageOf(game)
            val wasRunning = snap?.open(pkg) == true
            // Tandem's bottom-screen home first (when none is alive), so the companion and the game land above it.
            SecondaryHome.beforeLeave(ctx, pkg, game = true)
            // The bottom screen while it plays (GameCompanion.kt), opened first so the app, started last, keeps the controller.
            GameCompanion.show(ctx, game, pkg, bottom = options != null)
            CompanionApps.startFor(ctx, game, pkg, bottom = options != null)
            if (!AndroidApps.open(ctx, pkg, options)) { GameCompanion.dismiss(); CompanionApps.release(); return LaunchProblem.AppMissing(game) }
            GameSound.launched(ctx, pkg)
            onMain { Sessions.start(ctx, game, newPlay = !wasRunning, pkg = pkg) }
            io.github.zahakj.tandem.music.GameMix.started(ctx)
            return null
        }

        val spec = plan.spec
        if (PlayerTrust.needsAsk(ctx, spec)) return LaunchProblem.WontOpen(game, spec, "not allowed yet")
        val intent = plan.intent ?: return LaunchProblem.WontOpen(game, spec, null)
        val pkg = spec.packageName
        val key = "$pkg|${game.file.path}"
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val anyApp = spec.component == LaunchSpec.ANY_APP
        // Tandem's bottom-screen home first (when none is alive), so the companion and the game land above it.
        SecondaryHome.beforeLeave(ctx, if (anyApp) null else pkg, game = true)
        // Alive: the emulator's process exists, maybe only cached (its task gone, or back at its menu). Enough to close
        // it before starting; only a game still open in it is resumed.
        val running = if (anyApp) false else snap?.alive(pkg)
        val playing = !anyApp && snap?.playing(pkg) == true

        if (playing && prefs.getString(pkg, null) == key && RunningGames.stillOurs(ctx, pkg, snap)) {
            // The game's own task, moved to the front where it is (GameResume.kt); the launcher activity only when no
            // task is known, since starting it can open a new task and lose the game.
            val target = GameResume.target(snap?.tasks, pkg)
            val front = if (target == null) GameResume.launcherIntent(ctx, pkg) else null
            if (target != null || front != null) {
                // Where the game is, not where it would start: the companion goes on the other screen.
                val bottom = target?.let { GameResume.onBottom(it) } ?: (options != null)
                if (bottom && options == null) (ctx as? MainActivity)?.let { a -> a.runOnUiThread { a.hideBottomScreen(game = true) } }
                try {
                    // Brought back, not started: the companion's "Playing" carries on from this session's time.
                    val earlier = RunningGames.list.firstOrNull { it.pkg == pkg }?.let { RunningGames.sessionSeconds(it) } ?: 0L
                    GameCompanion.show(ctx, game, pkg, bottom = bottom, earlierMs = earlier * 1000)
                    CompanionApps.startFor(ctx, game, pkg, bottom = bottom)
                    SleepFreeze.launched(ctx, pkg)
                    if (target == null || !GameResume.bringBack(ctx, target)) {
                        val intent = front ?: GameResume.launcherIntent(ctx, pkg) ?: throw ActivityNotFoundException(pkg)
                        ctx.startActivity(intent, options ?: io.github.zahakj.tandem.ui.ScreenRoles.gameLaunchOptions(ctx))
                    }
                    onMain { Sessions.start(ctx, game, newPlay = false, pkg = pkg) }
                    Log.i(TAG, "Resumed ${LogSafe.game(game.key)} in $pkg" + (target?.let { " (task ${it.task} on display ${it.display})" } ?: ""))
                    return null
                } catch (e: Exception) {
                    Log.w(TAG, "Resume failed for ${LogSafe.game(game.key)} in $pkg, starting fresh", e)
                }
            }
        }
        // Only one game at a time, if that setting is on (no need for helper apps that close the previous game).
        if (running != null && RunningGames.closePreviousOn()) RunningGames.closeOthers(ctx, keep = pkg)
        // A different game is open in this emulator; some (Eden) ignore a new game while one is running.
        if (running == true) Shell.run("am", "force-stop", pkg)

        val uri = plan.uri
        if (uri?.scheme == "content" && !anyApp) {
            try {
                ctx.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (e: SecurityException) {
                Log.w(TAG, "Could not share ${LogSafe.game(game.key)} with $pkg", e)
            }
        }
        // The bottom screen while the game plays (GameCompanion.kt). Opened before the game, so the game, started last,
        // is the one with the controller.
        GameCompanion.show(ctx, game, if (anyApp) null else pkg, bottom = options != null)
        CompanionApps.startFor(ctx, game, if (anyApp) null else pkg, bottom = options != null)
        return try {
            if (!anyApp) SleepFreeze.launched(ctx, pkg)
            ctx.startActivity(intent, options ?: io.github.zahakj.tandem.ui.ScreenRoles.gameLaunchOptions(ctx))
            if (!anyApp) {
                prefs.edit().putString(pkg, key).apply()
                RunningGames.onStarted(ctx, pkg)
            } else RunningGames.stirred()
            onMain { Sessions.start(ctx, game, newPlay = true, pkg = pkg.takeIf { !anyApp }) }
            Log.i(TAG, "Started ${LogSafe.game(game.key)} with ${spec.name} on ${if (options != null) "bottom" else "main"} screen")
            null
        } catch (e: ActivityNotFoundException) {
            GameCompanion.dismiss()
            CompanionApps.release()
            Log.e(TAG, "No activity for ${spec.component}", e)
            if (Emulators.isInstalled(pkg)) LaunchProblem.WontOpen(game, spec, null) else LaunchProblem.NoEmulator(game, spec)
        } catch (e: SecurityException) {
            GameCompanion.dismiss()
            CompanionApps.release()
            Log.e(TAG, "Launch failed for ${LogSafe.game(game.key)} in $pkg", e)
            LaunchProblem.WontOpen(game, spec, e.message)
        } catch (e: IllegalArgumentException) {
            // Thrown for an unusable launch display, among others.
            GameCompanion.dismiss()
            CompanionApps.release()
            Log.e(TAG, "Launch failed for ${LogSafe.game(game.key)} in $pkg", e)
            LaunchProblem.WontOpen(game, spec, e.message)
        }
    }

    /** Play tracking and focus memory belong to the UI thread; [start] runs in the background. */
    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else Handler(Looper.getMainLooper()).post(block)
    }

    /** True when [game] is the last one started in its emulator and that emulator is still running. */
    fun canResume(ctx: Context, game: Game): Boolean {
        if (game.platform.isApps) return Processes.open(AndroidApps.packageOf(game)) == true
        val pkg = game.platform.playerFor(game)?.packageName ?: return false
        val last = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(pkg, null)
        // A few seconds' old answer is fine here, and keeps browsing from asking Shizuku on every game.
        return last == "$pkg|${game.file.path}" && Processes.playing(pkg) == true &&
            RunningGames.stillOurs(ctx, pkg, Processes.snapshot())
    }

    /** The file of the game Tandem last started in emulator [pkg], if any. */
    fun lastGamePath(ctx: Context, pkg: String): String? =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(pkg, null)?.substringAfter('|', "")?.ifEmpty { null }

    /**
     * Emulators that only open shared links (Eden, Cemu, melonDS) get a document link inside a folder the user gave
     * Tandem access to (the ROMs folder, or one added in Systems); access to that can be passed on, unlike a plain
     * file path.
     */
    internal fun documentUri(ctx: Context, file: File): Uri? {
        // Folders added with the folder picker come with their own access.
        for ((path, tree) in SystemPrefs.data.trees) {
            if (!file.path.startsWith("$path/")) continue
            val treeUri = Uri.parse(tree)
            val base = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            return DocumentsContract.buildDocumentUriUsingTree(treeUri, base.trimEnd('/') + "/" + file.path.removePrefix("$path/"))
        }
        val root = Environment.getExternalStorageDirectory().path
        val romsTree = Prefs.romsTree(ctx) ?: return null
        if (!file.path.startsWith("$root/")) return null
        return DocumentsContract.buildDocumentUriUsingTree(romsTree, "primary:" + file.path.removePrefix("$root/"))
    }
}


/**
 * Play time: a session starts when a game is launched and ends when Tandem is shown again. Sessions longer than
 * [MAX_SESSION_MS] are capped, in case the device slept with the game open.
 */
object Sessions {
    private const val PREFS = "session"
    private const val MAX_SESSION_MS = 6 * 60 * 60 * 1000L
    /** Shorter is a failed start or an accidental tap, not play: no play time, count or session. */
    const val MIN_PLAY_MS = 10_000L

    /**
     * Notes that [game] started. From now on it is the last game played ([opened]): Continue and "last played" follow
     * the launch itself. They used to wait for the return to Tandem and its 10 seconds, so a game opened and closed
     * quickly, or one whose return never came through the library (Tandem restarted while it ran, Home handing the
     * game back), left Continue on the game before. Play time, the play count and the session still wait until it
     * lasted a little while, see [finish]. Which game is open in which emulator, for resuming, is kept separately by
     * the launcher. [pkg]: the app it plays in, when that is known.
     */
    fun start(ctx: Context, game: Game, newPlay: Boolean, pkg: String? = null) {
        val now = System.currentTimeMillis()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("key", game.key).putLong("start", now).putBoolean("new", newPlay).putString("pkg", pkg)
            .putString("title", game.title.takeIf { !Privacy.isHidden(game) }).putString("system", game.platform.id).apply()
        io.github.zahakj.tandem.data.Store.update(game.key) { opened(it, now) }
        io.github.zahakj.tandem.data.HomeStore.start(game.key, now)
        // Wherever it was started from; one called off before it opened never comes here and keeps its paper.
        io.github.zahakj.tandem.ui.NewWrap.started(ctx.applicationContext, game.key)
        Offline.started()
        Immersion.started(ctx)
        Performance.started(ctx, game)
        DiscordPresence.playing(ctx, game, now)
        PadLink.gameStarted()
        io.github.zahakj.tandem.music.MusicLib.gameStarted(ctx.applicationContext, game.key, newPlay)
    }

    /** Called when Tandem comes back to the front. */
    fun finish(ctx: Context) { take(ctx)?.invoke() }

    /** The key of the game whose session is still open (started, and Tandem hasn't come back since), if any. */
    fun openKey(ctx: Context): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("key", null)

    /** When the open session began (wall clock), or 0. */
    fun openSince(ctx: Context): Long = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("start", 0L)

    /** The open session's game by name, and its system: known also where Android ended Tandem behind it and the library isn't read. Null for one that was hidden as it started. */
    fun openName(ctx: Context): Pair<String, String>? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { p -> p.getString("title", null)?.let { it to p.getString("system", null).orEmpty() } }

    /** The app the open session's game plays in, or null. */
    fun openApp(ctx: Context): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pkg", null)

    /**
     * Ends the session now (so a game started right after starts a new one) and returns the recording of it, to run
     * when convenient: recording changes the game's details, which recomposes the screens showing them, so coming
     * back to Tandem runs it after the first frames. Null when there is nothing to record.
     */
    fun take(ctx: Context): (() -> Unit)? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = prefs.getString("key", null) ?: return null
        DiscordPresence.stopped()
        Offline.gameEnded(ctx)
        Immersion.gameEnded(ctx)
        Performance.gameEnded(ctx)
        val start = prefs.getLong("start", 0)
        val newPlay = prefs.getBoolean("new", true)
        val now = System.currentTimeMillis()
        val elapsed = (now - start).coerceIn(0, MAX_SESSION_MS)
        prefs.edit().clear().apply()
        // A failed start or an accidental tap: no play time, count or session ("last played" came with the launch).
        if (elapsed < MIN_PLAY_MS) return null
        // A Steam game may have unlocked something: looked up in the background, announced when it has.
        SteamAchievements.afterSession(key)
        RaUnlocks.afterSession(ctx.applicationContext, key, start)
        io.github.zahakj.tandem.saves.SaveLink.ended(key)
        return {
            io.github.zahakj.tandem.data.Store.update(key) {
                val played = it.copy(playSeconds = it.playSeconds + elapsed / 1000, lastPlayed = now, playCount = it.playCount + if (newPlay) 1 else 0)
                // A real session moves a game out of the backlog (or out of having no status) into Playing.
                io.github.zahakj.tandem.data.GameStatus.afterSession(played, elapsed / 1000, now)
            }
            io.github.zahakj.tandem.data.HomeStore.addSession(key, start, elapsed / 1000)
            CoreSteps.played(ctx.applicationContext, key, elapsed / 1000)
        }
    }

    /** [m] once its game was opened at [now]: the last played, never moved back (a clock set back). Plain, for tests. */
    fun opened(m: io.github.zahakj.tandem.data.GameMeta, now: Long): io.github.zahakj.tandem.data.GameMeta =
        if (m.lastPlayed >= now) m else m.copy(lastPlayed = now)
}

/**
 * What Android keeps from apps, done with the shell's rights: by Tandem's own helper where the player turned the
 * handheld's device access on (access/Access.kt), else through Shizuku. Every feature asks here, and only here.
 */
object Shell {
    /** Commands may be run now, whichever way. Cheap; any thread. */
    fun ready(): Boolean = io.github.zahakj.tandem.access.Access.ready() || shizuku()

    /** Shizuku runs, allows Tandem, and wasn't turned off for it. */
    internal fun shizuku(): Boolean {
        if (io.github.zahakj.tandem.access.Access.off()) return false
        val ok = try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            false
        }
        // Shizuku may be running with its binder in Tandem's other process only: ask that one (ShizukuPeers).
        if (!ok) ShizukuPeers.nudge()
        return ok
    }

    /** Commands may also be run as root ([asRoot]): some things, like pausing other apps' processes, need that. */
    fun root(): Boolean = io.github.zahakj.tandem.access.Access.ready() || shizuku() && runCatching { Shizuku.getUid() == 0 }.getOrDefault(false)

    /**
     * Waits up to [timeoutMs] for [ready] in a process that has only just started (the helper and Shizuku's binder
     * arrive a moment after). Blocking: call off the main thread.
     */
    fun waitReady(timeoutMs: Long): Boolean {
        val end = android.os.SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            if (ready()) return true
            if (android.os.SystemClock.elapsedRealtime() >= end) return false
            Thread.sleep(250)
        }
    }

    /** [run] with what is allowed already, Shizuku or the helper: never through `su`, so no root app asks because of it. */
    fun runUnasked(vararg cmd: String): String? = spawn(cmd.asList())?.let { p -> said({ p }, cmd.firstOrNull().orEmpty()) }

    /** Runs one shell command and returns its output, or null when there is no way to. */
    fun run(vararg cmd: String): String? = exec(cmd, cmd.size)

    /**
     * [run] for a command that carries a secret (a Wi-Fi password) after its first [shown] arguments: a failure is
     * logged with those only, so the secret never reaches the log. Each argument goes to the process as it is, on
     * its own: no shell reads them.
     */
    fun runSecret(shown: Int, vararg cmd: String): String? = exec(cmd, shown)

    /**
     * [run] as root, where [root] says so: the helper's root part, or a Shizuku that runs as root itself. Null
     * without either. Blocking.
     */
    fun asRoot(vararg cmd: String): String? {
        val part = io.github.zahakj.tandem.access.Access.rootHelper()
        if (part != null) return said({ part.start(cmd.asList()) }, cmd.firstOrNull().orEmpty())
        return if (root()) run(*cmd) else null
    }

    private fun exec(cmd: Array<out String>, shown: Int, started: (Process) -> Unit = {}): String? {
        val what = cmd.take(shown).joinToString(" ") + if (shown < cmd.size) " …" else ""
        io.github.zahakj.tandem.access.Access.helper()?.let { h -> return said({ h.start(cmd.asList()) }, what, started) }
        // No Shizuku (its link down after Tandem was killed, say): root, on a handheld whose root Tandem may use.
        if (!shizuku()) return rootExec(cmd, shown, started)
        return said({ shizukuProcess(cmd) }, what, started)
    }

    /** All a program [start]ed prints until it ends; null when it couldn't start. [what] it was goes in the log then. */
    private fun said(start: () -> Process, what: String, started: (Process) -> Unit = {}): String? = try {
        val p = start()
        try {
            started(p)
            printed(p).also { p.waitFor() }
        } finally {
            release(p)
        }
    } catch (t: Throwable) {
        Log.w("Tandem", "Shell command failed: $what", t)
        null
    }

    /** All [p] prints until it ends. Its errors are read too, and dropped: more than a pipe holds would keep it from ending. */
    internal fun printed(p: Process): String {
        Thread({ runCatching { val b = ByteArray(8192); p.errorStream.use { while (it.read(b) >= 0) Unit } } }, "tandem-shell-errors").apply { isDaemon = true; start() }
        return p.inputStream.bufferedReader().readText()
    }

    private fun shizukuProcess(cmd: Array<out String>): Process {
        // newProcess is private in Shizuku 13, but still the simplest way to run a single command.
        val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        return m.invoke(null, arrayOf(*cmd), null, null) as Process
    }

    /** [exec] through `su`, when root may be asked (io.github.zahakj.tandem.monitor.RootShell); null otherwise. Blocking. */
    private fun rootExec(cmd: Array<out String>, shown: Int, started: (Process) -> Unit): String? = runCatching {
        if (!io.github.zahakj.tandem.monitor.RootShell.allowed()) return null
        // One line for `su -c`: each argument quoted, so nothing in it is read by the shell.
        val line = shellLine(cmd.asList())
        val p = ProcessBuilder("su", "-c", line).redirectErrorStream(false).start()
        started(p)
        val out = printed(p)
        if (!p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) { p.destroy(); return null }
        if (p.exitValue() != 0 && out.isEmpty()) null else out
    }.onFailure { Log.w("Tandem", "Root command failed: ${cmd.take(shown).joinToString(" ")}") }.getOrNull()

    /** Starts [cmd] and hands back the running process (its stdin, stdout), or null. */
    fun spawn(cmd: List<String>): Process? {
        val h = io.github.zahakj.tandem.access.Access.helper()
        if (h == null && !shizuku()) return null
        return try {
            h?.start(cmd) ?: shizukuProcess(cmd.toTypedArray())
        } catch (t: Throwable) {
            Log.w("Tandem", "Couldn't start ${cmd.firstOrNull()}", t)
            null
        }
    }

    /**
     * Shizuku keeps every process it starts in a static set until the process's binder dies, which only happens
     * when Shizuku itself goes away. Each command would otherwise stay referenced for as long as Tandem runs,
     * along with a binder and a death link (about two a minute while Tandem watches what is open).
     */
    private val cache: MutableSet<*>? by lazy {
        runCatching {
            ShizukuRemoteProcess::class.java.getDeclaredField("CACHE").apply { isAccessible = true }.get(null) as MutableSet<*>
        }.getOrNull()
    }

    /**
     * Runs the shell script at [script] (see [script]) as root: the helper's root part, which takes it out of the APK
     * itself, else `su` through Shizuku, each argument quoted. Its output, or null when there is no way to. Without
     * `su` the output is empty, so scripts print a word of their own to say they ran. Blocking: call off the main thread.
     */
    fun su(script: String, vararg args: String): String? = suExec(script, args.asList())

    private fun suExec(script: String, args: List<String>, gaveUp: () -> Boolean = { false }, started: (Process) -> Unit = {}): String? {
        fun run(): String? {
            // Nothing begins once nobody waits for it: it would come after what was done instead.
            if (gaveUp()) return null
            val part = io.github.zahakj.tandem.access.Access.rootHelper()
            return if (part != null) said({ part.script(File(script).name, args) }, File(script).name, started)
            else exec(arrayOf("su", "-c", shellLine(listOf("sh", script) + args)), 1, started)
        }
        return if (File(script).name.startsWith("save-")) oneScript(::run) else run()
    }

    private val scripts = Any()

    /** Runs [f], a step at saves (save-sync.sh, save-store.sh), once no other runs: two at one save would undo each other's work. Whoever has a time limit waits within it. */
    internal fun <T> oneScript(f: () -> T): T = synchronized(scripts, f)

    /** [su], given [ms] to answer: after that it is ended and counts as not having run (null). */
    fun suWithin(ms: Long, script: String, vararg args: String): String? =
        within(ms, args.firstOrNull().orEmpty()) { gaveUp, started -> suExec(script, args.asList(), gaveUp, started) }

    /** [run], given [ms] to answer in the same way: for what others wait on. */
    fun runWithin(ms: Long, vararg cmd: String): String? = within(ms, cmd.first()) { _, started -> exec(cmd, 1, started) }

    private fun within(ms: Long, name: String, f: (gaveUp: () -> Boolean, started: (Process) -> Unit) -> String?): String? {
        val lock = Any()
        var late = false
        var process: Process? = null
        return try {
            Within.run(ms, stop = { synchronized(lock) { late = true; process }?.destroy() }) {
                f({ synchronized(lock) { late } }) { p -> if (synchronized(lock) { process = p; late }) p.destroy() }
            }
        } catch (_: Within.Late) {
            Log.w("Tandem", "A command didn't answer in ${ms / 1000} s: $name")
            null
        }
    }

    /** Asset [name] copied out of the APK where root can read it (again whenever the app is updated): its path. */
    fun script(ctx: Context, name: String): String {
        val f = File(ctx.filesDir, name)
        val wanted = ctx.assets.open(name).use { it.readBytes() }
        if (!f.isFile || !f.readBytes().contentEquals(wanted)) f.writeBytes(wanted)
        return f.path
    }

    /**
     * Whether [p] still runs. Not [Process.isAlive]: for a process Shizuku started that throws for as long as it runs,
     * because the "hasn't exited" it waits for comes back from Shizuku as another exception (the one Java's own is a
     * kind of). Anything else means Shizuku itself is gone.
     */
    fun alive(p: Process): Boolean = try { p.exitValue(); false } catch (e: IllegalArgumentException) { true } catch (e: RuntimeException) { false }

    /** Whether [p] ends within [ms]; not Process.waitFor with a time, for the reason [alive] gives. Blocking. */
    fun ends(p: Process, ms: Long): Boolean {
        val until = System.nanoTime() + ms * 1_000_000
        while (alive(p)) { if (System.nanoTime() >= until) return false; Thread.sleep(10) }
        return true
    }

    /** Lets go of a finished process: closes its output, ends it on Shizuku's side and drops Shizuku's reference. */
    fun release(p: Process) {
        runCatching { p.inputStream.close() }
        runCatching { p.destroy() }
        runCatching { cache?.remove(p) }
    }
}

object Prefs {
    private const val NAME = "settings"

    fun romsTree(ctx: Context): Uri? =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("roms_tree", null)?.let(Uri::parse)

    fun setRomsTree(ctx: Context, uri: Uri) =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putString("roms_tree", uri.toString()).apply()

    /**
     * Whether first-run setup has a games folder: the ROMs folder's link (or all of internal storage's), or a games
     * folder picked anywhere else, which comes with its own link (SystemPrefs.trees).
     */
    fun hasGamesFolder(ctx: Context): Boolean =
        romsTree(ctx) != null || SystemPrefs.also { it.init(ctx) }.data.roots.isNotEmpty()
}

/**
 * Shizuku's binder, shared between Tandem's two processes (Tandem's own and Tandem Monitor's `:monitor`).
 *
 * Shizuku hands its binder only to a process that starts while no other process of the app runs. When Tandem's process
 * was restarted while `:monitor` lived on (a crash, Android reclaiming memory), Shizuku never sent it again: Tandem said
 * "Shizuku is off" while Shizuku ran (2026-12-05). And `:monitor`, which asks Tandem's process for it, got nothing when
 * it asked before Tandem's had it. So each process passes the binder to the other through Tandem Monitor's link
 * (MonitorLink, MonitorService): when they connect, and whenever one finds Shizuku missing ([nudge], at most every few
 * seconds). A binder taken from the other process is Shizuku's own; Shizuku still checks Tandem's permission itself.
 */
object ShizukuPeers {
    /** Asks the other process for the binder; set by whichever link this process has. */
    @Volatile var ask: (() -> Unit)? = null
    @Volatile private var askedAt = 0L

    fun nudge() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - askedAt < ASK_EVERY_MS) return
        askedAt = now
        runCatching { ask?.invoke() }
    }

    /** This process's living Shizuku binder, to hand over. */
    fun own(): android.os.IBinder? = runCatching { Shizuku.getBinder()?.takeIf { Shizuku.pingBinder() } }.getOrNull()

    /** A binder from the other process: taken when this process has none that lives. */
    fun take(b: android.os.IBinder?, pkg: String) {
        if (b == null || !b.pingBinder()) return
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return
        runCatching { Shizuku.onBinderReceived(b, pkg) }
            .onSuccess { Log.i("Tandem", "Shizuku's binder came from Tandem's other process") }
            .onFailure { Log.w("Tandem", "Shizuku's binder from the other process refused", it) }
    }

    private const val ASK_EVERY_MS = 5_000L
    const val X_BINDER = "shizuku"
}
