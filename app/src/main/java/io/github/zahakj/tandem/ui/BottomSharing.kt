package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomShare
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.BuiltInLooks
import io.github.zahakj.tandem.bottom.LookDials
import io.github.zahakj.tandem.bottom.LookRef
import io.github.zahakj.tandem.bottom.Offer
import io.github.zahakj.tandem.bottom.Motion
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.OwnKinds
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnMove
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.OwnTheme
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.PageEdit
import io.github.zahakj.tandem.bottom.PictureCut
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.bottom.Squares
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.data.Backups
import io.github.zahakj.tandem.data.GifFrames
import io.github.zahakj.tandem.data.ImageSniff
import io.github.zahakj.tandem.data.LookFile
import io.github.zahakj.tandem.data.LookFileException
import io.github.zahakj.tandem.data.LookManifest
import io.github.zahakj.tandem.data.LookPart
import io.github.zahakj.tandem.data.LookProblem
import io.github.zahakj.tandem.data.WebpAnim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.json.JSONObject
import java.io.File

/**
 * What the bottom screen shows during a game, passed on and taken in: a setup, a look or a piece as one `.tandem`
 * file (bottom/BottomShare.kt says what is in it; ui/LookShare.kt has the ways out and in, the same as for a look of
 * the home). The screens are in ui/BottomShareScreens.kt.
 */
internal object BottomSharing {
    private const val TAG = "Tandem"
    internal const val PREFS = "look_share"

    // ---- out ----

    /** Something to pass on. [setup] is what it is drawn on: the setup itself, one with the look, or for a [piece] or a [move] the one in use. */
    class Thing(val holds: String, val name: String, val setup: Setup, val piece: OwnPiece? = null, val move: OwnMove? = null) {
        /** The id its gallery page is remembered by. */
        val id: String get() = piece?.id ?: move?.id ?: if (holds == BottomShare.HOLDS_LOOK) setup.look?.theme.orEmpty() else setup.id
        /** The look of a setup alone. */
        val look: Thing get() = Thing(BottomShare.HOLDS_LOOK, setup.look?.theme?.let { BottomStore.theme(it) }?.name ?: name, setup.copy(id = "look", pages = null, motion = null))
    }

    /** What the Share panel is about; null: it is closed. */
    var thing by mutableStateOf<Thing?>(null)
        private set

    fun open(t: Thing) { FocusMemory.forget(ROUTE); thing = t }
    fun close() { thing = null; LookQr.link = null; Nav.focusTick++ }
    const val ROUTE = "bottomshare"

    fun setup(s: Setup) = Thing(BottomShare.HOLDS_SETUP, InGameStudio.name(s), s)
    fun look(t: OwnTheme) = Thing(BottomShare.HOLDS_LOOK, t.name ?: Tx.s(R.string.bottom_look_mine), Setup(id = "look", look = LookRef(t.id), background = t.background))
    fun piece(p: OwnPiece, on: Setup) = Thing(BottomShare.HOLDS_PIECE, ownTitle(p), on, p)
    fun move(m: OwnMove, on: Setup) = Thing(BottomShare.HOLDS_MOVE, m.name ?: Tx.s(R.string.bottom_move_mine), on, move = m)

    /** The part of the file that says it all, with what it was made from left as it is. */
    fun pack(ctx: Context, t: Thing, name: String = t.name): BottomShare.Packed {
        var setup = t.setup
        var made: OwnTheme? = null
        val ref = setup.look ?: LookRef()
        val own = BottomStore.theme(ref.theme)?.takeIf { BuiltInLooks.of(it.id) == null }
        // A look that follows the home's theme takes its colours along: elsewhere the home wears something else.
        val follows = (LookDials.values(own, ref.over)[LookDials.BASE] ?: ref.theme).let { it == BottomIds.THEME_HOME || BuiltInThemes.list.none { b -> "tandem/" + b.id == it } && BuiltInLooks.of(it) == null }
        if (t.piece == null && t.move == null && follows && (own != null || t.holds == BottomShare.HOLDS_LOOK)) {
            made = settled("settled", own?.name ?: name, ref, own)
            setup = setup.copy(look = LookRef(made.id))
        }
        val shelf = BottomShare.Shelf({ BottomStore.piece(it) }, { if (it == made?.id) made else BottomStore.theme(it) }, { BottomStore.move(it) }, { id, gif -> BottomPictures.file(ctx, id, gif)?.isFile == true })
        return when (t.holds) {
            BottomShare.HOLDS_PIECE -> BottomShare.piece(t.piece!!, name, shelf)
            BottomShare.HOLDS_MOVE -> BottomShare.move(t.move!!, name, shelf)
            BottomShare.HOLDS_LOOK -> BottomShare.look(setup.look ?: LookRef(), setup.background, name, shelf)
            else -> BottomShare.pack(setup, name, shelf)
        }
    }

