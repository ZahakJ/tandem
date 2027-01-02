package io.github.zahakj.tandem.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentHashMap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.zip.CRC32

// ---------------------------------------------------------------------------------------------------------------
// Network
// ---------------------------------------------------------------------------------------------------------------

class HttpError(val code: Int, val body: String, val retryAfter: String? = null) : IOException("HTTP $code")

/** True for a failure that says nothing about the game asked for: no connection, a busy or broken server, a used-up quota. */
internal fun passing(e: Throwable): Boolean = when (e) {
    is SourceDown -> e.passing
    is HttpError -> e.code == 408 || e.code == 429 || e.code >= 500
    is IOException -> true
    else -> false
}

/** Plain HTTPS GETs and POSTs. Every caller runs on Dispatchers.IO; nothing here touches the main thread. */
object Net {
    const val AGENT = "Tandem/0.2 (Android game frontend; open source)"

    /** POSTs [body] (JSON unless [contentType] says otherwise) and returns the answer as text. */
    fun post(url: String, body: String, headers: Map<String, String> = emptyMap(), contentType: String = "application/json"): String =
        String(bytes(url, headers + ("Content-Type" to contentType), 8 shl 20, body.toByteArray()))

    fun bytes(url: String, headers: Map<String, String> = emptyMap(), maxBytes: Int = 16 shl 20, post: ByteArray? = null, followRedirects: Boolean = true): ByteArray {
        var out: ByteArrayOutputStream? = null
        // Sized from the answer's length when it gives one: growing a buffer by doubling holds a big picture's bytes up
        // to three times over while it arrives.
        fetch(url, headers, maxBytes, post, followRedirects) { length -> ByteArrayOutputStream(if (length > 0) length.toInt() else 32 * 1024).also { out = it } }
        return out!!.toByteArray()
    }

    /** An answer and the mark ([etag]) to ask with the next time, so that only a changed one is sent. */
    class Marked(val bytes: ByteArray, val etag: String?)

    /** GETs [url] unless it is still the answer marked [etag]: then null, and next to nothing was sent. */
    fun changed(url: String, etag: String?, headers: Map<String, String> = emptyMap(), maxBytes: Int): Marked? {
        val out = ByteArrayOutputStream()
        var mark: String? = null
        try {
            fetch(url, if (etag == null) headers else headers + ("If-None-Match" to etag), maxBytes, null, true, { mark = it.getHeaderField("ETag") }) { out }
        } catch (e: HttpError) {
            if (e.code == 304 && etag != null) return null
            throw e
        }
        return Marked(out.toByteArray(), mark)
    }

    /**
     * Downloads [url] straight into [file] (a clip: never the whole of it in memory), at most [maxBytes]. A failed or
     * cancelled download leaves no file.
     */
    fun toFile(url: String, file: File, maxBytes: Int, headers: Map<String, String> = emptyMap()): Long = try {
        fetch(url, headers, maxBytes, null, true) { file.parentFile?.mkdirs(); java.io.FileOutputStream(file).buffered(64 * 1024) }
    } catch (e: Throwable) {
        file.delete()
        throw e
    }

    /** Fetches [url] into the stream [open] makes (given the answer's length, or -1); returns the bytes written. */
    private fun fetch(
        url: String, headers: Map<String, String>, maxBytes: Int, post: ByteArray?, followRedirects: Boolean,
        head: (HttpURLConnection) -> Unit = {},
        open: (Long) -> java.io.OutputStream,
    ): Long {
        // Private mode: nothing leaves the device (Offline.kt).
        io.github.zahakj.tandem.NetGate.check()
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 12_000
            c.readTimeout = 25_000
            c.instanceFollowRedirects = followRedirects
            c.setRequestProperty("User-Agent", AGENT)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (post != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setFixedLengthStreamingMode(post.size)
                c.outputStream.use { it.write(post) }
            }
            val code = c.responseCode
            if (code !in 200..299) {
                val body = runCatching { c.errorStream?.bufferedReader()?.use { it.readText().take(300) } }.getOrNull().orEmpty()
                throw HttpError(code, body, c.getHeaderField("Retry-After"))
            }
            head(c)
            val length = c.contentLengthLong
            if (length > maxBytes) throw IOException("too large")
            var total = 0L
            open(length).use { out ->
                c.inputStream.use { input ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw IOException("cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        if (total > maxBytes) throw IOException("too large")
                    }
                }
            }
            return total
        } finally {
            c.disconnect()
        }
    }

    fun text(url: String, headers: Map<String, String> = emptyMap()): String = String(bytes(url, headers, 8 shl 20))

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

// ---------------------------------------------------------------------------------------------------------------
// Saving media
// ---------------------------------------------------------------------------------------------------------------

/**
 * Writes pictures and clips to <place>/downloaded_media/<system>/<kind dir>/ ([ArtHome]), scaled down first so the library stays
 * light: a download as <file stem>.<ext>, which other frontends read too, a picture the player chose under a name of
 * Tandem's own ([ArtNames]). Remembers every download as it wrote it ([DownloadList]), so "Clear downloaded media"
 * only ever removes those (never art from Cocoon, ES-DE or the user).
 */
object Media {
    private var manifest: File? = null
    private var downloads: DownloadList? = null
    private val lock = Any()
    private val decodeLock = Any()

    fun init(ctx: Context) {
        manifest = File(ctx.filesDir, "downloaded-media.txt").also { if (downloads == null) downloads = DownloadList(it) }
    }

    fun dirFor(game: Game, kind: MediaKind): File = dirIn(ArtHome.baseOf(game), game, kind)

    private fun dirIn(base: File, game: Game, kind: MediaKind) =
        File(base, "${ArtHome.FOLDER}/${game.platform.artIds.firstOrNull() ?: game.platform.id}/${kind.dir}")

    /** [dirFor], then the same folder in the other places [game]'s art may be. */
    private fun dirsOf(game: Game, kind: MediaKind): List<File> =
        (listOf(dirFor(game, kind)) + ArtHome.basesOf(game).map { dirIn(it, game, kind) }).distinct()

    /**
     * [game]'s cover when a scrape may put one of another shape in its place: one Tandem downloaded itself, not locked.
     * Null for a cover from another app or the player, and for none. Reads the disk.
     */
    fun ownCover(game: Game): File? {
        if (MediaKind.Box.field in game.meta.lockedFields) return null
        val f = game.meta.box?.let(::File)?.takeIf { it.isFile } ?: saved(game, MediaKind.Box) ?: return null
        return f.takeIf { downloads?.holds(it) == true }
    }

