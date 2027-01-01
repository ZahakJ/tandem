package io.github.zahakj.tandem.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableLongStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.DeviceInfo
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.PrivateOffline
import io.github.zahakj.tandem.SystemNames
import io.github.zahakj.tandem.data.ScanCache
import io.github.zahakj.tandem.ui.LibraryScan
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Whether the PC could be reached the last time Tandem asked. */
enum class Reach { Unknown, Here, Away, Private }

/** Which games the library shows. [Pc] lasts until Tandem is closed. */
enum class Show { All, Device, Pc }

/**
 * Your games on your PC, as the rest of Tandem sees them: the connection ([PcStore]), the list ([RemoteIndex]), the
 * library with them blended in ([blend]), and the downloads ([Queue]). With nothing connected no thread, no list and
 * no request exists, and [blend] hands back what it was given.
 *
 * With one connected, a start still reads nothing: the list, the downloads and the connection itself wait for [wake],
 * called once the home is up and has arrived, or by the Shop. The games then join the library that is on show.
 *
 * The list is looked at again when Tandem comes to the front, at most every [AGAIN_MS], and when asked to. Nothing
 * runs in between, but a download that waits for the PC or for power tries again every [RETRY_MS] while Tandem is in
 * front.
 */
object PcGames {
    private const val AGAIN_MS = 15 * 60_000L
    private const val RETRY_MS = 60_000L
    private const val LANDING_MS = 20_000L
    /** How long the whole list stays in memory after something asked for it. */
    private const val HOLD_MS = 15_000L
    /** While the Shop is open and the PC or its games are away, the next look comes after this long, then twice that, up to [SLOW_MS]. */
    private const val SOON_MS = 5_000L
    private const val SLOW_MS = 5 * 60_000L
    /** At this much battery or less, with nothing charging it, downloads wait (Android's own "battery low"). */
    private const val LOW = 15
    private const val LIST = "pc-list.bin"
    private const val QUEUE = "pc-downloads.json"
    private const val SAME = "pc-same.json"
    /** Files compared by hash are at most this big. */
    private const val HASH_MAX = 768L * 1024 * 1024

