package io.github.zahakj.tandem.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.ui.Music
import io.github.zahakj.tandem.ui.MusicUi
import io.github.zahakj.tandem.ui.OwnCovers
import kotlinx.coroutines.asCoroutineDispatcher
import java.io.File

/** The songs on this handheld. Nothing is read before the music app (or a game's album) asks; then the index first, at once. */
object MusicLib {
    private const val INDEX = "music-index.bin"
    private val main = Handler(Looper.getMainLooper())
    /** Lives only while there is something to read. */
    private val worker = java.util.concurrent.ThreadPoolExecutor(1, 1, 5, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { r ->
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "tandem-music")
    }.apply { allowCoreThreadTimeOut(true) }

    var shelf by mutableStateOf(Shelf.EMPTY)
        private set
    /** The index was read, so an empty [shelf] means that there are no songs. */
    var ready by mutableStateOf(false)
        private set
    /** Folders are being read for what is new. */
    var reading by mutableStateOf(false)
        private set

    @Volatile private var index: TuneIndex? = null

    fun roots(): List<File> = (listOf(Music.dir) + MusicStore.prefs.folders.map(::File)).distinctBy { it.path }

    /** The page is closed and nothing plays: after a while the songs are let go, and read from the index when next asked for. */
    fun rest() { main.removeCallbacks(tidy); main.postDelayed(tidy, REST_MS) }
    private const val REST_MS = 30_000L
    private val tidy = Runnable { if (!reading && !Album.on && !MusicUi.active && !io.github.zahakj.tandem.ui.CompanionMusic.open) { shelf = Shelf.EMPTY; ready = false; index = null; MusicUi.letGo() } }

    /**
     * Shows what is known at once, then looks for what changed; songs show while they are found, less and less often, as each
     * time the covers move up. [all]: also where nothing seems to have changed.
     */
    fun open(ctx: Context, all: Boolean = false, then: (Shelf) -> Unit = {}) {
        val app = ctx.applicationContext
        val file = File(app.noBackupFilesDir, INDEX)
        val roots = roots()
        val paths = roots.map { it.path }
        main.removeCallbacks(tidy)
        worker.execute {
            val known = index ?: TuneIndex.load(file).also { index = it }
            if (!ready || all) show(shelfOf(known, paths), then) else main.post { then(shelf) }
            // A game has the handheld to itself: what is read by then is kept, and the rest is read when the page opens again.
            val scan = TuneScan(::tags) { Album.inGame && !MusicUi.active }
            main.post { reading = true }
            var gap = 400L
            var next = SystemClock.uptimeMillis() + gap
            val now = runCatching {
                scan.run(roots, known, all) { _, sofar ->
                    if (SystemClock.uptimeMillis() >= next) {
                        val some = sofar()
                        show(Shelf(some.tunes(paths)))
                        // Should Tandem be closed meanwhile, it goes on from here.
                        index = some
                        runCatching { TuneIndex.save(file, some) }
                        gap = (gap * 2).coerceAtMost(4_000); next = SystemClock.uptimeMillis() + gap
                    }
                }
            }
                .onFailure { Log.w("Tandem", "Music: couldn't read the folders", it) }.getOrNull()
            if (now != null && changed(known, now)) {
                index = now
                runCatching { TuneIndex.save(file, now) }.onFailure { Log.w("Tandem", "Music: couldn't keep the index", it) }
                show(shelfOf(now, paths))
            }
            main.post { reading = false; rest() }
        }
    }

    /** Whatever is in the player's files, it never ends Tandem. */
    private fun shelfOf(i: TuneIndex, paths: List<String>): Shelf =
        runCatching { Shelf(i.tunes(paths)) }.onFailure { Log.w("Tandem", "Music: couldn't put the songs in order", it) }.getOrDefault(Shelf.EMPTY)

    private fun changed(a: TuneIndex, b: TuneIndex): Boolean = a.folders.size != b.folders.size || b.folders.any { (k, v) -> a.folders[k] !== v }

    /** Puts [s] on the shelf; a test does it with made-up songs. */
    internal fun show(s: Shelf, then: (Shelf) -> Unit = {}) {
        val put = Runnable { shelf = s; ready = true; then(s) }
        if (Looper.myLooper() == Looper.getMainLooper()) put.run() else main.post(put)
    }

    /** What [from] holds, the index read first when it wasn't yet. */
    fun pieces(ctx: Context, from: From, got: (List<Piece>) -> Unit) {
        if (from == From.Own || ready) got(From.pieces(from, shelf, MusicStore.prefs.loved))
        else open(ctx) { got(From.pieces(from, it, MusicStore.prefs.loved)) }
    }

    /** Game [key] is up: its album, when the player gave it one. */
    fun gameStarted(ctx: Context, key: String, newPlay: Boolean) = Album.gameStarted(ctx, key, newPlay) { from, got -> pieces(ctx, from, got) }