    /** A picture's size in px from its header, or null when it isn't one. */
    fun sizeOf(f: File): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(f.path, o) }
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }

    /** True when [game]'s cover was downloaded by Tandem and hasn't [shape]: Redo covers fetches it again. */
    fun otherShape(game: Game, shape: CoverShape): Boolean =
        shape != CoverShape.Box && ownCover(game)?.let(::sizeOf)?.let { (w, h) -> !shape.fits(w, h) } == true

    /**
     * True when square covers are asked for and all [game] has is a scan of its box, with the strip down its side: a
     * square one goes beside it, in the folder for covers, and the scan stays for the Shelf.
     */
    private fun onlyScan(game: Game, shape: CoverShape): Boolean = shape == CoverShape.Square && MediaKind.Box.field !in game.meta.lockedFields &&
        game.meta.box == null && !inFolders(game, listOf("icon", "covers", "boxart")) && inFolders(game, listOf("box2dfront"))

    /** Whether one of the art folders [names] has a picture of [game]. */
    private fun inFolders(game: Game, names: List<String>): Boolean = game.platform.artIds.any { id ->
        names.any { d -> ArtHome.basesOf(game).any { game.stem.lowercase() in dirListing(game.platform.id, File(it, "${ArtHome.FOLDER}/$id/$d")) } }
    }

    /**
     * True when Redo covers has something to look for: [game]'s cover was downloaded by Tandem and has another shape than
     * [o] asks for, or was found under another order or style. One from the first source in the order is right as it is.
     */
    fun otherChoice(game: Game, o: ScrapeOptions): Boolean {
        val shape = o.shapeFor(game.platform.id)
        val choices = o.choices(game.platform.id) ?: return otherShape(game, shape) || onlyScan(game, shape)
        val cover = ownCover(game) ?: return onlyScan(game, shape)
        if (ScrapeMarks.chosen(ScrapeMarks.key(game), MediaKind.Box, cover, choices)) return false
        if (o.coverStyle != CoverStyle.Any || otherShape(game, shape)) return true
        return sourceOf(cover.path)?.let(ScrapeSource::named) != o.orders[MediaKind.Box]?.firstOrNull(o.sources::contains)
    }

    /** True when [game]'s [kind] was chosen while a source it was asked for couldn't be reached ([ScrapeMarks.unsure]). */
    fun unsure(game: Game, kind: MediaKind): Boolean {
        if (kind.field in game.meta.lockedFields) return false
        val f = kind.get(game.meta)?.let(::File)?.takeIf { it.isFile } ?: (if (kind.packaging) saved(game, kind) else null) ?: return false
        return ScrapeMarks.unsure(ScrapeMarks.key(game), kind, f)
    }

    /** True when [game] already has this kind of media, from any frontend. */
    fun has(game: Game, kind: MediaKind): Boolean {
        // One on a card that is out comes back with it.
        kind.get(game.meta)?.let { if (!ArtHome.gone(it)) return true }
        val names = when (kind) {
            MediaKind.Box -> listOf("icon", "covers", "box2dfront", "boxart")
            MediaKind.Hero -> listOf("hero", "fanart")
            MediaKind.Logo -> listOf("logo", "marquees", "wheel")
            MediaKind.Title -> listOf("screenshot_title", "titlescreens")
            MediaKind.Gameplay -> listOf("screenshot_gameplay", "screenshots")
            MediaKind.Video -> listOf("videos")
            MediaKind.Front -> listOf("box2dfront")
            MediaKind.Spine -> listOf("box2dside")
        }
        val stem = game.stem.lowercase()
        for (base in ArtHome.basesOf(game)) for (id in game.platform.artIds) for (d in names) {
            if (stem in dirListing(game.platform.id, File(base, "${ArtHome.FOLDER}/$id/$d"))) return true
        }
        val theirs = when (kind) {
            MediaKind.Box -> EsDeKind.Cover
            MediaKind.Hero -> EsDeKind.Fanart
            MediaKind.Logo -> EsDeKind.Logo
            MediaKind.Title -> EsDeKind.Title
            MediaKind.Gameplay -> EsDeKind.Shot
            MediaKind.Video -> EsDeKind.Video
            MediaKind.Front, MediaKind.Spine -> return false
        }
        return io.github.zahakj.tandem.Libraries.of(game)?.art?.esde(theirs, game) != null
    }

    /**
     * True when [game]'s [kind] is a download an older Tandem shrank ([MediaKind.shrunkBefore]) and not the user's own
     * pick: a scrape fetches it again, sharper, as Find art does. Once fetched again it isn't, even if it came back
     * the same size (the source has it no bigger: [ScrapeMarks.checked]). Reads only the picture's header.
     */
    fun shrunk(game: Game, kind: MediaKind): Boolean {
        val m = game.meta
        if (kind.field in m.lockedFields || kind.maxPx <= kind.oldMaxPx) return false
        val f = kind.get(m)?.let(::File)?.takeIf { it.isFile } ?: return false
        if (ScrapeMarks.checked(game.key, kind, f)) return false
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { android.graphics.BitmapFactory.decodeFile(f.path, o) }
        return kind.shrunkBefore(o.outWidth, o.outHeight)
    }

    // Listing a folder for every game would be slow; cache each folder's file keys for a short while. All of a
    // system's, however many places it has, and only the last systems': those of every system stayed for good once the
    // scrape page had counted what is missing.
    private val listings = object : LinkedHashMap<String, HashMap<String, Pair<Long, Set<String>>>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HashMap<String, Pair<Long, Set<String>>>>): Boolean = size > 4
    }

    private fun dirListing(system: String, dir: File): Set<String> = synchronized(listings) {
        val now = System.currentTimeMillis()
        val here = listings.getOrPut(system) { HashMap() }
        here[dir.path]?.takeIf { now - it.first < 60_000 }?.second ?: run {
            val leftOut = Taking.leftOut(dir)
            val keys = dir.list().orEmpty().filter { leftOut?.invoke(it) != true }.map { n ->
                val cut = n.indexOf("__")
                (if (cut > 0) n.substring(0, cut) else n.substringBeforeLast('.')).lowercase()
            }.toSet()
            here[dir.path] = now to keys
            keys
        }
    }

    /**
     * Saves downloaded [data] for [game]. Pictures are decoded, scaled to the kind's size and re-encoded
     * (JPEG, or PNG when they have transparency); videos are saved as they are. Returns the file, or null when
     * the data isn't a usable picture or clip, or its place is on a card that is out ([ArtHome.away]).
     */
    fun save(game: Game, kind: MediaKind, data: ByteArray, source: String? = null): File? {
        val (bytes, ext) = encoded(game, kind, data) ?: return null
        return place(game, kind, ext) { it.writeBytes(bytes) }?.also { noteSource(it, source) }
    }

    /** A picture or clip the player chose, saved: [undo] puts back what it took the place of (null for a clip). */
    class Chosen(val file: File, val undo: (() -> Unit)?)

    /**
     * [save] for one the player picked: it goes under Tandem's own name, always the same one, so what is there now is
     * set aside first ([removeOwn], for Undo) and a screen it is pinned to gets a copy: a picture chosen for a screen
     * never changes because the game got another. Null, and nothing changed, when it can't be saved or that copy can't
     * be made.
     */
    fun choose(game: Game, kind: MediaKind, data: ByteArray, source: String? = null): Chosen? {
        val (bytes, ext) = encoded(game, kind, data) ?: return null
        if (kind == MediaKind.Video) return place(game, kind, ext, chosen = true) { it.writeBytes(bytes) }?.let { noteSource(it, source); Chosen(it, null) }
        val before = Store.get(game.key)
        val back = removeOwn(game, kind, stays = true)
        val now = Store.get(game.key)
        val dirs = dirsOf(game, kind)
        val stuck = listOfNotNull(now.topArt, now.bottomArt).map(::File).any { f -> dirs.any { d -> f.parentFile?.let { ArtHome.same(it, d) } == true } && f.isFile && ownNames(game).any { it.equals(f.nameWithoutExtension, ignoreCase = true) } }
        val file = (if (stuck) null else runCatching { place(game, kind, ext, chosen = true) { it.writeBytes(bytes) } }.getOrNull())
            ?: run { back(); return null }
        noteSource(file, source)
        // How the old picture was framed says nothing of the new one at its path.
        reframe(game, file.path, null)
        sweep(ScreenArt.userDir(game))
        return Chosen(file) {
            file.delete()
            back()
            changed(file, game)
            reframe(game, file.path, before)
        }
    }

    /** The picture at [path] framed on each screen as in [from], or not at all. */
    private fun reframe(game: Game, path: String, from: GameMeta?) {
        val frames = ArtScreen.entries.associateWith { s -> from?.let { ScreenArt.framesOf(it, s)[path] } }
        if (ArtScreen.entries.all { ScreenArt.framesOf(Store.get(game.key), it)[path] == frames[it] }) return
        Store.update(game.key) { m -> ArtScreen.entries.fold(m) { acc, s -> ScreenArt.framed(acc, s, path, frames[s]) } }
    }

    private fun encoded(game: Game, kind: MediaKind, data: ByteArray): Pair<ByteArray, String>? = if (kind == MediaKind.Video) {
            clipExt(data)?.let { data to it }
        } else {
            // One picture at a time: a big download decodes to tens of megabytes, and several at once is a burst of
            // memory (and garbage collection) the screens feel.
            synchronized(decodeLock) { encodeScaled(data, kind.maxPx, cutFor(game, kind)) }
        }

    /**
     * Saves a clip already downloaded to [file] (never held in memory: a clip can be tens of megabytes) for [game],
     * moving it into place. Null, and [file] deleted, when it isn't an MP4 or WebM.
     */
    fun saveClip(game: Game, file: File, source: String? = null): File? {
        val head = ByteArray(16)
        val n = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(-1)
        val ext = if (n > 0) clipExt(head.copyOf(n)) else null
        if (ext == null) { file.delete(); return null }
        return place(game, MediaKind.Video, ext) { tmp -> if (!file.renameTo(tmp)) { file.copyTo(tmp, overwrite = true); file.delete() } }
            ?.also { noteSource(it, source) }
    }

    private fun clipExt(d: ByteArray): String? = when {
        isMp4(d) -> "mp4"
        isWebm(d) -> "webm"
        else -> null
    }

    /**
     * Writes [game]'s [kind] in its folder ([ArtPlace]). Another game's own pick (art locked by hand, a pinned screen
     * picture) is never replaced or deleted. Clips always go under the plain name first.
     */
    private fun place(game: Game, kind: MediaKind, ext: String, chosen: Boolean = false, write: (File) -> Unit): File? {
        // Never anywhere else while the card is out: what is saved would be in two places.
        if (ArtHome.away(game)) return null
        val dir = dirFor(game, kind).apply { mkdirs() }
        val m = Store.get(game.key)
        val own = chosen && kind != MediaKind.Video
        // A scrape doesn't replace a picture this game has pinned to a screen either.
        val keep = picks.ofOthers(game.key, game.stem, Store.meta) + if (own) emptyList() else listOfNotNull(m.topArt, m.bottomArt)
        val locked = !chosen && kind.field in m.lockedFields
        val mine = picks.of(game.key, m, kind, Store.meta.keys)
        val kept = ArtPaths.of(keep)
        val chosenOnes = ArtPaths.of(mine)
        // The player's choice is in another place, where it was made.
        if (locked && mine.any { File(it).let { f -> f.parentFile?.let { d -> ArtHome.same(d, dir) } != true && !ArtHome.gone(it) } }) return null
        val target = ArtPlace(dir, game.stem, ownNames(game), keep, downloads)
            .save(ext, own, locked = locked, picks = mine, write = write) ?: return null
        changed(target, game)
        ArtHome.moved.remove(target.path)
        // What this one takes the place of, in another place: Tandem's older download, or the player's last choice ([choose] kept a copy).
        val names = ownNames(game)
        // One folder by two names is one place: what is there is the picture just saved.
        for (d in dirsOf(game, kind)) if (d != dir && ArtHome.same(d, dir) == false) for (f in d.listFiles().orEmpty()) {
            val old = if (own) names.any { it.equals(f.nameWithoutExtension, ignoreCase = true) } else f.nameWithoutExtension == game.stem && f !in chosenOnes && downloads?.holds(f) == true
            if (old && f !in kept && (own || !shared(game)) && f.delete()) { downloads?.drop(f.path); changed(f, game) }
        }
        return target
    }

    /** True when another game, in another folder say, has the same file name, and so the same plain art. */
    private fun shared(game: Game): Boolean = io.github.zahakj.tandem.Libraries.games.any { o ->
        o.key != game.key && o.stem.equals(game.stem, ignoreCase = true) && o.platform.artIds.any { it in game.platform.artIds }
    }

    /** The pictures the player chose. */
    internal val picks by lazy {
        ArtPicks(ArtHome::media) { id ->
            io.github.zahakj.tandem.Libraries.byId(id)?.platform?.let { listOf(it.artIds.firstOrNull() ?: it.id) }
        }
    }

    /** The names (less the extension) [game]'s own pictures may have, see [ArtNames.own]. */
    private fun ownNames(game: Game): List<String> = ArtNames.own(
        game.stem, if (game.unpacked) "" else game.file.extension, game.platform.id, ArtNames.hasTwin(game.key, game.stem, Store.meta.keys),
    )

    /** The picture or clip at [f] is new or gone: often the same path as before, so the screens drop what they kept of it. */
    private fun changed(f: File, game: Game) {
        moved(f, game)
        io.github.zahakj.tandem.ui.Images.forget(f, game.key)
    }

    /** The picture at [f] was set aside or put back, still the same one: what the screens decoded of it stays good, so Undo shows it at once. */
    private fun moved(f: File, game: Game) {
        synchronized(listings) { listings.values.forEach { it.remove(f.parent.orEmpty()) } }
        io.github.zahakj.tandem.FileChecks.forget(f.path)
        io.github.zahakj.tandem.ui.CoverArts.forget(game.key, f.path)
    }

    /** [game]'s saved [kind] in its folder, with one of [exts]: its own, else the shared one. Reads the disk. */
    fun saved(game: Game, kind: MediaKind, exts: List<String> = listOf("jpg", "png")): File? {
        val names = ownNames(game) + game.stem
        for (dir in dirsOf(game, kind)) for (name in names) for (e in exts) File(dir, "$name.$e").let { if (it.isFile && Taking.shows(it)) return it }
        return null
    }

    /**
     * Takes away the picture of [game]'s [kind] kept under Tandem's own name, if there is one, so the shared one
     * shows again. It is only set aside at first: the answer puts it back, for Undo, within [ASIDE_MS]. With [stays]
     * another is about to take its place: it stays there until then, so no screen is without it for a moment.
     */
    fun removeOwn(game: Game, kind: MediaKind, stays: Boolean = false): () -> Unit {
        val m = Store.get(game.key)
        val names = ownNames(game)
        val kept = ArtPaths.of(picks.ofOthers(game.key, game.stem, Store.meta))
        val shown = ArtPaths.of(listOf(kind.get(m)))
        val pinned = ArtPaths.of(listOf(m.topArt, m.bottomArt))
        val all = dirsOf(game, kind).flatMap { it.listFiles().orEmpty().toList() }
        // Set aside by a Tandem that was closed before it could delete them.
        all.filter { it.name.endsWith(REMOVED) && it.path !in aside }.forEach { it.delete() }
        val files = all.filter { f ->
            !f.name.startsWith(".") && f !in kept && ArtNames.isOwn(f.name) &&
                (f in shown || names.any { it.equals(f.nameWithoutExtension, ignoreCase = true) })
        }
        val moved = files.mapNotNull { f ->
            // Without the copy the picture stays where it is: a pin is never lost.
            if (f in pinned && !keepPinned(game, f)) return@mapNotNull null
            val to = File(f.parentFile, ".${f.name}$REMOVED")
            aside += to.path
            if (stays && runCatching { f.copyTo(to, overwrite = true) }.isSuccess) f to to
            else if (!stays && f.renameTo(to)) { moved(f, game); f to to } else { aside -= to.path; null }
        }
        if (moved.isEmpty()) return {}
        Thread({
            runCatching { Thread.sleep(ASIDE_MS) }
            for ((_, to) in moved) { to.delete(); aside -= to.path }
        }, "tandem-art-removed").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
        return { for ((f, to) in moved) if (!f.exists() && to.renameTo(f)) moved(f, game) }
    }

    /** Where a picture of the kind in [folder] is kept for a screen of [game], among those added for it ([ScreenArt.keptFrom]). */
    private fun keptFile(game: Game, folder: String, ext: String): File {
        val dir = ScreenArt.userDir(game).apply { mkdirs() }
        return generateSequence(System.currentTimeMillis()) { it + 1 }.map { File(dir, "${game.stem}__$it-$folder.$ext") }.first { !it.exists() }
    }

    /** [f] is about to go but is also pinned to a screen: the pin gets a copy with the pictures added for [game]. False when it can't be made. */
    private fun keepPinned(game: Game, f: File): Boolean {
        val copy = keptFile(game, f.parentFile?.name?.lowercase().orEmpty().ifEmpty { "hero" }, f.extension)
        if (runCatching { f.copyTo(copy) }.isFailure) { copy.delete(); return false }
        noteSource(copy, sourceOf(f.path))
        Store.update(game.key) { m ->
            // The pin may spell the folder another way.
            val to = ArtPaths(mapOf(f.path to copy.path))
            val framed = (listOfNotNull(m.topArt, m.bottomArt).filter { it in to } + f.path).distinct().fold(m) { a, p -> ScreenArt.reframed(a, p, copy.path) }
            framed.copy(topArt = to[m.topArt] ?: m.topArt, bottomArt = to[m.bottomArt] ?: m.bottomArt)
        }
        return true
    }

    /**
     * Deletes the pictures Tandem itself kept in [dir] for a screen ([ScreenArt.keptFrom]) that no game shows any more.
     * The player's own stay, and so does one just saved or let go of (Undo).
     */
    fun sweep(dir: File) {
        val old = System.currentTimeMillis() - ASIDE_MS
        val kept = dir.listFiles().orEmpty().filter { it.isFile && ScreenArt.keptFrom(it) != null && it.lastModified() < old }
        if (kept.isEmpty()) return
        val used = ArtPaths.of(Store.meta.values.flatMapTo(HashSet()) { m -> listOfNotNull(m.topArt, m.bottomArt) + MediaKind.entries.mapNotNull { it.get(m) } })
        for (f in kept) if (f !in used) f.delete()
    }

    /** Saves a picture from [source] that the player chose for one screen of [game]: kept there, its hero stays as it is. Null when it isn't a picture. */
    fun saveForScreen(game: Game, data: ByteArray, source: String?): File? {
        val (bytes, ext) = synchronized(decodeLock) { encodeScaled(data, 3840) } ?: return null
        val target = keptFile(game, MediaKind.Hero.dir, ext)
        val tmp = File(target.parentFile, ".${target.name}.part")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) { tmp.delete(); return null }
        noteSource(target, source)
        return target
    }

    /** The files [removeOwn] set aside just now. */
    private val aside: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private const val REMOVED = ".removed"
    private const val ASIDE_MS = 60_000L

    /**
     * Saves a picture the user picked on the device for the art picker, beside the game's other art but in Tandem's
     * own folder (ROMs/tandem/art/games/<system>/<file name>__<time>.<ext>), at up to 3840 px a side, and never as
     * a download, so Clear downloaded media keeps it. Null when [data] isn't a picture.
     */
    fun saveYours(game: Game, data: ByteArray): File? {
        val (bytes, ext) = synchronized(decodeLock) { encodeScaled(data, 3840) } ?: return null
        val dir = ScreenArt.userDir(game).apply { mkdirs() }
        val target = File(dir, "${game.stem}__${System.currentTimeMillis()}.$ext")
        val tmp = File(dir, ".${target.name}.part")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) { tmp.delete(); return null }
        noteSource(target, FROM_DEVICE)
        return target
    }

    /**
     * Saves a picture fetched for a system (SystemArtFetch) as [dir]/[stem].<ext>, scaled to at most [maxPx] on a side
     * (PNG when something in it is see-through, else JPEG) and listed with the other downloads, so Clear downloaded
     * media removes it too. Null when [data] isn't a picture.
     */
    fun saveSystemArt(dir: File, stem: String, data: ByteArray, maxPx: Int): File? {
        val (bytes, ext) = synchronized(decodeLock) { encodeScaled(data, maxPx) } ?: return null
        dir.mkdirs()
        val target = File(dir, "$stem.$ext")
        val tmp = File(dir, ".$stem.$ext.part")
        tmp.writeBytes(bytes)
        dir.listFiles { f -> f.nameWithoutExtension == stem && f.name != target.name && !f.name.startsWith(".") }?.forEach { it.delete() }
        if (!tmp.renameTo(target)) { tmp.delete(); return null }
        record(target)
        return target
    }

    private fun isMp4(d: ByteArray) = d.size > 12 && String(d, 4, 4, Charsets.US_ASCII) == "ftyp"

    /** Matroska / WebM files start with the EBML magic number (Steam trailers from LaunchBox are WebM). */
    private fun isWebm(d: ByteArray) = d.size > 4 && d[0] == 0x1A.toByte() && d[1] == 0x45.toByte() && d[2] == 0xDF.toByte() && d[3] == 0xA3.toByte()

    /**
     * What to keep of a physical-box picture: a box front or spine scan as it is, the front or the spine cut out of
     * a full wraparound scan (back, spine and front in one picture), and nothing when it is neither (a cover offered
     * as a spine). [Cut] gets the decoded picture's size and gives the columns to keep, all of them, or null to drop
     * it. Null for every other kind.
     */
    private fun cutFor(game: Game, kind: MediaKind): Cut? {
        if (!kind.packaging) return null
        val region = ScrapeConfig.settings.regionPref
        val spec = Packaging.of(game.systemIds, region)
        return Cut { w, h ->
            val wrap = spec?.let { Packaging.spineIn(w, h, it) }
            when {
                kind == MediaKind.Spine && Packaging.isSpineShaped(w, h) -> 0 until w
                kind == MediaKind.Spine -> wrap
                // A front: cut from a wraparound, else the scan as it is (unless it is a lone spine).
                wrap != null && spec != null -> Packaging.frontIn(w, h, spec, rightToLeft = region == Region.JP)
                Packaging.isSpineShaped(w, h) -> null
                else -> 0 until w
            }
        }
    }

    private fun interface Cut { fun columns(width: Int, height: Int): IntRange? }

    /**
     * Most pixels a picture is decoded at before it is scaled down (48 MB as ARGB). A 3840 x 2160 picture fits as it
     * is; anything bigger is decoded at half (or a quarter…) its size, so one huge download can never take the app's
     * memory with it.
     */
    internal const val MAX_DECODE_PIXELS = 12L shl 20

    /**
     * The power-of-two inSampleSize for a picture whose kept part is [w] x [h] px, kept at up to [maxPx] a side;
     * [wholeW] is the whole picture's width (it is decoded whole, also when only some of its columns are kept).
     */
    internal fun sampleFor(w: Int, h: Int, maxPx: Int, wholeW: Int = w): Int {
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= maxPx) sample *= 2
        while ((wholeW.toLong() / sample) * (h.toLong() / sample) > MAX_DECODE_PIXELS) sample *= 2
        return sample
    }

    /** [data] as a picture at most [maxPx] on a side, and its ending; null when it isn't one. One at a time, like every other here. */
    internal fun scaled(data: ByteArray, maxPx: Int): Pair<ByteArray, String>? = synchronized(decodeLock) { encodeScaled(data, maxPx) }

    private fun encodeScaled(data: ByteArray, maxPx: Int, cut: Cut? = null): Pair<ByteArray, String>? = try {
        encodeScaledOrThrow(data, maxPx, cut)
    } catch (e: OutOfMemoryError) {
        // A picture too big for the memory left is skipped like a broken one: never the end of the app.
        android.util.Log.w("Tandem", "Picture too big to decode (${data.size} bytes)")
        null
    } catch (e: RuntimeException) {
        // So is one the decoder chokes on.
        android.util.Log.w("Tandem", "Picture would not decode", e)
        null
    }

    private fun encodeScaledOrThrow(data: ByteArray, maxPx: Int, cut: Cut?): Pair<ByteArray, String>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // A wraparound is cut before it is scaled, so the spine keeps the detail the kind's size allows.
        val keep = cut?.let { it.columns(bounds.outWidth, bounds.outHeight) ?: return null }
        val keptW = keep?.let { it.last - it.first + 1 } ?: bounds.outWidth
        val sample = sampleFor(keptW, bounds.outHeight, maxPx, bounds.outWidth)
        val whole = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val decoded = if (keep == null || keptW == bounds.outWidth) whole else {
            val x = (keep.first / sample).coerceIn(0, whole.width - 1)
            val w = (keptW / sample).coerceIn(1, whole.width - x)
            Bitmap.createBitmap(whole, x, 0, w, whole.height).also { if (it !== whole) whole.recycle() }
        }
        val longest = maxOf(decoded.width, decoded.height)
        val bmp = if (longest > maxPx) {
            val f = maxPx.toFloat() / longest
            Bitmap.createScaledBitmap(decoded, (decoded.width * f).toInt().coerceAtLeast(1), (decoded.height * f).toInt().coerceAtLeast(1), true)
                .also { if (it !== decoded) decoded.recycle() }
        } else decoded
        val alpha = bmp.hasAlpha() && hasTransparentPixels(bmp)
        val out = ByteArrayOutputStream()
        bmp.compress(if (alpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 88, out)
        bmp.recycle()
        return out.toByteArray() to (if (alpha) "png" else "jpg")
    }

    /** Many PNGs carry an alpha channel they never use; only keep PNG when something is actually see-through. */
    private fun hasTransparentPixels(b: Bitmap): Boolean {
        val stepX = maxOf(1, b.width / 24)
        val stepY = maxOf(1, b.height / 24)
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                if ((b.getPixel(x, y) ushr 24) < 250) return true
                x += stepX
            }
            y += stepY
        }
        return (b.getPixel(0, 0) ushr 24) < 250 || (b.getPixel(b.width - 1, b.height - 1) ushr 24) < 250
    }

    private fun record(f: File) { downloads?.add(f) }

    /** Where each saved picture came from (a source's name, or [FROM_DEVICE]), for the art picker. */
    private val sources = HashMap<String, String>()
    private var sourcesRead = false
    private fun sourcesFile() = manifest?.let { File(it.parentFile, "media-sources.tsv") }

    /** A picture the user picked on the device, in [sourceOf]. */
    const val FROM_DEVICE = "device"

    /** Remembers that the picture saved at [f] came from [source]. */
    fun noteSource(f: File, source: String?) {
        if (source.isNullOrBlank()) return
        val clean = source.replace('\t', ' ').replace('\n', ' ')
        synchronized(lock) {
            if (sources[f.path] == clean) return
            sources[f.path] = clean
            runCatching { sourcesFile()?.appendText(f.path + "\t" + clean + "\n") }
        }
    }

    /** Where the picture at [path] came from, when Tandem saved it and knows: a source's name, or [FROM_DEVICE]. */
    fun sourceOf(path: String): String? = synchronized(lock) {
        if (!sourcesRead) {
            sourcesRead = true
            runCatching {
                sourcesFile()?.takeIf { it.isFile }?.forEachLine { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) sources[line.substring(0, tab)] = line.substring(tab + 1)
                }
            }
        }
        sources[path]
    }

    /** Files Tandem downloaded that are still there as it left them. */
    fun downloaded(): List<File> = downloads?.files().orEmpty()

    /** Deletes Tandem's downloads, except files in [keep] and those changed since. Returns (files deleted, bytes freed). */
    fun clear(keep: Set<String>): Pair<Int, Long> =
        (downloads?.clear(keep) ?: (0 to 0L)).also { forgetFolders() }

    /** The list itself, for moving what is on it ([ArtMove]). */
    internal val list: DownloadList? get() = downloads

    /** Where Tandem's own settings are. */
    internal fun filesDir(): File? = manifest?.parentFile

    internal fun forgetFolders() = synchronized(listings) { listings.clear() }
}

