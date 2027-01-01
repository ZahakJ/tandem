package io.github.zahakj.tandem.inside

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.CoverArts
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The pictures games carry in their own files ([InsideGame]), for games with no other art: the player's own art and
 * downloaded art always come first ([PlatformLibrary.box] and [PlatformLibrary.hero]).
 *
 * After every library scan the games with no art are looked into, one at a time on a background thread, and only while
 * Tandem is on screen with no game running ([quiet], asked before each file). One file takes at most about 16 MB while it
 * is read, and nothing of it stays in memory. What was found is kept in the app's own
 * folder with a line on the file it came from, so a file is opened once and again only if it changes; one with nothing
 * in it is remembered too. Nothing is changed in or beside the game, and nothing is sent anywhere.
 *
 * The small icons (32 pixels on a DS) are never blown up into a cover: they are set in a square tile drawn here
 * ([tile]), which every view then shows like any other cover.
 */
object GamePictures {
    /** What was found in a game's file, as it was then. [cover] and [wide] are file names in [dir]. */
    class Entry(val path: String, val size: Long, val modified: Long, val cover: String?, val wide: String?, val title: String?)

    private const val DIR = "game-pictures"
    /** A full screen: the most pixels a picture may have. */
    private const val FULL = 1920 * 1088
    private const val LIST = "list.tsv"
    private const val WIDE = "-wide."
    private const val TILE = "-tile."
    /** The most kept in all; past it no more backgrounds are, only tiles. */
    private const val MOST = 300L * 1024 * 1024