    private fun tags(f: File): Tags {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(f.path)
            fun s(key: Int): String? = r.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
            return Tags(
                s(MediaMetadataRetriever.METADATA_KEY_TITLE), s(MediaMetadataRetriever.METADATA_KEY_ARTIST), s(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                s(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST), TuneScan.number(s(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)),
                TuneScan.number(s(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)),
                TuneScan.number((s(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: s(MediaMetadataRetriever.METADATA_KEY_DATE))?.take(4)),
                s(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
            )
        } finally { r.release() }
    }
}

/**
 * The covers, as small pictures of our own in the cache folder: from a picture beside the songs, else from inside the
 * first song, else drawn ([OwnCovers]). Made when one is first shown, never while the folders are read.
 */
object MusicCovers {
    private const val SIDE = 512
    private const val MOST_BYTES = 512 * 1024L
    private val main = Handler(Looper.getMainLooper())
    private val worker = java.util.concurrent.ThreadPoolExecutor(2, 2, 5, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { r ->
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "tandem-covers")
    }.apply { allowCoreThreadTimeOut(true) }
    /**
     * Where the page has them made: two at a time and behind everything else. Dozens at once, as fast as someone runs down
     * the wall, took time from the page and left the memory in pieces that Android didn't get back.
     */
    val lane: kotlinx.coroutines.CoroutineDispatcher = worker.asCoroutineDispatcher()
    private val names = listOf("cover", "folder", "front", "album", "albumart")
    private val kinds = setOf("jpg", "jpeg", "png", "webp")

    /** The picture file of [key], an album whose first song is [first]. Blocking the first time. */
    fun file(ctx: Context, key: String, title: String, first: Tune?): File? {
        val beside = first?.let { t -> listOf(t.dir, Shelf.home(t.dir)).distinct().firstNotNullOfOrNull { beside(File(it)) } }
        // Already a small picture: shown as it is. Reading, shrinking and writing hundreds anew took a gigabyte in passing.
        if (beside != null && fits(beside)) return beside
        val stamp = beside?.let { "${it.path}@${it.lastModified()}" } ?: first?.let { "${it.path}@${it.changed}" } ?: "own"
        val out = File(File(ctx.cacheDir, "music-covers").apply { mkdirs() }, name("$key\n$stamp") + ".webp")
        if (out.isFile) return out
        return runCatching {
            val b = beside?.let { decode({ o -> BitmapFactory.decodeFile(it.path, o) }) } ?: first?.let(::inside) ?: OwnCovers.draw(title)
            val tmp = File.createTempFile("cover", ".tmp", out.parentFile)
            tmp.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, it) }
            tmp.renameTo(out)
            out
        }.onFailure { Log.w("Tandem", "Music: no cover", it) }.getOrNull()
    }

    /** The cover in [f] for the room, never larger than [SIDE] asks for. Blocking. */
    fun large(f: File): Bitmap? = decode({ o -> BitmapFactory.decodeFile(f.path, o) })

    private fun fits(f: File): Boolean {
        if (f.length() > MOST_BYTES) return false
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        return o.outWidth > 0 && o.outHeight > 0 && maxOf(o.outWidth, o.outHeight) <= SIDE * 2
    }

    /** The cover [t] shows: its album's, so all its songs share one picture. */
    fun keyOf(t: Tune): String = MusicLib.shelf.recordOf(t)?.key ?: Shelf.keyOf(t)
    fun file(ctx: Context, t: Tune): File? {
        val r = MusicLib.shelf.recordOf(t)
        return file(ctx, keyOf(t), r?.title ?: t.tags.album ?: Shelf.home(t.dir).substringAfterLast('/'), r?.tunes?.first() ?: t)
    }

    /** The cover of the song playing for Android's controls: small, off the main thread. */
    fun small(ctx: Context, p: Playing, got: (Bitmap?) -> Unit) = worker.execute {
        val f = if (p.tune != null) file(ctx, p.tune) else file(ctx, "own:${p.own}", p.title, null)
        val b = f?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 2 }) }
        main.post { got(b) }
    }

    private fun beside(dir: File): File? = dir.listFiles().orEmpty().filter { it.extension.lowercase() in kinds }
        .minByOrNull { f -> names.indexOf(f.nameWithoutExtension.lowercase()).let { if (it < 0) 99 else it } }?.takeIf { it.nameWithoutExtension.lowercase() in names }

    private fun inside(t: Tune): Bitmap? {
        val r = MediaMetadataRetriever()
        val bytes = try { r.setDataSource(t.path); r.embeddedPicture } catch (e: RuntimeException) { null } finally { r.release() } ?: return null
        return decode({ o -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o) })
    }

    /** Most pixels a cover may have in its file: some kinds are unpacked whole, however small they are asked for. */
    private const val MOST_PIXELS = 40_000_000L
    /** And as it is unpacked, before it gets its size: 16 MB. */
    private const val PIXELS = 4L * 1024 * 1024

    /** By how much a picture of [w] x [h] is shrunk as it is read, its short side still [SIDE] where it had that; null: not read at all. */
    internal fun sample(w: Int, h: Int): Int? {
        if (w <= 0 || h <= 0 || w.toLong() * h > MOST_PIXELS) return null
        var n = 1
        while (minOf(w, h) / (n * 2) >= SIDE) n *= 2
        // A long strip has a short side that is small, and is still large.
        while (maxOf(1L, w.toLong() / n) * maxOf(1, h / n) > PIXELS) n *= 2
        return n
    }

    /** Never larger than needed, whatever is in the file. */
    private fun decode(read: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read(o)
        val n = sample(o.outWidth, o.outHeight) ?: return null
        val b = read(BitmapFactory.Options().apply { inSampleSize = n }) ?: return null
        val k = SIDE.toFloat() / minOf(b.width, b.height)
        return if (k >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
    }

    private fun name(s: String): String = java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
}