// ---------------------------------------------------------------------------------------------------------------
// Matching and hashing
// ---------------------------------------------------------------------------------------------------------------

object Match {
    // Made once: a list of pictures puts tens of thousands of names through these.
    private val marks = Regex("\\p{M}+")
    private val nonWord = Regex("[^a-z0-9]+")
    private val tag = Regex("""\(([^)]*)\)""")

    /** "The Legend of Zelda: A Link to the Past (USA)" and "Legend of Zelda, The - A Link to the Past" -> same key. */
    fun key(s: String): String = tokens(s).joinToString(" ")

    fun tokens(s: String): List<String> {
        val plain = Normalizer.normalize(io.github.zahakj.tandem.GameFinder.cleanTitle(s), Normalizer.Form.NFD).replace(marks, "")
        return plain.lowercase().replace("&", " and ").replace(nonWord, " ").trim()
            .split(' ').filter { it.isNotEmpty() && it != "the" }
    }

    /** Dice similarity of the two titles' words, 0..1. */
    fun similarity(a: String, b: String): Float {
        val ta = tokens(a).toSet()
        val tb = tokens(b).toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0f
        return 2f * ta.intersect(tb).size / (ta.size + tb.size)
    }

    /** Region tags in a No-Intro name, e.g. "(USA, Europe)" -> [USA, Europe]. */
    fun tags(name: String): List<String> =
        tag.findAll(name).flatMap { it.groupValues[1].split(',').map(String::trim) }.toList()

