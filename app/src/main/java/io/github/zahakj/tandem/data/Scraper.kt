package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Privacy

import android.content.Context
import android.os.Process
import android.os.SystemClock
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableLongStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.BuildConfig
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Which games a scrape covers. Hidden games are always left out. */
sealed interface ScrapeScope {
    data object All : ScrapeScope
    data class System(val platformId: String) : ScrapeScope
    data class Folder(val platformId: String, val folder: String) : ScrapeScope
    data class One(val key: String) : ScrapeScope
}

data class ScrapeOptions(
    val kinds: Set<MediaKind>,
    val metadata: Boolean,
    val mode: ScrapeMode,
    val region: Region,
    val languages: List<String>,
    val details: Set<MetaType> = MetaType.entries.toSet(),
    /** Sources to ask, in order. */
    val sources: List<ScrapeSource> = ScrapeSource.defaultOrder,
    /** The user agreed to download (or refresh) the LaunchBox database first. */
    val downloadLaunchBox: Boolean = false,
    /** A name to search by instead of the game's title (Find art › Search by another name…); one game's run only. */
    val searchName: String? = null,
    /** The shape of cover to look for first, and the systems that have their own. */
    val coverShape: CoverShape = CoverShape.Box,
    val coverShapes: Map<String, CoverShape> = emptyMap(),
    /**
     * Only covers Tandem downloaded that aren't what the choices ask for: another shape ([Media.otherShape]), or found
     * under another order or style ([Media.otherChoice]). Where no source has a better one, the cover stays.
     */
    val reshape: Boolean = false,
    /** The kinds whose source order the player decided ([ScrapeSettings.chosenOrders]). */
    val orders: Map<MediaKind, List<ScrapeSource>> = emptyMap(),
    /** The style of cover to look for first. */
    val coverStyle: CoverStyle = CoverStyle.Any,
) {
    fun shapeFor(platformId: String): CoverShape = coverShapes[platformId] ?: coverShape

    /**
     * What the player chose for [platformId]'s covers besides their shape (an order, a style), in words to tell one
     * choice from another; null for nothing.
     */
    fun choices(platformId: String): String? {
        val order = orders[MediaKind.Box]
        if (order == null && coverStyle == CoverStyle.Any) return null
        return "${shapeFor(platformId)} $coverStyle ${order?.filter(sources::contains)?.joinToString(",") { it.name } ?: "-"}"
    }

    /** The details this run looks for. */
    val types: Set<MetaType> get() = if (metadata) details else emptySet()

    /**
     * What this run fetches for a game with details [m], [has] telling which art it already has (from any frontend,
     * or put there by hand; a picture an older Tandem kept smaller counts as not had, so it comes back sharper). Art
     * and details are judged separately: a game with every picture but no description still gets its details. Locked
     * fields (what the user picked or edited) are left out. [missed]: kinds no source had for it lately
     * ([ScrapeMarks]), left out too unless this run redoes everything.
     */
    fun needs(m: GameMeta, has: (MediaKind) -> Boolean): Pair<List<MediaKind>, List<MetaType>> = needs(m, { false }, has)

    fun needs(m: GameMeta, missed: (MediaKind) -> Boolean, has: (MediaKind) -> Boolean): Pair<List<MediaKind>, List<MetaType>> {
        val locked = m.lockedFields
        val force = mode == ScrapeMode.Refresh
        return kinds.filter { k -> k.field !in locked && (force || (!has(k) && !missed(k))) } to
            types.filter { t -> t.fields.any { it !in locked } && (force || t.missing(m)) }
    }

    companion object {
        /**
         * The art every scrape fetches, whatever else is picked: what the library's layouts and a game's own screen
         * show. Find art and Scrape library both ask for these ([from]), so they get the same.
         */
        val CORE_KINDS = setOf(MediaKind.Box, MediaKind.Hero, MediaKind.Logo, MediaKind.Gameplay)

        /**
         * The options for a scrape from settings [s], shared by Scrape library and a game's Find art so both fetch
         * the same things: the core art plus any extras picked, and the details picked. [mode] is the setting's unless
         * given (Find art redoes its one game); [also] adds kinds (pictures an older Tandem kept smaller). What the
         * user picked or edited by hand (locked fields) is never replaced.
         */
        fun from(s: ScrapeSettings, mode: ScrapeMode? = null, also: Set<MediaKind> = emptySet(), sources: List<ScrapeSource> = s.active) =
            ScrapeOptions(
                s.kinds + CORE_KINDS + also, s.metadata, mode ?: s.mode, s.regionPref, s.languageChain,
                // Only the details a source being asked can give: the rest would count as missing on every run.
                s.details.filter { t -> sources.any { t in it.details } }.toSet(),
                sources = sources, coverShape = s.coverShape, coverShapes = CoverShape.ofSystems(),
                orders = s.chosenOrders,
                // Only SteamGridDB knows a cover's style.
                coverStyle = if (ScrapeSource.SteamGridDb in sources) s.coverStyle else CoverStyle.Any,
            )

        /** Redo covers: see [reshape]. */
        fun reshape(s: ScrapeSettings) = from(s, ScrapeMode.Refresh).copy(kinds = setOf(MediaKind.Box), metadata = false, reshape = true)
    }
}

enum class RunState { Running, Paused, Done, Cancelled }

/** A cover (or other picture) that just arrived, for the live progress view. */
data class Found(val key: String, val title: String, val file: File)

/**
 * One scrape: what it covers and how far it got. The fields are Compose state, refreshed from the workers'
 * counters at most four times a second so a big run never floods the UI with recompositions.
 */
class ScrapeRun(val scope: ScrapeScope, val options: ScrapeOptions, val total: Int) {
    var state by mutableStateOf(RunState.Running)
    var done by mutableIntStateOf(0)
    var withArt by mutableIntStateOf(0)
    /** Games a source knew but whose downloads (or lookups) kept failing; another run may get them. */
    var failed by mutableIntStateOf(0)
    var withDetails by mutableIntStateOf(0)
    var upToDate by mutableIntStateOf(0)
    var bytes by mutableLongStateOf(0L)
    var current by mutableStateOf("")
    /** The source being asked right now ("LaunchBox", "libretro"…), for the progress card. */
    var source by mutableStateOf("")
    /** Seconds left at the recent pace, rounded so the label doesn't change every tick; null until there's a pace. */
    var eta by mutableStateOf<Int?>(null)
    /** True when the user paused it (rather than a game being in front). */
    var held by mutableStateOf(false)
    /** 0..1 while getting ready (downloading the LaunchBox database), else null. */
    var prep by mutableStateOf<Float?>(null)
    var recent by mutableStateOf<List<Found>>(emptyList())
    /** Keys of games nothing was found for. */
    var missed by mutableStateOf<List<String>>(emptyList())
    var notes by mutableStateOf<List<String>>(emptyList())
    /** Sources really asked about a game in this run (set up, and covering its system), by name, in order. */
    var asked by mutableStateOf<List<String>>(emptyList())
    /** The kinds of picture this run saved, for a one-game run's summary ("Found box art and hero"). */
    var gotKinds by mutableStateOf<Set<MediaKind>>(emptySet())
    val finished get() = state == RunState.Done || state == RunState.Cancelled
    val missedCount get() = missed.size
    /** Missed games no source knew at all (the rest of [missed] are [failed]). */
    val notFound get() = (missed.size - failed).coerceAtLeast(0)
}