    /** The main thread's queue: a seam, so the plain tests run without Android's. */
    internal interface Loop { fun post(r: Runnable); fun postDelayed(r: Runnable, ms: Long); fun removeCallbacks(r: Runnable) }
    private val looper by lazy {
        val h = Handler(Looper.getMainLooper())
        object : Loop {
            override fun post(r: Runnable) { h.post(r) }
            override fun postDelayed(r: Runnable, ms: Long) { h.postDelayed(r, ms) }
            override fun removeCallbacks(r: Runnable) = h.removeCallbacks(r)
        }
    }
    @Volatile internal var loop: Loop? = null
    private val main: Loop get() = loop ?: looper
    /** Listing, one at a time. Made with the first connection. */
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "tandem-pc").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 } } }
    private val scope by lazy { MainScope() }

    @Volatile private var app: Context? = null
    private var watching: CoroutineJob? = null

    val on: Boolean get() = PcStore.on

    var reach by mutableStateOf(Reach.Unknown)
        private set
    /** Why the PC couldn't be reached, for the Shop and Settings. */
    var problem by mutableStateOf<SourceError?>(null)
        private set
    var looking by mutableStateOf(false)
        private set
    /** Files found so far while looking. */
    var found by mutableIntStateOf(0)
        private set
    /** Every game on the PC, by system id, whether it is on this device or not. */
    var games by mutableStateOf<Map<String, List<Game>>>(emptyMap())
        private set
    var skipped by mutableIntStateOf(0)
        private set
    var syncedAt by mutableLongStateOf(0L)
        private set
    var show by mutableStateOf(Show.All)
        private set
    /** The downloads, and a tick while one runs (its bytes are in [gotOf]). */
    var jobs by mutableStateOf<List<Job>>(emptyList())
        private set
    var tick by mutableLongStateOf(0L)
        private set

    /**
     * The whole list, while something uses it. A shared folder can hold a hundred thousand files of which a few hundred
     * are games: the library needs only those ([games0]), so once they are found the list goes back to its file
     * ([letGoSoon]) and [list] reads it again for a look, a download or a cover.
     */
    @Volatile private var index: RemoteIndex? = null
        set(i) { field = i; if (i != null) { version++; onDisk = false } }
    @Volatile private var indexLoaded = false
    /** Which list this is: goes up with each new one, not when the same one is read again. */
    @Volatile private var version = 0
    /** The file holds the list as it is now. */
    @Volatile private var onDisk = false
    /** There is a list, in memory or in its file. */
    private val listed: Boolean get() = index != null || onDisk
    private val readAgain = Any()

    /** Everything on the PC, as far as it is known, read from its file when it isn't in memory. Not for the main thread. */
    internal val list: RemoteIndex? get() {
        val now = index ?: synchronized(readAgain) {
            index ?: if (!onDisk) null else {
                val v = version
                RemoteIndex.load(File(files(), LIST), PcStore.config.id)?.index?.also { i ->
                    // The very same list as before, unless another came meanwhile.
                    if (version == v && onDisk) { index = i; version = v; onDisk = true }
                }
            }
        }
        letGoSoon()
        return now
    }

    private val toFile = Runnable {
        // While it still comes, or isn't in its file, it stays. A look or a download under way holds it itself.
        if (!onDisk || index?.listing?.partial == true || gamesFor?.first != version) return@Runnable
        index = null
        PcCovers.rest()
        main.post { io.github.zahakj.tandem.MemoryRest.soon() }
    }

    /** Nothing has asked for the list for a while: it goes back to its file. */
    private fun letGoSoon() { if (onDisk) { main.removeCallbacks(toFile); main.postDelayed(toFile, HOLD_MS) } }

    private fun saved(i: RemoteIndex) { if (index === i) onDisk = File(files(), LIST).isFile; letGoSoon() }
    /** Games on this device that are a PC's game under another name: the PC's path to the key here. */
    @Volatile private var same: Map<String, String> = emptyMap()
    /** The list ([version]) and the systems [games0] was found for. */
    private var gamesFor: Pair<Int, List<Any>>? = null

    /** From MainActivity.onCreate: whether a PC is connected (is there a file), nothing else. */
    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        PcStore.init(ctx)
        PcCovers.init(ctx)
    }

    @Volatile private var awake = false

    /** The home is up and still (StartFlow), or the Shop was opened: now the list is read, in the background. Cheap to call again. */
    fun wake() {
        if (awake || app == null) return
        awake = true
        if (!on) return
        worker.execute {
            // Reading the connection asks the keystore, so it isn't left to the main thread either.
            PcStore.config
            loadIndex()
            main.post {
                if (!on) return@post
                start()
                if (listed) rescan()
                look(force = false)
                app?.let(Archiving::resume)
            }
        }
    }

    private fun files(): File = app!!.noBackupFilesDir

    private fun start() {
        show = if (PcStore.config.shopOnly) Show.Device else Show.All
        if (watching == null) watching = scope.launch {
            var before = NetGate.closed
            snapshotFlow { NetGate.closed }.collect { closed ->
                if (closed) { if (on) reach = Reach.Private } else if (before) { reach = Reach.Unknown; look(force = false) }
                before = closed
            }
        }
    }

    // --- The connection ----------------------------------------------------------------------------------------------

    /** What talks to the PC [c] describes. Throws [SourceError] for an address it can't use. */
    fun source(c: PcConfig = PcStore.config): Source {
        val address = Address.parse(c.address)
        val wire = Wire(address, when { c.token.isNotEmpty() -> Wire.bearer(c.token); c.password.isNotEmpty() || c.user.isNotEmpty() -> Wire.basic(c.user, c.password); else -> null }, c.pin.ifEmpty { null }, socket = { socket() }, known = c.greeting, lanes = if (c.romm) 1 else FolderSource.AT_ONCE)
        return if (c.romm) RommSource(wire, folderNames) else FolderSource(wire)
    }

    /** Tandem's folder for a system a server names its own way; one no Tandem system answers to is left out. */
    private val folderNames: (List<String>) -> String? by lazy {
        val names = SystemNames(io.github.zahakj.tandem.Platforms.load(app!!).filter { it.source == null })
        return@lazy { said: List<String> -> said.firstNotNullOfOrNull { n -> names.of(n) }?.let { p -> p.folders.firstOrNull { !it.startsWith("/") } ?: p.id } }
    }

    /** Connects to a PC that answered [Source.check]. The first look starts at once. */
    fun connect(c: PcConfig, samePc: Boolean = false) {
        awake = true
        val was = PcStore.config
        // The same share at another address (the router gave the PC a new one) keeps its list and its downloads.
        val moved = samePc || was.kind == c.kind && was.user == c.user && was.password.isNotEmpty() && was.password == c.password
        if (was.on && was.id != c.id && !moved) forget()
        val new = c.copy(saveTo = was.saveTo, shopOnly = was.shopOnly, lookUp = c.lookUp ?: was.lookUp, lookUpLater = was.lookUpLater)
        // Its saves stay turned on there; another PC never gets the password of this one's.
        PcStore.update { if (!moved && was.id != c.id) new else new.copy(savesOn = was.savesOn, savesPort = was.savesPort, savesPassword = was.savesPassword, savesId = was.savesId, savesGreeting = was.savesGreeting, savesDevice = was.savesDevice) }
        elsewhere = emptyList()
        // What stopped because the PC refused goes on by itself.
        jobs.filter { it.stage == Stage.Failed && it.trouble == Trouble.Denied }.forEach { queue?.resume(it.id) }
        reach = Reach.Here
        problem = null
        start()
        look(force = true)
    }

    /** Forgets the PC, its list, its pictures and what was being fetched. Games already here stay. */
    fun disconnect() {
        PcStore.update { PcConfig() }
        watching?.cancel(); watching = null
        forget()
        rescan()
    }

    private fun forget() {
        queue?.clear()
        onDisk = false; index = null; indexLoaded = true; gamesFor = null
        same = emptyMap()
        games = emptyMap(); syncedAt = 0; skipped = 0; reach = Reach.Unknown; problem = null; show = Show.All
        twins = emptyMap(); elsewhere = emptyList(); lost = 0; looked = false
        if (app == null) return
        PcCovers.forget()
        worker.execute { File(files(), LIST).delete(); File(files(), SAME).delete() }
    }

    fun update(change: (PcConfig) -> PcConfig) {
        val before = PcStore.config
        PcStore.update(change)
        if (before.shopOnly != PcStore.config.shopOnly) show(if (PcStore.config.shopOnly) Show.Device else Show.All)
    }

    fun show(what: Show) {
        if (show == what) return
        show = what
        rescan()
    }

    /** The library on show was put together before something here changed: the scan under way must replace it. */
    @Volatile private var stale = false

    private fun rescan() {
        stale = true
        app?.let { a -> main.post { LibraryScan.request(a, announce = false, onlyIfChanged = true) } }
    }

    // --- The list ----------------------------------------------------------------------------------------------------

    /** Tandem is in front again. On a start that is before the first frame: [wake] does it then. */
    fun resumed() {
        if (!awake || !on) return
        app?.let(DownloadService::seen)
        look(force = false)
    }

    private val asked = AtomicBoolean(false)
    @Volatile private var triedAt = 0L

    /** Looks at what is on the PC, now with [force], else when the last look is old enough. */
    fun look(force: Boolean, soon: Boolean = false) {
        if (!on) return
        if (NetGate.closed) { reach = Reach.Private; return }
        kick()
        val clock = SystemClock.elapsedRealtime()
        if (!force && !soon && triedAt != 0L && clock - triedAt < (if (reach == Reach.Away) AGAIN_MS / 15 else AGAIN_MS)) return
        if (!asked.compareAndSet(false, true)) return
        triedAt = clock
        if (force) soughtAt = 0L
        looking = true
        found = 0
        val c = PcStore.config
        worker.execute {
            var why: SourceError? = null
            var private = false
            try {
                loadIndex()
                val before = list?.takeIf { !it.listing.partial }
                val s = source(c)
                val listing = try {
                    var said = 0L
                    whole(s, if (force || !looked) null else before?.listing, before, { some ->
                        // The first look shows the games as they come; a later one changes nothing until it is done.
                        if (before == null && PcStore.config.id == c.id && some.files.isNotEmpty()) { index = RemoteIndex(some); rescan() }
                    }) { n ->
                        if (PcStore.config.id != c.id) throw SourceError(SourceError.Kind.Gone)
                        val t = SystemClock.elapsedRealtime()
                        if (t - said > 250) { said = t; main.post { found = n } }
                    }
                } finally { s.close() }
                // Connected by a Tandem that didn't ask yet.
                if (c.greeting.isEmpty() && !c.romm) greeting(c)?.let { g -> PcStore.update { if (it.id == c.id) it.copy(greeting = g) else it } }
                if (PcStore.config.id == c.id) {
                    val at = System.currentTimeMillis()
                    looked = true
                    val fresh = RemoteIndex(taken(before, listing, at))
                    val changed = before == null || !fresh.listing.sameAs(before.listing)
                    if (changed) { index = fresh; match(fresh) }
                    (if (changed) fresh else before).let { it.save(File(files(), LIST), c.id, at); saved(it) }
                    main.post { syncedAt = at }
                    if (changed) rescan()
                }
            } catch (_: PrivateOffline) { private = true } catch (e: SourceError) { why = e } catch (e: Exception) { why = SourceError(SourceError.Kind.Server, cause = e) }
            asked.set(false)
            main.post {
                looking = false
                if (PcStore.config.id == c.id) {
                    problem = why
                    reach = if (private) Reach.Private else if (why == null) Reach.Here else Reach.Away
                    if (why == null) { kick(); tidy() } else seek()
                    askAgain(started = false)
                }
            }
        }
    }

    /** How the PC of [c] answers someone it doesn't know, to know it by ([Wire.known]); null where https tells already. */
    fun greeting(c: PcConfig): String? = runCatching { Address.parse(c.address).takeIf { !it.secure }?.let { Wire(it, null, socket = { socket() }).greeting() } }.getOrNull()

    // --- A new address -------------------------------------------------------------------------------------------------

    /*
     * The router may give the PC another address. Then Tandem looks for it by itself, once each time it isn't where it
     * was, for as long as the Shop is open and only on the network the PC was on. Without encryption nothing a machine
     * says proves that it is the same PC (any other could say it too), so an address found that way is only offered
     * ([elsewhere]) and the password goes to it after one press. A PC with its own certificate proves itself before
     * anything is sent, and is connected at once.
     */

    /** Addresses that share games now that the PC isn't where it was, for the person to say which is theirs. */
    var elsewhere by mutableStateOf<List<String>>(emptyList())
        private set
    private var seeker: PcFinder? = null
    private var shop = false
    private var soughtAt = 0L
    /** The Wi-Fi to look on; a test has one of its own. */
    internal var wifi: (Context) -> HomeWifi? = HomeWifi::of
    /** Where its connections come from; a test's lead to a PC of its own. */
    internal var socket: () -> java.net.Socket = { java.net.Socket() }

    /** The Shop is in front, or no longer. */
    fun shopOpen(on: Boolean) { shop = on; if (on) { seek(); askAgain(started = true) } else { seeker?.close(); seeker = null; main.removeCallbacks(later) } }

    private var laterMs = SOON_MS
    private val later = Runnable { if (shop && missing()) look(force = false, soon = true) }

    /** Something that should be there isn't: the PC, all of its games or some, for a drive that was unplugged or is slow to start. */
    private fun missing(): Boolean = on && !NetGate.closed && (lost > 0 || syncedAt > 0 && games.isEmpty() || (reach == Reach.Away && problem?.kind != SourceError.Kind.Denied && problem?.kind != SourceError.Kind.Scope))

    /** The next look, while the Shop is in front and something is missing; nothing runs otherwise. */
    private fun askAgain(started: Boolean) {
        main.removeCallbacks(later)
        if (started || !missing()) laterMs = SOON_MS
        if (!shop || !missing()) return
        main.postDelayed(later, laterMs)
        laterMs = (laterMs * 2).coerceAtMost(SLOW_MS)
    }

    /** Games the PC should have and doesn't show, though it answers ([Losses]). */
    var lost by mutableIntStateOf(0)
        private set

    /** The person says so: what can't be found on the PC was deleted. */
    fun letGo() {
        val c = PcStore.config
        worker.execute {
            val i = list?.takeIf { !it.listing.partial && it.listing.away.isNotEmpty() } ?: return@execute
            val l = i.listing
            val fresh = RemoteIndex(RemoteListing(l.files.filter { it.path !in l.away }, l.folders, l.playlists - l.away.keys, l.details, l.skipped, l.added - l.away.keys, gone = l.gone + l.away.keys.associateWith { l.added[it] ?: 0L }))
            if (PcStore.config.id != c.id) return@execute
            index = fresh
            fresh.save(File(files(), LIST), c.id, System.currentTimeMillis())
            saved(fresh)
            rescan()
        }
    }


    private fun seek() {
        val a = app ?: return
        val c = PcStore.config
        val gone = problem?.kind == SourceError.Kind.Unreachable || problem?.kind == SourceError.Kind.NotIt
        if (!shop || !on || !gone || reach != Reach.Away || c.romm || NetGate.closed || seeker != null) return
        val was = runCatching { Address.parse(c.address) }.getOrNull() ?: return
        // A name finds its PC again by itself, and only a pinned certificate can be told apart over https.
        if (was.secure && c.pin.isEmpty()) return
        val clock = SystemClock.elapsedRealtime()
        if (soughtAt != 0L && clock - soughtAt < RETRY_MS) return
        val w = wifi(a) ?: return
        // Only at home: another network's machines are none of Tandem's business.
        val near = PcFinder.candidates(w.own, w.prefix)
        if (was.host !in near && was.host != w.own.hostAddress) return
        soughtAt = clock
        lateinit var mine: PcFinder
        mine = PcFinder(
            w, was.port, pin = c.pin.ifEmpty { null }.takeIf { was.secure },
            found = { host -> main.post { if (seeker === mine && PcStore.config.id == c.id && reach == Reach.Away) { if (was.secure) moveTo(host) else if (host !in elsewhere) elsewhere = elsewhere + host } } },
            over = { main.post { if (seeker === mine) seeker = null } },
        )
        seeker = mine
        mine.start()
    }

    /** The PC is at [host] now: the same connection, list and downloads, at that address. */
    fun moveTo(host: String) {
        val c = PcStore.config
        val was = runCatching { Address.parse(c.address) }.getOrNull() ?: return
        seeker?.close(); seeker = null; soughtAt = 0L
        connect(c.copy(address = (if (was.secure) "https://" else "") + "$host:${was.port}" + was.base), samePc = true)
    }

    /** The first look since Tandem started asks for everything: a folder's date can stay the same while its links lead nowhere. */
    @Volatile private var looked = false

    /** Everything [s] holds; nothing at all when the shared folder itself isn't there and used to be. */
    private fun whole(s: Source, previous: RemoteListing?, before: RemoteIndex?, soFar: (RemoteListing) -> Unit, progress: (Int) -> Unit): RemoteListing =
        try { s.list(previous, soFar, progress) } catch (e: SourceError) { if (e.kind != SourceError.Kind.Gone || e.code == 0 || before == null) throw e; RemoteListing(emptyList()) }

    /** What a look found, with the games that are only out of reach and the day each was first seen here: the PC's own dates are often a dump's. */
    private fun taken(before: RemoteIndex?, now: RemoteListing, at: Long): RemoteListing {
        if (before == null) return now
        val games = if (gamesFor?.first == version) games0.values.flatMapTo(HashSet()) { l -> l.map { it.remote!!.path } }
        // Not read by the scanner yet: what lies in a system's folder is a game, near enough.
        else before.listing.files.mapTo(HashSet()) { it.path.split('/').take(2).joinToString("/") }
        return Losses.keep(before.listing, now, games, at)
    }

    @Synchronized private fun loadIndex() {
        if (indexLoaded) return
        indexLoaded = true
        val dir = files()
        RemoteIndex.load(File(dir, LIST), PcStore.config.id)?.let { s -> index = s.index; onDisk = true; main.post { syncedAt = s.at; skipped = s.index.listing.skipped } }
        same = runCatching { Json.decodeFromString<Map<String, String>>(File(dir, SAME).readText()) }.getOrDefault(emptyMap())
    }

    private fun remember(path: String, key: String) {
        synchronized(this) { same = same + (path to key) }
        runCatching { val f = File(files(), SAME); val t = File(f.path + ".tmp"); t.writeText(Json.encodeToString(same)); t.renameTo(f) }
    }

    /** Games here that are the PC's under another file name: the same system, size and hash. Only files that could match are read. */
    private fun match(i: RemoteIndex) {
        if (i.listing.files.none { it.md5 != null }) return
        val libs = Libraries.all ?: return
        val pc = i.games(libs.map { it.platform })
        for (lib in libs) {
            val there = pc[lib.platform.id].orEmpty()
            val keys = there.mapTo(HashSet()) { it.key }
            val here = lib.games.filter { it.remote == null }
            val hereKeys = here.mapTo(HashSet()) { it.key }
            val open = there.filter { it.key !in hereKeys && it.remote!!.path !in same }.mapNotNull { g -> i.file(g.remote!!.path)?.takeIf { it.md5 != null && it.size in 1..HASH_MAX }?.let { it.size to it } }.groupBy({ it.first }, { it.second })
            if (open.isEmpty()) continue
            for (g in here) {
                if (g.key in keys || !on) continue
                val could = open[g.file.length()] ?: continue
                val hash = runCatching { md5(g.file) }.getOrNull() ?: continue
                could.firstOrNull { it.md5.equals(hash, true) }?.let { remember(it.path, g.key) }
            }
        }
    }

    private fun md5(f: File): String {
        val d = java.security.MessageDigest.getInstance("MD5")
        f.inputStream().use { s -> val b = ByteArray(256 * 1024); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) }
    }

    // --- The library --------------------------------------------------------------------------------------------------

    /** Called by [Library.scan], off the main thread: [libs] with the PC's games, or [libs] itself when there are none. */
    fun blend(libs: List<PlatformLibrary>, platforms: List<Platform>, quick: Boolean, roots: List<File>): List<PlatformLibrary> {
        // Counted as a changed folder while the scan runs: one that finds none keeps the library it has.
        if (!quick && stale) { stale = false; ScanCache.bump() }
        // The first library of a start holds the home's first frame back: the PC's games join it after [wake].
        if (!awake || app == null || !on) return libs
        loadIndex()
        if (!listed) return libs
        val all = gamesOf(platforms) ?: return libs
        twins = Twins.of(libs, all)
        return Blend.libraries(libs, platforms, all, twins + same, show) { p ->
            ArtIndex(p.artIds, quick, roots, esde = { io.github.zahakj.tandem.data.EsDe.of(p, emptyList(), io.github.zahakj.tandem.data.ArtHome.all(), quick) })
        }
    }

    /** The list's games, found again only when the list or the systems changed. */
    @Synchronized private fun gamesOf(platforms: List<Platform>): Map<String, List<Game>>? {
        val stamp: List<Any> = platforms.map { listOf(it.id, it.title, it.shortName, it.folders, it.extensions, it.skipDirs, it.aliases, it.artIds, it.allPlayers) } + io.github.zahakj.tandem.data.ArcadeNames.stampNow()
        gamesFor?.let { (was, s) -> if (was == version && s == stamp) return games0 }
        val v = version
        val i = list ?: return null
        games0 = i.games(platforms).mapValues { io.github.zahakj.tandem.data.ArcadeNames.titled(Twins.once(it.value)) }
        gamesFor = v to stamp
        letGoSoon()
        val all = games0
        val out = if (i.listing.away.isEmpty()) 0 else all.values.sumOf { l -> l.count { it.remote!!.away } }
        main.post { if (version == v && listed) { games = all; skipped = i.listing.skipped; if (lost != out) { lost = out; askAgain(started = false) } } }
        return all
    }

    @Volatile private var games0: Map<String, List<Game>> = emptyMap()

    /** Games on this device that are a PC's game by their title ID or name ([Twins]), found with each scan: the PC's path to the key here. */
    @Volatile private var twins: Map<String, String> = emptyMap()

    /** The game on this device that is [g] of the PC, or null. */
    fun here(g: Game): Game? {
        val r = g.remote ?: return g
        (Libraries.byKey(g.key)?.takeIf { it.remote == null } ?: io.github.zahakj.tandem.data.ArcadeNames.left[g.key] ?: (same[r.path] ?: twins[r.path])?.let(Libraries::byKey))?.takeIf { it.remote == null }?.let { return it }
        if (!r.unpack) return null
        return Libraries.byId(g.platform.id)?.games?.firstOrNull { it.remote == null && it.stem == g.stem }
    }

    /** The PC's own copy of the game [g] on this device, or null. */
    fun onPc(g: Game): Game? {
        if (g.remote != null) return g
        return byKey()[g.key] ?: (same.entries.firstOrNull { it.value == g.key } ?: twins.entries.firstOrNull { it.value == g.key })?.let { e -> games[g.platform.id]?.firstOrNull { it.remote?.path == e.key } }
    }

    private var keys: Pair<Map<String, List<Game>>, Map<String, Game>>? = null
    private fun byKey(): Map<String, Game> {
        val g = games
        keys?.let { if (it.first === g) return it.second }
        return g.values.flatten().associateBy { it.key }.also { keys = g to it }
    }

    // --- Downloads ----------------------------------------------------------------------------------------------------

    @Volatile private var queue: Queue? = null
    private val running = AtomicBoolean(false)

    @Synchronized private fun queue(): Queue {
        queue?.let { return it }
        val q = Queue(
            File(files(), QUEUE), source = { runCatching { source() }.getOrNull() },
            changed = { l -> main.post { said(jobs, l); jobs = l; app?.let { DownloadService.changed(it, l) } } },
            finished = { j, names -> landed(j, names) },
            closed = { NetGate.closed || !on }, weak = ::weak, lost = ::alone,
        )
        q.load()
        queue = q
        return q
    }

    /** Whether other games near [f] are missing as well: then it wasn't deleted, its drive is away. One that is there settles it. */
    private fun alone(s: Source, f: RemoteFile): Boolean {
        val l = list?.listing ?: return false
        val system = f.path.substringBefore('/') + "/"
        val own = f.path.substringBeforeLast('/', "")
        val near = l.files.filter { it.path.startsWith(system) && it.path != f.path && (own + "/" == system || it.path.substringBeforeLast('/') != own) }.ifEmpty { l.files.filter { !it.path.startsWith(system) } }
        val asked = near.filter { it.size > 0 }.let { n -> if (n.size <= 3) n else listOf(n.first(), n[n.size / 2], n.last()) }
        return asked.none { o -> try { s.open(o).use { it.stream.read() >= 0 } } catch (e: SourceError) { if (e.passing) throw e; false } }
    }

    private fun landed(j: Job, names: List<String>) {
        val g = games0[j.system]?.firstOrNull { it.remote?.path == j.id }
        var file = g?.remote?.home
        if (j.unpack) {
            // The scanner takes whichever of them is the system's: a sheet before its tracks.
            val p = Libraries.byId(j.system)?.platform ?: games0[j.system]?.firstOrNull()?.platform
            val best = names.filter { p?.matches(it.substringAfterLast('/')) == true }.minByOrNull { if (it.substringAfterLast('.').lowercase() in listOf("m3u", "cue", "gdi", "ccd")) 0 else 1 }
            file = best
            best?.let { remember(j.id, "${j.system}/${it.substringAfterLast('/')}") }
        }
        // Before the library shows it, so that its tile never goes bare in between.
        if (g != null) file?.let { f -> runCatching { PcCovers.keep(g, File(j.folder, f)) } }
        main.post { landing = landing + j.id }
        rescan()
        main.post {
            scope.launch {
                // Said once the library has it, so that Play plays.
                val g = kotlinx.coroutines.withTimeoutOrNull(LANDING_MS) { var g: Game?; while (true) { g = games[j.system]?.firstOrNull { it.remote?.path == j.id }?.let(::here); if (g != null) break; kotlinx.coroutines.delay(200) }; g }
                landing = landing - j.id
                app?.let { DownloadService.landed(it, j, g) }
            }
        }
    }

    /** Finished downloads the library doesn't show yet: for a moment there is nothing to play. */
    var landing by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Tells of a download that has just stopped; one that had before Tandem was opened is told by its row alone. */
    private fun said(before: List<Job>, now: List<Job>) {
        for (j in now) if (j.stage == Stage.Failed && before.any { it.id == j.id && it.open }) app?.let { DownloadService.stopped(it, j) }
    }

    /** What getting a game takes, worked out before asking. */
    class Offer(val game: Game, val parts: List<Part>, val bytes: Long, val root: File, val folder: File, val room: Long, /** The PC is there and its drive isn't: it is fetched once that is back. */ val lost: Boolean = false) {
        val fits: Boolean get() = room >= bytes + Queue.MARGIN
    }

    /** Looks up what [g] is made of. Blocking; throws [SourceError] or [PrivateOffline]. */
    fun offer(g: Game): Offer {
        val r = g.remote ?: throw SourceError(SourceError.Kind.Gone)
        NetGate.check()
        // A game asked for while the list still comes: all of its files must be known first.
        while (index?.listing?.partial == true && asked.get()) { NetGate.check(); Thread.sleep(100) }
        val i = list?.takeIf { !it.listing.partial } ?: throw SourceError(if (!listed) SourceError.Kind.Gone else SourceError.Kind.Unreachable)
        val s = source()
        var lost = false
        val parts = try {
            Plans.make(s, i, r, g.discs.map { it.path.removePrefix(RemoteIndex.ROOT.path).trimStart('/') }).also { p -> lost = missing(s, p) }
        } catch (e: SourceError) {
            // A sheet or playlist of the game's own is read for this too.
            if (e.kind == SourceError.Kind.Gone && i.listing.files.firstOrNull { it.path == r.path || it.path.startsWith(r.path + "/") }?.let { alone(s, it) } == true) { looked = false; main.post { look(force = false, soon = true) } }
            throw e
        } finally { s.close() }
        val (root, folder) = r.archived?.let(::place) ?: place(g.platform)
        return Offer(g, parts, parts.sumOf { it.size.coerceAtLeast(0) }, root, folder, root.usableSpace.takeIf { it > 0 } ?: root.parentFile?.usableSpace ?: 0, lost)
    }

    /**
     * Whether the first of [parts] is out of reach with its drive, though the list has it. Asked before a game is
     * offered, so nobody is offered one that was deleted. A PC that doesn't answer says nothing of its files.
     */
    private fun missing(s: Source, parts: List<Part>): Boolean {
        val f = parts.firstOrNull { it.size != 0L }?.remote ?: return false
        if (PcStore.config.romm) return false
        try { s.open(f).use { it.stream.read() }; return false } catch (e: SourceError) {
            if (e.passing) return false
            if (e.kind != SourceError.Kind.Gone) throw e
            val away = try { alone(s, f) } catch (_: SourceError) { return false }
            looked = false
            main.post { look(force = false, soon = true) }
            if (!away) throw e
            return true
        }
    }

    /** Where games of [p] go: the chosen game folder, and in it the folder the system already has, else its first name. */
    fun place(p: Platform): Pair<File, File> {
        val chosen = PcStore.config.saveTo.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it in Library.roots() } ?: Library.romsDir
        val names = SystemNames(listOf(p))
        // A game folder that is one system's own takes only that system's games.
        val own = chosen != Library.romsDir && SystemNames(platforms()).allOf(chosen.name).let { it.isNotEmpty() }
        val root = if (own && names.of(chosen.name) == null) Library.romsDir else chosen
        if (own && root == chosen) return root to root
        val has = Libraries.byId(p.id)?.folders.orEmpty().firstOrNull { it.path.startsWith(root.path + "/") }
        return root to (has ?: File(root, p.folders.firstOrNull { !it.startsWith("/") } ?: p.id))
    }

    /** An archived game goes back to where it was, while that folder is there. */
    private fun place(a: io.github.zahakj.tandem.data.Archived): Pair<File, File>? {
        if (!a.path.endsWith("/" + a.home)) return null
        val folder = File(a.path.removeSuffix("/" + a.home))
        val root = Library.roots().filter { folder == it || folder.path.startsWith(it.path + "/") }.maxByOrNull { it.path.length } ?: return null
        return (root to folder).takeIf { root.isDirectory }
    }

    /** The PC's game of this key, whatever the library shows. */
    fun there(key: String): Game? = if (on) byKey()[key] else null

    private fun platforms(): List<Platform> = (Libraries.all.orEmpty().map { it.platform } + games0.values.mapNotNull { it.firstOrNull()?.platform }).distinctBy { it.id }

    fun get(o: Offer) {
        val r = o.game.remote ?: return
        if (o.root == Library.romsDir) o.root.mkdirs()
        val q = queue()
        q.add(Job(r.path, o.game.key, o.game.title, o.game.platform.id, o.root.path, o.folder.path, o.parts, unpack = r.unpack))
        kick()
    }

    fun jobOf(g: Game): Job? = g.remote?.let { r -> jobs.firstOrNull { it.id == r.path } }

    /** How much of [j] is here, 0 to 1. Reading it follows [tick]. */
    fun progressOf(j: Job): Float { tick; val b = j.bytes; return if (j.stage == Stage.Done) 1f else if (b <= 0) 0f else (gotOf(j).toFloat() / b).coerceIn(0f, 1f) }
    /** What [j] waits for though it is its turn; it goes on by itself once that is there. */
    fun waits(j: Job): Waits? {
        tick
        val q = queue ?: return null
        return when (j.stage) {
            Stage.Running -> Waits.Pc.takeIf { q.stalled }
            Stage.Waiting -> q.waits.takeIf { jobs.firstOrNull { it.open }?.id == j.id }
            else -> null
        }
    }
    fun gotOf(j: Job): Long { tick; return queue?.got(j) ?: 0L }

    fun pause(j: Job) { queue?.pause(j.id) }
    fun pauseAll() { queue?.pauseAll() }
    fun resume(j: Job) { queue?.resume(j.id); kick() }
    fun resumeAll() { queue?.resumeAll(); kick() }
    fun first(j: Job) { queue?.first(j.id); kick() }
    fun cancel(j: Job) { val q = queue ?: return; worker.execute { q.cancel(j.id) } }
    fun clearDone() { queue?.clearDone() }
    /** [g] was deleted from this device: its finished download has nothing left to play. */
    fun gone(g: Game) { onPc(g)?.let(::jobOf)?.takeIf { it.stage == Stage.Done }?.let(::cancel) }

    /** The game of the download being asked for anew ([retry]). */
    var renewing by mutableStateOf<String?>(null)
        private set

    /** Asks the PC again now, for what waits for it too. */
    fun nudge() { queue?.hurry(); look(force = true) }

    /**
     * Tries a failed one again. When the PC's file had changed or wasn't there its list is looked at first, and when
     * the game folder couldn't be used the one chosen now is taken; it stays as it is if that leads nowhere.
     */
    fun retry(j: Job) {
        if (j.stage != Stage.Failed || j.trouble !in listOf(Trouble.Changed, Trouble.Gone, Trouble.NoFolder)) { resume(j); return }
        if (NetGate.closed) { reach = Reach.Private; return }
        if (renewing != null) return
        val c = PcStore.config
        renewing = j.id
        worker.execute {
            val o = runCatching {
                if (j.trouble != Trouble.NoFolder) {
                    val s = source(c)
                    val fresh = RemoteIndex(list?.takeIf { !it.listing.partial }.let { was -> taken(was, try { whole(s, null, was, {}, {}) } finally { s.close() }, System.currentTimeMillis()) })
                    index = fresh
                    fresh.save(File(files(), LIST), c.id, System.currentTimeMillis())
                    saved(fresh)
                    rescan()
                }
                list?.games(platforms())?.get(j.system)?.firstOrNull { it.remote?.path == j.id }?.let(::offer)
            }.getOrNull()
            // What came of the old file is no part of the new one.
            if (o != null) queue?.cancel(j.id)
            main.post { renewing = null; if (o != null) get(o) else app?.let { DownloadService.stopped(it, j) } }
        }
    }

    private val pace = Pace()
    /** How fast the running download comes, bytes a second, and the minutes it still takes; null while that isn't steady. */
    var speed by mutableStateOf<Long?>(null)
        private set
    var left by mutableStateOf<Int?>(null)
        private set

    private var weakAt = 0L
    private var weakThen = false

    /** The battery is low and nothing charges it, asked of Android at most every 15 seconds. */
    @Synchronized private fun weak(): Boolean {
        val clock = SystemClock.elapsedRealtime()
        if (weakAt == 0L || clock - weakAt > 15_000) { weakAt = clock; weakThen = app?.let { DeviceInfo.battery(it) }?.let { weak(it.level, it.plugged) } ?: false }
        return weakThen
    }

    internal fun weak(level: Int, plugged: Boolean): Boolean = !plugged && level in 0..LOW

    /** A queue that waits for the PC or for power, tried again while someone may be watching; else [resumed] does. */
    private val again = Runnable {
        if (MainActivity.live?.get()?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) == true) kick()
    }

    /** Starts working through the queue if anything waits. Its thread ends with the last download. Main thread. */
    private fun kick() {
        val a = app ?: return
        if (queue == null && !File(files(), QUEUE).isFile) return
        val q = queue()
        if (!q.pending || NetGate.closed || running.get()) return
        main.removeCallbacks(again)
        synchronized(this) { weakAt = 0L }
        // Nothing to start for: it still waits for power.
        if (q.waits == Waits.Power && weak()) { main.postDelayed(again, RETRY_MS); return }
        if (!running.compareAndSet(false, true)) return
        DownloadService.start(a)
        Awake.hold(a)
        Thread({
            try { q.work() } finally { running.set(false) }
            main.post {
                if (q.waits == Waits.Pc && reach == Reach.Here) reach = Reach.Away
                if (q.pending && !NetGate.closed && q.waits == null) { kick(); return@post }
                DownloadService.stop(a)
                // The folders' dates don't tell: everything is asked for.
                if (q.waits == Waits.Files) { looked = false; look(force = false, soon = true) }
                if (q.pending && q.waits != null) main.postDelayed(again, RETRY_MS)
            }
        }, "tandem-get").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
        ticking?.cancel()
        ticking = scope.launch {
            var before = q.gotBytes
            while (running.get()) {
                // Paused, all of it, or private: the thread may still sit in its last read.
                if (q.pending && !NetGate.closed) Awake.hold(a) else Awake.letGo()
                val got = q.gotBytes
                if (reach == Reach.Away && got > before && !q.stalled) { reach = Reach.Here; problem = null }
                before = got
                measure(q)
                tick++
                DownloadService.progress(a)
                kotlinx.coroutines.delay(400)
            }
            Awake.letGo()
            measure(null)
            tick++
        }
    }

    private var ticking: CoroutineJob? = null

    private fun measure(q: Queue?) {
        val id = q?.running?.takeUnless { q.stalled }
        pace.at(SystemClock.elapsedRealtime(), id, id?.let { q.gotBytes }, id?.let { q.job(it)?.bytes } ?: 0)
        speed = pace.speed
        left = pace.left
    }

    /** From [DownloadService] when Android started it again after ending Tandem's process. */
    internal fun revive(ctx: Context): Boolean { init(ctx); if (!on) return false; kick(); return queue?.pending == true }

    /** After the first list of a session: old pictures go. */
    private fun tidy() { if (on) PcCovers.tidy() }
}