    private val languageTag = Regex("""[A-Za-z]{2}(-[A-Za-z]{2})?""")

    /** The language codes a release name lists: "(En,Fr,Pt-BR)" gives En, Fr and Pt-BR. A region's own code ("US", "JP-US") is not one. */
    fun languages(name: String): List<String> =
        tags(name).filter { languageTag.matches(it) && Region.entries.none { r -> r.named(it.substringBefore('-')) } }

    private val junk = setOf("beta", "proto", "demo", "sample", "kiosk", "pirate", "unl", "program", "debug")

    /**
     * Release names, best first for a player whose region is [pref], whose languages are [languages] and whose ROM is
     * [romName]: a beta or prototype last, then the name whose region is closest to [pref] in its chain, then the one
     * in the best language, then one from the ROM's own region, then the one with fewer tags.
     */
    fun ranking(pref: Region, romName: String, languages: List<String> = emptyList()): Ranking<String> {
        val chain = RegionChain.of(pref)
        val rom = tags(romName).map { it.lowercase() }
        return Ranking(
            { name -> if (tags(name).any { tag -> junk.any { tag.lowercase().startsWith(it) } }) 1 else 0 },
            { name -> chain.rankOfTags(tags(name)) },
            { name -> ScrapeLanguages.rankOf(languages(name), languages) },
            { name -> if (tags(name).any { it.lowercase() in rom }) 0 else 1 },
            { name -> tags(name).size },
        )
    }
}

