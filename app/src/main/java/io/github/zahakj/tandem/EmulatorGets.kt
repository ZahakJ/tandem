package io.github.zahakj.tandem

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableLongStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.data.HttpError
import io.github.zahakj.tandem.data.LaunchBoxDb
import io.github.zahakj.tandem.data.LibretroHost
import io.github.zahakj.tandem.data.Net
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.remote.Awake
import io.github.zahakj.tandem.remote.DownloadService
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/*
 * Getting emulators, always because someone pressed it: first what is newest at each one's own maker ([EmulatorGets.look]),
 * shown with its size, and after one yes the files come one after another ([EmulatorQueue]). Each is checked against its
 * maker's certificate, and Android asks before it installs any. Tandem never installs one silently, updates one that is
 * there only when asked and only when it is signed by the same maker, and keeps no file once it is in. Nobody is sent to
 * a shop for one.
 */

/** Who brings an emulator: Tandem itself, or in a build that installs nothing (BuildConfig.SELF_UPDATE off) the person, from its maker's website. */
enum class GetVia { Tandem, Page }

/** One emulator of the list to say yes to; [file] only when Tandem fetches it. [update]: it is installed; [current]: and as new as its maker's; [unsure]: as new as the release Tandem knows, but its maker didn't answer; [gone]: it did, and the file is not there. */
data class GetItem(val app: EmulatorApp, val systems: List<String>, val via: GetVia, val file: EmulatorFile?, val update: Boolean = false, val current: Boolean = false, val unsure: Boolean = false, val gone: Boolean = false)

/** What a maker said is newest; without a [file], [gone] when it said that there is none at the place it should be. */
class Newest(val file: EmulatorFile?, val gone: Boolean = false)

/** Opens an emulator's file at its maker's, following only to hosts of theirs. [at] is another address in tests. */
class EmulatorHttp(private val at: (String) -> URL = { URL(it) }) {
    fun open(url: String, from: Long, mark: String?): GetAnswer = ask(url, from, mark, "GET")

    /** What the maker's page or list at [url] says, at most [MOST_SAID] bytes of it; no turn leads anywhere a file may not come from. */
    fun text(url: String): String = ask(url, 0, null, "GET").use { a ->
        val body = a.body ?: throw HttpError(a.code, "")
        if (a.length > MOST_SAID) throw IOException("too large")
        val out = java.io.ByteArrayOutputStream()
        body.use { i ->
            val buf = ByteArray(32 * 1024)
            while (true) { val n = i.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > MOST_SAID) throw IOException("too large") }
        }
        String(out.toByteArray())
    }

    /** Blocking: what [from]'s maker has now for [h]. [failed] hears of each question without an answer. */
    fun newest(from: EmulatorSource, h: Handheld, failed: (IOException) -> Unit = {}): Newest {
        var gone = false
        for (q in EmulatorFiles.questions(from)) {
            gone = false
            try { EmulatorFiles.ask(from, q, h, ::text)?.let { return Newest(sized(it)) } } catch (e: IOException) {
                gone = e is HttpError && e.code in EmulatorQueue.GONE
                failed(e)
            }
        }
        return Newest(null, gone)
    }

    /** Where the maker's page doesn't say how big [f] is, its server does. One that isn't there is no answer. */
    private fun sized(f: EmulatorFile): EmulatorFile = if (f.size > 0) f else f.copy(size = size(f.url))

    /** How big the file at [url] is, 0 when its server doesn't say. The file itself is not fetched, not even its start. */
    fun size(url: String): Long {
        for (how in listOf("HEAD", "GET")) ask(url, 0, null, how, body = false).use {
            if (it.code in 200..299 && (it.length >= 0 || how == "GET")) return it.length.coerceAtLeast(0)
            // Some servers only know the one way of asking.
            if (how == "GET" || it.code !in 200..299 && it.code !in REFUSE_HEAD) throw HttpError(it.code, "")
        }
        return 0
    }

    private fun ask(url: String, from: Long, mark: String?, how: String, body: Boolean = true): GetAnswer {
        var to = url
        repeat(6) {
            NetGate.check()
            if (!EmulatorFiles.trusted(to)) throw IOException("not the maker's")
            val c = at(to).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            c.requestMethod = how
            c.setRequestProperty("User-Agent", Net.AGENT)
            c.setRequestProperty("Accept-Encoding", "identity")
            if (from > 0 && mark != null) { c.setRequestProperty("Range", "bytes=$from-"); c.setRequestProperty("If-Range", mark) }
            val code = try { c.responseCode } catch (e: Throwable) { c.disconnect(); throw e }
            if (code in 300..399 && code != 304) {
                val next = c.getHeaderField("Location")
                c.disconnect()
                // What a server sends may be no address at all.
                to = next?.let { runCatching { java.net.URI(to).resolve(it).toString() }.getOrNull() } ?: throw IOException("no way on")
                // GitLab asks for a sign-in where there is nothing, or nothing for everybody: the file is gone.
                if (to == GITLAB_SIGN_IN) return GetAnswer(404, 0, -1, null, null)
                return@repeat
            }
            val start = if (code == 206) c.getHeaderField("Content-Range")?.let { Regex("""bytes (\d+)-""").find(it) }?.groupValues?.get(1)?.toLongOrNull() ?: -1 else 0
            // Only a strong mark says that two parts are of one file.
            val etag = c.getHeaderField("ETag")?.takeIf { !it.startsWith("W/") }
            return GetAnswer(code, start, c.contentLengthLong, etag ?: mark.takeIf { code == 206 }, if (body && code in 200..299) c.inputStream else null) { c.disconnect() }
        }
        throw IOException("too many turns")
    }

    private companion object {
        const val MOST_SAID = 4 shl 20
        val REFUSE_HEAD = setOf(403, 405, 501)
        const val GITLAB_SIGN_IN = "https://gitlab.com/users/sign_in"
    }
}