/** Everything the chooser found for one game. */
data class Gallery(
    val byKind: Map<MediaKind, List<Candidate>>, val notes: List<String>,
    /** The sources that were asked and didn't answer, with their own words when they gave some. */
    val trouble: Map<ScrapeSource, String> = emptyMap(),
    /** True when nobody was asked at all ([notes] says why, unless there is no connection). */
    val unasked: Boolean = false,
    val offline: Boolean = false,
    /** Those of [trouble] that refused the key or login: asking again with the same one is no use. */
    val refused: Set<ScrapeSource> = emptySet(),
    /** Those of [trouble] whose limit is used up, and until when they are left alone. */
    val limits: Map<ScrapeSource, Long> = emptyMap(),
    /** Whose pictures of a kind are from an answer before this one, which brought none: the page keeps them and says what went wrong. */
    val kept: Set<Pair<MediaKind, ScrapeSource>> = emptySet(),
)

/**
 * Scraping. Runs in its own scope so it keeps going when the user leaves the scrape screen, pauses while a game
 * is in front, and only ever touches the network after the user starts it.
 *
 * It runs on its own few low-priority threads rather than Dispatchers.IO: that pool is also where Coil loads the
 * library's art, and a scrape decoding big downloads there made covers (and everything waiting on them) stall.
 */
object Scraper {
    /** Most games worked on at once, whatever ScreenScraper's account allows. */
    private const val MAX_WORKERS = 4