object Hashes {
    /** Games bigger than this aren't hashed: reading gigabytes would take ages and drain the battery. */
    const val MAX_BYTES = 64L shl 20

    data class Result(val crc: String, val md5: String)

    fun of(file: File): Result? {
        if (!file.isFile || file.length() > MAX_BYTES) return null
        return runCatching {
            val crc = CRC32()
            val md5 = MessageDigest.getInstance("MD5")
            file.inputStream().use { input ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    crc.update(buf, 0, n)
                    md5.update(buf, 0, n)
                }
            }
            Result("%08X".format(crc.value), md5.digest().joinToString("") { "%02x".format(it) })
        }.getOrNull()
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Systems (the table is in ScrapePlatforms.kt)
// ---------------------------------------------------------------------------------------------------------------

/** The names a game's system goes by: its id, its art folder names and its ROM folder names. */
val Game.systemIds: List<String> get() =
    (if (io.github.zahakj.tandem.NupFiles.isSwitch2(this)) listOf("switch2") else emptyList()) + listOf(platform.id) + platform.artIds + platform.folders

/**
 * The names a game is looked up by in the lists on the device, best first: its title, the one its file's name gives,
 * then the one inside the file when that was read (GamePictures), for a file named only "0123.nds".
 */
val Game.lookupNames: List<String> get() =
    // An arcade set by its real names; its file's short one would only find another game that happens to be called that.
    ArcadeNames.of(this)?.let { n -> (listOfNotNull(meta.title) + n.names).distinct() } ?: listOfNotNull(title, fileTitle, io.github.zahakj.tandem.GameFinder.cleanTitle(stem), io.github.zahakj.tandem.inside.GamePictures.title(this)).distinct()

/**
 * The name to search for this game by: the title the player gave it, else the one its file has (an arcade set's without
 * what only tells it from the game's other sets). Not a title a scrape filled in: a second scrape, or one on another
 * device, would then search by another name than the first and could end at another game's pictures.
 */
val Game.searchTitle: String get() = meta.title?.takeIf { MetaField.TITLE in meta.lockedFields } ?: ArcadeNames.of(this)?.title ?: fileTitle

/**
 * What [ask] finds by [names], asked in their order until one is sure: a title of two words or more whose find is
 * [near] it. A name of one word (an arcade set's "1941", a file called "smb3") says too little, and so does a find that
 * only looks like the name: that one is kept while the next names are tried, and the nearest wins, a longer name's on a
 * tie. So a file's odd name never ends worse than the title Tandem knows.
 */
internal inline fun <T : Any> byNames(names: List<String>, ask: (String) -> T?, near: (String, T) -> Float = { _, _ -> 1f }): T? {
    var held: Triple<T, Float, Int>? = null
    for (n in names) {
        val found = ask(n) ?: continue
        val score = near(n, found)
        val words = Match.tokens(n).size
        if (score >= SURE && words > 1) return found
        if (held == null || score > held.second || (score == held.second && words > held.third)) held = Triple(found, score, words)
    }
    return held?.first
}

/** How near a find must be to its name to look no further. */
internal const val SURE = 0.9f

/**
 * [searchTitle], then what to try when that isn't sure ([byNames]): [found] (the name another source gave) and the title
 * it has. A title the player gave is the only one.
 */
fun Game.searchTitles(found: String? = null): List<String> =
    if (MetaField.TITLE in meta.lockedFields && meta.title != null) listOf(searchTitle)
    else listOfNotNull(searchTitle, found, meta.title, io.github.zahakj.tandem.inside.GamePictures.title(this)).filter { it.isNotBlank() }.distinct().take(3)

/**
 * The LaunchBox query for [g] by [titles]: on its own platform (Nintendo Switch 2 for a Switch 2 game), with its
 * system's as the fallback when nothing matches there; only platforms [has] says the index holds.
 */
internal fun lbQuery(g: Game, titles: List<String>, has: (String) -> Boolean = { true }, hack: HackName? = HackName.of(g)): LbQuery? {
    val all = ScrapeSystems.launchBoxAll(g.systemIds).filter(has)
    val arcade = ArcadeNames.of(g)
    return all.firstOrNull()?.let { LbQuery(g.key, it, titles, all.drop(1), arcade?.parents.orEmpty(), numbers = arcade != null, own = hack?.first.orEmpty(), later = hack?.later.orEmpty(), words = hack?.words.orEmpty()) }
}

fun ScrapeSystems.libretro(g: Game): String? = libretro(g.systemIds)
fun ScrapeSystems.screenScraper(g: Game): Int? = screenScraper(g.systemIds)
fun ScrapeSystems.launchBox(g: Game): String? = launchBox(g.systemIds)
fun ScrapeSystems.igdb(g: Game): Int? = igdb(g.systemIds)

/**
 * [g]'s product code: from its shortcut ("[ps4_title_id] CUSA04943"; only tiny files are read, never a ROM) or a file
 * name that is the code itself. Null for games without one.
 */
fun ScrapeSystems.serial(g: Game): String? {
    val f = g.file
    val line = if (f.isFile && f.length() in 1..1024) io.github.zahakj.tandem.GameFiles.firstLine(f) else null
    return serial(line) ?: serial(g.stem)
}

// ---------------------------------------------------------------------------------------------------------------
// Sources
// ---------------------------------------------------------------------------------------------------------------

/**
 * A picture or clip some source offers for a game. [rank] is how close its region is to the one asked for
 * ([RegionChain.rankOf]), null when the source has no regions; [languageRank] is how well its language fits
 * ([ScrapeLanguages.rankOf]).
 */
data class Candidate(
    val kind: MediaKind, val source: String, val url: String, val thumb: String, val note: String = "",
    val rank: Int? = null, val languageRank: Int = 0,
    /** Its size (or its thumbnail's: only the proportions count), 0 when not known. */
    val width: Int = 0, val height: Int = 0,
    /** It has the cover style asked for ([CoverStyle]). */
    val styled: Boolean = false,
) {
    companion object {
        /**
         * [all] as a scrape would choose: with a [shape] chosen, the ones of that shape first, then the ones of unknown
         * shape, then the rest; then the ones of the style asked for. After that the best region, then the best
         * language, equals staying as they came; with [inOrder] a source's place in [order] (the player's own) comes
         * before the region.
         */
        fun ordered(
            all: List<Candidate>, chain: RegionChain, shape: CoverShape = CoverShape.Box,
            order: List<ScrapeSource> = ScrapeSource.defaultOrder, inOrder: Boolean = false,
        ): List<Candidate> {
            val place = Ranking.positionIn(order) { c: Candidate -> ScrapeSource.named(c.source) }
            return Ranking<Candidate>(
                { if (shape == CoverShape.Box || shape.fits(it.width, it.height)) 0 else if (it.width == 0) 1 else 2 },
                { if (it.styled) 0 else 1 },
                { if (inOrder) place(it) else 0 },
                { it.rank ?: chain.neutral }, { it.languageRank },
            ).order(all)
        }
    }
}

/** libretro-thumbnails: free, no account. Pictures only (box, title screen, gameplay). */
class Libretro(private val cacheDir: File, private val languages: List<String> = emptyList()) {
    // Named_Boxarts are scans of the real boxes' fronts, so they also serve as the Shelf's physical box fronts.
    private val folder = mapOf(
        MediaKind.Box to "Named_Boxarts", MediaKind.Front to "Named_Boxarts", MediaKind.Title to "Named_Titles", MediaKind.Gameplay to "Named_Snaps",
    )
    /** The lists (by [index]'s key) that couldn't be read for a reason that passes: no connection, a busy host. */
    private val unread = ConcurrentHashMap.newKeySet<String>()

    /** True when the list [game]'s [kind] would come from couldn't be read in this run, so nothing found says nothing. */
    fun unread(game: Game, kind: MediaKind): Boolean = ScrapeSystems.libretroAll(game.systemIds).any { "$it/${folder[kind]}" in unread }

    private val indexes = PictureListCache { key -> cacheFile(key.substringBeforeLast('/'), key.substringAfterLast('/')).isFile }
    /** Which host each list came from: its pictures are fetched from there. */
    private val hosts = ConcurrentHashMap<String, LibretroHost>()
    /** The other folders of an answer that listed them all, until they are asked for; only those the disk had no room for. */
    private val listings = ConcurrentHashMap<String, LibretroListing>()
    private val locks = ConcurrentHashMap<String, Any>()

    fun supports(kind: MediaKind) = kind in folder

    private val NOT_IN_NAMES = Regex("""[&*/:`<>?\\|"]""")