    /** [ref] with every colour said and one of Tandem's own themes under it. */
    private fun settled(id: String, name: String, ref: LookRef, own: OwnTheme?): OwnTheme {
        val t = BottomLook.of(Whole.of(Setup(id = "x", look = ref))).t
        val said = LookDials.own(id, name, ref, own).values.orEmpty()
        val colours = listOf(t.background, t.card, t.text, t.accent, t.mint, t.peach, t.lavender, t.sky, t.butter).map { LookDials.hex(it.toArgb()) }
        val base = (t.baseId ?: t.id).takeIf { b -> BuiltInThemes.list.any { it.id == b } } ?: BuiltInThemes.PastelNight.id
        val all = LookDials.COLOURS.zip(colours).toMap().mapValues { JsonPrimitive(it.value) } + (LookDials.CORNER to JsonPrimitive(t.corner.toInt().toString()))
        return OwnTheme(id = id, name = name, values = JsonObject(all + said + (LookDials.BASE to JsonPrimitive("tandem/$base"))))
    }

    /** The bottom screen's shape here: what a background is seen through. */
    private fun screen(): Float = screenPx(ScreenSlot.Bottom).let { (w, h) -> w.toFloat() / h }

    /** The width and height of the picture [id]; null for one that can't be cut: a moving one from a shared file is taken as it came. */
    private fun sizeOf(ctx: Context, id: String, gif: Boolean): Pair<Int, Int>? = runCatching {
        val f = BottomPictures.file(ctx, id, gif) ?: return null
        if (!gif) return ImageSniff.size(f)?.let { it.width to it.height }
        val b = ByteArray(10)
        if (f.inputStream().use { it.read(b) } < 10 || String(b, 0, 4, Charsets.US_ASCII) != "GIF8") return null
        fun side(i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
        side(6) to side(8)
    }.getOrNull()?.takeIf { (w, h) -> w > 0 && h > 0 }

    /** [pack] with each picture cut to what is seen of it. [parts]: by its number in the file. [wholes]: moving ones that go whole though only a part is seen. */
    class Cut(val packed: BottomShare.Packed, val parts: Map<String, PictureCut.Part>, val wholes: Int)

    /** Reads the pictures' sizes: off the main thread. */
    fun cut(ctx: Context, t: Thing, name: String = t.name): Cut {
        val p = pack(ctx, t, name)
        val ids = p.numbers.entries.associate { (id, n) -> n.toString() to id }
        val sizes = HashMap<String, Pair<Int, Int>?>()
        fun size(n: String) = sizes.getOrPut(n) { sizeOf(ctx, ids.getValue(n), p.content.pictures[n] == true) }
        val parts = PictureCut.parts(p.content, screen(), ::size)
        val whole = p.content.pictures.keys.filter { size(it) == null }.toSet()
        // One that is taken as it came: is there more to it than is seen?
        val hides = if (whole.isEmpty()) 0 else whole.count { n ->
            WebpAnim.read(BottomPictures.file(ctx, ids.getValue(n), true)?.readBytes() ?: return@count false)?.let { m -> n in PictureCut.parts(p.content, screen()) { if (it == n) m.width to m.height else null } } == true
        }
        return Cut(BottomShare.cut(p, parts, screen(), ::size), parts, hides)
    }

    /** [t] as a `.tandem` file in the cache, read once as somebody else's before it is handed out. [card]: its picture. Blocking. */
    fun export(ctx: Context, t: Thing, name: String, author: String, card: Bitmap?): LookShare.Exported {
        val cut = cut(ctx, t, name)
        val packed = cut.packed
        val work = File(ctx.cacheDir, "bottom-export").apply { deleteRecursively(); mkdirs() }
        val files = LinkedHashMap<String, File>()
        for ((id, n) in packed.numbers) {
            val moves = packed.content.pictures[n.toString()] == true
            val from = BottomPictures.file(ctx, id, moves) ?: throw LookFileException(LookProblem.BadImage)
            val out = File(work, "$n.webp")
            // Made anew, and only what is seen of it: a picture's own notes (where it was taken) and its edges stay here.
            val part = cut.parts[n.toString()]
            val ok = if (moves) moving(from, out, part) else LookShare.reencode(from, out, BottomPictures.SIDE, BottomPictures.SIDE, Bitmap.CompressFormat.WEBP_LOSSY, 88, part)
            if (!ok) throw LookFileException(LookProblem.BadImage)
            files[LookFile.bottomPicture(n)] = out
        }
        if (card != null) {
            val png = File(work, "preview.png")
            val fitted = Bitmap.createScaledBitmap(if (card.config == Bitmap.Config.HARDWARE) card.copy(Bitmap.Config.ARGB_8888, false) else card, 640, 360, true)
            png.outputStream().use { fitted.compress(Bitmap.CompressFormat.PNG, 100, it) }
            files["preview.png"] = png
        }
        // The same colours as a plain theme, for the home and for a Tandem that knows nothing of the rest.
        val spec = BottomLook.of(Whole.of(t.setup)).t
        val theme = JSONObject(LookShare.themeJson(spec, name, author, "", JSONObject()))
        packed.theme?.let { theme.put("bottom", JSONObject(it.toString())) }
        // Neither the day nor the Tandem it was made with: nothing that opens it needs them.
        val manifest = LookManifest(name = name.trim().take(60), author = author.trim().take(40), parts = listOf(LookPart.Colours.id), holds = listOf(packed.content.holds))
        val out = File(work, PackImport.safeName(name) + "." + LookFile.EXTENSION)
        out.outputStream().use { LookFile.write(it, manifest, theme.toString(2), files, bottom = packed.bottom) }
        if (out.length() > LookFile.MAX_FILE) throw LookFileException(LookProblem.TooBig)
        val check = File(work, "check")
        LookFile.read(out.inputStream(), check)
        check.deleteRecursively()
        return LookShare.Exported(out, manifest, videoLeftOut = false, heroesLeftOut = false)
    }

    /** A GIF, or the [part] of it, as a moving WebP: 320 on its longest side, twelve pictures a second, eight seconds at most. */
    fun moving(from: File, out: File, part: PictureCut.Part? = null): Boolean = runCatching {
        val b = from.readBytes()
        // One that came in a shared file is that already.
        WebpAnim.read(b)?.let { out.writeBytes(WebpAnim.write(it)); return true }
        class Shown(val hash: Int, val webp: ByteArray, var ms: Int)
        val shown = ArrayList<Shown>()
        var total = 0
        val least = 1000 / 12
        GifFrames.walk(b) { pixels, w, h, ms ->
            val room = (LookFile.MOVING_MS - 100 - total).coerceAtLeast(0)
            val time = minOf(ms, room)
            if (time <= 0) return@walk false
            total += time
            val last = shown.lastOrNull()
            val hash = pixels.contentHashCode()
            if (last != null && (last.ms < least || last.hash == hash) || shown.size >= LookFile.MOVING_FRAMES) { last!!.ms += time; return@walk time < room }
            val (x, y, cw, ch) = part?.of(w, h) ?: listOf(0, 0, w, h)
            val whole = Bitmap.createBitmap(pixels, y * w + x, w, cw, ch, Bitmap.Config.ARGB_8888)
            val k = minOf(1f, BottomPictures.GIF_SIDE.toFloat() / maxOf(cw, ch))
            val small = if (k < 1f) Bitmap.createScaledBitmap(whole, maxOf(1, (cw * k).toInt()), maxOf(1, (ch * k).toInt()), true) else whole
            val to = java.io.ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.WEBP_LOSSY, 80, to)
            if (small !== whole) small.recycle()
            whole.recycle()
            shown += Shown(hash, to.toByteArray(), time)
            // Its time is full: what comes after would only be unpacked for nothing.
            time < room
        }
        val frames = shown.map { WebpAnim.frame(it.webp, it.ms) ?: return false }
        if (frames.isEmpty()) return false
        out.writeBytes(WebpAnim.write(WebpAnim.Moving(frames[0].width, frames[0].height, frames)))
        true
    }.getOrElse { Log.w(TAG, "Couldn't pack a GIF: ${it.javaClass.simpleName}"); false }

