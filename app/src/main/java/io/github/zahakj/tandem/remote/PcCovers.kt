package io.github.zahakj.tandem.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.data.CoverFinder
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.Packaging
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.CoverArts
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * The pictures of games that are only on the PC. A game that has art on this device already shows that. Otherwise, in
 * turn: the picture the PC has (a RomM server's cover, or one kept with the games, [PcPictures]), then, once the person
 * said yes ([PcConfig.lookUp]), the artwork sources they use for the rest of their games ([CoverFinder]).
 *
 * Only what rests on screen is asked for, a few at a time, and what leaves the screen before its turn is dropped. A
 * picture is kept in the cache folder at the size the library draws it, [MOST] in all, and goes with the game when it is
 * fetched ([keep]), so it is never looked for twice. Private mode asks nobody.
 */
object PcCovers {
    private const val DIR = "pc-covers"
    private const val MOST = 250L * 1024 * 1024
    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var app: Context? = null
    @Volatile private var have: MutableSet<String>? = null
    /** Asked this session without finding anything. */
    private val none: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** Goes up when a wide picture has come, for the page that shows one. */
    var wides by mutableIntStateOf(0)
        private set

    /** A game that was on screen has no picture here or on the PC. */
    var bare by mutableStateOf(false)
        private set

    internal fun init(ctx: Context) { app = ctx.applicationContext }

    private fun dir() = File(app!!.cacheDir, DIR)

    /** A picture's file name: a hash that says nothing of the address, a key or the game. */
    private fun name(r: RemoteGame, kind: MediaKind): String =
        MessageDigest.getInstance("SHA-256").digest("${kind.name}|${r.details?.art ?: ""}|${r.path}".toByteArray()).take(16).joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) }

    /** The picture of [r], if it is here already. Never asks for it ([want]). */
    fun of(r: RemoteGame, kind: MediaKind = MediaKind.Box): File? {
        if (app == null) return null
        val all = have ?: ConcurrentHashMap.newKeySet<String>().also { s -> dir().list()?.let { s.addAll(it) }; have = s }
        if (all.isEmpty()) return null
        val n = name(r, kind)
        return if (n in all) File(dir(), n) else null
    }

    private class Want(val name: String, val game: Game, val kind: MediaKind)

    /** A few threads that take what was asked in turn and end when nothing is left. */
    private class Lane(private val name: String, private val threads: Int, private val work: (Want) -> Unit) {
        private val waiting = LinkedHashMap<String, Want>()
        private val doing = HashSet<String>()
        private var running = 0
        @Synchronized fun add(w: Want) {
            if (w.name in doing || waiting.putIfAbsent(w.name, w) != null || running >= threads) return
            running++
            Thread({ while (true) { val next = take() ?: break; try { work(next) } catch (_: Exception) { } finally { done(next) } } }, name).apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
        }
        @Synchronized private fun take(): Want? { val k = waiting.keys.firstOrNull() ?: run { running--; return null }; doing += k; return waiting.remove(k) }
        @Synchronized private fun done(w: Want) { doing -= w.name }
        @Synchronized fun drop(key: String) { waiting.values.removeAll { it.game.key == key && it.kind == MediaKind.Box } }
        @Synchronized fun clear() = waiting.clear()
    }

    private val fromPc by lazy { Lane("tandem-pc-covers", 3, ::ask) }
    private val fromSources by lazy { Lane("tandem-pc-artwork", 2, ::lookUp) }

    /** Finds [g]'s picture, once, and shows it wherever the game is when it is here. Main thread. */
    fun want(g: Game, kind: MediaKind = MediaKind.Box) {
        val r = g.remote ?: return
        if (app == null || !PcGames.on || NetGate.closed || !Privacy.canShow(g)) return
        val lib = Libraries.of(g)
        if ((if (kind == MediaKind.Box) lib?.box(g) else lib?.hero(g)) != null) return
        if (of(r, kind) != null) { shown(g, kind, of(r, kind)!!); return }
        val w = Want(name(r, kind), g, kind)
        if (PcGames.reach != Reach.Away && !r.away && "pc|${w.name}" !in none) fromPc.add(w) else later(w)
    }

    /** [g]'s tile is off the screen. */
    fun leave(g: Game) { if (g.remote == null || app == null) return; fromPc.drop(g.key); fromSources.drop(g.key) }

    private fun later(w: Want) {
        if (w.kind == MediaKind.Box) bare = true
        if (PcStore.config.lookUp == true && w.name !in none) fromSources.add(w)
    }

    // --- From the PC ---------------------------------------------------------------------------------------------------

    @Volatile private var source: Pair<PcConfig, Source>? = null
    @Volatile private var pictures: Pair<RemoteIndex, PcPictures>? = null

    @Synchronized private fun source(): Source {
        val c = PcStore.config
        source?.let { (was, s) -> if (was.id == c.id && was.password == c.password && was.token == c.token && was.pin == c.pin && was.greeting == c.greeting) return s; s.close() }
        return PcGames.source(c).also { source = c to it }
    }

    /** The list went back to its file ([PcGames.list]): what was read from it goes too. */
    @Synchronized internal fun rest() { pictures = null }

    @Synchronized private fun pictures(i: RemoteIndex): PcPictures {
        pictures?.let { if (it.first === i) return it.second }
        return PcPictures(i) { f -> bytes(source(), f, 8 * 1024 * 1024) }.also { pictures = i to it }
    }

    private fun bytes(s: Source, f: RemoteFile, max: Int): ByteArray? = s.open(f).use { r ->
        if (r.total > max) return null
        val out = java.io.ByteArrayOutputStream(maxOf(f.size.toInt().coerceIn(0, max), 32))
        val b = ByteArray(32 * 1024)
        while (true) { val n = r.stream.read(b); if (n < 0) break; if (out.size() + n > max) return null; out.write(b, 0, n) }
        out.toByteArray()
    }

    private fun ask(w: Want) {
        val r = w.game.remote!!
        val i = PcGames.list
        val got = try {
            if (r.details?.art != null) (if (w.kind == MediaKind.Box) source().art(r.details, PcPictures.MOST.toInt()) else null)
            else i?.let { pictures(it).of(r, w.kind) }?.let { bytes(source(), it, PcPictures.MOST.toInt()) }
        } catch (e: Exception) {
            // The PC is away or private mode came on: another time.
            source = null
            return
        }
        if (got != null && put(w, got)) return
        // The rest of the list may still bring one.
        if (i?.listing?.partial == true) return
        none += "pc|${w.name}"
        main.post { later(w) }
    }

    // --- From the artwork sources ---------------------------------------------------------------------------------------

    private fun lookUp(w: Want) {
        val a = app ?: return
        if (NetGate.closed || !CoverFinder.ready(a)) return
        val got = CoverFinder.find(a, w.game, w.kind)
        if (got == null || !put(w, got)) none += w.name
    }

    // --- Keeping them ---------------------------------------------------------------------------------------------------

    private fun put(w: Want, data: ByteArray): Boolean {
        // Read and drawn anew at the library's size: what is kept is a picture, whatever was sent.
        val (small, _) = Media.scaled(data, w.kind.maxPx) ?: return false
        if (!PcGames.on) return true
        val d = dir().apply { mkdirs() }
        val tmp = File(d, "${w.name}.tmp")
        tmp.writeBytes(small)
        val f = File(d, w.name)
        if (!tmp.renameTo(f)) { tmp.delete(); return false }
        have?.add(w.name)
        main.post { shown(w.game, w.kind, f) }
        return true
    }

    private fun shown(g: Game, kind: MediaKind, f: File) { if (kind == MediaKind.Box) CoverArts.forget(g.key, f.path) else wides++ }

    /** [g] is on this device now, at [file]: its pictures go into its art folder, as if they had been found for it here. */
    internal fun keep(g: Game, file: File) {
        val r = g.remote ?: return
        val here = g.copy(file = file, remote = null)
        for (kind in listOf(MediaKind.Box, MediaKind.Hero)) {
            val f = of(r, kind) ?: continue
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(f.path, o)
            // A Switch case's front has a folder of its own, which its cover is taken from first.
            val to = if (kind == MediaKind.Box && Packaging.casesFirst(g.platform.id) && o.outWidth < o.outHeight * 0.8f) MediaKind.Front else kind
            if (Media.has(here, kind) || Media.has(here, to)) continue
            val saved = Media.save(here, to, f.readBytes()) ?: continue
            main.post { Store.update(here.key) { m -> if (to.get(m) == null && to.field !in m.lockedFields) to.set(m, saved.path) else m } }
        }
    }

    /** Keeps the folder within [MOST], oldest first. */
    internal fun tidy() {
        val a = app ?: return
        Thread({
            runCatching {
                val all = File(a.cacheDir, DIR).listFiles()?.sortedByDescending { it.lastModified() } ?: return@runCatching
                var sum = 0L
                for (f in all) { sum += f.length(); if (sum > MOST || f.name.endsWith(".tmp") && System.currentTimeMillis() - f.lastModified() > 3_600_000) { f.delete(); have?.remove(f.name) } }
            }
        }, "tandem-pc-covers-tidy").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    internal fun forget() {
        fromPc.clear(); fromSources.clear(); none.clear(); have = null; bare = false
        val s = source; source = null; pictures = null
        val a = app ?: return
        // Out of the way at once: the next PC's pictures may come before all of these are gone.
        val old = File(a.cacheDir, "$DIR-gone-${System.nanoTime()}")
        dir().renameTo(old)
        have = null
        Thread({ runCatching { s?.second?.close(); a.cacheDir.listFiles { f -> f.name.startsWith("$DIR-gone-") }?.forEach { it.deleteRecursively() } } }, "tandem-pc-covers-gone").apply { isDaemon = true }.start()
    }
}
