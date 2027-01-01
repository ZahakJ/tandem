package io.github.zahakj.tandem.bottom

import io.github.zahakj.tandem.data.LookFile
import io.github.zahakj.tandem.data.LookFileException
import io.github.zahakj.tandem.data.LookProblem
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.encodeToJsonElement

/*
 * What the bottom screen adds to a `.tandem` file (data/LookFile.kt): one setup, one look, one piece or one
 * move, with everything it is drawn from.
 *
 *   bottom.json              { "format": "tandem-bottom", "version", "name", "pages", "look", "background", "motion",
 *                              "pieces": { "<id>": .. }, "moves": { "<id>": .. } }, every part optional
 *   bottom/pictures/<n>      own pictures; a part names one by its number
 *   theme.json, "bottom"     the look itself, when it is one of the player's own: its id, name and dials
 *
 * In the zip both names are written with a dot (".bottom.json", "bottom/pictures/.1.webp"): Tandem up to 0.16.0 steps
 * over dot files and refuses any other name it doesn't know, so it opens the file as the plain theme it also is.
 *
 * Both ways go through the same allow-list: what a part may say is built anew field by field, so nothing else can
 * travel or arrive. Ids are numbered for the file and made anew on the way in. Limits are checked on what the file
 * says, before anything is cut to size: over one, the file is refused whole. Pure: no Android, nothing is written.
 */
object BottomShare {
    const val FORMAT = "tandem-bottom"

    const val PICTURES = 40
    const val THEMES = 8

    const val HOLDS_SETUP = "bottom-setup"
    const val HOLDS_LOOK = "bottom-theme"
    const val HOLDS_PIECE = "bottom-piece"
    const val HOLDS_MOVE = "bottom-move"
    val HOLDS = listOf(HOLDS_SETUP, HOLDS_LOOK, HOLDS_PIECE, HOLDS_MOVE)

    /** The player's own things by id, as the shelf has them; [has]: whether a picture (true: one that moves) is there. */
    class Shelf(val piece: (String) -> OwnPiece?, val theme: (String) -> OwnTheme?, val move: (String) -> OwnMove? = { null }, val has: (String, Boolean) -> Boolean = { _, _ -> true })

    /**
     * What a file holds. [setup] has pages when it is a whole setup, and only a look and a background when it is a look;
     * null for a piece alone, which is then the first of [pieces], and for a move alone. [pictures]: each picture's id, and whether it moves.
     */
    data class Content(
        val name: String?, val setup: Setup?, val theme: OwnTheme? = null, val pieces: List<OwnPiece> = emptyList(), val moves: List<OwnMove> = emptyList(),
        val pictures: Map<String, Boolean> = emptyMap(),
        /** Pieces left out, whose room went to those beside them, and whether anything else was. */
        val lostPieces: Int = 0, val lostParts: Boolean = false, val newer: Boolean = false,
    ) {
        val holds: String get() = when {
            setup?.pages != null -> HOLDS_SETUP
            setup != null -> HOLDS_LOOK
            pieces.isNotEmpty() -> HOLDS_PIECE
            else -> HOLDS_MOVE
        }
        val placed: Int get() = setup?.pages.orEmpty().sumOf { it.pieces.size }
    }

    /** A file's own text: [bottom] for bottom.json, [theme] for theme.json's "bottom", and each picture's number by the id it has here. */
    class Packed(val bottom: JsonObject, val theme: JsonObject?, val numbers: Map<String, Int>, val content: Content)

    // ---- the allow-list, the same both ways ----

    private fun refuse(what: String): Nothing = throw LookFileException(LookProblem.TooMuch, what)

    private val LINK = Regex("""(?i)(\b[a-z][a-z0-9+.-]*://\S*|\bwww\.\S*|\b[\w-]+(\.[\w-]+)*\.[a-z]{2,}/\S*|\b[\w-]+\.(com|net|org|io|gg|me|app|dev|xyz|link|info|co)\b\S*)""")
    private val PATH = Regex("""(?i)(?<!\S)(\b[a-z]:\\\S*|[~.]{0,2}/[^\s/]+/\S*|\\\\\S+|(?=\S*[a-z])[^\s/]+(/[^\s/]+){2,}/?)""")

    /** More than this is never looked at: far over every limit for words, so it is refused where one holds. */
    private const val LONGEST = 400

    /** The most words and values one line may be made of, counted before they are cleaned. */
    private const val BITS = OwnMake.LETTERS + OwnMake.VALUES