    private val pool = ThreadPoolExecutor(MAX_WORKERS + 1, MAX_WORKERS + 1, 20, TimeUnit.SECONDS, LinkedBlockingQueue()) { r ->
        // Background priority (and the background CPU group): the screens' frames always come first.
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "tandem-scrape").apply { isDaemon = true }
    }.apply { allowCoreThreadTimeOut(true) }.asCoroutineDispatcher()

    // Whatever slips past the run's own catches is logged, not left to crash the app.
    private val scope = CoroutineScope(SupervisorJob() + pool + kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.e("Tandem", "Scrape failed", e) })
    private var job: Job? = null
    private var appContext: Context? = null

    var run by mutableStateOf<ScrapeRun?>(null)
        private set

    /** True while Tandem is in the background (a game is running): workers wait before their next step. */
    val backgrounded = MutableStateFlow(false)

    /** True while the user has paused the run. */
    private val held = MutableStateFlow(false)

    /** Workers wait while this is true. */
    private val blocked = combine(backgrounded, held) { a, b -> a || b }.stateIn(scope, SharingStarted.Eagerly, false)

    val running get() = run?.finished == false

    fun init(ctx: Context) { appContext = ctx.applicationContext; ScrapeMarks.init(ctx.filesDir) }

    /** True on a metered connection (mobile data, a hotspot). */
    fun metered(): Boolean = appContext?.let { LaunchBoxDb.metered(it) } == true

    /** Games a scope covers, never including hidden ones. */
    fun gamesIn(scope: ScrapeScope): List<Game> {
        val all = Libraries.games
        val picked = when (scope) {
            ScrapeScope.All -> all
            is ScrapeScope.System -> all.filter { it.platform.id == scope.platformId }
            is ScrapeScope.Folder -> all.filter { it.platform.id == scope.platformId && it.group == scope.folder }
            is ScrapeScope.One -> all.filter { it.key == scope.key }
        }
        return picked.filter { !Privacy.isHidden(it) }
    }

    /** Options for a scrape from the user's settings: see [ScrapeOptions.from]. */
    fun options(mode: ScrapeMode? = null, also: Set<MediaKind> = emptySet()): ScrapeOptions =
        ScrapeOptions.from(ScrapeConfig.settings, mode, also)

    /**
     * What [g] would get from a run with [o]: the art kinds and details it lacks (Media.has, sharper art too), less
     * the kinds no source had for it lately.
     */
    fun needsOf(g: Game, o: ScrapeOptions): Pair<List<MediaKind>, List<MetaType>> =
        if (o.reshape) (if (Media.otherChoice(g, o)) listOf(MediaKind.Box) else emptyList<MediaKind>()) to emptyList()
        else o.needs(g.meta, { k -> ScrapeMarks.missed(ScrapeMarks.key(g), k) }) { k -> Media.has(g, k) && !Media.shrunk(g, k) && !Media.unsure(g, k) }
            // An arcade set's own title tells it from the game's other sets, which a source names alike.
            .let { (kinds, types) -> if (ArcadeNames.of(g) == null) kinds to types else kinds to types - MetaType.Name }

    /**
     * Why LaunchBox can't be used for [scope] yet: null when it's ready (or off), else what's missing. The scrape
     * screen asks before downloading (it's about 100 MB).
     */
    fun launchBoxNeeds(scope: ScrapeScope, options: ScrapeOptions): Set<String>? {
        if (ScrapeSource.LaunchBox !in options.sources) return null
        val wanted = gamesIn(scope).mapNotNull { ScrapeSystems.launchBox(it) }.toSet()
        if (wanted.isEmpty()) return null
        return wanted.takeIf { LaunchBoxDb.missing(it) }
    }

    /** Starts a scrape. Returns false when one is already running or there is nothing to do. */
    fun start(scrapeScope: ScrapeScope, options: ScrapeOptions): Boolean {
        if (running) return false
        if (io.github.zahakj.tandem.NetGate.closed) return false
        val ctx = appContext ?: return false
        val games = gamesIn(scrapeScope)
        if (games.isEmpty()) return false
        val r = ScrapeRun(scrapeScope, options, games.size)
        held.value = false
        run = r
        job = scope.launch {
            try {
                execute(ctx, r, games)
            } catch (e: Throwable) {
                rethrowCancel(e)
                android.util.Log.w("Tandem", "Scrape stopped", e)
                withContext(Dispatchers.Main) { r.notes = r.notes + Tx.s(R.string.scrape_note_stopped_early); r.state = RunState.Done }
            }
        }
        return true
    }

    fun cancel() {
        val r = run ?: return
        if (r.finished) return
        job?.cancel()
        held.value = false
        r.state = RunState.Cancelled
    }

    /** Pauses or resumes the run (the games being worked on finish first). */
    fun togglePause() {
        val r = run ?: return
        if (r.finished) return
        val hold = !held.value
        held.value = hold
        r.held = hold
        r.state = if (hold || backgrounded.value) RunState.Paused else RunState.Running
    }

    /** Forgets a finished run (back to the setup view). */
    fun dismiss() { if (run?.finished == true) run = null }

    /** What was found is saved at least this often, or as soon as this many games have something. */
    private const val FLUSH_MS = 5_000L
    private const val FLUSH_GAMES = 20
    /** As many games as IGDB is asked the times of in one go: few enough that they come while one looks on. */
    private const val TIMES_AT_ONCE = 40

    // -----------------------------------------------------------------------------------------------------------

    /** Counters the workers update; copied into the [ScrapeRun] by a ticker. */
    private class Progress {
        val done = AtomicInteger()
        val withArt = AtomicInteger()
        val failed = AtomicInteger()
        val withDetails = AtomicInteger()
        val upToDate = AtomicInteger()
        val bytes = AtomicLong()
        @Volatile var current = ""
        @Volatile var source = ""
        @Volatile var prep: Float? = null
        val recent = ConcurrentLinkedQueue<Found>()
        val missed = ConcurrentLinkedQueue<String>()
        val notes = ConcurrentLinkedQueue<String>()
        val asked = java.util.concurrent.CopyOnWriteArraySet<ScrapeSource>()
        val gotKinds = java.util.concurrent.ConcurrentHashMap.newKeySet<MediaKind>()
        val pending = ConcurrentHashMap<String, (GameMeta) -> GameMeta>()
        /** Bumped whenever one of the lists changes, so the UI copies them only then. */
        val listVersion = AtomicInteger()
        var publishedVersion = -1
        /** (time, games done) over the last minute or so, for the time left. Main thread only. */
        val pace = ArrayDeque<Pair<Long, Int>>()

        fun note(text: String) { if (text !in notes) { notes += text; listVersion.incrementAndGet() } }
        fun found(f: Found) { recent += f; while (recent.size > 40) recent.poll(); listVersion.incrementAndGet() }
        fun miss(key: String) { missed += key; listVersion.incrementAndGet() }
    }

    private suspend fun execute(ctx: Context, r: ScrapeRun, games: List<Game>) {
        val p = Progress()
        val cfg = ScrapeConfig.settings
        val o = r.options
        val libretro = Libretro(ctx.cacheDir, o.languages)

        coroutineScope {
            // Copy progress to the UI four times a second, and save what was found in batches: each change to the
            // library's details makes every screen showing games look again, so never once per game.
            val ticker = launch(Dispatchers.Main) {
                var lastFlush = SystemClock.uptimeMillis()
                while (isActive) {
                    publish(p, r)
                    val now = SystemClock.uptimeMillis()
                    val due = p.pending.size >= FLUSH_GAMES || now - lastFlush >= FLUSH_MS || blocked.value
                    if (due && p.pending.isNotEmpty()) { flush(p); lastFlush = now }
                    delay(250)
                }
            }
            try {
                val src = o.sources
                // Set up, but not there today: what is found without them is looked for again.
                val unreachable = HashSet<ScrapeSource>()
                var ss: ScreenScraper? = null
                var ssThreads = 1
                if (ScrapeSource.ScreenScraper in src && cfg.hasScreenScraper) {
                    p.current = Tx.s(R.string.scrape_now_ss_sign_in)
                    try {
                        val s = ScreenScraper(cfg)
                        ssThreads = runInterruptible { s.signIn() }
                        ss = s
                        ScrapeConfig.update { it.copy(ssVerifiedUser = it.ssUser, ssThreads = ssThreads) }
                    } catch (e: SourceDown) {
                        if (e.passing) unreachable += ScrapeSource.ScreenScraper
                        p.note(e.message ?: Tx.s(R.string.scrape_note_ss_unavailable))
                    } catch (e: Throwable) { rethrowCancel(e)
                        if (passing(e)) unreachable += ScrapeSource.ScreenScraper
                        p.note(Tx.s(R.string.scrape_note_ss_unreachable))
                    }
                }
                var igdb: Igdb? = null
                if (ScrapeSource.Igdb in src && cfg.hasIgdb) {
                    p.current = Tx.s(R.string.scrape_now_igdb_sign_in)
                    try {
                        igdb = Igdb(cfg.igdbClientId, cfg.igdbSecret).also { runInterruptible { it.signIn() } }
                    } catch (e: SourceDown) {
                        if (e.passing) unreachable += ScrapeSource.Igdb
                        p.note(e.message ?: Tx.s(R.string.scrape_note_igdb_unavailable))
                    } catch (e: Throwable) { rethrowCancel(e)
                        if (passing(e)) unreachable += ScrapeSource.Igdb
                        p.note(Tx.s(R.string.scrape_note_igdb_unreachable))
                    }
                }
                val launchBox = prepareLaunchBox(ctx, r, p, games)
                if (o.downloadLaunchBox && LaunchBoxDb.info == null) unreachable += ScrapeSource.LaunchBox
                if (o.types.isNotEmpty() && src.none { s -> o.types.any { it in s.details } }) {
                    p.note(Tx.s(R.string.scrape_note_details_need))
                }
                val sources = RunSources(
                    order = src, options = o, libretro = libretro, ss = ss, ssThreads = ssThreads, launchBox = launchBox,
                    iidb = if (ScrapeSource.Iidb in src) runCatching { IidbKey.client(patient = true) }.getOrElse {
                        p.note(Tx.s(R.string.scrape_iidb_key_error))
                        null
                    } else null,
                    igdb = igdb, sgdb = if (ScrapeSource.SteamGridDb in src && cfg.hasSteamGridDb) SteamGridDb(cfg.sgdbKey) else null,
                    hltb = if (ScrapeSource.Hltb in src) Hltb() else null, note = p::note, unreachable = unreachable,
                )
                val w = Worker(p, o, sources)

                // A few games at once: enough to hide network latency, few enough to stay gentle on the device.
                eachGame(games, maxOf(3, ssThreads).coerceAtMost(MAX_WORKERS), before = { waitIfBackgrounded(r) },
                    failed = { g, e -> gameFailed(g, e); p.failed.incrementAndGet(); p.miss(g.key) },
                    after = { p.done.incrementAndGet() },
                ) { g -> withItsCard(g, { waitForCard(r, p, g) }) { w.process(g) }; w.lateTimes() }
                w.lateTimes(all = true)
                p.current = ""
                p.source = ""
                withContext(Dispatchers.Main) { flush(p); publish(p, r); r.state = RunState.Done }
            } catch (e: CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { flush(p); publish(p, r); r.state = RunState.Cancelled }
                throw e
            } finally {
                ticker.cancel()
            }
        }
    }

    /**
     * Gets the LaunchBox database ready and looks every game of the run up in it (on the device, no network).
     * Downloads it first when the user agreed to, or refreshes a month-old copy when on Wi-Fi.
     */
    private suspend fun prepareLaunchBox(ctx: Context, r: ScrapeRun, p: Progress, games: List<Game>): Map<String, LbGame> {
        if (ScrapeSource.LaunchBox !in r.options.sources) return emptyMap()
        val wanted = games.mapNotNull { ScrapeSystems.launchBox(it) }.toSet()
        if (wanted.isEmpty()) return emptyMap()
        val info = LaunchBoxDb.info
        val refresh = info != null && info.stale && !LaunchBoxDb.metered(ctx)
        if (r.options.downloadLaunchBox || refresh) {
            p.current = Tx.s(if (info == null) R.string.scrape_now_lb_downloading else R.string.scrape_now_lb_refreshing)
            try {
                runInterruptible {
                    LaunchBoxDb.download(LaunchBoxDb.wantedPlatforms() + wanted) { f ->
                        p.current = Tx.s(R.string.scrape_now_lb_progress, (f * 100).toInt())
                        p.prep = f
                    }
                }
            } catch (e: Throwable) {
                rethrowCancel(e)
                if (e is java.io.InterruptedIOException) throw CancellationException("cancelled")
                android.util.Log.w("Tandem", "LaunchBox download failed", e)
                p.note(Tx.s(when {
                    !LaunchBoxDb.online(ctx) -> R.string.scrape_note_lb_offline
                    LaunchBoxDb.info == null -> R.string.scrape_note_lb_failed
                    else -> R.string.scrape_note_lb_refresh_failed
                }))
            } finally {
                p.prep = null
            }
        }
        val index = LaunchBoxDb.index()
        if (index == null) {
            p.note(Tx.s(R.string.scrape_note_lb_needs))
            return emptyMap()
        }
        if (wanted.any { !index.has(it) } && LaunchBoxDb.info?.platforms?.containsAll(wanted) != true) {
            p.note(Tx.s(R.string.scrape_note_lb_missing_systems))
        }
        p.current = Tx.s(R.string.scrape_now_lb_looking)
        return try {
            runInterruptible { index.find(RunSources.launchBoxQueries(games, r.options.searchName)) }
        } catch (e: Throwable) {
            rethrowCancel(e)
            android.util.Log.w("Tandem", "LaunchBox lookup failed", e)
            p.note(Tx.s(R.string.scrape_note_lb_unreadable))
            emptyMap()
        }
    }

    /** Does [work] for [g] once its place is there: a card that is out is waited for ([back]), and one that goes in the middle has it done again. */
    internal suspend fun withItsCard(g: Game, back: suspend () -> Unit, work: suspend () -> Unit) {
        while (true) {
            if (ArtHome.away(g)) back()
            try { work(); return } catch (_: ArtAway) {}
        }
    }

    /** Waits while the place for [g]'s art is on a card that is out, and says so. */
    private suspend fun waitForCard(r: ScrapeRun, p: Progress, g: Game) {
        p.note(Tx.s(R.string.artplace_scrape_waits))
        withContext(Dispatchers.Main) { if (r.state == RunState.Running) r.state = RunState.Paused }
        while (ArtHome.away(g)) delay(CARD_MS)
        withContext(Dispatchers.Main) { if (r.state == RunState.Paused && !blocked.value) r.state = RunState.Running }
    }

    private const val CARD_MS = 1_500L

    private suspend fun waitIfBackgrounded(r: ScrapeRun) {
        if (!blocked.value) return
        withContext(Dispatchers.Main) { if (r.state == RunState.Running) r.state = RunState.Paused }
        blocked.first { !it }
        withContext(Dispatchers.Main) { if (r.state == RunState.Paused) r.state = RunState.Running }
    }

    /** Logs why one game's scrape went wrong; the run goes on with the next. */
    private fun gameFailed(g: Game, e: Throwable) {
        android.util.Log.w("Tandem", "Scrape of ${io.github.zahakj.tandem.LogSafe.game(g.key)} failed", e)
        // Whatever it held is garbage now: give the memory back before the next big picture.
        if (e is OutOfMemoryError) System.gc()
    }

    private fun publish(p: Progress, r: ScrapeRun) {
        r.done = p.done.get(); r.withArt = p.withArt.get(); r.withDetails = p.withDetails.get(); r.failed = p.failed.get()
        r.upToDate = p.upToDate.get(); r.bytes = p.bytes.get(); r.current = if (Libretro.readingLists) Tx.s(R.string.scrape_now_lists) else p.current; r.source = p.source; r.prep = p.prep
        r.eta = eta(p, r)
        val v = p.listVersion.get()
        if (v != p.publishedVersion) {
            p.publishedVersion = v
            r.recent = p.recent.toList().asReversed().distinctBy { it.key }
            r.missed = p.missed.distinct()
            r.notes = p.notes.toList()
        }
        if (r.asked.size != p.asked.size) r.asked = p.asked.sortedBy { r.options.sources.indexOf(it) }.map { it.label }
        if (r.gotKinds.size != p.gotKinds.size) r.gotKinds = p.gotKinds.toSet()
    }

    /** Seconds left at the pace of the last minute, rounded; null while paused or before there's a pace. */
    private fun eta(p: Progress, r: ScrapeRun): Int? {
        val now = SystemClock.uptimeMillis()
        val done = p.done.get()
        if (r.state != RunState.Running || p.prep != null) { p.pace.clear(); return null }
        if (p.pace.lastOrNull()?.second != done) p.pace.addLast(now to done)
        while (p.pace.size > 2 && now - p.pace.first().first > 60_000) p.pace.removeFirst()
        val (t0, d0) = p.pace.firstOrNull() ?: return null
        val left = r.total - done
        if (left <= 0) return null
        if (done - d0 < 2) return r.eta
        val secs = ((now - t0) / 1000.0 / (done - d0) * left).toInt()
        // Coarser as it grows: 5 s steps under two minutes, then whole minutes.
        return if (secs < 120) (secs + 4) / 5 * 5 else (secs + 59) / 60 * 60
    }

    /** What a run does with [g], on its own: for the tests. */
    internal suspend fun scrapeOne(g: Game, o: ScrapeOptions, sources: RunSources) = Progress().let { p -> Worker(p, o, sources).run { process(g); lateTimes(all = true) }; flush(p) }

    private fun flush(p: Progress) {
        if (p.pending.isEmpty()) return
        val batch = HashMap(p.pending)
        // Only what was copied: a time may have come for the same game since.
        batch.forEach { (k, v) -> p.pending.remove(k, v) }
        Store.updateAll(batch)
    }

    /**
     * Scrapes single games. Shared by every worker coroutine of a run. Sources are asked in the user's order, each
     * only for what the ones before couldn't fill, and each at most once per game.
     */
    private class Worker(val p: Progress, val o: ScrapeOptions, val sources: RunSources) {
        /** Only a debug build says why it chose a picture: the trace carries the titles of the player's games. */
        private val trace: ScrapeTrace = if (BuildConfig.DEBUG) LogcatScrapeTrace else NoScrapeTrace

        init {
            trace.line("run: region ${o.region.code}, pictures from ${RegionChain.of(o.region).codes}, text languages ${o.languages}, sources ${sources.order.map { it.name }}")
        }

        suspend fun process(g: Game) {
            val opened = HashMap<String, File>()
            try { process(g, opened) } finally { opened.values.forEach { it.delete() } }
        }

        /** [opened]: covers downloaded to see their shape, by address, so choosing one doesn't fetch it twice. */
        private suspend fun process(g: Game, opened: MutableMap<String, File>) {
            val m = g.meta
            // Checked again here: the user may have hidden it after the run started.
            if (m.hidden || Privacy.isHidden(g)) return
            p.current = g.title
            val force = o.mode == ScrapeMode.Refresh
            val (kinds, types) = needsOf(g, o)
            // Pictures fetched again only to be sharper: marked as checked afterwards, however it went.
            val resharpen = kinds.filter { Media.shrunk(g, it) }
            // Pictures it has, looked for again because a source was away the last time.
            val again = if (force) emptySet() else kinds.filterTo(HashSet()) { Media.unsure(g, it) }
            val clip = appContext?.takeIf { !o.reshape && Store.settings.look.gameSoundbites && ScrapeSource.Iidb in sources.order &&
                sources.covers(ScrapeSource.Iidb, g) }?.let { SoundbiteCache.file(it, g.key) }
            val miss = clip?.let { SoundbiteCache.missFile(it, sources.nameOf(g), g.platform.title, o.region) }
            val needClip = clip != null && miss != null && SoundbiteCache.needsDownload(clip, miss, force)
            if (kinds.isEmpty() && types.isEmpty() && !needClip) { p.upToDate.incrementAndGet(); return }

            val hits = HashMap<ScrapeSource, Hit?>()
            var found: String? = null
            suspend fun hitOf(s: ScrapeSource): Hit? {
                if (s in hits) return hits[s]
                waitWhileBackgrounded()
                if (s != ScrapeSource.Hltb && sources.covers(s, g)) p.asked += s
                p.source = s.label
                return sources.lookup(s, g, kinds, needClip, found).also { hits[s] = it }
            }

            // Details: each field from the first source that has it.
            val own = sources.hackOf(g)
            // IGDB is asked for the times of many games at once, so those come on their own ([timeOf]).
            val alone = MetaType.TimeToBeat in types && ScrapeSource.Igdb in sources.order
            var details = detailsFrom(sources.order, if (alone) types - MetaType.TimeToBeat else types, own, { t, s -> trace.line("${g.title}: ${t.name} from ${s.name}") }) { src -> hitOf(src)?.also { if (found == null) found = it.details.name } }
            val later = alone && timeOf(g, ::hitOf) { details = details.copy(time = it) }
            val filled = types.filterTo(HashSet(), details::has)

            // Pictures and clips: the first source with one that downloads.
            val saved = HashMap<MediaKind, File>()
            var boxUrl: String? = null
            var offered = false
            val offeredKinds = HashSet<MediaKind>()
            for (k in kinds) {
                val key = ScrapeMarks.key(g)
                val asked = HashSet<ScrapeSource>()
                val shape = if (k == MediaKind.Box) o.shapeFor(g.platform.id) else CoverShape.Box
                val title = "${k.name} \"${g.title}\""
                val order = sources.orderFor(k, g)
                val choices = if (k == MediaKind.Box) o.choices(g.platform.id) else null
                /* [own]: only what sources have of this hack itself, not of the game it was made from. */
                suspend fun look(own: HackName?) {
                    suspend fun hit(s: ScrapeSource): Hit? = hitOf(s)?.takeIf { own?.isOriginal(it.title) != true }
                    suspend fun covers(from: List<ScrapeSource>, shape: CoverShape, styled: Boolean) {
                        val shaped = ShapeSearch(
                            from, shape,
                            offer = { s -> hit(s)?.covers(shape).orEmpty().filter { it.styled || !styled }.also { asked += s } },
                            open = { s, art -> p.source = s.label; open(s, g, art.url, opened) },
                            sizeOf = Media::sizeOf,
                            save = { s, art, file ->
                                if (k in again && sources.unsure(asked, g, k)) null
                                else keep(g, k, file, s)?.also { boxUrl = art.url }
                            },
                            trace = trace, label = title,
                        )
                        shaped.run()?.let { saved[k] = it.file }
                        if (shaped.offered) { offered = true; offeredKinds += k }
                    }
                    // The shape first, then the style, then the order: each only where the one before has nothing.
                    val style = if (k == MediaKind.Box && o.coverStyle != CoverStyle.Any) order.filter { it == ScrapeSource.SteamGridDb } else emptyList()
                    if (shape != CoverShape.Box) {
                        if (style.isNotEmpty()) covers(style, shape, styled = true)
                        if (k !in saved) covers(order, shape, styled = false)
                    }
                    // With a shape asked for and not found, today's choice; Redo covers then keeps a cover it has nothing better for.
                    val keep = o.reshape && (choices == null || (shape != CoverShape.Box && !Media.otherShape(g, shape)))
                    if (k !in saved && !keep && style.isNotEmpty()) covers(style, CoverShape.Box, styled = true)
                    val search = ArtSearch(
                        if (k in saved || keep) emptyList() else order,
                        offer = { s -> asked += s; hit(s)?.media?.invoke(k).orEmpty() },
                        fetch = { s, art ->
                            p.source = s.label
                            // Still not every source: the picture it has stays, and is looked for once more.
                            if (k in again && sources.unsure(asked, g, k)) null
                            else (opened[art.url]?.let { f -> keep(g, k, f, s) } ?: download(g, k, art.url, s))
                                ?.also { if (k == MediaKind.Box) boxUrl = art.url }
                        },
                        trace = trace,
                        label = title,
                        preferred = sources.promoted(k, g),
                        inOrder = sources.inOrder(k),
                    )
                    search.run()?.let { saved[k] = it.file }
                    if (search.offered) { offered = true; offeredKinds += k }
                }
                own?.let { look(it) }
                if (k !in saved) look(null)
                val unsure = sources.unsure(asked, g, k)
                when {
                    k in saved -> ScrapeMarks.found(key, k)
                    k !in offeredKinds && !unsure && !o.reshape -> ScrapeMarks.miss(key, k)
                }
                if (choices != null && !unsure && (k in saved || o.reshape)) ScrapeMarks.choose(key, k, choices)
                if (!unsure) ScrapeMarks.settle(key, k) else if (k in saved || k in again) ScrapeMarks.doubt(key, k)
            }
            resharpen.forEach { ScrapeMarks.check(g.key, it) }

            val savedClip = if (needClip) {
                val result = hitOf(ScrapeSource.Iidb)
                if (result?.soundbiteMissing == true) SoundbiteCache.rememberMiss(miss)
                val urls = result?.soundbites.orEmpty()
                if (urls.isNotEmpty()) {
                    // Once iiDB offers a clip, ordinary scrapes should retry even if the download fails.
                    miss.delete()
                    offered = true
                }
                urls.take(2).any { url ->
                    waitWhileBackgrounded()
                    try {
                        runInterruptible {
                            p.bytes.addAndGet(SoundbiteCache.download(clip, url).toLong())
                        }
                        true
                    } catch (e: Throwable) {
                        rethrowCancel(e)
                        false
                    }
                }
            } else false

            if (saved.isNotEmpty() || filled.isNotEmpty()) {
                val paths = saved.mapValues { it.value.path }
                val d = details
                val types2 = filled.toSet()
                val cover = boxUrl
                val prev = p.pending[g.key]
                p.pending[g.key] = { meta -> apply(prev?.invoke(meta) ?: meta, paths, d, types2, force, cover) }
            }
            if (saved.isNotEmpty() || savedClip) {
                p.gotKinds.addAll(saved.keys)
                p.withArt.incrementAndGet()
                val shown = saved[MediaKind.Box] ?: saved.entries.firstOrNull { it.key != MediaKind.Video }?.value
                if (shown != null) p.found(Found(g.key, g.title, shown))
                io.github.zahakj.tandem.ui.Sounds.found()
            }
            if (filled.isNotEmpty()) p.withDetails.incrementAndGet()
            if (saved.isEmpty() && filled.isEmpty() && !savedClip && types.isEmpty() && !needClip && again.containsAll(kinds)) p.upToDate.incrementAndGet()
            else if (saved.isEmpty() && filled.isEmpty() && !savedClip && !later) {
                // A source had pictures but none would download: a failure (worth another try), not just a miss.
                if (offered) p.failed.incrementAndGet()
                p.miss(g.key)
            }
        }

        /** Games waiting for IGDB's times: each with its number there ([askable] before they are sent). */
        private val waiting = ConcurrentLinkedQueue<Pair<Game, Int>>()

        /**
         * [g]'s time from the first source, in the player's order, that has it: [got] now, or true when IGDB is to be
         * asked for it with others ([lateTimes]).
         */
        private suspend fun timeOf(g: Game, hitOf: suspend (ScrapeSource) -> Hit?, got: (TimeToBeat) -> Unit): Boolean {
            for (s in sources.order) if (MetaType.TimeToBeat in s.details) {
                val h = hitOf(s) ?: continue
                if (s == ScrapeSource.Igdb && h.igdbId > 0) { waiting += g to h.igdbId; return true }
                h.details.time?.takeIf { it.any }?.let { got(it); return false }
            }
            return false
        }

        /** IGDB's times for the games waiting, once there are enough of them (or [all]); the sources after it for those it has none of. */
        suspend fun lateTimes(all: Boolean = false) {
            if (!all && waiting.size < TIMES_AT_ONCE) return
            val now = ArrayList<Pair<Game, Int>>()
            while (true) now += waiting.poll() ?: break
            if (now.isEmpty()) return
            waitWhileBackgrounded()
            // Hidden while it waited: its number isn't sent either.
            now.retainAll(askable(now) { Privacy.isHidden(it) })
            if (now.isEmpty()) return
            val times = sources.times(now.map { it.second })
            val after = sources.order.dropWhile { it != ScrapeSource.Igdb }.drop(1).filter { MetaType.TimeToBeat in it.details }
            for ((g, id) in now) {
                var t = times[id]
                for (s in after) {
                    if (t != null) break
                    // Hidden since: not sent anywhere.
                    if (Privacy.isHidden(g)) break
                    waitWhileBackgrounded()
                    t = sources.lookup(s, g, emptyList(), false, null)?.details?.time?.takeIf { it.any }
                }
                val got = t ?: continue
                p.pending.compute(g.key) { _, prev -> { m -> apply(prev?.invoke(m) ?: m, emptyMap(), Details(time = got), setOf(MetaType.TimeToBeat), o.mode == ScrapeMode.Refresh) } }
            }
        }

        /** Downloads a cover beside the others only to see its shape. */
        private suspend fun open(s: ScrapeSource, g: Game, url: String, opened: MutableMap<String, File>): File? = opened[url] ?: try {
            waitWhileBackgrounded()
            val f = File(appContext?.cacheDir ?: return null, "scrape-shape/${System.nanoTime()}")
            again { p.bytes.addAndGet(Net.toFile(url, f, 16 shl 20)) }
            f.also { opened[url] = it }
        } catch (e: Throwable) { rethrowCancel(e)
            if (passing(e)) sources.failed(s, g, MediaKind.Box)
            null
        }

        /** Runs [block], once more after a moment when the connection hiccuped. */
        private suspend fun <T> again(block: () -> T): T = try { runInterruptible { block() } } catch (e: IOException) {
            if (!passing(e) || e is java.net.UnknownHostException) throw e
            delay(1_000)
            runInterruptible { block() }
        }

        /** The cover at [file], downloaded already, saved as [g]'s. */
        private suspend fun keep(g: Game, k: MediaKind, file: File, src: ScrapeSource): File? = try {
            runInterruptible { Media.save(g, k, file.readBytes(), src.name) }
        } finally { if (ArtHome.away(g)) throw ArtAway() }

        private suspend fun download(g: Game, k: MediaKind, url: String, src: ScrapeSource): File? = try {
            val source = src.name
            if (ArtHome.away(g)) throw ArtAway()
            again {
                if (k == MediaKind.Video) {
                    // Straight to a file: four workers each holding a 24 MB clip in memory (and a copy of it) is most
                    // of a small heap.
                    val part = File(Media.dirFor(g, k), ".${g.stem}.${System.nanoTime()}.download")
                    try {
                        p.bytes.addAndGet(Net.toFile(url, part, 24 shl 20))
                        Media.saveClip(g, part, source)
                    } finally {
                        part.delete()
                    }
                } else {
                    val data = Net.bytes(url, maxBytes = 16 shl 20)
                    p.bytes.addAndGet(data.size.toLong())
                    Media.save(g, k, data, source)
                }
            } ?: if (ArtHome.away(g)) throw ArtAway() else null
        } catch (e: Throwable) { rethrowCancel(e)
            // Not the source's doing, but the card's.
            if (ArtHome.away(g)) throw ArtAway()
            if (passing(e)) sources.failed(src, g, k)
            null
        }

        private suspend fun waitWhileBackgrounded() { if (blocked.value) blocked.first { !it } }
    }

    /**
     * Merges scraped results into a game's data. Locked fields are kept. Without [force] only empty fields are filled.
     * [boxUrl] is where a new box picture came from; only a credential-free address is kept ([CoverUrl.safe]).
     */
    fun apply(
        m: GameMeta, media: Map<MediaKind, String>, d: Details?, types: Set<MetaType>,
        force: Boolean, boxUrl: String? = null,
    ): GameMeta {
        val locked = m.lockedFields
        var out = m
        for ((k, path) in media) if (k.field !in locked) {
            out = k.set(out, path)
            if (k == MediaKind.Box) out = out.copy(coverUrl = CoverUrl.safe(boxUrl))
        }
        if (d != null) {
            fun <T> pick(field: String, current: T?, new: T?): T? =
                if (field in locked || new == null || (!force && current != null)) current else new
            for (t in types) out = when (t) {
                MetaType.Name -> out.copy(title = pick(MetaField.TITLE, out.title, d.name))
                MetaType.Description -> out.copy(description = pick(MetaField.DESCRIPTION, out.description, d.description))
                MetaType.Genres -> out.copy(genres = pick(MetaField.GENRES, out.genres.ifEmpty { null }, d.genres.ifEmpty { null }).orEmpty())
                MetaType.Credits -> out.copy(
                    developer = pick(MetaField.DEVELOPER, out.developer, d.developer),
                    publisher = pick(MetaField.PUBLISHER, out.publisher, d.publisher),
                )
                MetaType.Year -> out.copy(year = pick(MetaField.YEAR, out.year, d.year))
                MetaType.Players -> out.copy(players = pick(MetaField.PLAYERS, out.players, d.players))
                MetaType.Rating -> out.copy(rating = pick(MetaField.RATING, out.rating, d.rating))
                MetaType.TimeToBeat -> out.copy(timeToBeat = pick(MetaField.TIME, out.timeToBeat, d.time?.takeIf { it.any }))
            }
        }
        return out
    }

    // -----------------------------------------------------------------------------------------------------------
    // Per-game artwork chooser

    /** Answers in place of the sources it is given, for the tests. */
    internal var galleryForTests: (suspend (Game, String?, Set<ScrapeSource>) -> Gallery)? = null

    /**
     * Every candidate picture from every configured source, for the art chooser; with [only] from that one alone (to go
     * into what the others said, [joined]). Never for hidden games. A source whose limit is used up isn't asked.
     */
    suspend fun gallery(game: Game, name: String? = null, only: ScrapeSource? = null): Gallery {
        val cfg = ScrapeConfig.settings
        val wanted = only?.let(::setOf) ?: cfg.active.toSet()
        val limited = wanted.mapNotNull { s -> SourceLimits.of(s, cfg.account(s))?.let { s to it } }.toMap()
        val ask = wanted - limited.keys
        val g = try {
            galleryForTests?.invoke(game, name, ask) ?: galleryOf(game, name, ask)
        } catch (e: Throwable) {
            // Find art is often opened while a library scrape runs: whatever goes wrong shows as no pictures, never a crash.
            rethrowCancel(e)
            android.util.Log.w("Tandem", "Find art failed", e)
            Gallery(emptyMap(), emptyList(), trouble = ask.associateWith { "" })
        }
        g.limits.forEach { (s, until) -> SourceLimits.reached(s, cfg.account(s), until, g.trouble[s].orEmpty()) }
        if (g.unasked || limited.isEmpty()) return g
        return g.copy(notes = g.notes + limited.values.map { it.why }, trouble = g.trouble + limited.mapValues { it.value.why }, limits = g.limits + limited.mapValues { it.value.until })
    }

    /**
     * [old] with what [s], asked once more, said now ([new]) in place of what it said before; without [s] all of them were
     * asked again, under the same name. What a source had found stays where its new answer is only a failure.
     */
    fun joined(game: Game, old: Gallery, s: ScrapeSource?, new: Gallery): Gallery {
        val had = old.byKind.flatMap { (k, v) -> ScrapeSource.entries.filter { o -> v.any { it.source == o.label } }.map { k to it } }.toSet()
        // The connection went in the meantime: the page says so, and keeps its pictures.
        if (new.unasked) return new.copy(byKind = old.byKind, kept = had)
        val kept = had.filter { (k, o) -> o in new.trouble && new.byKind[k].orEmpty().none { it.source == o.label } }.toSet()
        val all = (old.byKind.keys + new.byKind.keys).associateWith { k ->
            old.byKind[k].orEmpty().filter { c -> (s != null && c.source != s.label) || kept.any { it.first == k && it.second.label == c.source } } + new.byKind[k].orEmpty()
        }
        if (s == null) return new.copy(byKind = arranged(game, all), kept = kept)
        return Gallery(
            arranged(game, all), old.notes - listOfNotNull(old.trouble[s]).toSet() + new.notes, old.trouble - s + new.trouble,
            refused = old.refused - s + new.refused, limits = old.limits - s + new.limits, kept = old.kept.filter { it.second != s }.toSet() + kept,
        )
    }

    /** Each kind's pictures once, in the order the player wants them. */
    private fun arranged(game: Game, all: Map<MediaKind, List<Candidate>>): Map<MediaKind, List<Candidate>> {
        val cfg = ScrapeConfig.settings
        val chain = RegionChain.of(cfg.regionPref)
        val orders = cfg.chosenOrders
        val shape = CoverShape.forSystem(game.platform.id)
        return all.mapValues { (k, v) -> Candidate.ordered(v.distinctBy { it.url }, chain, if (k == MediaKind.Box) shape else CoverShape.Box, orders[k] ?: cfg.sourceOrder, k in orders) }
    }

    private suspend fun galleryOf(game: Game, name: String?, on: Set<ScrapeSource>): Gallery = withContext(Dispatchers.IO) {
        val names = name?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: game.searchTitles()
        val hack = if (name.isNullOrBlank()) HackName.of(game) else null
        if (Privacy.isHidden(game)) return@withContext Gallery(emptyMap(), listOf(Tx.s(R.string.scrape_hidden_never_sent)), unasked = true)
        if (io.github.zahakj.tandem.NetGate.closed) return@withContext Gallery(emptyMap(), listOf(OFFLINE_NOTE), unasked = true)
        val ctx = appContext ?: return@withContext Gallery(emptyMap(), emptyList())
        // Without a connection nobody can be asked, and the pictures LaunchBox knows of could not be shown either.
        if (!LaunchBoxDb.online(ctx)) return@withContext Gallery(emptyMap(), emptyList(), unasked = true, offline = true)
        val cfg = ScrapeConfig.settings
        val notes = mutableListOf<String>()
        val trouble = HashMap<ScrapeSource, String>()
        val refused = HashSet<ScrapeSource>()
        val limits = HashMap<ScrapeSource, Long>()
        fun failed(s: ScrapeSource, why: String, e: Throwable) {
            notes += why; trouble[s] = why
            if (e is SourceDown) { if (e.until > 0) limits[s] = e.until else if (!e.passing) refused += s }
        }
        val out = HashMap<MediaKind, MutableList<Candidate>>()
        val kinds = listOf(MediaKind.Box, MediaKind.Hero, MediaKind.Logo)
        val shape = CoverShape.forSystem(game.platform.id)
        val tallFirst = shape == CoverShape.Tall || (shape == CoverShape.Box && ScrapeSystems.portraitBox(game.systemIds))
        if (ScrapeSource.LaunchBox in on) {
            // On the device: no network.
            val lb = try {
                runInterruptible { LaunchBoxDb.index()?.find(RunSources.launchBoxQueries(listOf(game), name))?.get(game.key) }
            } catch (e: Throwable) { rethrowCancel(e)
                trouble[ScrapeSource.LaunchBox] = ""
                null
            }
            if (lb != null) kinds.forEach { k ->
                out.getOrPut(k) { mutableListOf() } += lb.ranked(k, cfg.regionPref).take(8).map { Candidate(k, "LaunchBox", it.url, it.url, it.region, it.rank) }
            }
        }
        if (ScrapeSource.Igdb in on) {
            try {
                val g = runInterruptible { Igdb(cfg.igdbClientId, cfg.igdbSecret).find(names, game, hack) }
                if (g != null) {
                    g.cover?.let { out.getOrPut(MediaKind.Box) { mutableListOf() } += Candidate(MediaKind.Box, "IGDB", IgdbGame.image(it, IgdbGame.COVER), IgdbGame.image(it, "cover_big")) }
                    (g.artworks + g.screenshots).take(8).forEach {
                        out.getOrPut(MediaKind.Hero) { mutableListOf() } += Candidate(MediaKind.Hero, "IGDB", IgdbGame.image(it, "1080p"), IgdbGame.image(it, "screenshot_med"))
                    }
                }
            } catch (e: SourceDown) {
                failed(ScrapeSource.Igdb, e.message.orEmpty(), e)
            } catch (e: Throwable) { rethrowCancel(e)
                failed(ScrapeSource.Igdb, Tx.s(R.string.scrape_note_igdb_short), e)
            }
        }
        if (ScrapeSource.ScreenScraper in on) {
            try {
                val info = runInterruptible { ScreenScraper(cfg).lookup(game, if (ScrapeSystems.screenScraper(game) != null) Hashes.of(game.file) else null, cfg.languageChain, cfg.regionPref, names, hack) }
                if (info != null) kinds.forEach { k -> out.getOrPut(k) { mutableListOf() } += ScreenScraper.candidates(info, k, cfg.regionPref) }
            } catch (e: SourceDown) {
                failed(ScrapeSource.ScreenScraper, e.message.orEmpty(), e)
            } catch (e: Throwable) { rethrowCancel(e)
                failed(ScrapeSource.ScreenScraper, Tx.s(R.string.scrape_note_ss_short), e)
            }
        }
        val lr = Libretro(ctx.cacheDir, cfg.languageChain)
        if (ScrapeSource.Libretro in on) try {
            out.getOrPut(MediaKind.Box) { mutableListOf() } += runInterruptible { lr.candidates(game, MediaKind.Box, cfg.regionPref) }
            out.getOrPut(MediaKind.Hero) { mutableListOf() } += runInterruptible {
                lr.candidates(game, MediaKind.Title, cfg.regionPref).take(2) + lr.candidates(game, MediaKind.Gameplay, cfg.regionPref).take(2)
            }.map { it.copy(kind = MediaKind.Hero) }
            if (listOf(MediaKind.Box, MediaKind.Title, MediaKind.Gameplay).any { lr.unread(game, it) }) trouble[ScrapeSource.Libretro] = ""
        } catch (e: Throwable) { rethrowCancel(e)
            trouble[ScrapeSource.Libretro] = ""
        }
        if (ScrapeSource.SteamGridDb in on) {
            try {
                val sg = SteamGridDb(cfg.sgdbKey)
                val id = runInterruptible { sg.find(names, hack)?.first }
                if (id != null) kinds.forEach { k -> out.getOrPut(k) { mutableListOf() } += runInterruptible { sg.candidates(id, k, cfg.languageChain, tallFirst, style = cfg.coverStyle) } }
            } catch (e: SourceDown) {
                failed(ScrapeSource.SteamGridDb, e.message.orEmpty(), e)
            } catch (e: Throwable) { rethrowCancel(e)
                failed(ScrapeSource.SteamGridDb, Tx.s(R.string.scrape_note_sgdb_short), e)
            }
        }
        if (ScrapeSource.Iidb in on) {
            try {
                val art = runInterruptible { IidbKey.client()?.let { c -> byNames(names, { n -> c.artwork(n, game.platform.title, cfg.regionPref, kinds).takeIf { a -> a.values.any { it.isNotEmpty() } } }) } }
                art.orEmpty().forEach { (kind, urls) ->
                    out.getOrPut(kind) { mutableListOf() } += urls.map { Candidate(kind, "iiDB", it, it) }
                }
            } catch (e: Throwable) {
                rethrowCancel(e)
                failed(ScrapeSource.Iidb, (e as? SourceDown)?.message ?: Tx.s(R.string.scrape_iidb_unavailable), e)
            }
        }
        if (shape != CoverShape.Box) out[MediaKind.Box]?.let { out[MediaKind.Box] = measured(ctx, it).toMutableList() }
        Gallery(arranged(game, out), notes, trouble, refused = refused, limits = limits)
    }

    /**
     * [all] with the proportions of the ones that don't tell theirs, read off their thumbnails (which the chooser shows
     * next, from the same cache). Whatever takes longer than a few seconds stays unknown.
     */
    private suspend fun measured(ctx: Context, all: List<Candidate>): List<Candidate> {
        val sizes = ConcurrentHashMap<String, Pair<Int, Int>>()
        val gate = Semaphore(6)
        kotlinx.coroutines.withTimeoutOrNull(4_000) {
            all.filter { it.width == 0 }.map { it.thumb }.distinct().forEach { url ->
                launch {
                    gate.withPermit {
                        val r = coil.Coil.imageLoader(ctx).execute(coil.request.ImageRequest.Builder(ctx).data(url).size(256).build())
                        r.drawable?.let { d -> if (d.intrinsicWidth > 0 && r is coil.request.SuccessResult) sizes[url] = d.intrinsicWidth to d.intrinsicHeight }
                    }
                }
            }
        }
        return all.map { c -> sizes[c.thumb]?.let { (w, h) -> c.copy(width = w, height = h) } ?: c }
    }

    /** Downloads a chosen candidate, saves it and locks that picture so later scrapes keep it. */
    suspend fun use(game: Game, c: Candidate): Used? = withContext(Dispatchers.IO) {
        if (Privacy.isHidden(game)) return@withContext null
        val data = fetched(c) ?: return@withContext null
        Media.choose(game, c.kind, data, c.source)?.let { used(game, c.kind, it, c.url) }
    }

    /** Saves a picture the user picked on the device as [kind] for [game], locked. */
    suspend fun useLocal(game: Game, kind: MediaKind, data: ByteArray): Used? = withContext(Dispatchers.IO) {
        Media.choose(game, kind, data, Media.FROM_DEVICE)?.let { used(game, kind, it) }
    }

    /** Downloads a chosen candidate for one screen of [game] and keeps it there: its hero stays as it is. */
    suspend fun forScreen(game: Game, c: Candidate): File? = withContext(Dispatchers.IO) {
        if (Privacy.isHidden(game)) return@withContext null
        fetched(c)?.let { Media.saveForScreen(game, it, c.source) }
    }

    private suspend fun fetched(c: Candidate): ByteArray? = try {
        runInterruptible { Net.bytes(c.url) }
    } catch (e: Throwable) { rethrowCancel(e); null }

    /** A picture or clip that is the game's now; [undo] gives it back what it had (null for a clip). */
    class Used(val undo: (() -> Unit)?)

    private fun used(game: Game, kind: MediaKind, c: Media.Chosen, url: String? = null): Used {
        val before = Store.get(game.key)
        setArt(game, kind, c.file.path, url)
        val back = c.undo ?: return Used(null)
        return Used { putBack(game, kind, before, back) }
    }

    /** Undo for a changed or removed picture: [back] puts the file back, and the details say of it what they did [before]. */
    fun putBack(game: Game, kind: MediaKind, before: GameMeta, back: () -> Unit) {
        back()
        Store.update(game.key) { m ->
            kind.set(m, kind.get(before)).copy(
                lockedFields = if (kind.field in before.lockedFields) m.lockedFields + kind.field else m.lockedFields - kind.field,
                coverUrl = if (kind == MediaKind.Box) before.coverUrl else m.coverUrl,
            )
        }
    }

    /** [url] is where the picture came from (null from the device); a new box keeps it as the cover address, if safe. */
    private fun setArt(game: Game, kind: MediaKind, path: String, url: String? = null) =
        Store.update(game.key) { m ->
            kind.set(m, path).copy(lockedFields = m.lockedFields + kind.field)
                .let { if (kind == MediaKind.Box) it.copy(coverUrl = CoverUrl.safe(url)) else it }
        }

    /**
     * Goes back to the shared art in the folder, unlocking it; the picture saved for Tandem alone goes. The answer
     * puts that file back (Undo).
     */
    fun resetArt(game: Game, kind: MediaKind): () -> Unit {
        val back = Media.removeOwn(game, kind)
        Store.update(game.key) { m ->
            kind.set(m, null).copy(lockedFields = m.lockedFields - kind.field)
                .let { if (kind == MediaKind.Box) it.copy(coverUrl = null) else it }
        }
        return back
    }

    // -----------------------------------------------------------------------------------------------------------

    /** Size of everything Tandem downloaded. Reads the disk: call off the main thread. */
    fun downloadedSize(): Pair<Int, Long> = Media.downloaded().let { files -> files.size to files.sumOf { it.length() } }

    /**
     * Deletes Tandem's downloads. Pictures the user chose by hand (locked) stay. Game data pointing at deleted
     * files is cleared so the folder art shows again. Call off the main thread.
     */
    fun clearDownloaded(): Pair<Int, Long> {
        val keep = Media.picks.all(Store.meta)
        val result = Media.clear(keep)
        // And what was kept for a screen that shows something else by now.
        File(io.github.zahakj.tandem.Library.romsDir, ScreenArt.DIR).listFiles().orEmpty().filter { it.isDirectory }.forEach(Media::sweep)
        val changes = Store.meta.filter { (_, m) -> MediaKind.entries.any { k -> k.get(m)?.let(ArtHome::gone) == true } }
            .mapValues { { m: GameMeta -> MediaKind.entries.fold(m) { acc, k -> if (k.get(acc)?.let(ArtHome::gone) == true) k.set(acc, null) else acc } } }
        Store.updateAll(changes)
        // System art went with the rest: its folders (and their credits) go once no picture is left in them.
        File(io.github.zahakj.tandem.Library.romsDir, SystemArt.ROOT).listFiles().orEmpty().filter { d ->
            d.isDirectory && d.listFiles().orEmpty().none { WebOption.ofFile(it.name) != null }
        }.forEach { it.deleteRecursively() }
        SystemArtFetch.forget()
        return result
    }
}