    // ---- in ----

    /** A file's contents with ids of their own, and its pictures scaled, in the cache: ready to be drawn and kept. */
    class Arrival(val content: BottomShare.Content, val pictures: Map<String, File>, /** What the file holds, in short: the same for the same things. */ val sign: String) {
        /** The very same thing, taken before and still as it came: that one is used, no second one made ([had]). */
        var had: BottomShare.Content? = null
    }

    /** What a checked file has for the bottom screen; null when it has nothing. Blocking. */
    fun arrival(u: LookFile.Unpacked): Arrival? {
        val (content, ids) = BottomShare.renamed(u.bottom ?: return null)
        val pictures = HashMap<String, File>()
        val from = u.images.filter { it.startsWith("bottom/pictures/") }.associateBy { it.substringAfterLast('/').substringBefore('.') }
        for ((n, id) in ids) {
            val src = from[n]?.let(u::file) ?: throw LookFileException(LookProblem.BadImage)
            if (content.pictures[id] == true) { pictures[id] = src; continue }
            val out = File(u.dir, "ready/$id.webp")
            if (!LookShare.reencode(src, out, BottomPictures.SIDE, BottomPictures.SIDE, Bitmap.CompressFormat.WEBP_LOSSY, 90)) throw LookFileException(LookProblem.BadImage)
            pictures[id] = out
        }
        val said = java.security.MessageDigest.getInstance("SHA-256")
        said.update(u.bottom.toString().toByteArray())
        for (n in ids.keys.sorted()) { said.update(n.toByteArray()); said.update(u.file(from.getValue(n)).readBytes()) }
        return Arrival(content, pictures, hex(said))
    }