    /** Plain letters on one line: no control or direction characters, no links, no paths. */
    fun words(s: String): String =
        s.take(LONGEST).filter { c -> !Character.isISOControl(c) && (Character.getType(c) != Character.FORMAT.toInt() || c == '\u200C' || c == '\u200D') && c != '\u2028' && c != '\u2029' }
            .replace(LINK, "").replace(PATH, "")

    private fun name(s: String?, strict: Boolean): String? = s?.let(::words)?.trim()?.takeIf { it.isNotEmpty() }?.let {
        if (it.length > BottomLimits.NAME) { if (strict) refuse("name") else it.take(BottomLimits.NAME).trim() } else it
    }

    private val WORD = Regex("[a-z0-9-]{1,24}")
    private val KIND = Regex("tandem/[a-z0-9-]{1,40}")
    private val STYLES = mapOf(
        Kinds.FRAMES to setOf("dial", "number", "tag"), Kinds.CLOCK to setOf("digital", "bare", "hands"), Kinds.PLAYTIME to setOf("plain", "week"),
        Kinds.GRAPH to setOf("bars", "line", "dots"), Kinds.READINGS to setOf("ring", "bar"), Kinds.BATTERY to setOf("ring"), Kinds.BUTTONS to setOf("tiles", "cards", "pills"),
    )

    /** The dials a piece of [kind] may carry; [picture] says a picture's id on the other side. */
    private fun dials(p: Piece, picture: (String) -> String?): JsonObject? {
        fun one(key: String, vararg of: String) = p.dial(key)?.takeIf { it in of }?.let { key to it }
        val all: List<Pair<String, String>?> = when (p.kind) {
            Kinds.TITLE -> listOf(one("face", "companion", "monitor"), one("close", "off"), one("line", "verdict"))
            Kinds.BUTTONS -> listOf(one("set", "game", "apps", "levels", "chips", "bar", "close"), one("part", "captures", "rest"), one("tint", "one"))
            Kinds.READINGS -> listOf(p.dial("of")?.let { Kinds.reads(p) }?.let { "of" to it.joinToString(",") })
            Kinds.CLOCK -> listOf(one("date", "on"))
            Kinds.GRAPH -> listOf(one("figure", "on"))
            Kinds.PICTURE -> listOf(one("of", "art", "box", "latest") ?: p.dial("of")?.let(picture)?.let { "of" to it })
            Kinds.STICKER -> return OwnMake.sticker(p, OwnMake.sticker(p)).dials
            else -> emptyList()
        }
        return all.filterNotNull().takeIf { it.isNotEmpty() }?.let { JsonObject(it.associate { (k, v) -> k to JsonPrimitive(v) }) }
    }

    /** [p] with only what the list allows; null for a kind this Tandem doesn't know, and for one of the player's own that isn't there. */
    private fun placed(p: Piece, picture: (String) -> String?, own: (String) -> String?): Piece? {
        val id = OwnMake.idOf(p.kind)
        val kind = if (id != null) OwnMake.kindId(own(id) ?: return null) else p.kind.takeIf { it in Kinds.all || it == Kinds.STICKER } ?: return null
        val style = p.style?.takeIf { it in STYLES[kind].orEmpty() || it in OpenStyle.of(kind, p.dial("set")) }
        return p.copy(kind = kind, style = style, dials = if (id == null) dials(p, picture) else null)
    }

    /**
     * [all] as [build] makes them. One it makes nothing of is left out ([lost] is told), and its room goes to the
     * pieces beside it: those above grow down first, then those below, then to the sides. No hole is left for it.
     */
    fun closed(all: List<Piece>, lost: () -> Unit = {}, build: (Piece) -> Piece?): List<Piece> {
        val free = HashSet<Pair<Int, Int>>()
        fun cells(p: Piece) = (p.x until p.x + p.w).flatMap { x -> (p.y until p.y + p.h).map { x to it } }
        val made = all.mapNotNull { p -> build(p) ?: run { lost(); if (p.kind != Kinds.STICKER) free += cells(p); null } }.toMutableList()
        for (p in made) if (p.kind != Kinds.STICKER) free -= cells(p).toSet()
        if (free.isEmpty()) return made
        // One side at a time, over all of them, so what is above takes the room before what is beside.
        val sides = listOf<(Piece) -> Piece>({ it.copy(h = it.h + 1) }, { it.copy(y = it.y - 1, h = it.h + 1) }, { it.copy(w = it.w + 1) }, { it.copy(x = it.x - 1, w = it.w + 1) })
        for (more in sides) for (i in made.indices) while (made[i].kind != Kinds.STICKER) {
            val next = more(made[i])
            val takes = cells(next) - cells(made[i]).toSet()
            if (!free.containsAll(takes)) break
            free -= takes.toSet()
            made[i] = next
        }
        return made
    }

