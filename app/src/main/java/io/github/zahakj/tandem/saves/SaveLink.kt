package io.github.zahakj.tandem.saves

import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateMapOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.Discs
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameScreens
import io.github.zahakj.tandem.LaunchSpec
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.LogSafe
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.PeanutsNative
import io.github.zahakj.tandem.Processes
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.SaveSync
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Within
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SafeJson
import io.github.zahakj.tandem.remote.Address
import io.github.zahakj.tandem.remote.DavSaves
import io.github.zahakj.tandem.remote.Greeting
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.remote.SourceError
import io.github.zahakj.tandem.remote.Wire
import io.github.zahakj.tandem.ui.ShopConnect
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Keeps saves the same on this device and in the saves folder of the PC the Shop is connected to: checks before a game
 * starts, sends after it has closed, and is what the screens read and call ([SaveDesk]). What is done with a save is
 * [SaveEngine]'s to decide; this only says when, and where things are. Off until the player turns it on.
 *
 * Playing never waits long for the PC ([Patience]): the check before a game is over in about a second, and a newer save
 * that can't be here within three is asked about ([hold]). Nothing is synced while its game is open.
 */
object SaveLink : SaveDesk {
    /** The name the saves folder is shared with. */
    const val USER = "tandem"
    private const val FILE = "saves.json"
    /** The longest a swap on the device itself may take. */
    private const val LAST_MS = 30_000L
    /** A game that has closed is looked at this often, until its save has stayed the same for [STILL] looks. */
    private const val EVERY_MS = 2_000L
    private const val STILL = 3
    /** How long after a game closed Tandem waits for its emulator to go, looking less and less often. */
    private const val AGAIN_MS = 60_000L