    private fun hex(d: java.security.MessageDigest) = d.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

    /** What a file became when it was taken, by its [Arrival.sign]: the ids of its things, and how they were. */
    private const val HAD = "had:"

    /** [c]'s things as the shelf has them now; null when one of them is gone. */
    private fun onShelf(ctx: Context, c: BottomShare.Content): BottomShare.Content? {
        val theme = c.theme?.let { BottomStore.theme(it.id) ?: return null }
        if (c.pictures.any { (id, gif) -> !BottomPictures.own(ctx, id, gif).isFile }) return null
        return c.copy(
            setup = if (c.setup?.pages != null) BottomStore.all().firstOrNull { it.id == c.setup.id } ?: return null else c.setup,
            theme = theme, pieces = c.pieces.map { BottomStore.piece(it.id) ?: return null }, moves = c.moves.map { BottomStore.move(it.id) ?: return null },
        )
    }

    /** How the things of [c] are, in short: another when the player changed one. */
    private fun state(c: BottomShare.Content): String {
        val d = java.security.MessageDigest.getInstance("SHA-256")
        val json = io.github.zahakj.tandem.bottom.BottomCodec.json
        c.setup?.takeIf { it.pages != null }?.let { d.update(json.encodeToString(Setup.serializer(), it).toByteArray()) }
        c.theme?.let { d.update(json.encodeToString(OwnTheme.serializer(), it).toByteArray()) }
        for (p in c.pieces) d.update(json.encodeToString(OwnPiece.serializer(), p).toByteArray())
        for (m in c.moves) d.update(json.encodeToString(OwnMove.serializer(), m).toByteArray())
        return hex(d)
    }