    /** libretro's file-name rule: these characters become underscores. */
    private fun sanitize(name: String) = name.replace(NOT_IN_NAMES, "_")

    /** From the host that listed the system: its pictures are fetched from where its names were read. */
    private fun url(system: String, kind: MediaKind, name: String): String {
        val host = hosts["$system/${folder[kind]}"] ?: LibretroHost.Server
        return host.url(system, folder.getValue(kind), name)
    }

    // The lists in "libretro" lacked the pictures GitHub has marked as programs, most of MAME's: read again.
    private fun cacheFile(system: String, folderName: String) = File(cacheDir, "libretro-2/${"$system/$folderName".replace('/', '_')}.txt")

    /** False when it couldn't be written. */
    private fun save(system: String, folderName: String, listing: LibretroListing): Boolean =
        // Through a temporary file: a scrape and Find art can both be reading it.
        runCatching {
            val cache = cacheFile(system, folderName)
            if (cache.parentFile?.mkdirs() == true) File(cacheDir, "libretro").deleteRecursively()
            val tmp = File(cache.path + ".${Thread.currentThread().id}.tmp")
            tmp.writeText(listing.serialize())
            tmp.renameTo(cache).also { if (!it) tmp.delete() }
        }.getOrDefault(false)

    /** The list kept on the device, for a week; one [old]er when no host answers. An empty one is a folder without pictures. */
    private fun cached(system: String, folderName: String, old: Boolean = false): LibretroListing? {
        val cache = cacheFile(system, folderName)
        if (!cache.isFile || (!old && System.currentTimeMillis() - cache.lastModified() >= 7 * 86_400_000L)) return null
        return LibretroListing.parse(cache.readLines())
    }

    private fun listedByServer(system: String, folderName: String): LibretroListing? = runCatching {
        LibretroListing.fromServerPage(Net.text("https://thumbnails.libretro.com/${Net.enc(system)}/$folderName/"))
            .takeIf { it.isNotEmpty() }?.let { LibretroListing(LibretroHost.Server, it) }
    }.onFailure { if (passing(it)) unread += "$system/$folderName" }.getOrNull()

    /**
     * One answer lists every folder of the system's repository, so each folder's list is saved from it. GitHub gives an
     * address 60 such answers an hour without an account: once it refuses, it is left alone for an hour.
     */
    private fun listedByGitHub(system: String, folderName: String): LibretroListing? = if (System.currentTimeMillis() < LibretroHost.gitHubRetryAt) { unread += "$system/$folderName"; null } else runCatching {
        // Through a file, read piece by piece: a system's answer is some 10 MB, held twice over as bytes and as text.
        val answer = File(cacheDir, "libretro-tree.${System.nanoTime()}.tmp")
        var whole = false
        val found = try {
            Net.toFile(LibretroHost.treeUrl(system), answer, 32 shl 20, mapOf("Accept" to "application/vnd.github+json"))
            whole = LibretroListing.isWhole(answer)
            answer.bufferedReader().use { LibretroListing.fromGitHubTree(it, folder.values.toSet()) }
        } finally { answer.delete() }
        for ((name, names) in found) {
            // A folder without pictures is kept too, or every scrape would fetch the whole answer again for it.
            if (names.isEmpty() && !whole) continue
            val listing = LibretroListing(LibretroHost.GitHub, names)
            if (!save(system, name, listing) || name == folderName) listings["$system/$name"] = listing
        }
        listings["$system/$folderName"]
    }.onFailure {
        if (LibretroHost.refused(it) || passing(it)) unread += "$system/$folderName"
        if (LibretroHost.refused(it)) LibretroHost.gitHubRetryAt = System.currentTimeMillis() + 3_600_000L
    }.getOrNull()

    /**
     * Every picture of this kind for a system: from the disk cache (a week), else the server's file listing, else
     * GitHub's when the server lists nothing for it.
     */
    private fun index(system: String, kind: MediaKind): PictureNames? {
        val folderName = folder.getValue(kind)
        val key = "$system/$folderName"
        indexes[key]?.let { return it.index }
        // Held for the whole fetch, so workers starting together download each listing only once. One lock per system:
        // games of another go on meanwhile.
        synchronized(locks.getOrPut(system) { Any() }) {
            indexes[key]?.let { return it.index }
            reading.incrementAndGet()
            try {
                val listing = listings.remove(key) ?: cached(system, folderName)
                    ?: listedByServer(system, folderName)?.also { save(system, folderName, it) }
                    ?: listedByGitHub(system, folderName)?.also { listings.remove(key) }
                    ?: cached(system, folderName, old = true)
                if (listing != null) unread -= key
                if (listing != null) hosts[key] = listing.host
                return listing?.let { PictureNames(it.names) }.also { indexes[key] = PictureListCache.Known(it) }
            } finally {
                reading.decrementAndGet()
            }
        }
    }

    companion object {
        private val reading = AtomicInteger()

        /** The [n] names with the highest scores; equal scores go by name, the same on every device. */
        internal fun closest(scored: List<Pair<String, Float>>, n: Int): List<String> =
            scored.sortedWith(compareByDescending<Pair<String, Float>> { it.second }.thenBy { it.first }).take(n).map { it.first }

        /** Whether a system's list of pictures is being fetched or read now: games wait for it, and the scrape says so. */
        val readingLists: Boolean get() = reading.get() > 0
    }

    /** Best-matching picture names for [game], best first, and the list they are from: exact file name, same title, then close titles. */
    private fun matches(game: Game, kind: MediaKind, pref: Region, limit: Int = 1): Pair<String, List<String>>? {
        val systems = ScrapeSystems.libretroAll(game.systemIds)
        val own = systems.firstOrNull() ?: return null
        val arcade = ArcadeNames.of(game)
        // Without the listing, guess the exact file name for a scrape, but offer nothing unverified in the chooser. An
        // arcade set's file is never named like its picture: no guess.
        if (index(own, kind) == null && systems.size == 1) return if (limit == 1 && arcade == null) own to listOf(sanitize(game.stem)) else null
        // The same title on any of the lists before a close one on the first.
        for (close in listOf(false, true)) for (system in systems) {
            val found = index(system, kind)?.let { matches(it, game, arcade, pref, limit, close) }.orEmpty()
            if (found.isNotEmpty()) return system to found
        }
        return null
    }

    private fun matches(index: PictureNames, game: Game, arcade: ArcadeNames.Name?, pref: Region, limit: Int, close: Boolean): List<String> {
        // An arcade set's picture is named by its whole title, version and all: "Aero Fighters 2 _ Sonic Wings 2 (World)".
        val whole = if (arcade == null) listOf(sanitize(game.stem)) else arcade.names.map(::sanitize)
        val same = whole.firstOrNull { it in index }
        if (limit == 1 && same != null) return listOf(same)
        fun of(titles: List<String>) = titles.flatMap { index.titled(Match.key(it)) }.distinct()
        val titles = if (arcade == null) listOf(game.title, game.fileTitle).distinct() else (listOfNotNull(game.meta.title) + arcade.names).distinct()
        val exact = of(titles).ifEmpty { arcade?.let { of(it.parents) }.orEmpty() }
            // The name inside the game's file, only when its own finds nothing.
            .ifEmpty { io.github.zahakj.tandem.inside.GamePictures.title(game)?.let { index.titled(Match.key(it)) }.orEmpty() }
        val pool = exact.ifEmpty {
            if (!close) return@ifEmpty emptyList()
            val scored = LinkedHashMap<String, Float>()
            for (t in titles) {
                val words = Match.tokens(t).toSet()
                if (words.isEmpty()) continue
                for ((name, s) in index.near(words, 0.8f)) {
                    // A sequel's number makes it another game; arcade lists are full of them.
                    if (arcade != null && words.filter { w -> w.any(Char::isDigit) }.toSet() != Match.tokens(name).filter { w -> w.any(Char::isDigit) }.toSet()) continue
                    if (s > (scored[name] ?: 0f)) scored[name] = s
                }
            }
            closest(scored.map { it.key to it.value }, 12)
        }
        val ranked = Match.ranking(pref, arcade?.names?.first() ?: game.file.name, languages).order(pool)
        return (if (same != null) listOf(same) + ranked.filter { it != same } else ranked).take(limit)
    }

    /** True when the server lists a picture called [name] (the setup screen's Test button). */
    fun listed(system: String, kind: MediaKind, name: String): Boolean = index(system, kind)?.contains(name) == true

    /**
     * The address of the best listed picture for [game], never a guess (the Discord status's cover, see Covers.kt).
     * Null when nothing matches; throws when the server's listing can't be read, so a failed lookup isn't a miss.
     */
    fun listedUrl(game: Game, kind: MediaKind, pref: Region): String? {
        val systems = ScrapeSystems.libretroAll(game.systemIds).ifEmpty { return null }
        if (systems.all { index(it, kind) == null }) throw IOException("libretro listing unavailable")
        return find(game, kind, pref)
    }

    fun find(game: Game, kind: MediaKind, pref: Region): String? {
        val (system, names) = matches(game, kind, pref) ?: return null
        return names.firstOrNull()?.let { url(system, kind, it) }
    }