object EmulatorGets {
    private const val FRESH_MS = 60 * 60_000L
    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var app: Context? = null
    private var queue: EmulatorQueue? = null
    private val running = AtomicBoolean(false)

    /** What Tandem fetches. */
    var jobs by mutableStateOf<List<GetJob>>(emptyList())
        private set
    /** What somebody else brings, still to be opened there or installed. */
    var others by mutableStateOf<List<GetItem>>(emptyList())
        private set
    /** Of those, the ones that are in now. */
    var landed by mutableStateOf<Set<String>>(emptySet())
        private set
    /** The list to say yes to. */
    var offer by mutableStateOf<List<GetItem>?>(null)
        private set
    /** The makers are being asked what is newest. */
    var looking by mutableStateOf(false)
        private set
    var held by mutableStateOf<GetHold?>(null)
        private set
    /** Android hasn't been told yet that Tandem may ask to install. */
    var needsAllow by mutableStateOf(false)
        private set
    private var tick by mutableLongStateOf(0)
    private var anyNetwork = false

    /** Its page is on the screen: only then Android's questions come up. */
    @Volatile var watched = false

    val busy: Boolean get() = running.get()
    /** Something was asked for and isn't over. */
    val active: Boolean get() = jobs.isNotEmpty() || others.isNotEmpty()
    /** Everything asked for is in, or didn't come. */
    val over: Boolean get() = others.all { it.app.id in landed } && jobs.all { it.stage == GetStage.Done || it.stage == GetStage.Failed }

    fun gotOf(j: GetJob): Long { tick; return queue?.gotOf(j) ?: 0 }
    fun progressOf(j: GetJob): Float = if (j.stage == GetStage.Done || j.stage == GetStage.Ready || j.stage == GetStage.Asking || j.stage == GetStage.Checking) 1f else if (j.file.size <= 0) 0f else (gotOf(j).toFloat() / j.file.size).coerceIn(0f, 1f)

    private fun files(ctx: Context) = File(ctx.noBackupFilesDir, "emulators")
    private fun state(ctx: Context) = File(ctx.noBackupFilesDir, "emulators.json")

    @Synchronized private fun queue(ctx: Context): EmulatorQueue = queue ?: run {
        val a = ctx.applicationContext
        app = a
        val http = EmulatorHttp()
        val picks = EmulatorPicks.load(a)
        EmulatorQueue(
            files(a), state(a), picks::app, Build.VERSION.SDK_INT, http::open, { hold(a) }, { a.noBackupFilesDir.usableSpace }, { facts(a, it) },
        ) { now -> main.post { jobs = now; DownloadService.progress(a, force = true) } }.also { queue = it; jobs = it.jobs }
    }