    /** Notes what [a] became: [c], just written. */
    private fun note(ctx: Context, a: Arrival, c: BottomShare.Content) {
        val now = onShelf(ctx, c) ?: return
        val ids = listOf(listOfNotNull(c.setup?.takeIf { it.pages != null }?.id), listOfNotNull(c.theme?.id), c.pieces.map { it.id }, c.moves.map { it.id }, c.pictures.map { (id, gif) -> if (gif) "$id*" else id })
        val p = prefs(ctx)
        val gone = p.all.filter { (k, v) -> k.startsWith(HAD) && !stands(v as? String) }.keys
        p.edit().apply { gone.forEach(::remove) }.putString(HAD + a.sign, state(now) + "|" + ids.joinToString("|") { it.joinToString(",") }).apply()
    }

    /** Whether everything the note [line] names is still on the shelf. */
    private fun stands(line: String?): Boolean {
        val (setup, theme, pieces, moves) = line?.split('|')?.takeIf { it.size == 6 }?.drop(1)?.map { p -> p.split(',').filter { it.isNotEmpty() } } ?: return false
        return setup.all { id -> BottomStore.all().any { it.id == id } } && theme.all { BottomStore.theme(it) != null } && pieces.all { BottomStore.piece(it) != null } && moves.all { BottomStore.move(it) != null }
    }

    /** What [a] became when it was taken before, if all of it is still there and as it came; null otherwise. Blocking. */
    fun had(ctx: Context, a: Arrival): BottomShare.Content? = runCatching {
        val parts = prefs(ctx).getString(HAD + a.sign, null)?.split('|')?.takeIf { it.size == 6 } ?: return null
        val (setup, theme, pieces, moves, pictures) = parts.drop(1).map { p -> p.split(',').filter { it.isNotEmpty() } }
        val c = a.content
        if (pieces.size != c.pieces.size || moves.size != c.moves.size) return null
        val then = c.copy(
            setup = c.setup?.let { s -> s.copy(id = setup.firstOrNull() ?: s.id, look = theme.firstOrNull()?.let { (s.look ?: LookRef()).copy(theme = it) } ?: s.look) },
            theme = theme.firstOrNull()?.let { OwnTheme(id = it) },
            pieces = pieces.map { OwnPiece(id = it) }, moves = moves.map { OwnMove(id = it) }, pictures = pictures.associate { it.removeSuffix("*") to it.endsWith("*") },
        )
        val now = onShelf(ctx, then) ?: return null
        // A look alone brings the background it was kept with, whose picture has the kept one's name.
        val whole = if (now.setup != null && now.setup.pages == null) now.copy(setup = now.setup.copy(background = now.theme?.background)) else now
        whole.takeIf { state(now) == parts[0] }
    }.getOrNull()

    /** What is being looked at, for both screens; null: nothing. */
    var looking by mutableStateOf<Arrival?>(null)
        private set

    fun look(a: Arrival?) { looking = a; BottomPictures.guests = a?.pictures.orEmpty(); BottomStore.show(a?.content) }

    /** How a thing is drawn: a setup as itself, a look on Tandem's own page. */
    fun drawn(s: Setup): Setup = if (s.pages != null) s else s.copy(pages = BuiltIn.tuner.pages)

    /** The moment a move that came alone is shown on and put on. */
    const val PAGES = "pages"

    enum class How { Use, Look, Keep }

    /** What taking something came to: the toast's words, and what undoes it. */
    class Taken(val words: String, val undo: () -> Unit)

    /**
     * Takes [a] in, called [name]: everything new gets files of its own, nothing of the player's is written over but
     * the setup in use, when a look or a piece goes on it. All of it or, when a file can't be written, nothing (null).
     * A backup comes first; when none can be made nothing is taken in either ([LookShare.NoBackup]).
     */
    suspend fun take(ctx: Context, a: Arrival, name: String, how: How, gallery: String?): Taken? {
        val app = ctx.applicationContext
        if (!Backups.before(app, "Bottom screen")) throw LookShare.NoBackup() // tx-ok: the reason is saved with the backup
        return withContext(Dispatchers.IO) { store(app, a, name, how, gallery) }
    }