    /** [find], with how close the picture's region tags are to [pref]. */
    fun findRanked(game: Game, kind: MediaKind, pref: Region): RankedUrl? {
        val (system, names) = matches(game, kind, pref) ?: return null
        val name = names.firstOrNull() ?: return null
        return Match.tags(name).let {
            RankedUrl(url(system, kind, name), RegionChain.of(pref).rankOfTags(it), it.joinToString(","), ScrapeLanguages.rankOf(Match.languages(name), languages))
        }
    }

    fun candidates(game: Game, kind: MediaKind, pref: Region): List<Candidate> {
        val (system, names) = matches(game, kind, pref, limit = 4) ?: return emptyList()
        return names.map { n ->
            val u = url(system, kind, n)
            val tags = Match.tags(n)
            Candidate(kind, "libretro", u, u, tags.joinToString(", "), RegionChain.of(pref).rankOfTags(tags), ScrapeLanguages.rankOf(Match.languages(n), languages))
        }
    }
}

/** What ScreenScraper knows about a game. */
data class SsGame(
    val name: String?,
    val description: String?,
    val genres: List<String>,
    val developer: String?,
    val publisher: String?,
    val year: Int?,
    val players: String?,
    val rating: Float?,
    /** (type, region, url, format, size) */
    val media: List<SsMedia>,
)

data class SsMedia(val type: String, val region: String, val url: String, val format: String, val size: Long)

/** Thrown when ScreenScraper can't be used for the rest of this run (quota, bad login, closed API). */
class SourceDown(
    message: String,
    /** It may answer again later by itself (a quota, a closed API), unlike a refused key. */
    val passing: Boolean = false,
    /** When the account's limit is used up: until when asking again is no use. 0 for anything else. */
    val until: Long = 0,
) : Exception(message)

/** ScreenScraper API v2, with the user's own account and developer credentials. */
class ScreenScraper(private val s: ScrapeSettings, private val base: String = "https://api.screenscraper.fr/api2") {

    private fun auth(): String = buildString {
        append("devid=").append(Net.enc(s.ssDevId)).append("&devpassword=").append(Net.enc(s.ssDevPassword))
        append("&softname=Tandem&output=json")
        if (s.ssUser.isNotBlank()) append("&ssid=").append(Net.enc(s.ssUser)).append("&sspassword=").append(Net.enc(s.ssPassword))
    }

    /** Checks the sign-in and returns how many requests at once the account may make. */
    fun signIn(): Int {
        if (s.ssUser.isBlank()) return 1
        val o = call("$base/ssuserInfos.php?${auth()}")
        val user = o.optJSONObject("response")?.optJSONObject("ssuser") ?: throw SourceDown(Tx.s(R.string.scrape_down_ss_login))
        return user.optString("maxthreads").toIntOrNull()?.coerceIn(1, 4) ?: 1
    }

    /** Looks a game up by hash and file name, then by title. Null when ScreenScraper doesn't know it. */
    internal fun lookup(game: Game, hash: Hashes.Result?, langs: List<String>, region: Region, titles: List<String> = game.searchTitles(), hack: HackName? = null): SsGame? {
        val system = ScrapeSystems.screenScraper(game) ?: return null
        // A shortcut holding a title id (a PS4 game's "[ps4_title_id] CUSA04943") is matched by that id too.
        val serial = ScrapeSystems.serial(game)
        val q = buildString {
            append("$base/jeuInfos.php?").append(auth()).append("&romtype=rom")
            append("&systemeid=$system")
            append("&romnom=").append(Net.enc(game.file.name))
            append("&romtaille=").append(game.remote?.size?.coerceAtLeast(0) ?: game.file.length())
            if (hash != null) append("&crc=${hash.crc}&md5=${hash.md5}")
            if (serial != null) append("&serialnum=").append(Net.enc(serial))
        }
        val jeu = try {
            call(q).optJSONObject("response")?.optJSONObject("jeu")
        } catch (e: HttpError) {
            if (e.code == 404) null else throw e
        }
        // A name match can come back on another system (a new Star Fox found the 1993 SNES game): not this game.
        val same = jeu?.takeIf { onSystem(it, system) }
        fun usual() = same ?: byNames(titles, { search(it, system) })
        // The file itself may be known, as the hack: then nothing else is asked.
        val found = if (hack == null || (same != null && named(same).any(hack::fits))) usual()
            else hack.seek({ j -> named(j).let { all -> all.firstOrNull(hack::fits) ?: all.firstOrNull() } }, { search(it, system) }, ::usual)
        return parse(found ?: return null, langs, region)
    }

    /** A title search on one system (used by the setup screen's Test button). */
    fun findByTitle(title: String, system: Int, langs: List<String>, region: Region): SsGame? =
        search(title, system)?.let { parse(it, langs, region) }

    private fun search(title: String, system: Int): JSONObject? {
        val q = "$base/jeuRecherche.php?${auth()}&recherche=${Net.enc(title)}" + "&systemeid=$system"
        val list = try {
            call(q).optJSONObject("response")?.optJSONArray("jeux")
        } catch (e: HttpError) {
            if (e.code == 404) null else throw e
        } ?: return null
        for (i in 0 until list.length()) {
            val j = list.optJSONObject(i)?.takeIf { onSystem(it, system) } ?: continue
            if (named(j).any { Match.similarity(it, title) >= 0.75f }) return j
        }
        return null
    }

    private fun named(jeu: JSONObject): List<String> = jeu.optJSONArray("noms").objects().mapNotNull { it.optString("text").takeIf(String::isNotBlank) }

    /** False when [jeu] is on a system Tandem knows other than [system]; one it doesn't know may be a newer sibling. */
    private fun onSystem(jeu: JSONObject, system: Int): Boolean {
        val id = jeu.optJSONObject("systeme")?.optString("id")?.toIntOrNull() ?: return true
        return id == system || id !in ScrapeSystems.screenScraperIds
    }

    /** Every system ScreenScraper knows, with its media (systemesListe), as JSON text for SystemArt.ssSystems. */
    fun systemsJson(): String = call("$base/systemesListe.php?${auth()}", maxBytes = 40 shl 20).toString()

    /** It doesn't say when the day's limit starts anew, so it is left alone for an hour at a time. */
    private val LIMIT_MS = 60 * 60_000L

    private fun call(url: String, maxBytes: Int = 8 shl 20): JSONObject {
        var wait = 1500L
        repeat(4) { attempt ->
            try {
                return JSONObject(String(Net.bytes(url, maxBytes = maxBytes)))
            } catch (e: HttpError) {
                when (e.code) {
                    429 -> if (attempt < 3) { Thread.sleep(wait); wait *= 2 } else throw e
                    430 -> throw SourceDown(Tx.s(R.string.scrape_down_ss_quota), passing = true, until = System.currentTimeMillis() + LIMIT_MS)
                    431 -> throw SourceDown(Tx.s(R.string.scrape_down_ss_unknown), until = System.currentTimeMillis() + LIMIT_MS)
                    401, 423 -> throw SourceDown(Tx.s(R.string.scrape_down_ss_closed), passing = true)
                    403 -> throw SourceDown(Tx.s(R.string.scrape_down_ss_dev))
                    426 -> throw SourceDown(Tx.s(R.string.scrape_down_ss_version))
                    else -> throw e
                }
            } catch (e: org.json.JSONException) {
                throw IOException("ScreenScraper sent something unexpected")
            }
        }
        throw IOException("ScreenScraper is busy")
    }

    private fun parse(j: JSONObject, langs: List<String>, region: Region): SsGame {
        val regions = regionOrder(RegionChain.of(region))
        val byRegion = Ranking<JSONObject>(Ranking.positionIn(regions) { it.optString("region") })
        fun textByRegion(arr: JSONArray?): String? = byRegion.best(arr.objects())?.optString("text")
        fun byLang(arr: JSONArray?): String? {
            return ScrapeLanguages.pick(arr.objects(), langs, { it.optString("langue") }, { it.optString("text") })
        }
        val genres = j.optJSONArray("genres").objects().let { all ->
            all.filter { it.optString("principale") == "1" }.ifEmpty { all }
        }.mapNotNull { byLang(it.optJSONArray("noms")) }.distinct().take(3)
        val media = j.optJSONArray("medias").objects().mapNotNull { m ->
            val url = m.optString("url").takeIf { it.startsWith("http") } ?: return@mapNotNull null
            SsMedia(m.optString("type"), m.optString("region"), url, m.optString("format"), m.optString("size").toLongOrNull() ?: 0L)
        }
        return SsGame(
            name = textByRegion(j.optJSONArray("noms"))?.trim()?.takeIf(String::isNotEmpty),
            description = byLang(j.optJSONArray("synopsis")),
            genres = genres,
            developer = j.optJSONObject("developpeur")?.optString("text")?.trim()?.takeIf(String::isNotEmpty),
            publisher = j.optJSONObject("editeur")?.optString("text")?.trim()?.takeIf(String::isNotEmpty),
            year = textByRegion(j.optJSONArray("dates"))?.take(4)?.toIntOrNull(),
            players = j.optJSONObject("joueurs")?.optString("text")?.trim()?.takeIf { it.isNotEmpty() && it != "0" },
            rating = j.optJSONObject("note")?.optString("text")?.toFloatOrNull()?.let { (it / 20f).coerceIn(0f, 1f) },
            media = media,
        )
    }