/** Lets cancellation through when catching everything else. */
/** What a scrape or artwork search says in private mode. */
val OFFLINE_NOTE: String get() = Tx.s(R.string.scrape_offline)

internal fun rethrowCancel(e: Throwable) { if (e is CancellationException || e is ArtAway) throw e }

/**
 * Works through [items] with [workers] coroutines at once. One item going wrong (a source's odd answer, a picture too
 * big for memory) is passed to [failed] and the rest go on: never the end of the run, or of the app. Cancellation
 * still stops everything.
 */
internal suspend fun <T> eachGame(
    items: List<T>, workers: Int,
    before: suspend (T) -> Unit = {}, failed: (T, Throwable) -> Unit, after: (T) -> Unit = {},
    process: suspend (T) -> Unit,
) {
    val queue = Channel<T>(Channel.UNLIMITED)
    items.forEach { queue.trySend(it) }
    queue.close()
    coroutineScope {
        repeat(workers.coerceAtLeast(1)) {
            launch {
                for (item in queue) {
                    before(item)
                    ensureActive()
                    try { process(item) } catch (e: Throwable) { rethrowCancel(e); runCatching { failed(item, e) } }
                    after(item)
                }
            }
        }
    }
}

/** The games of [waiting] that may still be asked about elsewhere: none that was [hidden] since. */
internal fun askable(waiting: List<Pair<Game, Int>>, hidden: (Game) -> Boolean): List<Pair<Game, Int>> = waiting.filterNot { hidden(it.first) }