    fun store(ctx: Context, a: Arrival, name: String, how: How, gallery: String? = null): Taken? {
        // The same thing is there already: nothing is written but what puts it on.
        val had = a.had
        val c = had ?: a.content
        val was = BottomStore.on()
        val undo = ArrayList<() -> Unit>()
        fun done(ok: Boolean) { if (!ok) throw java.io.IOException("not written") }
        return try {
            val setup = c.setup
            val whole = setup?.pages != null && how != How.Look
            val takesLook = how == How.Look || (setup != null && setup.pages == null)
            // The look: a file's own, or one of Tandem's (kept as the player's own when there is something to keep).
            var theme = c.theme
            if (theme == null && how == How.Keep && setup != null && setup.pages == null) theme = (setup.look ?: LookRef()).let { LookDials.own("my" + BottomIds.newPieceId(), name.take(40), it, BottomStore.theme(it.theme)) }
            else if (theme != null && how == How.Keep && takesLook) setup?.look?.takeIf { it.over != null }?.let { theme = LookDials.own(theme!!.id, theme!!.name ?: name.take(40), it, theme) }
            // It keeps the background it came with, and brings it wherever it is put on.
            theme = theme?.copy(background = setup?.background)
            val pieces = if (takesLook) emptyList() else c.pieces
            val moves = if (takesLook) emptyList() else c.moves
            val shown = when { had != null -> emptySet(); whole -> c.pictures.keys; takesLook -> setOfNotNull(setup?.background?.picture); else -> c.pictures.keys }
            for (id in shown) {
                val from = a.pictures[id] ?: continue
                val to = BottomPictures.own(ctx, id, c.pictures[id] == true)
                undo += { if (BottomStore.all().none { id in InGameStudio.pictures(it) } && BottomStore.themes().none { it.background?.picture == id } && id !in BottomShare.pictures(null, BottomStore.pieces())) to.delete() }
                to.parentFile?.mkdirs()
                val part = File(to.path + ".part")
                from.copyTo(part, overwrite = true)
                done(part.renameTo(to))
            }
            if (had == null) for (p in pieces) { undo += { if (BottomStore.piece(p.id) == p && BottomStore.all().none { p.id in owns(it) }) BottomStore.removePiece(p.id) }; done(BottomStore.keep(p)) }
            if (had == null) theme?.let { t -> undo += { if (BottomStore.theme(t.id) == t && BottomStore.all().none { it.look?.theme == t.id }) BottomStore.removeTheme(t.id) }; done(BottomStore.keep(t)) }
            if (had == null) for (m in moves) { undo += { if (BottomStore.move(m.id) == m && BottomStore.all().none { "own/" + m.id in it.motion?.moves.orEmpty().values }) BottomStore.removeMove(m.id) }; done(BottomStore.keep(m)) }

            /** [next] goes on: written, chosen, and what was on comes back when it is undone and nobody changed it since. */
            fun wear(next: Setup) {
                val stored = next.id == was.id
                var written: Setup? = null
                fun now() = BottomStore.all().firstOrNull { it.id == next.id }
                undo += {
                    if (BottomStore.on().id == next.id && !stored) BottomStore.choose(was.id)
                    if (written == null || now() == written) { if (stored) BottomStore.keep(was) else BottomStore.remove(next.id) }
                }
                done(BottomStore.put(next))
                written = now()
            }
            /** The setup in use as one of the player's own, on squares: what a look or a piece goes on. */
            fun mine(): Setup = Whole.of(was).let { w ->
                val tandems = BuiltIn.setup(was.id) != null
                Setup(id = if (tandems) "my" + BottomIds.newPieceId() else was.id, name = if (tandems) null else was.name, pages = w.pages, look = w.look, background = w.background, motion = w.motion)
            }
            val alone = c.holds == BottomShare.HOLDS_MOVE
            var words = Tx.s(if (how != How.Keep) R.string.bottom_get_on else R.string.bottom_get_kept, name)
            when {
                had != null && how == How.Keep -> Unit
                had != null && whole -> if (was.id != setup!!.id) {
                    undo += { if (BottomStore.on().id == setup.id) BottomStore.choose(was.id) }
                    done(BottomStore.choose(setup.id))
                }
                whole && how == How.Use -> wear(setup!!.copy(name = name.take(40)))
                whole -> { val s = setup!!.copy(name = name.take(40)); var kept: Setup? = null; undo += { if (kept == null || BottomStore.all().any { it == kept }) BottomStore.remove(s.id) }; done(BottomStore.keep(s)); kept = BottomStore.all().firstOrNull { it.id == s.id } }
                takesLook && how != How.Keep -> mine().let { m ->
                    wear(m.copy(pages = m.pages!!.map { if (it.classic) Squares.of(it) else it }, look = setup?.look ?: LookRef(), background = setup?.background ?: m.background))
                }
                !takesLook && how == How.Use && pieces.isNotEmpty() -> {
                    val m = mine()
                    val next = placed(m.pages!!, pieces.first())
                    if (next != null) wear(m.copy(pages = next)) else words = Tx.s(R.string.bottom_get_full)
                }
                // A move goes between the pages; Motion puts it anywhere else.
                alone && how == How.Use && moves.isNotEmpty() -> mine().let { m -> wear(m.copy(motion = Moves.put(m.motion ?: Motion(), PAGES, Moves.ownId(moves.first().id)))) }
                how == How.Use -> words = Tx.s(R.string.bottom_get_kept, name)
            }
            val main = when { whole -> setup!!.id; takesLook -> theme?.id; alone -> moves.firstOrNull()?.id; else -> pieces.firstOrNull()?.id }
            if (had == null && gallery != null && main != null) prefs(ctx).edit().putString(GALLERY + main, gallery).apply()
            BottomStore.changed()
            // All of it was taken: the same file again finds it. Not a setup of which only the look was.
            if (had == null && main != null && (whole || c.setup?.pages == null)) note(ctx, a, c.copy(theme = theme))
            // Last made, first undone: a setup goes before the pieces it names.
            Taken(words) { undo.asReversed().forEach { it() }; if (had == null) prefs(ctx).edit().remove(HAD + a.sign).apply { main?.let { remove(GALLERY + it) } }.apply(); BottomStore.changed() }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't keep a shared setup: ${e.javaClass.simpleName}")
            undo.asReversed().forEach { runCatching { it() } }
            BottomStore.changed()
            null
        }
    }