    companion object {
        /** ScreenScraper media types for each kind, best first. */
        fun types(kind: MediaKind) = when (kind) {
            MediaKind.Box -> listOf("box-2D")
            MediaKind.Hero -> listOf("fanart")
            MediaKind.Logo -> listOf("wheel-hd", "wheel")
            MediaKind.Title -> listOf("sstitle")
            MediaKind.Gameplay -> listOf("ss")
            MediaKind.Video -> listOf("video-normalized", "video")
            // The physical box: its front scan, its spine scan, or the full wraparound ("box-texture") to cut them from.
            MediaKind.Front -> listOf("box-2D", "box-texture")
            MediaKind.Spine -> listOf("box-2D-side", "box-texture")
        }

        /**
         * The region codes to take a text or picture from, best first: the chain's, with ScreenScraper's own "ss" (its
         * screenshots) at the neutral place when the chain has one, else just before Japan, or last when Japan is the
         * region asked for.
         */
        fun regionOrder(chain: RegionChain): List<String> {
            val at = chain.neutralIndex ?: chain.codes.indexOf(Region.JP.code).takeIf { it > 0 } ?: chain.codes.size
            return chain.codes.take(at) + "ss" + chain.codes.drop(at)
        }

        /** How close ScreenScraper's region [code] is to the chain's first; its own "ss" says nothing about a region. */
        fun rankOf(code: String, chain: RegionChain): Int = if (code == "ss") chain.neutral else chain.rankOfCode(code)

        fun pick(g: SsGame, kind: MediaKind, region: Region): SsMedia? {
            val chain = RegionChain.of(region)
            // A picture with no region sits with ScreenScraper's own "ss" when the chain gives them a place, else last.
            val order = if (chain.neutralIndex != null) regionOrder(chain).flatMap { if (it == "ss") listOf(it, "") else listOf(it) } else regionOrder(chain) + ""
            val byRegion = Ranking<SsMedia>(Ranking.positionIn(order) { it.region })
            return types(kind).firstNotNullOfOrNull { t -> byRegion.best(g.media.filter { it.type == t }) }
        }

        /** The pictures to offer, best first: by type, then by how close their region is to [region]'s chain, as [pick] ranks them. */
        fun candidates(g: SsGame, kind: MediaKind, region: Region): List<Candidate> {
            val types = when (kind) {
                MediaKind.Hero -> listOf("fanart", "sstitle", "ss")
                else -> types(kind)
            }
            val chain = RegionChain.of(region)
            val ordered = Ranking<SsMedia>({ types.indexOf(it.type) }, { rankOf(it.region, chain) }).order(g.media.filter { it.type in types })
            return ordered.distinctBy { it.url }.take(12).map {
                Candidate(kind, "ScreenScraper", it.url, it.url + "&maxwidth=320", listOf(it.type, it.region.uppercase()).filter(String::isNotBlank).joinToString(" · "), rankOf(it.region, chain))
            }
        }
    }
}

/** SteamGridDB with the user's API key: box grids, heroes and logos. */
class SteamGridDb(key: String, private val base: String = "https://www.steamgriddb.com/api/v2") {
    private val headers = mapOf("Authorization" to "Bearer $key")

    /** The answer's list. Asked too fast it waits and asks again, twice; busy still, that is a failure, not "no pictures". */
    private fun get(path: String, tries: Int = 3): List<JsonObject> = try {
        ((Json.parseToJsonElement(Net.text(base + path, headers)) as? JsonObject)?.get("data") as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    } catch (e: kotlinx.serialization.SerializationException) {
        throw IOException("SteamGridDB sent something unexpected")
    } catch (e: HttpError) {
        when (e.code) {
            401, 403 -> throw SourceDown(Tx.s(R.string.scrape_down_sgdb_key))
            404 -> emptyList()
            429 -> {
                if (tries <= 1) throw e
                Thread.sleep((e.retryAfter?.toLongOrNull() ?: 2).coerceIn(1, 15) * 1000)
                get(path, tries - 1)
            }
            else -> throw e
        }
    }

    private fun JsonObject.text(field: String): String = (get(field) as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.int(field: String): Int? = (get(field) as? JsonPrimitive)?.intOrNull

    /** SteamGridDB's id for [game], when its name search finds a close match. */
    fun gameId(game: Game): Int? = find(game.searchTitle)?.first

    /** [find] by the first of [names] that is sure ([byNames]). */
    fun find(names: List<String>): Pair<Int, String>? = byNames(names, ::find) { n, (_, name) -> Match.similarity(name, n) }

    /** The same, a [hack] by its own names first. */
    internal fun find(names: List<String>, hack: HackName?): Pair<Int, String>? =
        if (hack == null) find(names) else hack.seek({ it.second }, ::find) { find(names) }

    /** SteamGridDB's (id, name) for the closest title, when its name search finds a close match. */
    fun find(title: String): Pair<Int, String>? {
        val hits = get("/search/autocomplete/${Net.enc(io.github.zahakj.tandem.GameFinder.cleanTitle(title))}")
        // Two games of one name: the one listed first at SteamGridDB, not the one its answer happens to begin with.
        return hits.minWithOrNull(compareBy({ -Match.similarity(it.text("name"), title) }, { it.int("id") ?: Int.MAX_VALUE }))
            ?.takeIf { Match.similarity(it.text("name"), title) >= 0.6f }?.let { (it.int("id") ?: 0) to it.text("name") }
    }

    /**
     * Box grids (square first, then the tall ones; the tall ones first for a system whose box is a tall case,
     * [portrait]), heroes and logos for [id], in the order of [langs] and then the sharpest first ([ranked]). With
     * [only] a shape, only the grids of that shape. With a [style] the grids that have it come before all others.
     */
    fun candidates(
        id: Int, kind: MediaKind, langs: List<String>, portrait: Boolean = false, only: CoverShape = CoverShape.Box, style: CoverStyle = CoverStyle.Any,
    ): List<Candidate> {
        val wanted = style.api?.takeIf { kind == MediaKind.Box }
        val square = "/grids/game/$id?dimensions=1024x1024,512x512&types=static&nsfw=false&humor=false"
        val tall = "/grids/game/$id?dimensions=660x930,600x900,342x482&types=static&nsfw=false&humor=false"
        val paths = when (kind) {
            MediaKind.Box -> when {
                only == CoverShape.Square -> listOf(square)
                only == CoverShape.Tall -> listOf(tall)
                portrait -> listOf(tall, square)
                else -> listOf(square, tall)
            }
            MediaKind.Hero -> listOf("/heroes/game/$id?types=static&nsfw=false&humor=false")
            MediaKind.Logo -> listOf("/logos/game/$id?types=static&nsfw=false&humor=false")
            else -> return emptyList()
        }
        return paths.flatMap { p ->
            var list = get(p)
            // It lists the $PAGE with the most votes: one of the style may be further down.
            if (wanted != null && list.size >= PAGE && list.none { it.text("style") == wanted }) list = get("$p&styles=$wanted") + list
            ranked(kind, list.mapNotNull { o ->
                val url = o.text("url").takeIf { it.startsWith("http") } ?: return@mapNotNull null
                Image(url, o.text("thumb").ifBlank { url }, o.int("width") ?: 0, o.int("height") ?: 0, o.text("language"), o.int("score"), o.int("id") ?: 0, wanted != null && o.text("style") == wanted)
            }, langs)
        }.sortedBy { if (it.styled) 0 else 1 }.take(16).map {
            Candidate(
                kind, "SteamGridDB", it.url, it.thumb, listOf("${it.width}×${it.height}", it.language).filter(String::isNotBlank).joinToString(" · "),
                languageRank = ScrapeLanguages.rankOf(listOfNotNull(it.language.takeIf(String::isNotBlank)), langs),
                width = it.width, height = it.height, styled = it.styled,
            )
        }
    }

    /** One picture SteamGridDB lists, with the size it gives, the language of the text in it ("" for none), its votes and number, and whether it has the style asked for. */
    data class Image(
        val url: String, val thumb: String, val width: Int, val height: Int, val language: String = "", val score: Int? = null, val id: Int = 0, val styled: Boolean = false,
    )

    companion object {
        /** The most pictures one answer lists. */
        private const val PAGE = 50

        fun supports(kind: MediaKind) = kind == MediaKind.Box || kind == MediaKind.Hero || kind == MediaKind.Logo

        /**
         * [images] (in SteamGridDB's own order, its votes) by the place of their language in [langs], then with the
         * bigger ones first: a 3840 x 1240 hero before a 1920 x 620 one, a 1024 grid before a 512. Sizes at or past what
         * Tandem keeps of [kind] ([MediaKind.maxPx]) count as the same, so among pictures that are all big enough the
         * votes still decide. A picture in a language outside [langs] comes last but is still offered: one in another
         * language beats none. Pictures with the same votes go by their number, oldest first, so two devices asking on
         * the same day never get them in another order.
         */
        fun ranked(kind: MediaKind, images: List<Image>, langs: List<String> = emptyList()): List<Image> {
            val voted = images.all { it.score != null }
            return Ranking<Image>(
                { ScrapeLanguages.rankOf(listOfNotNull(it.language.takeIf(String::isNotBlank)), langs) },
                { -minOf(maxOf(it.width, it.height), kind.maxPx) },
                { if (voted) -it.score!! else 0 }, { if (voted) it.id else 0 },
            ).order(images)
        }
    }
}

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