    @Serializable private data class Mark(val status: String, val at: Long = 0, /** Why, as [said] knows it. */ val why: String = "")
    @Serializable private data class Kept(val marks: Map<String, Mark> = emptyMap(), val users: Map<String, String> = emptyMap(), val used: Boolean = false, val on: Boolean = false, /** The Tandem that last looked at the games that weren't covered. */ val version: Int = 0)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "tandem-saves").apply { isDaemon = true } }
    private val states = mutableStateMapOf<String, SaveState>()
    private val whys = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** The question each game waits on. */
    private val asked = java.util.concurrent.ConcurrentHashMap<String, Outcome>()
    private val users = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var app: Context? = null
    @Volatile internal var used = false
    /** The version that last looked at what wasn't covered ([updated]). */
    internal var version = 0
    /** Turned on, as this object's own file says: the home asks for every game from its first frame, and must not wait for the keystore. */
    private var flag by mutableStateOf(false)
    private var root: KeptShell? = null

    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        SaveTrouble.tell = { Log.w("Tandem", "Saves: $it") }
        val kept = runCatching { file().takeIf { it.isFile }?.let { SafeJson.decode<Kept>(it.readText(), json) } }.onFailure { SaveTrouble.saw("What was written down not read", it) }.getOrNull() ?: return
        used = kept.used
        flag = kept.on
        version = kept.version
        users.putAll(kept.users)
        for ((k, m) in kept.marks) runCatching { SaveStatus.valueOf(m.status) }.getOrNull()?.let { if (m.why.isNotEmpty()) whys[k] = m.why; states[k] = SaveState(it, m.at, why = said(m.why)) }
    }

    private fun file() = File(app!!.noBackupFilesDir, FILE)

    private fun keep() {
        val k = kept()
        worker.execute { write(k) }
    }

    private fun kept() = Kept(states.toMap().mapValues { Mark((if (it.value.status == SaveStatus.Sending) SaveStatus.Waiting else it.value.status).name, it.value.lastSync, whys[it.key].orEmpty()) }, users.toMap(), used, flag, version)

    @Synchronized private fun write(k: Kept) {
        runCatching { io.github.zahakj.tandem.data.BackupFiles.atomicWrite(file(), json.encodeToString(k)) }.onFailure { SaveTrouble.saw("Not written down", it) }
    }

    private fun onMain(f: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) f() else main.post(f) }

    private fun put(key: String, status: SaveStatus, mine: SaveCard? = null, others: List<SaveCard> = emptyList(), why: Enum<*>? = null, synced: Boolean = false) = onMain {
        if (why == null) whys -= key else whys[key] = why.name
        states[key] = SaveState(status, if (synced) System.currentTimeMillis() else states[key]?.lastSync ?: 0, mine, others, said(why?.name.orEmpty()))
        if (status != SaveStatus.Sending) keep()
    }

    // --- What the screens read and call ------------------------------------------------------------------------------

    override val on: Boolean get() = flag && PcStore.on && PcStore.known?.let(::kept) != false
    private fun kept(c: PcConfig) = c.savesOn && c.on && !c.romm

    /** Another PC was connected since saves were turned on: they are off for this one. Off the main thread. */
    private fun still(): Boolean {
        if (flag && !kept(PcStore.config)) onMain { if (flag && !kept(PcStore.config)) { flag = false; keep() } }
        return on && kept(PcStore.config)
    }
    override val place: String? get() = PcStore.config.takeIf { it.on && !it.romm }?.let { it.name.ifEmpty { Address.parse(it.address).host } }

    override val setUp: SaveSetUp? get() {
        if (!PcStore.on) return null
        val c = PcStore.config.takeIf { it.on && !it.romm } ?: return null
        val port = port(c)
        val secure = runCatching { Address.parse(c.address).secure }.getOrDefault(false)
        val key = c.savesPassword.ifEmpty { spare.also { p -> main.post { PcStore.update { if (it.savesPassword.isEmpty() && it.id == c.id) it.copy(savesPassword = p) else it } } } }
        return SaveSetUp("rclone serve webdav ", " --addr :$port --user $USER --pass $key" + if (secure) " --cert cert.pem --key key.pem" else "", port)
    }

    private val spare by lazy { ShopConnect.made() }

    private fun port(c: PcConfig): Int = c.savesPort.takeIf { it > 0 } ?: runCatching { Address.parse(c.address).port }.getOrDefault(8080).let { if (it < 65_535) it + 1 else it - 1 }

    override fun state(gameKey: String): SaveState = if (!on) OFF else states[gameKey] ?: NONE
    private val OFF = SaveState(SaveStatus.Off, 0, null, emptyList())
    private val NONE = SaveState(SaveStatus.NoSave, 0, null, emptyList())

    override fun turnOn(join: Boolean, done: (TurnedOn) -> Unit) {
        val c = PcStore.config
        if (!c.on || c.romm) { done(TurnedOn.NoPc); return }
        val with = c.copy(savesPort = port(c), savesPassword = c.savesPassword.ifEmpty { spare })
        PcStore.update { it.copy(savesPort = with.savesPort, savesPassword = with.savesPassword) }
        worker.execute {
            val said = runCatching { begin(with, join) }.getOrElse { e ->
                Log.w("Tandem", "Saves not turned on: ${(e as? SourceError)?.kind ?: e.javaClass.simpleName}")
                when ((e as? SourceError)?.kind) {
                    SourceError.Kind.Denied -> TurnedOn.Denied
                    SourceError.Kind.Scope -> TurnedOn.ReadOnly
                    else -> TurnedOn.NoPc
                }
            }
            // Every game, whatever was said of it before: that may have been another PC, or an emulator not covered then.
            onMain { done(said); if (said == TurnedOn.Ready) all(Libraries.games.map { it.key }) }
        }
    }

    private fun begin(c: PcConfig, join: Boolean): TurnedOn {
        val greeting = wire(c, known = null, name = false).let { w -> try { w.greeting() } finally { w.close() } }
        if (greeting != Greeting.SHARE) return TurnedOn.NoPc
        val pc = DavSaves(wire(c, greeting), spool())
        val id = try {
            when (val s = SaveEngine.setUp(pc, Hashes.hex(ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }))) {
                is SetUp.Created -> s.id
                is SetUp.Existing -> if (join || s.id == c.savesId) s.id else return TurnedOn.Existing
                SetUp.NotEmpty -> return TurnedOn.NotEmpty
            }
        } finally { pc.close() }
        used = true
        pace.forget()
        PcStore.update { if (it.id == c.id) it.copy(savesOn = true, savesId = id, savesGreeting = greeting, savesDevice = it.savesDevice.ifEmpty { Hashes.hex(ByteArray(8).also { b -> java.security.SecureRandom().nextBytes(b) }) }) else it }
        onMain { flag = true; keep() }
        return TurnedOn.Ready
    }

    override fun turnOff() { PcStore.update { it.copy(savesOn = false) }; flag = false; keep() }

    override fun syncNow(gameKey: String) = work(gameKey, bringIn = false) { e, f -> e.sync(f.save) }

    override fun choose(gameKey: String, keep: String?) {
        val answer = when (val q = asked[gameKey]) {
            is Outcome.Conflict -> if (keep == null) Answer.KeepMine(q.id) else Answer.KeepOther(q.id, keep)
            is Outcome.HistoryMissing -> Answer.PublishAgain(q.id)
            // Tandem was started again since: the question is asked afresh, and never answered for the player.
            else -> null
        }
        work(gameKey, bringIn = answer != null) { e, f -> e.sync(f.save, answer) }
    }

    override fun versions(gameKey: String, done: (List<SaveCard>) -> Unit) {
        val game = Libraries.games.firstOrNull { it.key == gameKey }
        if (!used || game == null) { done(emptyList()); return }
        worker.execute {
            val run = Attempt()
            // Without the PC, the ones kept on this device.
            val all = try { (player(game)?.takeIf { sure(game) }?.let { find(game, it) } as? Found.Save)?.let { run.engine(it).history(it.save) }.orEmpty() }
                catch (e: Exception) { SaveTrouble.saw("Earlier saves of ${LogSafe.game(game.key)} not read", e); emptyList() } finally { run.close() }
            onMain { done(all.map { SaveCard(it.id, it.device, it.time, it.bytes, code(it.by)) }) }
        }
    }

    override fun restore(gameKey: String, id: String) = work(gameKey, bringIn = true) { e, f -> e.restore(f.save, id) }

    /** A newer save is on its way and takes long: the game waits for it, or for the player. Read by the launch screen. */
    var hold: SaveHold? by mutableStateOf(null)
        internal set
    /** Whether the launch screen is there to ask. */
    internal var asks: () -> Boolean = { io.github.zahakj.tandem.ui.LaunchFx.shown }
    internal val pace = PcPace()

    // --- When --------------------------------------------------------------------------------------------------------

    /**
     * Before [game] starts in [spec]'s app. Blocking. Null when it may start; otherwise why a save left half
     * moved can't be put right.
     */
    fun beforeLaunch(game: Game, spec: LaunchSpec): Half? {
        if (!used || game.platform.isApps) return null
        // A game that is open is brought back as it is: its save is the one in memory.
        if (mayBeOpen(game, spec.packageName)) return null
        // Whatever is on its way to or from the PC stops here and goes on later; a swap on this device is finished first.
        current?.stop()
        return try { worker.submit(Callable { heal(game, spec) }).get(LAST_MS, TimeUnit.MILLISECONDS) } catch (e: Exception) { SaveTrouble.saw("Save of ${LogSafe.game(game.key)} not looked at before its start", e); Half.Stuck }
    }

    /** Why a save left half moved stays so for now: Tandem may not reach it (device access was turned off since), or something went wrong. */
    enum class Half { Access, Stuck }

    /** Finishes every swap of [game]'s save that was stopped part way, in each app that keeps one. */
    private fun heal(game: Game, spec: LaunchSpec): Half? {
        for ((pkg, f) in listOf(spec.packageName to find(game, spec)) + others(game, spec)) {
            // A swap begun while there was root, and none now: the game would find half a save, or none.
            if (pkg == spec.packageName && f == Found.Not(Found.Why.Root) && halfSeen(game, pkg)) return Half.Access
            if (f !is Found.Save) continue
            // Open there, started from outside Tandem: its save isn't touched.
            if (pkg != spec.packageName && open(pkg) == true) continue
            try { LocalSave(f.store, f.save) { nonce() }.recover() }
            catch (e: NoRoot) { if (pkg == spec.packageName && halfSeen(game, pkg)) return Half.Access else continue }
            catch (e: java.io.IOException) { Log.w("Tandem", "Save of ${LogSafe.game(game.key)} can't be put right: ${SaveTrouble.name(e)}"); return Half.Stuck }
        }
        return null
    }

    /** Whether a swap of [game]'s Switch save in [pkg] is under way, as far as can be seen without root: Tandem's own folder is on the shared storage. */
    private fun halfSeen(game: Game, pkg: String): Boolean {
        val title = PeanutsNative.titleId(game, pkg)?.takeIf { SwitchSaves.hex(it, 16) } ?: return false
        val roms = only?.let { File(under("/data/media/0/ROMs")) } ?: File(Environment.getExternalStorageDirectory(), "ROMs")
        return File(roms, "tandem/saves/switch-${title.lowercase()}/$pkg/journal").isFile
    }

    /**
     * The check itself, once an app's own newer save has come over ([SaveSync]). Blocking. False when the player went
     * back instead of starting the game.
     *
     * A newer save that can't be here in time is worth a question, because starting without it leaves two saves to
     * choose from later. Unanswered, the game goes on waiting for as long as the save goes on coming: that harms
     * nothing, where starting would. A PC that is gone holds nobody up: the game starts, and says with which save.
     * [off]: the start was called off meanwhile; nothing is asked any more, and it is false then too.
     */
    fun fetch(game: Game, spec: LaunchSpec, off: () -> Boolean = { false }): Boolean {
        if (off()) return false
        if (!on || game.platform.isApps || mayBeOpen(game, spec.packageName)) return true
        val f = try { find(game, spec) } catch (e: Exception) { odd(game, e); return true } as? Found.Save ?: return true
        if (!allowed()) { put(game.key, SaveStatus.Waiting); return true }
        if (off()) return false
        val run = Attempt()
        val tired = pace.tired; val rate = pace.rate; val from = System.nanoTime()
        fun since(t: Long) = (System.nanoTime() - t) / 1_000_000
        val job = worker.submit(Callable {
            val e = run.engine(f, tidies = false)
            when (val o = e.look(f.save)) {
                // What is only here goes out when the game has closed: starting it doesn't wait for that.
                is Outcome.Uploaded -> { put(game.key, SaveStatus.Waiting); o }
                is Outcome.Downloaded -> { run.bring(o.coming); e.sync(f.save).also { tell(game.key, it, f) } }
                else -> { tell(game.key, o, f); o }
            }
        })
        var asked: SaveHold? = null
        try {
            while (!job.over(TICK_MS)) {
                if (off()) break
                val c = run.clock
                if (run.bringing == 0L) {
                    if (c != null && Patience.enough(c.spent(), c.heardAt, tired) || since(from) >= Patience.MOST) break
                    continue
                }
                if (c == null) continue
                val got = c.got - run.before
                if (c.quiet() >= Patience.GONE) break
                val h = asked ?: if (Patience.ask(since(from), since(run.bringing), got, run.all, rate)) { if (!asks()) break; SaveHold().also { asked = it; hold = it } } else continue
                h.progress = if (run.all <= 0) 0f else (got.toFloat() / run.all).coerceIn(0f, 0.99f)
                if (h.answer != null) break
            }
            // Over, or no more from the PC. What is under way on this device is finished first: never half a save.
            if (!job.isDone) { hold = null; run.stop() }
            val o = job.get(LAST_MS, TimeUnit.MILLISECONDS)
            if (off() || asked?.answer == SaveHold.Answer.Back) return false
            if (run.bringing != 0L && o is Outcome.Unavailable && asked?.answer == null) onMain { io.github.zahakj.tandem.ui.Toasts.show(Tx.s(R.string.saves_wait_without)) }
        } catch (e: Exception) { odd(game, e) } finally {
            hold = null
            run.clock?.let { c ->
                if (run.bringing == 0L && Patience.enough(c.spent(), c.heardAt, tired) || c.quiet() >= Patience.GONE) pace.late()
                else if (c.heardAt >= 0) { pace.answered(); if (run.bringing != 0L) pace.came(c.got - run.before, c.spent() - run.spentBefore) }
            }
            worker.execute { run.close() }
        }
        return !off()
    }
    private const val TICK_MS = 20L
    private fun java.util.concurrent.Future<*>.over(ms: Long): Boolean = try { get(ms, TimeUnit.MILLISECONDS); true } catch (e: TimeoutException) { false }

    /** The session of the game with [key] is over (Tandem is back in front): its save goes to the PC once the app has let go of it. */
    fun ended(key: String) { if (on) { put(key, SaveStatus.Waiting); worker.schedule({ settled(key, 0, null, 0) }, EVERY_MS, TimeUnit.MILLISECONDS) } }

    /** Tandem is in front again, or saves were just turned on: what waits is tried once more. */
    fun settle() { unfinished(); if (on) worker.execute { if (still()) onMain { waiting(); updated() } } }

    /**
     * Once after Tandem has started: finishes every swap that was cut off with it, whether or not saves are still on.
     * What stays undone here, because its app is open or can't be seen, is done before its game starts ([beforeLaunch]).
     */
    private fun unfinished() {
        if (!used || looked || Libraries.games.isEmpty()) return
        looked = true
        val games = Libraries.games.filter { !it.platform.isApps }
        worker.execute {
            try {
                val left = LocalSave.halfDone(only?.let { listOf(File(it, "ROMs"), File(under("/data/media/0/ROMs"))) } ?: (Library.roots() + File(Environment.getExternalStorageDirectory(), "ROMs")))
                if (left.isEmpty()) return@execute
                for (g in games) {
                    if (g.platform.id != "switch" && PlainSaves.id(g.platform.id, g.file.nameWithoutExtension) !in left && g.discs.isEmpty()) continue
                    if (g.platform.id == "switch" && left.none { it.startsWith("switch-") }) continue
                    val spec = player(g) ?: continue
                    // Each app that may keep a save of it is looked at: none may have a game open.
                    val apps = if (g.platform.id == "switch") (GameScreens.PACKAGES + PeanutsNative.PACKAGES + spec.packageName).distinct() else listOf(spec.packageName)
                    if (apps.all { open(it) == false }) heal(g, spec)
                }
            } catch (e: Exception) { SaveTrouble.saw("Unfinished saves not looked at", e) }
        }
    }
    @Volatile internal var looked = false
    /** For tests: what was begun is over. */
    internal fun idle() { worker.submit {}.get(60, java.util.concurrent.TimeUnit.SECONDS) }
    /** What runs right now, or null when that can't be seen. */
    internal var running: () -> Processes.Snapshot? = { Processes.snapshot(1_000) }
    /** Whether an app has a game open; null when that can't be seen, and then nothing is moved under it unasked. */
    private fun open(pkg: String): Boolean? = running()?.playing(pkg)
    /** As [open], and for a while after a look that failed what was open before it ([RunningGames.mayRun]): no save is changed under it. */
    private fun mayBeOpen(game: Game, pkg: String): Boolean = open(pkg) ?: io.github.zahakj.tandem.RunningGames.mayRun(game.key)

    /** Tandem was updated: what it didn't cover before is looked at once more. */
    private fun updated() {
        val now = io.github.zahakj.tandem.BuildConfig.VERSION_CODE
        if (version == now || Libraries.games.isEmpty()) return
        version = now
        keep()
        all(Libraries.games.map { it.key }.filter { states[it]?.status == SaveStatus.NotCovered })
    }
    private fun waiting() {
        // What stood in the way may be gone: Shizuku was started, the apps' games are known. Now and then: each look costs.
        val now = System.nanoTime()
        if (whys.values.any { it in PASSING } && (lookedAt == 0L || now - lookedAt > LOOK_MS * 1_000_000) && (Shell.ready() || io.github.zahakj.tandem.monitor.RootShell.worthTrying())) {
            lookedAt = now
            all(whys.filterValues { it in PASSING }.keys.toList())
        }
        for ((k, s) in states.toMap()) if (s.status == SaveStatus.Waiting) worker.schedule({ settled(k, 0, null, 0) }, EVERY_MS, TimeUnit.MILLISECONDS)
    }
    private var lookedAt = 0L
    private const val LOOK_MS = 5 * 60_000L
    private val PASSING = setOf(Found.Why.App.name, Found.Why.Root.name, Found.Why.Settings.name)

    /** Saves were just turned on: every game's is looked at once, one after another, so that a game being started never waits for the rest. */
    private fun all(keys: List<String>) {
        val key = keys.firstOrNull() ?: return
        if (!on) return
        work(key, bringIn = false) { e, f -> e.sync(f.save) }
        worker.execute { onMain { all(keys.drop(1)) } }
    }

    private val watched = HashSet<String>()

    /** On [worker]: one look at whether the save has stopped changing; sends it when it has. */
    private fun settled(key: String, still: Int, last: String?, tries: Int) {
        try { look(key, still, last, tries) } catch (e: Exception) { watched -= key; Libraries.games.firstOrNull { it.key == key }?.let { odd(it, e) } }
    }
    private fun look(key: String, still: Int, last: String?, tries: Int) {
        if (!on || (tries == 0 && !watched.add(key))) return
        fun later(s: Int, l: String?, ms: Long) { worker.schedule({ settled(key, s, l, tries + 1) }, ms, TimeUnit.MILLISECONDS) }
        val game = Libraries.games.firstOrNull { it.key == key }
        val spec = game?.let(::player)
        val f = if (game == null || spec == null) null else if (!sure(game)) Found.Not(Found.Why.App) else find(game, spec)
        if (game == null || spec == null || f !is Found.Save) { watched -= key; if (f is Found.Not && game != null) not(key, f); return }
        if (open(spec.packageName) == true) {
            if (tries < 60) later(0, null, if (tries < 5) EVERY_MS else AGAIN_MS) else watched -= key
            return
        }
        val now = try { f.save.parts.joinToString { p -> if (p.folder) f.store.walk(p.path).joinToString { (r, e) -> "$r ${e.size} ${e.modified}" } else f.store.entry(p.path)?.let { "${it.size} ${it.modified}" } ?: "-" } }
            catch (e: java.io.IOException) { watched -= key; odd(game, e); return }
        if (now != last || still + 1 < STILL) { later(if (now == last) still + 1 else 0, now, EVERY_MS); return }
        watched -= key
        // Without a look at what runs, a save is only sent, never put under a game that may still be open.
        go(game, f, bringIn = open(spec.packageName) == false) { e, s -> e.sync(s.save) }
    }

    private fun work(key: String, bringIn: Boolean, act: (SaveEngine, Found.Save) -> Outcome) {
        if (!on) return
        val game = Libraries.games.firstOrNull { it.key == key } ?: return
        worker.execute {
            val spec = player(game) ?: return@execute
            when (val f = try { if (sure(game)) find(game, spec) else Found.Not(Found.Why.App) } catch (e: Exception) { odd(game, e); return@execute }) {
                is Found.Save -> {
                    val open = open(spec.packageName)
                    // An answer is the player's own word; without one, a save isn't put under an app that can't be seen.
                    if (open == true) put(key, SaveStatus.Waiting) else go(game, f, bringIn || open == false, act)
                }
                is Found.Not -> not(key, f)
            }
        }
    }

    /** On [worker]. */
    private fun go(game: Game, f: Found.Save, bringIn: Boolean, act: (SaveEngine, Found.Save) -> Outcome) {
        if (!allowed()) { put(game.key, SaveStatus.Waiting); return }
        put(game.key, SaveStatus.Sending)
        val run = Attempt().also { current = it }
        try {
            val e = run.engine(f)
            if (!bringIn && (LocalSave(f.store, f.save) { nonce() }.swapping() || e.look(f.save) is Outcome.Downloaded)) { put(game.key, SaveStatus.Waiting); return }
            tell(game.key, act(e, f), f)
        } catch (e: java.io.IOException) {
            Log.w("Tandem", "Save of ${LogSafe.game(game.key)} not synced: ${SaveTrouble.name(e)}")
            put(game.key, SaveStatus.Waiting)
        } catch (e: RuntimeException) { odd(game, e) } finally {
            current = null
            // A PC seen to be away or back while nobody waits for it: the next game needn't find out.
            run.clock?.let { if (it.heardAt in 0..Patience.CHECK) pace.answered() else if (it.heardAt < 0 && it.spent() >= Patience.CHECK) pace.late() }
            run.close()
        }
    }

    /** Something nobody thought of: written down, and tried again later, where the worker would have passed over it in silence. */
    private fun odd(game: Game, e: Exception) { Log.w("Tandem", "Save of ${LogSafe.game(game.key)} not synced: ${SaveTrouble.name(e)}"); put(game.key, SaveStatus.Waiting) }

    private fun tell(key: String, o: Outcome, f: Found.Save) {
        if (o is Outcome.Conflict || o is Outcome.HistoryMissing) asked[key] = o else asked -= key
        when (o) {
            is Outcome.Nothing -> put(key, SaveStatus.NoSave)
            is Outcome.Same, is Outcome.Uploaded, is Outcome.Downloaded -> put(key, SaveStatus.UpToDate, synced = true)
            is Outcome.Conflict -> put(key, SaveStatus.NeedsChoice, o.mine?.let(::card), o.others.map(::card))
            is Outcome.HistoryMissing -> put(key, SaveStatus.NeedsChoice, here(f))
            is Outcome.KeptForThisDevice -> put(key, SaveStatus.ThisDeviceOnly, why = o.why, synced = o.stored)
            is Outcome.Refused -> put(key, SaveStatus.ThisDeviceOnly, why = o.why)
            is Outcome.Unavailable -> { Log.i("Tandem", "Save of ${LogSafe.game(key)} waits: ${o.why}"); put(key, SaveStatus.Waiting) }
            is Outcome.Full -> { Log.w("Tandem", "Save of ${LogSafe.game(key)} waits: no room ${if (o.onPc) "on the PC" else "here"}"); put(key, SaveStatus.Waiting) }
        }
    }

    /** This device's save as it is now, for a question that has no other side. */
    private fun here(f: Found.Save): SaveCard {
        val files = try { f.save.parts.flatMap { p -> if (p.folder) f.store.walk(p.path).map { it.second } else listOfNotNull(f.store.entry(p.path)) } } catch (e: java.io.IOException) { SaveTrouble.saw("This device's save not read", e); emptyList() }
        return SaveCard("", name(), files.maxOfOrNull { it.modified } ?: 0, files.sumOf { it.size }, code(PcStore.config.savesDevice))
    }

    private fun card(s: Side) = SaveCard(s.claim.orEmpty(), s.device, s.time, s.bytes, code(s.by))
    private fun code(device: String) = device.take(4).uppercase()

    /** A [Refusal] or a [Found.Why], in a few words. */
    private fun said(why: String): String? = when (why) {
        Refusal.NoConverter.name, Refusal.UnknownPart.name -> R.string.saves_why_other_app
        Refusal.NoAccount.name -> R.string.saves_why_account
        Refusal.NotConvertible.name, Refusal.TooLarge.name, Refusal.UnsafeNames.name -> R.string.saves_why_shape
        Found.Why.Emulator.name -> R.string.saves_not_emulator
        Found.Why.Root.name -> R.string.saves_not_root
        Found.Why.PlayFirst.name -> R.string.saves_not_yet
        Found.Why.Settings.name -> R.string.saves_not_settings
        Found.Why.App.name -> R.string.saves_not_app
        else -> null
    }?.let { Tx.s(it) }

    private fun not(key: String, f: Found.Not) = put(key, SaveStatus.NotCovered, why = f.why)

    // --- Where ------------------------------------------------------------------------------------------------------

    private fun allowed(): Boolean = still() && !NetGate.closed

    /** One run's connection. [stop] ends it at once and lets nothing more through. */
    private class Attempt {
        /** When a newer save began to come (nanoTime), 0 before; how much the PC will send for it, and had sent by then. */
        @Volatile var bringing = 0L
            private set
        var all = 0L; private set
        var before = 0L; private set
        var spentBefore = 0L; private set
        @Volatile var clock: PcClock? = null
            private set
        fun bring(bytes: Long) { all = bytes; before = clock?.got ?: 0; spentBefore = clock?.spent() ?: 0; bringing = System.nanoTime() }
        @Volatile private var over = false
        private val c = PcStore.config
        private val wire = wire(c, c.savesGreeting, gate = { if (over) throw SourceError(SourceError.Kind.Unreachable) else NetGate.check() })
        fun engine(f: Found.Save, tidies: Boolean = true) = SaveEngine(PcClock(pc?.invoke { over } ?: DavSaves(wire, spool())).also { clock = it }, f.store, Device(c.savesDevice, name()), c.savesId, SwitchSaves.converters(), blanks = PlainSaves.blanks(), tidies = tidies)
        fun stop() { over = true; wire.cut() }
        fun close() = wire.close()
    }

    /** Another PC than the one connected, for tests; asks whether the attempt was stopped. */
    internal var pc: ((stopped: () -> Boolean) -> SaveStore)? = null

    private fun spool() = File(app!!.cacheDir, "saves")
    @Volatile private var current: Attempt? = null
    private fun nonce() = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
    /** The name its player gave the device in Android's settings; its model where there is none. */
    private fun name(): String = runCatching { android.provider.Settings.Global.getString(app!!.contentResolver, android.provider.Settings.Global.DEVICE_NAME) }.getOrNull()?.trim().orEmpty()
        .ifEmpty { android.os.Build.MODEL.orEmpty() }.ifEmpty { "Android" }

    private fun wire(c: PcConfig, known: String?, name: Boolean = true, gate: () -> Unit = NetGate::check): Wire {
        val a = Address.parse(c.address)
        return Wire(Address(a.secure, a.host, port(c), ""), if (name) Wire.basic(USER, c.savesPassword) else null, c.pin.ifEmpty { null }, gate, connectMs = 2_000, known = known)
    }

    /** The app [game] opens in, as the launcher picks it; for a Switch game only certain when [sure]. */
    private fun player(game: Game): LaunchSpec? = if (game.platform.isApps) null else { sure(game); game.platform.playerFor(game) }

    /**
     * On [worker]: whether it is certain which app plays [game]. Which of the Peanuts apps has built it is in their
     * libraries; until each is read, as just after Tandem started, the other app's older save could be taken for the
     * game's. Then nothing is sent or brought in.
     */
    private fun sure(game: Game): Boolean {
        if (!switchSaves || game.platform.id != "switch" || PeanutsNative.unread().isEmpty()) return true
        val now = System.nanoTime()
        if (readAt == 0L || now - readAt > READ_MS * 1_000_000) { readAt = now; PeanutsNative.refreshNow() }
        return PeanutsNative.unread().isEmpty()
    }
    private var readAt = 0L
    private const val READ_MS = 60_000L

    /** The one folder that stands for the whole storage, in the build that tries this with made-up saves (src/savecheck). */
    internal var only: File? = null

    /** Where [game]'s save is when it plays in [spec]'s app; root is asked for the ones only root can read. */
    private fun find(game: Game, spec: LaunchSpec): Found {
        val pkg = spec.packageName
        if (game.platform.id == "switch") return switch(game, pkg) ?: Found.Not(Found.Why.Emulator)
        val storage = only ?: Environment.getExternalStorageDirectory()
        val plain = PlainSaves(storage, if (only == null) ::settings else { _ -> null })
        val file = Discs.launchFile(game, spec)?.takeIf { it.exists() } ?: game.file
        val at = (only?.let { listOf(File(it, "ROMs")) } ?: Library.roots()).firstOrNull { file.startsWith(it) } ?: return Found.Not(Found.Why.Emulator)
        val core = spec.extras["LIBRETRO"]?.values?.firstOrNull()?.substringAfterLast('/')?.removeSuffix("_libretro_android.so")
        return when {
            core != null && pkg.startsWith("com.retroarch") -> plain.retroArch(game.platform.id, pkg, core, file, at)
            PlainSaves.isBeside(pkg) -> plain.beside(game.platform.id, pkg, file, at)
            else -> Found.Not(Found.Why.Emulator)
        }
    }

    /** RetroArch's settings file, through Shizuku; null when it can't be read. */
    private fun settings(pkg: String): String? =
        Shell.runWithin(10_000, "cat", "${Environment.getExternalStorageDirectory()}/Android/data/$pkg/files/retroarch.cfg")?.takeIf { "savefile" in it }

    /** Switch saves are only in builds made for trying them (-PswitchSaves): until then they aren't covered, and no root is asked for. */
    internal var switchSaves = io.github.zahakj.tandem.BuildConfig.SWITCH_SAVES

    /** For tests, where [only] isn't in an app's folder: the script made to work there, and Tandem's cache within its reach. */
    internal var script: (() -> String)? = null
    internal var cache: File? = null
    /** Another shell than root's, for tests; with [only], the apps' folders and ROMs are made up in there as well. */
    internal var shell: (() -> Process?)? = null
        set(v) { field = v; root?.close(); root = null }
    internal var stepMs = KeptShell.STEP_MS

    private fun under(path: String) = only?.let { it.path + path } ?: path

    private fun switch(game: Game, pkg: String): Found? {
        if (!switchSaves) return null
        if (!GameScreens.isFor(pkg) && !PeanutsNative.isPeanuts(pkg)) return null
        val title = PeanutsNative.titleId(game, pkg)?.takeIf { SwitchSaves.hex(it, 16) } ?: return Found.Not(Found.Why.Emulator)
        val saves = SwitchSaves(rooted(), users, under("/data/media/0/ROMs"))
        if (PeanutsNative.isPeanuts(pkg)) return saves.peanuts(title.uppercase(), pkg, under(SaveSync.peanutsRoot(pkg)), SaveSync.PEANUTS_USER)
        val before = users.toMap()
        // Whose save it is is written down before anything is moved: a swap that is stopped is finished for the same account.
        return saves.eden(title.uppercase(), pkg, under(SaveSync.edenRoot(pkg))).also { if (users.toMap() != before) write(kept()) }
    }

    /** The same game in the other apps that keep a save of it: [SaveSync] may be about to copy from there. */
    private fun others(game: Game, spec: LaunchSpec): List<Pair<String, Found>> =
        if (game.platform.id != "switch") emptyList()
        else (GameScreens.PACKAGES + PeanutsNative.PACKAGES).filter { it != spec.packageName && Emulators.isInstalled(it) }.mapNotNull { p -> switch(game, p)?.let { p to it } }

    private fun rooted(): RootStore {
        val spool = cache ?: spool()
        lateinit var store: RootStore
        store = RootStore(spool, work = { p -> "/files/saves/" in p && PeanutsNative.PACKAGES.any { "/$it/" in p } }) { args ->
            only?.let { fence(args, listOf(it, spool)) }
            // A big save is copied and read back several times: longer the more there is, as the helper counts it.
            val bytes = when (args[0]) {
                "write" -> File(args[1]).length()
                "move" -> runCatching { store.walk(args[1]).sumOf { it.second.size } }.getOrDefault(0)
                else -> 0
            }
            step(args, if (args[0] == "list" || args[0] == "users" || args[0] == "touch") stepMs else limit(stepMs, bytes))
        }
        return store
    }

    /**
     * One step of save-store.sh as root, while no other step at any save runs. Null only when there is no root to ask;
     * a step refused, cut off or late is an error, and is never tried another way: it may have been under way.
     */
    private fun step(args: List<String>, ms: Long): String? = Shell.oneScript {
        if (shell == null) {
            // `su` is asked for only where the player chose Shizuku, never beside the handheld's own access or none.
            val part = Access.rootHelper()
            if (part != null) return@oneScript helped(part, args, ms)
            if (!Access.maySu()) return@oneScript null
        }
        val kept = root ?: KeptShell(script?.invoke() ?: Shell.script(app!!, "save-store.sh"), stepMs) {
            shell?.let { return@KeptShell it() }
            Shell.spawn(listOf("su")) ?: if (io.github.zahakj.tandem.monitor.RootShell.allowed()) runCatching { ProcessBuilder("su").start() }.getOrNull() else null
        }.also { root = it }
        kept.ask(args, ms)
    }

    private fun helped(part: io.github.zahakj.tandem.access.HelperLink, args: List<String>, ms: Long): String {
        val lock = Any(); var late = false; var made: Process? = null
        val said = try {
            Within.run(ms, stop = { synchronized(lock) { late = true; made }?.destroy() }) {
                val p = try { part.script("save-store.sh", args) } catch (e: Exception) { throw java.io.IOException("the step was refused", e) }
                try {
                    if (synchronized(lock) { made = p; late }) p.destroy()
                    Shell.printed(p)
                } finally { Shell.release(p) }
            }
        } catch (e: Within.Late) { throw java.io.IOException("the step didn't end in time", e) }
        // It always has a last word.
        return said.ifBlank { throw java.io.IOException("the step was cut off") }
    }

    /** How long a step at [bytes] may take, from [base] for a small one: a little more than the helper's own limit, 4 MB a second. */
    internal fun limit(base: Long, bytes: Long): Long = (base * 8 + bytes / 4_000).coerceAtMost(31 * 60_000L)

    /**
     * [f] in the line everything at saves waits in, after what is under way on the PC's side was told to stop: for
     * copies between the apps on this device. Blocking, off the main thread.
     */
    fun <T> alone(f: () -> T): T {
        current?.stop()
        return try { worker.submit(Callable { f() }).get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
    }
}