    private val main by lazy { Handler(Looper.getMainLooper()) }
    /** One thread, gone a few seconds after the last file, and what it held with it. */
    private val worker by lazy {
        ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>()) { r ->
            Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "tandem-game-pictures").apply { isDaemon = true }
        }.apply { allowCoreThreadTimeOut(true) }
    }
    /** The bytes kept in [dir], counted when a pass starts. */
    @Volatile private var used = 0L
    private val queued = AtomicBoolean(false)
    private val entries = ConcurrentHashMap<String, Entry>()
    @Volatile private var dir: File? = null

    /** Goes up when there are new pictures, for what a view remembers about a game's art. */
    var revision by mutableIntStateOf(0)
        private set

    /** The games' art is other than it was, though no picture here is new. Main thread. */
    fun shownAnew() { revision++ }

    val on: Boolean get() = Store.settings.gamePictures

    /** Reads what was found before. Off the main thread, before the library shows (LibraryScan). */
    fun load(ctx: Context) = loadIn(File(ctx.applicationContext.noBackupFilesDir, DIR))

    internal fun loadIn(folder: File) {
        synchronized(this) {
            if (dir == folder) return
            entries.clear()
            runCatching { File(folder, LIST).takeIf { it.isFile }?.forEachLine { line -> read(line)?.let { (k, e) -> entries[k] = e } } }
            dir = folder
        }
    }

    internal fun line(key: String, e: Entry): String =
        listOf(key, e.path, e.size, e.modified, e.cover ?: "", e.wide ?: "", e.title ?: "").joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') }

    internal fun read(line: String): Pair<String, Entry>? {
        val p = line.split('\t')
        if (p.size != 7) return null
        return p[0] to Entry(p[1], p[2].toLongOrNull() ?: return null, p[3].toLongOrNull() ?: return null, p[4].ifEmpty { null }, p[5].ifEmpty { null }, p[6].ifEmpty { null })
    }

    private fun entry(g: Game): Entry? = if (!on || (g.remote != null && g.remote.archived == null)) null else entries[g.key]?.takeIf { it.path == g.file.path }
    private fun kept(name: String?): File? = name?.let { n -> dir?.let { FileChecks.file(File(it, n).path) } }

    /** [g]'s cover made from its own file, or null. From memory: safe on the main thread. */
    fun cover(g: Game): File? = kept(entry(g)?.cover)

    /** The background [g]'s own file has, or null. */
    fun wide(g: Game): File? = kept(entry(g)?.wide)

    /** The name [g]'s own file gives, to look it up by (never shown, and never its name in the library). */
    fun title(g: Game): String? = entry(g)?.title

    /** Whether [f] is one of the pictures kept here, and if so whether it is a background. */
    fun isWide(f: File): Boolean? = if (f.parentFile != dir || dir == null) null else f.name.contains(WIDE)

    /** Whether [f] is a small icon on a tile drawn here, which leaves room for the game's name under it. */
    fun isTile(f: File): Boolean = f.parentFile == dir && f.name.contains(TILE)

    // --- Looking -------------------------------------------------------------------------------------------------------

    /** Nothing is read while a game is running, or while Tandem isn't on screen to know. */
    private fun quiet(): Boolean = MainActivity.onScreen && GameCompanion.gamePackage() == null && RunningGames.list.isEmpty()

    /** Looks into the games with no art, in the background. Requests while one is waiting share it. */
    fun request() {
        if (dir == null || !on || !queued.compareAndSet(false, true)) return
        worker.execute {
            queued.set(false)
            runCatching { pass() }
        }
    }

    /** The switch in Settings was pressed: every view follows at once. */
    fun switched() {
        tell(InsideGame.SYSTEMS)
        request()
    }

    private fun pass() {
        val libs = Libraries.all ?: return
        used = dir?.listFiles().orEmpty().sumOf { it.length() }
        val news = LinkedHashSet<String>()
        var told = SystemClock.elapsedRealtime()
        var looked = false
        for (lib in libs) {
            if (lib.platform.id !in InsideGame.SYSTEMS) continue
            for (g in lib.games) {
                if (g.remote != null || !InsideGame.reads(lib.platform.id, g.file) || lib.hasOwnArt(g)) continue
                if (!on || !quiet()) { finish(news, looked); return }
                if (!stale(g)) continue
                looked = true
                // One file at a time, the art picker's too.
                if (synchronized(this) { look(g) }) news += lib.platform.id
                // The first ones show at once, the rest every few seconds.
                val now = SystemClock.elapsedRealtime()
                if (news.isNotEmpty() && now - told > 3_000) { tell(news.toSet()); news.clear(); told = now }
            }
        }
        finish(news, looked)
    }

    private fun finish(news: Set<String>, looked: Boolean) {
        if (looked) save()
        if (news.isNotEmpty()) tell(news.toSet())
    }

    /** True when [g]'s file was never looked into, or has changed since. */
    private fun stale(g: Game): Boolean {
        val e = entries[g.key] ?: return true
        return e.path != g.file.path || e.modified != g.file.lastModified() || e.size != g.file.length()
    }

    /** Looks into [g]'s file for the art picker, which shows what is there whatever other art the game has. Off the main thread. */
    fun lookNow(g: Game) {
        if (dir == null || !on || g.remote != null || !InsideGame.reads(g.platform.id, g.file) || !quiet() || !stale(g)) return
        if (runCatching { synchronized(this) { stale(g) && look(g) } }.getOrDefault(false)) CoverArts.forget(g.key, "")
        save()
    }

    /** The views read their pictures again: the systems of [ids] are put up anew, unchanged but for that. */
    internal fun tell(ids: Set<String>) {
        main.post {
            revision++
            Libraries.all = Libraries.all?.map { l -> if (l.platform.id in ids) PlatformLibrary(l.platform, l.games, l.art, l.folders) else l }
        }
    }

    /** Reads [g]'s file and keeps what it holds; true when that is a picture. */
    internal fun look(g: Game): Boolean {
        val to = dir ?: return false
        val size = g.file.length()
        val modified = g.file.lastModified()
        val found = InsideGame.read(g.platform.id, g.file)
        val name = name(g.key)
        to.mkdirs()
        // A background is unpacked small, for the tile and for a look at what it is, and kept as it came.
        val wide = found?.wide?.let { p -> bitmap(p, SIDE)?.takeIf { background(p, it) } }
        val icon = found?.icon?.let { bitmap(it, SIDE) }
        val cover = icon?.let { i ->
            // One already the size of a cover is one.
            val whole = minOf(i.width, i.height) >= 256 && i.width == i.height && solid(i)
            if (whole) keep(to, "$name-cover.", i, photo = false)
            else tile(i, wide).let { t -> keep(to, name + TILE, t, photo = wide != null).also { t.recycle() } }
        }
        icon?.recycle()
        val back = if (wide == null || used > MOST) null else when (val p = found.wide) {
            is Pic.Packed -> write(to, name + WIDE + if (p.data[0] == 0x89.toByte()) "png" else "jpg") { it.write(p.data) }
            else -> keep(to, name + WIDE, wide, photo = true)
        }
        wide?.recycle()
        // What an older version of the file held.
        entries[g.key]?.let { old -> for (n in listOfNotNull(old.cover, old.wide)) if (n != cover && n != back) File(to, n).delete() }
        entries[g.key] = Entry(g.file.path, size, modified, cover, back, found?.title)
        for (n in listOfNotNull(cover, back)) FileChecks.forget(File(to, n).path)
        return cover != null || back != null
    }

    private fun name(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(12).joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) }

    private fun keep(to: File, name: String, b: Bitmap, photo: Boolean): String? = write(to, name + if (photo) "webp" else "png") {
        b.compress(if (photo) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.PNG, 92, it)
    }

    private fun write(to: File, n: String, put: (java.io.OutputStream) -> Unit): String? = runCatching {
        val tmp = File(to, "$n.tmp")
        tmp.outputStream().use { put(it) }
        if (!tmp.renameTo(File(to, n))) return null
        used += File(to, n).length()
        n
    }.getOrNull()

    private fun save() {
        val to = dir ?: return
        runCatching {
            to.mkdirs()
            val tmp = File(to, "$LIST.tmp")
            tmp.bufferedWriter().use { w -> for ((k, e) in entries) { w.write(line(k, e)); w.newLine() } }
            tmp.renameTo(File(to, LIST))
        }
    }

    // --- Pictures ------------------------------------------------------------------------------------------------------

    private fun bounds(p: Pic.Packed) = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(p.data, 0, p.data.size, it) }

    /**
     * [p] as a bitmap, unpacked no bigger than it takes for its short side to have [side]. One of more than a full
     * screen's pixels is refused before it is unpacked: no console's own picture is, and some kinds need room for all of it.
     */
    private fun bitmap(p: Pic, side: Int): Bitmap? = when (p) {
        is Pic.Pixels -> Bitmap.createBitmap(p.raster.argb, p.raster.width, p.raster.height, Bitmap.Config.ARGB_8888)
        is Pic.Packed -> {
            val o = bounds(p)
            if (o.outWidth !in 8..4096 || o.outHeight !in 8..4096 || o.outWidth * o.outHeight > FULL) null
            else BitmapFactory.decodeByteArray(p.data, 0, p.data.size, BitmapFactory.Options().apply {
                inSampleSize = 1
                while (minOf(o.outWidth, o.outHeight) / (inSampleSize * 2) >= side) inSampleSize *= 2
            })
        }
    }

    /** Whether [p] can fill a screen, [small] being a smaller copy: big enough, wide, and not see-through. */
    private fun background(p: Pic, small: Bitmap): Boolean {
        val (w, h) = if (p is Pic.Packed) bounds(p).let { it.outWidth to it.outHeight } else small.width to small.height
        return w >= 300 && h >= 160 && w > h && solid(small)
    }

    /** False for a picture meant to lie over another: much of it see-through. */
    private fun solid(b: Bitmap): Boolean {
        if (!b.hasAlpha()) return true
        var clear = 0
        for (y in 0 until 24) for (x in 0 until 24) if (b.getPixel(x * (b.width - 1) / 23, y * (b.height - 1) / 23) ushr 24 < 200) clear++
        return clear < 24
    }

    /** A tile's side, and how much of its middle the picture may take: a tall or a wide card crops the rest away. */
    private const val SIDE = 512
    private const val ACROSS = 300
    private const val DOWN = 224

    /**
     * A small [icon] as a cover: whole and sharp in the middle, on the game's own background picture when it has one
     * ([wide]), else on a ground in the icon's own colour. Drawn pixels grow by whole steps, so they stay square.
     */
    internal fun tile(icon: Bitmap, wide: Bitmap?): Bitmap {
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val s = SIDE.toFloat()
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val tone = toneOf(icon)
        if (wide != null) {
            val side = minOf(wide.width, wide.height)
            val x = (wide.width - side) / 2
            c.drawBitmap(wide, Rect(x, 0, x + side, side), RectF(0f, 0f, s, s), smooth)
            c.drawColor(0x59000000)
        } else {
            c.drawRect(0f, 0f, s, s, Paint().apply { shader = LinearGradient(0f, 0f, s * 0.35f, s, shade(tone, 0.62f, 0.5f), shade(tone, 0.7f, 0.2f), Shader.TileMode.CLAMP) })
            c.drawRect(0f, 0f, s, s, Paint().apply { shader = RadialGradient(s / 2, s * 0.46f, s * 0.42f, shade(tone, 0.55f, 0.8f) and 0xFFFFFF or (0x70 shl 24), 0, Shader.TileMode.CLAMP) })
        }
        val fit = minOf(ACROSS.toFloat() / icon.width, DOWN.toFloat() / icon.height)
        val drawn = icon.width <= 128 && icon.height <= 128
        val by = if (drawn) maxOf(1f, kotlin.math.floor(fit)) else fit
        val w = icon.width * by
        val h = icon.height * by
        val at = RectF((s - w) / 2, (s - h) / 2, (s + w) / 2, (s + h) / 2)
        val solid = solid(icon)
        val round = if (solid) 14f else 26f
        // A cut-out stands on a plate of its own; a whole picture is one already.
        val plate = if (solid) RectF(at) else RectF(at).apply { inset(-16f, -16f) }
        for (i in 6 downTo 1) c.drawRoundRect(RectF(plate).apply { inset(-i * 2f, -i * 2f); offset(0f, 6f) }, round + i * 2, round + i * 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x10000000 })
        if (!solid) c.drawRoundRect(plate, round, round, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F2F7.toInt() })
        c.save()
        c.clipPath(android.graphics.Path().apply { addRoundRect(if (solid) at else plate, round, round, android.graphics.Path.Direction.CW) })
        c.drawBitmap(icon, null, at, Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = !drawn })
        c.restore()
        return out
    }

    /** The colour [b] is mostly in: its strongest hue, the vivid pixels counting most. */
    private fun toneOf(b: Bitmap): FloatArray {
        val weight = FloatArray(24)
        val hsv = FloatArray(3)
        val most = maxOf(1, maxOf(b.width, b.height) / 48)
        for (y in 0 until b.height step most) for (x in 0 until b.width step most) {
            val p = b.getPixel(x, y)
            if (p ushr 24 < 128) continue
            android.graphics.Color.colorToHSV(p, hsv)
            weight[(hsv[0] / 15f).toInt().coerceIn(0, 23)] += hsv[1] * hsv[1] * hsv[2]
        }
        val best = weight.indices.maxBy { weight[it] }
        // Greys only: a quiet blue, as the rest of a plain card is.
        return if (weight[best] < 4f) floatArrayOf(225f, 0.35f) else floatArrayOf(best * 15f + 7.5f, 1f)
    }

    private fun shade(tone: FloatArray, s: Float, v: Float): Int = android.graphics.Color.HSVToColor(floatArrayOf(tone[0], s * tone[1], v))
}