    private fun owns(s: Setup): Set<String> = Whole.of(s).pages.flatMapTo(HashSet()) { p -> p.pieces.mapNotNull { OwnMake.idOf(it.kind) } }

    /** [pages] with [own] on the first that has room; null when none has. */
    private fun placed(pages: List<Page>, own: OwnPiece): List<Page>? {
        for ((i, p) in pages.withIndex()) {
            // Tandem's own Monitor page stays as it ships.
            if (p.classic && p.id == BottomIds.PAGE_MONITOR) continue
            val on = if (p.classic) Squares.of(p) else p
            val next = if (OwnMake.kind(own) == OwnKinds.GROUP) OwnMake.place(on, OwnMake.group(own), "g" + BottomIds.newPieceId()) { BottomIds.newPieceId() }
            else OwnMake.squares(OwnMake.kind(own) ?: return null).let { (w, h) -> PageEdit.add(on, Offer("own:" + own.id, OwnMake.kindId(own.id), w, h))?.first }
            if (next != null) return pages.toMutableList().also { it[i] = next }
        }
        return null
    }

    // ---- its page in the gallery ----

    private const val GALLERY = "gallery:"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The gallery id [t] came by, for its QR code; null when it is the player's own. */
    fun galleryId(ctx: Context, t: Thing): String? = prefs(ctx).getString(GALLERY + t.id, null)?.takeIf { Regex("[a-z0-9][a-z0-9-]{0,47}").matches(it) }
}