    private val BASE = Regex("tandem/[a-z0-9-]{1,40}")

    /** The dials of a look that are known, each in its range. */
    fun looks(values: JsonObject?): JsonObject {
        val out = LinkedHashMap<String, JsonElement>()
        for ((key, e) in values.orEmpty()) {
            val v = (e as? JsonPrimitive)?.content ?: continue
            val ok: String? = when (key) {
                in LookDials.COLOURS, LookDials.EDGE_COLOUR -> LookDials.colour(v)?.let(LookDials::hex)
                LookDials.CORNER -> v.toDoubleOrNull()?.takeIf { !it.isNaN() }?.coerceIn(0.0, 60.0)?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toFloat().toString() }
                LookDials.EDGE -> v.takeIf { it in LookDials.EDGES }
                LookDials.GLASS -> v.takeIf { it in LookDials.GLASSES } ?: v.toDoubleOrNull()?.takeIf { !it.isNaN() }?.coerceIn(0.0, 1.0)?.toFloat()?.toString()
                LookDials.TYPE -> v.takeIf { it in LookDials.TYPES }
                LookDials.DIALS -> v.takeIf { it in LookDials.DIAL_KINDS }
                LookDials.GRAPH -> v.takeIf { it in LookDials.GRAPHS }
                LookDials.BASE -> v.takeIf { BASE.matches(it) }
                else -> null
            }
            if (ok != null) out[key] = JsonPrimitive(ok)
        }
        return JsonObject(out)
    }

    private val GROUNDS = setOf("plain", "gradient", "grid", "art", "top", "picture", "gif")

    private fun ground(b: Background, picture: (String) -> String?): Background {
        val own = b.picture?.takeIf { b.kind == "picture" || b.kind == "gif" }?.let(picture)
        if (b.kind !in GROUNDS || ((b.kind == "picture" || b.kind == "gif") && own == null)) return Background()
        return Background(
            b.kind, own, b.dim?.takeIf { it.isFinite() }?.coerceIn(0f, 1f), b.angle?.coerceIn(0, 359),
            b.colours?.mapNotNull { LookDials.colour(it)?.let(LookDials::hex) }?.take(3)?.takeIf { it.isNotEmpty() }, frame(b.frame).takeIf { own != null },
        )
    }

    private fun frame(f: List<Float>?): List<Float>? = f?.takeIf { it.size == 3 && it.all(Float::isFinite) }?.let { listOf(it[0].coerceIn(-1f, 2f), it[1].coerceIn(-1f, 2f), it[2].coerceIn(0.02f, 4f)) }

    /** The player's piece [p] built anew: its one part, its words made plain, its pictures and pieces by their ids on the other side. */
    private fun own(p: OwnPiece, id: String, picture: (String) -> String?, own: (String) -> String?, lost: () -> Unit = {}): OwnPiece? {
        val bare = OwnPiece(id = id, name = name(p.name, false))
        val made = when (OwnMake.kind(p)) {
            OwnKinds.WORDS -> OwnMake.words(bare, OwnMake.lines(p).map { l -> OwnMake.line(OwnMake.segs(l).map { if (it is OwnSeg.Words) OwnSeg.Words(words(it.text)) else it }) }, OwnMake.size(p))
            OwnKinds.FACE -> OwnMake.face(p)?.let { f -> OwnMake.face(bare, f.copy(label = f.label?.let(::words))) }
            OwnKinds.PICTURE -> OwnMake.picture(p)?.let { (of, gif, frame) -> OwnMake.picture(bare, of?.let(picture), gif, frame(frame)) }
            OwnKinds.GROUP -> closed(OwnMake.group(p), lost) { placed(it, picture, own) }.takeIf { it.isNotEmpty() }?.let { OwnMake.group(bare, it) }
            else -> null
        }
        return made?.let(OwnMake::tidy)
    }

    private val MOVE_DIALS = setOf("leaves", "arrives", "pieces", "direction", "speed", "feel", "sound")

    private fun move(m: OwnMove, id: String): OwnMove = OwnMove(id = id, name = name(m.name, false), dials = m.dials?.mapNotNull { (k, e) ->
        val v = (e as? JsonPrimitive) ?: return@mapNotNull null
        val n = v.content.toDoubleOrNull()
        when {
            k !in MOVE_DIALS -> null
            k == "speed" && n != null && !n.isNaN() -> k to JsonPrimitive(n.coerceIn(150.0, 400.0).toInt())
            v.booleanOrNull != null && !v.isString -> k to JsonPrimitive(v.booleanOrNull)
            WORD.matches(v.content) -> k to JsonPrimitive(v.content)
            else -> null
        }
    }?.toMap()?.let(::JsonObject))

    /** Moves by moment: Tandem's by name, the player's by the id on the other side. */
    private fun motion(m: Motion, move: (String) -> String?): Motion = Motion(
        m.moves.filterKeys { it in BottomIds.MOMENTS }.mapNotNull { (k, v) -> (if (KIND.matches(v)) v else move(v.removePrefix("own/"))?.let { if (v.startsWith("own/")) "own/$it" else it })?.let { k to it } }.toMap(),
        m.soundInGame,
    )

    /** The own pieces a list of placed ones names. */
    private fun named(pieces: List<Piece>) = pieces.mapNotNull { OwnMake.idOf(it.kind) }

    // ---- out ----

    /** A whole setup. */
    fun pack(s: Setup, name: String, shelf: Shelf): Packed = Whole.of(s).let { w -> pack(name, s.copy(pages = w.pages, look = w.look, background = w.background, motion = w.motion), null, null, shelf) }

    /** A look alone: the theme and what is changed over it, with the background it is shown on. */
    fun look(look: LookRef, background: Background?, name: String, shelf: Shelf): Packed = pack(name, Setup(id = "look", look = look, background = background), null, null, shelf)

    /** One piece of the player's, a group with the pieces it is made of. */
    fun piece(p: OwnPiece, name: String, shelf: Shelf): Packed = pack(name, null, p, null, shelf)

    /** One move of the player's. */
    fun move(m: OwnMove, name: String, shelf: Shelf): Packed = pack(name, null, null, m, shelf)

    /** What goes alone, a look, a [piece] or a [move], is called [name]: the name it is passed on by. */
    private fun pack(name: String, s: Setup?, piece: OwnPiece?, move: OwnMove?, shelf: Shelf): Packed {
        val one = piece?.copy(name = name)
        // The player's pieces that go along: those on the pages, and those their groups are made of.
        val pieces = LinkedHashMap<String, OwnPiece>()
        fun take(id: String) { if (id !in pieces) shelf.piece(id)?.let { p -> if (OwnMake.kind(p) != null) { pieces[id] = p; named(OwnMake.group(p)).forEach(::take) } } }
        if (one != null) { pieces[one.id] = one; named(OwnMake.group(one)).forEach(::take) }
        s?.pages?.forEach { named(it.pieces).forEach(::take) }
        val ownIds = pieces.keys.withIndex().associate { (i, id) -> id to "o${i + 1}" }
        val along = if (move != null) listOf(move.copy(name = name)) else s?.motion?.moves?.values.orEmpty().map { it.removePrefix("own/") }.distinct().mapNotNull { shelf.move(it) }
        val moveIds = along.withIndex().associate { (i, m) -> m.id to ("m${i + 1}" to m) }

        val pictures = LinkedHashMap<String, Int>()
        val moving = LinkedHashMap<String, Boolean>()
        fun picture(gif: Boolean): (String) -> String? = { id -> if (!BottomIds.fileSafe(id) || !shelf.has(id, gif)) null else { moving["" + pictures.getOrPut(id) { pictures.size + 1 }] = gif; pictures[id].toString() } }

        var at = 0
        val groups = HashMap<String, String>()
        val pages = s?.pages?.mapIndexed { i, page ->
            // A page of Tandem's keeps its name in the file: whoever gets it has the way back to the original too.
            val ships = page.takeIf { it.classic || it.fits }?.let { BuiltIn.page(it.id) }
            Page(
                ships?.id ?: "p${i + 1}", name(page.name, false), if (page.fits) Page.MEASURE_FIT else if (ships != null) Page.MEASURE_CLASSIC else null,
                closed(page.pieces) { p ->
                    placed(p, picture(false)) { ownIds[it] }?.let { q ->
                        q.copy(id = ships?.pieces?.firstOrNull { b -> b.id == p.id }?.id ?: "a${++at}", group = p.group?.let { g -> groups.getOrPut(g) { "g${groups.size + 1}" } })
                    }
                },
                page.ground?.takeIf { it == Page.GROUND_ART },
            )
        }
        val theme = s?.look?.let { shelf.theme(it.theme) }?.takeIf { !it.id.startsWith("tandem/") }
        val look = s?.look?.let { r -> LookRef(if (theme != null) "t1" else r.theme.takeIf { BASE.matches(it) } ?: BottomIds.THEME_HOME, looks(r.over).takeIf { it.isNotEmpty() }) }
        val background = s?.background?.let { b -> ground(b, picture(b.kind == "gif")) }
        val out = Setup(id = "file", name = name(name, false), pages = pages, look = look, background = background, motion = s?.motion?.let { m -> motion(m) { moveIds[it]?.first } })
        val made = pieces.mapNotNull { (id, p) -> own(p, ownIds.getValue(id), picture(OwnMake.picture(p)?.second == true), { ownIds[it] }) }
        val moves = moveIds.values.map { (id, m) -> move(m, id) }
        val own = theme?.let { OwnTheme(id = "t1", name = name(if (s?.pages == null) name else it.name, false), values = looks(it.values)) }
        val content = Content(out.name, out.takeIf { s != null }, own, made, moves, moving)
        return Packed(text(content), own?.let { JsonObject(BottomCodec.json.encodeToJsonElement(OwnTheme.serializer(), it) as JsonObject) }, pictures, content)
    }

    /** [p] with its pictures cut to [parts] (PictureCut.kt): the file's text says the frames they then have. */
    fun cut(p: Packed, parts: Map<String, PictureCut.Part>, screen: Float, size: (String) -> Pair<Int, Int>?): Packed =
        if (parts.isEmpty()) p else PictureCut.fitted(p.content, parts, screen, size).let { Packed(text(it), p.theme, p.numbers, it) }

    /** Every name and word of the player's own in [c], as it is read by whoever opens it: page, look, piece and move names, and what was typed into pieces. */
    fun typed(c: Content): List<String> = (
        c.setup?.pages.orEmpty().map { it.name } + c.theme?.name.takeIf { c.setup?.pages != null } +
            c.pieces.flatMap { p -> listOf(p.name.takeIf { c.setup != null || p !== c.pieces.first() }) + OwnMake.lines(p).flatMap { l -> OwnMake.segs(l).filterIsInstance<OwnSeg.Words>().map { it.text } } + OwnMake.face(p)?.label } +
            c.moves.map { m -> m.name.takeIf { c.holds != HOLDS_MOVE } }
        ).mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.distinct()

    private fun text(c: Content): JsonObject {
        val json = BottomCodec.json
        val out = LinkedHashMap<String, JsonElement>()
        out["format"] = JsonPrimitive(FORMAT)
        out["version"] = JsonPrimitive(BOTTOM_VERSION)
        c.name?.let { out["name"] = JsonPrimitive(it) }
        c.setup?.pages?.let { out["pages"] = json.encodeToJsonElement(ListSerializer(Page.serializer()), it) }
        c.setup?.look?.let { out["look"] = json.encodeToJsonElement(LookRef.serializer(), it) }
        c.setup?.background?.let { out["background"] = json.encodeToJsonElement(Background.serializer(), it) }
        c.setup?.motion?.let { out["motion"] = json.encodeToJsonElement(Motion.serializer(), it) }
        if (c.pieces.isNotEmpty()) out["pieces"] = JsonObject(c.pieces.associate { it.id to json.encodeToJsonElement(OwnPiece.serializer(), it) })
        if (c.moves.isNotEmpty()) out["moves"] = JsonObject(c.moves.associate { it.id to json.encodeToJsonElement(OwnMove.serializer(), it) })
        return JsonObject(out)
    }

    // ---- in ----

    private val KNOWN = setOf("format", "version", "name", "pages", "look", "background", "motion", "pieces", "moves")

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.num(key: String, or: Int, lo: Int, hi: Int): Int = (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf { !it.isNaN() }?.coerceIn(lo.toDouble(), hi.toDouble())?.toInt() ?: or
    private fun JsonObject.real(key: String): Float? = (this[key] as? JsonPrimitive)?.content?.toFloatOrNull()?.takeIf { it.isFinite() }

    /**
     * What [bottom] and [theme] (theme.json) hold, with [pictures] (each number in the file, and whether it moves).
     * Throws [LookProblem.TooMuch] over a limit and [LookProblem.NotALook] when it is something else. Anything that
     * can't be read, or that this Tandem doesn't know, is left out and counted.
     */
    fun read(bottom: JsonObject, theme: JsonObject, pictures: Map<String, Boolean>): Content {
        if (bottom.str("format") != FORMAT) throw LookFileException(LookProblem.NotALook)
        if (pictures.size > PICTURES) refuse("pictures")
        val newer = bottom.num("version", BOTTOM_VERSION, 0, Int.MAX_VALUE) > BOTTOM_VERSION
        // One look goes in a file; room for more is kept, and never more than the limit.
        if ((bottom["themes"] as? JsonObject).orEmpty().size > THEMES || (bottom["themes"] as? JsonArray).orEmpty().size > THEMES) refuse("themes")
        var lostPieces = 0
        var lost = bottom.keys.any { it !in KNOWN }

        val rawPages = bottom["pages"] as? JsonArray
        val rawPieces = (bottom["pieces"] as? JsonObject).orEmpty()
        val rawMoves = (bottom["moves"] as? JsonObject).orEmpty()
        if (rawPages.orEmpty().size > BottomGrid.MAX_PAGES) refuse("pages")
        if (rawPieces.size > BottomLimits.SHARED_PIECES) refuse("pieces")
        if (rawMoves.size > BottomLimits.SHARED_MOVES) refuse("moves")

        fun picture(want: Boolean?): (String) -> String? = { n -> n.takeIf { it in pictures && (want == null || pictures[it] == want) }.also { if (it == null) lost = true } }

        // The own pieces first: a placed one is known by them.
        val pieces = rawPieces.mapNotNull { (id, e) ->
            val p = (e as? JsonObject)?.also(::fits)?.takeIf { BottomIds.fileSafe(id) }?.let { BottomCodec.piece(it, id) }?.takeIf { OwnMake.kind(it) != null }
            if (p == null) lost = true
            p
        }.associateBy { it.id }
        val groups = pieces.filterValues { OwnMake.kind(it) == OwnKinds.GROUP }.keys
        val own = pieces.values.mapNotNull { p ->
            own(p, p.id, picture(null), { it.takeIf { id -> id in pieces && id !in groups } }, { lostPieces++ })?.let { made ->
                val (of, _, frame) = OwnMake.picture(made) ?: return@let made
                // Whether it moves is what the file itself is, not what is said of it.
                OwnMake.tidy(OwnMake.picture(made, of, pictures[of] == true, frame))
            }
        }

        val pages = rawPages?.mapNotNull { e ->
            val o = e as? JsonObject ?: run { lost = true; return@mapNotNull null }
            val all = (o["pieces"] as? JsonArray).orEmpty()
            val stickers = all.count { (it as? JsonObject)?.str("kind") == Kinds.STICKER }
            if (stickers > BottomGrid.MAX_STICKERS || all.size - stickers > BottomGrid.MAX_PIECES) refuse("pieces on a page")
            val raw = all.mapNotNull { x ->
                val q = x as? JsonObject
                val kind = q?.str("kind") ?: run { lostPieces++; return@mapNotNull null }
                val px = q.num("x", 0, 0, BottomGrid.COLUMNS - 1)
                val py = q.num("y", 0, 0, BottomGrid.ROWS - 1)
                Piece(q.str("id").orEmpty(), kind, px, py, q.num("w", 1, 1, BottomGrid.COLUMNS - px), q.num("h", 1, 1, BottomGrid.ROWS - py), q.str("style"), q["dials"] as? JsonObject, q.str("group"))
            }
            // A kind from a later Tandem, or one of the maker's own that didn't come: left out, and no hole for it.
            val placed = closed(raw, { lostPieces++ }) { r -> placed(r, picture(false)) { id -> id.takeIf { own.any { p -> p.id == it } } } }
            if (placed.isEmpty() && all.isNotEmpty()) return@mapNotNull null
            val id = o.str("id").orEmpty().let { i -> if (BuiltIn.page(i) != null || BottomIds.fileSafe(i)) i else BottomIds.newPieceId() }
            val page = BottomCodec.tidy(listOf(Page(id, name(o.str("name"), true), o.str("measure"), placed, o.str("ground")))).first()
            if (page.classic) page else apart(page).let { (settled, gone) -> lostPieces += gone; settled }
        }?.takeIf { it.isNotEmpty() }?.let { BottomCodec.tidy(it) }

        val ownTheme = theme(theme)
        val look = (bottom["look"] as? JsonObject)?.let { o ->
            val to = o.str("theme")
            val known = to != null && (BASE.matches(to) || to == ownTheme?.id)
            if (to != null && !known) lost = true
            LookRef(if (known) to!! else BottomIds.THEME_HOME, looks(o["over"] as? JsonObject).takeIf { it.isNotEmpty() })
        }
        val background = (bottom["background"] as? JsonObject)?.let { o ->
            val kind = o.str("kind").orEmpty()
            if (kind !in GROUNDS) lost = true
            val b = Background(
                kind, o.str("picture"), o.real("dim"), o["angle"]?.let { o.num("angle", 90, 0, 359) }, (o["colours"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content },
                (o["frame"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.toFloatOrNull() },
            )
            ground(b, picture(null)).let { g -> if (g.picture == null) g else g.copy(kind = if (pictures[g.picture] == true) "gif" else "picture") }
        }
        val moves = rawMoves.mapNotNull { (id, e) ->
            val o = e as? JsonObject
            if ((o?.str("name")?.let(::words)?.trim()?.length ?: 0) > BottomLimits.NAME) refuse("name")
            val m = o?.takeIf { BottomIds.fileSafe(id) }?.let { BottomCodec.move(it, id) }
            if (m == null) lost = true
            m?.let { move(it, id) }
        }
        // Sounds in games are the player's to turn on, never a file's.
        val motion = (bottom["motion"] as? JsonObject)?.let { runCatching { BottomCodec.json.decodeFromJsonElement(Motion.serializer(), it) }.getOrNull() }
            ?.let { m -> motion(m) { id -> id.takeIf { moves.any { mv -> mv.id == id } } }.also { if (it.moves.size < m.moves.size) lost = true }.copy(soundInGame = false) }

        val setup = if (pages == null && look == null && background == null) null
            else Setup(id = "file", name = name(bottom.str("name"), true), pages = pages, look = look ?: ownTheme?.takeIf { pages == null || theme["bottom"] is JsonObject }?.let { LookRef(it.id) }, background = background, motion = motion)
        if (setup == null && own.isEmpty() && moves.isEmpty()) {
            // Only a theme: a plain theme is a look for the bottom screen too.
            if (ownTheme == null || bottom.keys.any { it == "pages" || it == "pieces" || it == "moves" }) throw LookFileException(LookProblem.NotALook)
            return Content(name(bottom.str("name"), true), Setup(id = "file", look = LookRef(ownTheme.id)), ownTheme, lostParts = lost, newer = newer)
        }
        // What nothing in the file uses stays out: pieces without a name that no page or group holds, and spare pictures.
        val used = HashSet(setup?.pages.orEmpty().flatMap { named(it.pieces) })
        for (p in own) if (p.name != null || p.id in used || (setup == null && p === own.first())) { used += p.id; used += named(OwnMake.group(p)) }
        val kept = own.filter { it.id in used }
        val seen = pictures(setup, kept)
        return Content(name(bottom.str("name"), true), setup, ownTheme?.takeIf { setup?.look?.theme == it.id }, kept, moves, pictures.filterKeys { it in seen }, lostPieces, lost, newer)
    }

    /** Refuses a raw own piece over a limit: more lines, letters, values or pieces than one may have. */
    private fun fits(o: JsonObject) {
        if ((o.str("name")?.let(::words)?.trim()?.length ?: 0) > BottomLimits.NAME) refuse("name")
        val parts = (o["parts"] as? JsonArray).orEmpty()
        if (parts.size > BottomLimits.PARTS) refuse("parts")
        // A piece is read from its first part alone (OwnMake.part).
        for (part in parts.take(1)) {
            val p = part as? JsonObject ?: continue
            val lines = (p["lines"] as? JsonArray).orEmpty()
            if (lines.size > OwnMake.LINES) refuse("lines")
            val segs = lines.map { l -> OwnMake.segs((l as? JsonPrimitive)?.content.orEmpty()) }
            // Counted as they stand first: cleaning words takes its time, and links clean away to nothing.
            if (segs.any { l -> l.size > BITS || l.sumOf { if (it is OwnSeg.Words) it.text.length else 0 } > LONGEST }) refuse("letters")
            if (segs.any { l -> l.sumOf { if (it is OwnSeg.Words) words(it.text).length else 0 } > OwnMake.LETTERS }) refuse("letters")
            if (segs.sumOf { l -> l.count { it is OwnSeg.Value } } > OwnMake.VALUES) refuse("values")
            if ((p.str("label")?.let(::words)?.length ?: 0) > OwnMake.LETTERS) refuse("letters")
            if ((p["pieces"] as? JsonArray).orEmpty().size > OwnMake.GROUP_PIECES) refuse("pieces in a group")
        }
    }

    /** [page] with no two pieces on one square: a piece in another's way goes to the first free place, smaller if it must; and how many found none. */
    private fun apart(page: Page): Pair<Page, Int> {
        var gone = 0
        val kept = ArrayList<Piece>()
        for (p in page.pieces) {
            val clear = p.kind == Kinds.STICKER || kept.none { it.kind != Kinds.STICKER && p.x < it.x + it.w && it.x < p.x + p.w && p.y < it.y + it.h && it.y < p.y + p.h }
            if (clear) { kept += p; continue }
            val sizes = listOf(p.w to p.h) + PageEdit.sizes.filter { it.first <= p.w && it.second <= p.h }.sortedByDescending { it.first * it.second }
            val spot = sizes.firstNotNullOfOrNull { (w, h) -> PageEdit.free(kept, w, h)?.let { p.copy(x = it.first, y = it.second, w = w, h = h) } }
            if (spot != null) kept += spot else gone++
        }
        return page.copy(pieces = kept) to gone
    }

    /** The look in theme.json: its own "bottom", else the plain theme's colours, corners and base. */
    private fun theme(o: JsonObject): OwnTheme? {
        val b = o["bottom"] as? JsonObject
        val called = name(b?.str("name") ?: o.str("name"), b != null)
        if (b != null) return OwnTheme(id = b.str("id")?.takeIf(BottomIds::fileSafe) ?: "t1", name = called, values = looks(b["values"] as? JsonObject))
        val colours = (o["colors"] as? JsonObject).orEmpty().filterKeys { it in LookDials.COLOURS }
        val corner = (o["shape"] as? JsonObject)?.get("corner")?.let { mapOf(LookDials.CORNER to it) }.orEmpty()
        val base = o.str("base")?.let { mapOf<String, JsonElement>(LookDials.BASE to JsonPrimitive("tandem/$it")) }.orEmpty()
        return looks(JsonObject(base + colours + corner)).takeIf { it.isNotEmpty() }?.let { OwnTheme(id = "t1", name = called, values = it) }
    }

    /** Every picture [setup] and [pieces] show, by id. */
    fun pictures(setup: Setup?, pieces: List<OwnPiece>): Set<String> {
        fun of(p: Piece) = p.takeIf { it.kind == Kinds.PICTURE }?.dial("of")?.takeIf { it != "art" && it != "box" && it != "latest" }
        return (
            listOfNotNull(setup?.background?.picture) + setup?.pages.orEmpty().flatMap { it.pieces.mapNotNull(::of) } +
                pieces.mapNotNull { OwnMake.picture(it)?.first } + pieces.flatMap { OwnMake.group(it).mapNotNull(::of) }
        ).toSet()
    }

    /**
     * [c] with every id made anew by [fresh], so nothing on the shelf is ever written over; and each picture's number
     * in the file by the id it now has.
     */
    fun renamed(c: Content, fresh: () -> String = { BottomIds.newPieceId() }): Pair<Content, Map<String, String>> {
        val pics = c.pictures.keys.associateWith { "p" + fresh() }
        val own = c.pieces.associate { it.id to "p" + fresh() }
        val moves = c.moves.associate { it.id to "v" + fresh() }
        val theme = c.theme?.let { it.id to "my" + fresh() }
        val groups = HashMap<String, String>()
        fun place(p: Piece): Piece = placedAs(p, pics, own).copy(group = p.group?.let { g -> groups.getOrPut(g) { "g" + fresh() } })
        val setup = c.setup?.let { s ->
            s.copy(
                id = "my" + fresh(), name = c.name,
                pages = s.pages?.map { page -> if (page.classic) page else page.copy(id = if (page.fits && BuiltIn.page(page.id) != null) page.id else fresh(), pieces = page.pieces.map(::place)) },
                look = s.look?.let { l -> if (l.theme == theme?.first) l.copy(theme = theme.second) else l },
                background = s.background?.let { b -> b.copy(picture = b.picture?.let { pics[it] }) },
                motion = s.motion?.let { m -> motion(m) { moves[it] } },
            )
        }
        return c.copy(
            setup = setup, theme = c.theme?.copy(id = theme!!.second, name = c.theme.name ?: c.name),
            pieces = c.pieces.mapIndexed { i, p ->
                val q = p.copy(id = own.getValue(p.id), name = p.name ?: c.name.takeIf { i == 0 && c.setup == null })
                when (OwnMake.kind(p)) {
                    OwnKinds.PICTURE -> OwnMake.picture(p)!!.let { (of, gif, frame) -> OwnMake.picture(q, of?.let { pics[it] }, gif, frame) }
                    OwnKinds.GROUP -> OwnMake.group(q, OwnMake.group(p).map { placedAs(it, pics, own) })
                    else -> q
                }
            },
            moves = c.moves.map { it.copy(id = moves.getValue(it.id)) }, pictures = c.pictures.mapKeys { pics.getValue(it.key) },
        ) to pics
    }

    private fun placedAs(p: Piece, pics: Map<String, String>, own: Map<String, String>): Piece {
        val id = OwnMake.idOf(p.kind)
        val of = p.takeIf { it.kind == Kinds.PICTURE }?.dial("of")?.let { pics[it] }
        return p.copy(kind = if (id == null) p.kind else OwnMake.kindId(own[id] ?: id), dials = if (of == null) p.dials else JsonObject(mapOf("of" to JsonPrimitive(of))))
    }
}