    /** Tandem opened: what an earlier time left unfinished is known again, paused; without any, nothing is read but a file's name. */
    fun init(ctx: Context) {
        val a = ctx.applicationContext
        app = a
        if (queue != null || !(state(a).isFile || files(a).isDirectory)) return
        Thread({ val q = queue(a); q.forget(); q.tidy(); noticed(a) }, "tandem-emulators").start()
    }

    private fun hold(ctx: Context): GetHold? = when {
        NetGate.closed -> GetHold.Private
        !LaunchBoxDb.online(ctx) -> GetHold.Offline
        !anyNetwork && LaunchBoxDb.metered(ctx) -> GetHold.Wifi
        else -> null
    }

    /** What stands in the way of the list's yes, before anything is fetched. */
    fun holdNow(ctx: Context): GetHold? = if (NetGate.closed) GetHold.Private else if (!LaunchBoxDb.online(ctx)) GetHold.Offline else if (LaunchBoxDb.metered(ctx)) GetHold.Wifi else null

    /** Calls [change] on the main thread whenever the network is another; what it returns ends that. */
    fun onNetwork(ctx: Context, change: () -> Unit): () -> Unit {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { main.post(change) }
            override fun onLost(network: Network) { main.post(change) }
        }
        val on = runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess
        return { if (on) runCatching { cm.unregisterNetworkCallback(cb) } }
    }

    /** Room that is missing for [items]; 0 when they fit. */
    fun missing(ctx: Context, items: List<GetItem>): Long =
        (EmulatorQueue.need(items.mapNotNull { it.file?.size?.takeIf { n -> n > 0 } }) - ctx.noBackupFilesDir.usableSpace).coerceAtLeast(0)

    // --- What is newest ---

    private val known = HashMap<String, Pair<Long, EmulatorFile>>()
    @Volatile private var quietUntil = 0L

    /** How [a] comes. Every emulator of the list has a file at its maker's, so it is the same for all. */
    fun via(@Suppress("UNUSED_PARAMETER") a: EmulatorApp, fetches: Boolean = BuildConfig.SELF_UPDATE): GetVia = if (fetches) GetVia.Tandem else GetVia.Page

    /** The installed [a] is signed by its maker, as the file Tandem would fetch is: only then that one can go over it. */
    fun sameMaker(ctx: Context, a: EmulatorApp): Boolean = runCatching {
        val i = ctx.packageManager.getPackageInfo(a.pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        sameMaker(a, i.signingInfo?.apkContentsSigners.orEmpty().map { Releases.sha256(it.toByteArray()) }.toSet())
    }.getOrDefault(false)

    internal fun sameMaker(a: EmulatorApp, installed: Set<String>): Boolean = a.certs.isNotEmpty() && installed == a.certs

    /** Whether version [installed] is [theirs] or newer. One that is told by its day alone never is: nobody can say. */
    internal fun current(installed: String?, theirs: String): Boolean {
        val a = installed?.trim()?.removePrefix("v")?.substringBefore(' ') ?: return false
        if (theirs.isEmpty() || a == theirs) return theirs.isNotEmpty()
        val plain = Regex("\\d+(\\.\\d+)*")
        return a.matches(plain) && theirs.matches(plain) && Releases.compare(a, theirs) >= 0
    }

    private fun versionOf(ctx: Context, pkg: String): String? = runCatching { ctx.packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull()

    /** Asks each maker what is newest and makes the list to say yes to. Without an answer it is the release Tandem's list was checked with. [update]: for ones that are installed. */
    fun look(ctx: Context, picks: List<Pick>, update: Boolean = false) {
        if (looking || picks.isEmpty()) return
        val a = ctx.applicationContext
        app = a
        looking = true
        val h = Handheld.of(a, false)
        Thread({
            val pool = Executors.newFixedThreadPool(4)
            val items = try {
                pool.invokeAll(picks.filter { Emulators.isInstalled(it.app.pkg) == update }.map { p ->
                    Callable {
                        val via = via(p.app)
                        val answer = if (via == GetVia.Tandem) newest(p.app, h) else Newest(null)
                        val file = answer.file ?: if (via == GetVia.Tandem) EmulatorFiles.checked(p.app.from, h) else null
                        // No file for this handheld at all: there is nothing to offer.
                        if (via == GetVia.Tandem && file == null) null
                        else GetItem(p.app, p.systems, via, file, update, update && file != null && current(versionOf(a, p.app.pkg), file.version), unsure = answer.file == null, gone = answer.gone)
                    }
                }).mapNotNull { it.get() }
            } finally { pool.shutdown() }
            main.post { if (looking) { looking = false; offer = items } }
        }, "tandem-emulators-look").start()
    }

    /** Blocking; no file when its maker doesn't answer. */
    private fun newest(e: EmulatorApp, h: Handheld): Newest {
        val now = SystemClock.elapsedRealtime()
        synchronized(known) { known[e.id]?.takeIf { now - it.first < FRESH_MS } }?.let { return Newest(it.second) }
        if (NetGate.closed || (e.from.github != null && now < quietUntil)) return Newest(null)
        val found = EmulatorHttp().newest(e.from, h) { t ->
            // GitHub answers 60 questions an hour: then the checked release will do.
            if (e.from.github != null && LibretroHost.refused(t)) quietUntil = now + 15 * 60_000L
            Log.i("Tandem", "${e.id}: ${t.message}")
        }
        found.file?.let { synchronized(known) { known[e.id] = now to it } }
        return found
    }

    fun withdraw() { looking = false; offer = null }

    // --- Getting ---

    /** The yes to the list, but for those [without]. [anyway]: also over mobile data, this once. */
    fun start(ctx: Context, anyway: Boolean, without: Set<String> = emptySet()) {
        val items = offer?.filter { it.app.id !in without && !it.current } ?: return
        val q = queue(ctx)
        anyNetwork = anyway
        others = items.filter { it.via != GetVia.Tandem }
        landed = emptySet()
        q.add(items.filter { it.via == GetVia.Tandem }.map { GetJob(it.app.id, it.systems, it.file!!, update = it.update) })
        jobs = q.jobs
        offer = null
        kick()
    }

    fun pause() { queue?.pause() }
    fun resume(ctx: Context) { queue(ctx).resume(); kick() }
    fun useAnyNetwork() { anyNetwork = true; kick() }
    fun again(id: String) { queue?.again(id); kick() }
    /** Each that didn't come and may still. */
    fun againAll() { queue?.let { q -> q.jobs.filter { it.trouble?.again == true }.forEach { q.again(it.id) } }; kick() }
    fun remove(id: String) { queue?.remove(id); others = others.filter { it.app.id != id } }

    /** Its page is opened: a file somebody paused days ago is let go; what it is of is offered again. */
    fun visited() { queue?.let { q -> Thread({ q.forget() }, "tandem-emulators").start() } }

    /** The page is left, or its list is done with: what is over goes. */
    fun clear() {
        val q = queue
        others = others.filter { it.app.id !in landed }.takeIf { q?.jobs?.any { j -> j.stage != GetStage.Done && j.stage != GetStage.Failed } == true }.orEmpty()
        landed = emptySet()
        needsAllow = false
        q?.let { Thread({ it.tidy() }, "tandem-emulators").start() }
    }

    private fun kick() {
        val a = app ?: return
        val q = queue ?: return
        if (!q.pending || !running.compareAndSet(false, true)) return
        val hold = hold(a)
        if (hold != null) { running.set(false); held = hold; wait(a); return }
        held = null
        stopWaiting(a)
        DownloadService.start(a)
        Awake.hold(a)
        Thread({
            try { q.work() } catch (t: Throwable) { Log.w("Tandem", "emulators: ${t.javaClass.simpleName}") } finally { running.set(false) }
            main.post {
                held = q.held
                Awake.letGo()
                if (io.github.zahakj.tandem.remote.PcGames.jobs.none { it.open }) DownloadService.stop(a)
                if (held != null) wait(a) else if (q.pending) kick()
                else if (!watched && q.jobs.any { it.stage == GetStage.Ready }) said(a)
            }
        }, "tandem-emulators").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
        main.post(ticker)
    }

    private val ticker = object : Runnable {
        override fun run() {
            val a = app ?: return
            tick++
            if (!running.get()) return
            Awake.hold(a)
            DownloadService.progress(a)
            main.postDelayed(this, 400)
        }
    }

    /** They came while something else was on the screen: said once, and nothing pops up over it. */
    private fun said(ctx: Context) = DownloadService.say(ctx, "", Tx.s(R.string.getemu_all_here), io.github.zahakj.tandem.ui.Toasts.Action(Tx.s(R.string.home_find_open)) { io.github.zahakj.tandem.ui.EmulatorsUi.open() })

    private var waiter: ConnectivityManager.NetworkCallback? = null

    /** Goes on by itself once the network is right again; nothing ticks meanwhile. */
    private fun wait(ctx: Context) {
        if (waiter != null || held == GetHold.Private) return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { main.post { if (waiter === this && hold(ctx) == null) kick() } }
        }
        if (runCatching { ctx.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(cb) }.isSuccess) waiter = cb
    }

    private fun stopWaiting(ctx: Context) { waiter?.let { cb -> runCatching { ctx.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) } }; waiter = null }

    /** Tandem is in front again: private mode may be off, and installing may be allowed now. */
    fun resumed(ctx: Context) {
        val q = queue ?: return
        if (q.pending && !running.get()) kick()
        if (needsAllow && ctx.packageManager.canRequestPackageInstalls()) needsAllow = false
    }

    // --- Installing ---

    @Volatile private var session = -1

    /** Whoever showed what is being got is gone; a file that waits for Android's question is spoken of once. */
    fun left(ctx: Context) {
        watched = false
        val q = queue ?: return
        if (!busy && !q.pending && q.jobs.any { it.stage == GetStage.Ready }) said(ctx.applicationContext)
        if (over) clear()
    }

    /** Android's question for the next one that is here, one at a time; only while its page is on the screen. */
    fun installNext(ctx: Context) {
        val q = queue ?: return
        if (!watched || q.jobs.any { it.stage == GetStage.Asking }) return
        val j = q.jobs.firstOrNull { it.stage == GetStage.Ready } ?: return
        install(ctx, j.id)
    }

    /** Asked again by hand too: when Android's question was left without an answer. */
    fun install(ctx: Context, id: String) {
        val q = queue ?: return
        val a = ctx.applicationContext
        val e = EmulatorPicks.load(a).app(id) ?: return
        if (Emulators.isInstalled(e.pkg)) {
            if (q.jobs.none { it.id == id && it.update }) { noticed(a); return }
            if (!sameMaker(a, e)) { q.failed(id, GetTrouble.Elsewhere); return }
        }
        if (!a.packageManager.canRequestPackageInstalls()) { needsAllow = true; return }
        needsAllow = false
        q.asking(id)
        Thread({
            try { hand(a, id, e.pkg, q.file(id)) } catch (t: Throwable) {
                Log.w("Tandem", "emulators: ${t.javaClass.simpleName}: ${t.message}")
                q.failed(id, if (t is IOException && a.noBackupFilesDir.usableSpace < EmulatorQueue.MARGIN) GetTrouble.Room else GetTrouble.Refused)
            }
        }, "tandem-emulators-install").start()
    }

    @Synchronized private fun hand(ctx: Context, id: String, pkg: String, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        // Forgotten before it is given up: what Android says to that is no answer to the question that comes now.
        val old = session
        session = -1
        if (old >= 0) runCatching { installer.abandonSession(old) }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(pkg)
            setSize(apk.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Whatever Android would allow: this is always asked.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        session = installer.createSession(params)
        installer.openSession(session).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out, 256 * 1024) }; s.fsync(out) }
            val answer = Intent(ctx, EmulatorInstallReceiver::class.java).putExtra(EmulatorInstallReceiver.ID, id).putExtra(EmulatorInstallReceiver.SESSION, session)
            s.commit(PendingIntent.getBroadcast(ctx, session, answer, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
        }
    }

    /** Android's answer for session [of]; one of an earlier question says nothing any more. */
    internal fun answered(ctx: Context, id: String, of: Int, status: Int) {
        if (of != session) return
        val q = queue(ctx)
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> { session = -1; finish(ctx, id) }
            PackageInstaller.STATUS_FAILURE_ABORTED -> { session = -1; q.failed(id, GetTrouble.Declined) }
            else -> { session = -1; q.failed(id, trouble(status)) }
        }
    }

    internal fun trouble(status: Int): GetTrouble = when (status) {
        PackageInstaller.STATUS_FAILURE_ABORTED -> GetTrouble.Declined
        PackageInstaller.STATUS_FAILURE_STORAGE -> GetTrouble.Room
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> GetTrouble.Android
        else -> GetTrouble.Refused
    }

    private fun finish(ctx: Context, id: String) {
        val q = queue(ctx)
        val j = q.jobs.firstOrNull { it.id == id } ?: return
        q.done(id)
        if (!j.update) settle(ctx, id, j.systems)
    }

    /** The installed apps changed: one that was waited for may be in, wherever it came from. Off the main thread. */
    fun noticed(ctx: Context) {
        val q = queue
        val picks = EmulatorPicks.load(ctx)
        q?.jobs?.filter { !it.update && it.stage != GetStage.Done && it.stage != GetStage.Asking && picks.app(it.id)?.pkg?.let(Emulators::isInstalled) == true }?.forEach { finish(ctx, it.id) }
        val now = others.filter { it.app.id !in landed && Emulators.isInstalled(it.app.pkg) }
        if (now.isEmpty()) return
        main.post { landed = landed + now.map { it.app.id } }
        now.forEach { settle(ctx, it.app.id, it.systems) }
    }

    /** The systems it was got for play in it, unless something was chosen for them. */
    private fun settle(ctx: Context, id: String, systems: List<String>) {
        val app = EmulatorPicks.load(ctx).app(id) ?: return
        if (id == EmulatorPicks.RETROARCH) CoreSteps.got(ctx, systems)
        main.post {
            val known = Libraries.all.orEmpty().associate { it.platform.id to it.platform }
            for (s in systems) {
                if (SystemPrefs.config(s).player != null) continue
                val spec = known[s]?.allPlayers?.let(app::playerIn) ?: continue
                SystemPrefs.updateSystem(s) { it.copy(player = spec.name) }
            }
        }
    }

    private fun facts(ctx: Context, f: File): ApkFacts? {
        val i = ctx.packageManager.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return null
        return ApkFacts(i.packageName, i.signingInfo?.apkContentsSigners.orEmpty().map { Releases.sha256(it.toByteArray()) }.toSet(), i.applicationInfo?.minSdkVersion ?: 0)
    }

    /** Android's own page where Tandem is allowed to ask for installs. */
    fun allow(ctx: Context): Boolean = open(ctx, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))

    /** The website of [e]'s maker, where its files are. */
    internal fun pageOf(e: EmulatorApp): String? = e.page ?: e.from.github?.let { "https://github.com/$it/releases" } ?: e.from.gitlab?.let { "https://gitlab.com/$it/-/releases" }

    /** Opens the maker's website of [i], in a build that fetches nothing itself; false when nothing on this handheld can. */
    fun openPlace(ctx: Context, i: GetItem): Boolean = pageOf(i.app)?.let { open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(it))) } == true

    private fun open(ctx: Context, i: Intent): Boolean = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** For pictures and tests. */
    internal fun show(offer: List<GetItem>? = null, jobs: List<GetJob> = emptyList(), others: List<GetItem> = emptyList(), landed: Set<String> = emptySet(), held: GetHold? = null, needsAllow: Boolean = false) {
        this.offer = offer; this.jobs = jobs; this.others = others; this.landed = landed; this.held = held; this.needsAllow = needsAllow; looking = false
    }
}

/** Android's answers while an emulator installs (see [EmulatorGets.install]). */
class EmulatorInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(ID) ?: return
        val session = intent.getIntExtra(SESSION, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (status != PackageInstaller.STATUS_SUCCESS) Log.i("Tandem", "emulators: Android says $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            return EmulatorGets.answered(context.applicationContext, id, session, status)
        }
        @Suppress("DEPRECATION") val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        val from = MainActivity.live?.get() ?: context
        // One that was left without an answer goes: Android would bring that dead one up again instead of this.
        if (question == null || runCatching { from.startActivity(question.addFlags(ASKED)) }.isFailure)
            EmulatorGets.answered(context.applicationContext, id, session, PackageInstaller.STATUS_FAILURE)
    }

    companion object {
        const val ID = "id"
        const val SESSION = "session"
        private const val ASKED = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    }
}
