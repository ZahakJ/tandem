package io.github.zahakj.tandem.bottom

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

/** The twelve values a piece of one's own may show. A piece names a value; it never says how to get it. */
object OwnValues {
    const val TIME = "time"
    const val DATE = "date"
    const val FRAMES = "frames"
    const val BATTERY = "battery"
    const val PLAYTIME = "playtime"
    const val RUN = "run"
    const val TROPHIES = "trophies"
    const val GAME = "game"
    const val HEAT = "heat"
    const val FAN = "fan"
    const val GPU = "gpu"
    const val POWER = "power"

    val all = listOf(TIME, DATE, FRAMES, BATTERY, PLAYTIME, RUN, TROPHIES, GAME, HEAT, FAN, GPU, POWER)

    /** Those that are a share of a whole, so a dial or a bar can show them. */
    val measured = listOf(BATTERY, FRAMES, TROPHIES, GPU, HEAT, FAN, POWER)

    /** How often a value can change: 2 each second, 1 each minute, 0 never while the page shows. */
    fun pace(value: String): Int = when (value) {
        FRAMES, RUN, HEAT, FAN, GPU, POWER -> 2
        TIME, BATTERY, PLAYTIME -> 1
        else -> 0
    }
}

/** What a piece of one's own is made as. */
object OwnKinds {
    const val WORDS = "words"
    const val FACE = "face"
    const val PICTURE = "picture"
    const val STICKER = "sticker"
    const val GROUP = "group"
    /** What an [OwnPiece] can be. A sticker is a piece of Tandem's with dials ([Kinds.STICKER]): it needs no file. */
    val all = listOf(PICTURE, WORDS, FACE, GROUP)
}

/** One part of a line: words as typed, or one of the [OwnValues]. */
sealed class OwnSeg {
    data class Words(val text: String) : OwnSeg()
    data class Value(val name: String) : OwnSeg()
}

/** One value drawn the player's way: a gauge, a bar, stars or a ring. */
data class OwnFace(
    val value: String = OwnValues.BATTERY,
    val face: String = "gauge",
    /** 0: smooth; else the bar's blocks or the stars. */
    val steps: Int = 0,
    /** A colour of the look by name ("mint", "sky", "peach", "butter", "lavender", "accent") or "#RRGGBB". */
    val colour: String = "mint",
    /** The mark, in hundredths, past which the colour turns; null: never. */
    val warnAt: Int? = null,
    val warnBelow: Boolean = true,
    val warnColour: String = "peach",
    /** The words under it; null: the value's own name; empty: none. */
    val label: String? = null,
    /** Fills from the end of the line instead of its start. */
    val fromEnd: Boolean = false,
)

/** A sticker: one of the shipped drawings, in a colour, turned. */
data class OwnSticker(val shape: String = "star", val colour: String = "butter", val turn: Int = 0)

/**
 * Making and reading pieces of one's own ([OwnPiece]). A piece holds one part that says what it is; everything in
 * it is data with a fixed meaning, cut to its limits when read. Nothing here draws or saves.
 */
object OwnMake {
    const val LINES = 3
    const val LETTERS = 40
    const val VALUES = 6
    const val GROUP_PIECES = 12
    val FACES = listOf("gauge", "bar", "stars", "ring")
    val STEPS = listOf(0, 3, 5, 8, 10)
    val COLOURS = listOf("mint", "sky", "peach", "butter", "lavender", "accent", "text")
    /** Off, then the marks a warning can sit at: below a fifth, below a half, above four fifths, above nine tenths. */
    val WARNINGS: List<Pair<Int, Boolean>?> = listOf(null, 20 to true, 50 to true, 80 to false, 90 to false)
    val SHAPES = listOf(
        "star", "heart", "bolt", "moon", "flag", "pip", "sun", "cloud", "drop", "leaf", "flame", "note",
        "crown", "gem", "spark", "flower", "circle", "ring", "square", "triangle", "arrow", "check", "cross", "plus",
    )
    val TURNS = (0 until 360 step 15).toList()

    fun kindId(id: String) = "own/$id"
    /** The own piece a placed piece's kind names, or null for Tandem's and others. */
    fun idOf(kind: String): String? = kind.removePrefix("own/").takeIf { kind.startsWith("own/") && BottomIds.fileSafe(it) }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
    private fun obj(vararg pairs: Pair<String, JsonElement?>) = JsonObject(pairs.mapNotNull { (k, v) -> v?.let { k to it } }.toMap())
    private fun s(v: String?) = v?.let(::JsonPrimitive)

    private fun part(p: OwnPiece): JsonObject? = p.parts.firstOrNull()

    /** What [p] is: one of [OwnKinds], or null when it says nothing this Tandem knows. */
    fun kind(p: OwnPiece): String? = part(p)?.str("type")?.takeIf { it in OwnKinds.all }

    // ---- words and values ----

    /** Plain letters only: no control characters, no braces of its own, one line. */
    private fun plain(text: String): String = text.filter { it != '{' && it != '}' && !it.isISOControl() }

    /** A line as written, "Played {playtime}": its words and values in order. A name that is no value stays out. */
    fun segs(line: String): List<OwnSeg> {
        val out = ArrayList<OwnSeg>()
        var i = 0
        while (i < line.length) {
            val open = line.indexOf('{', i)
            val close = if (open < 0) -1 else line.indexOf('}', open)
            if (open < 0 || close < 0) { plain(line.substring(i)).takeIf { it.isNotEmpty() }?.let { out += OwnSeg.Words(it) }; break }
            plain(line.substring(i, open)).takeIf { it.isNotEmpty() }?.let { out += OwnSeg.Words(it) }
            line.substring(open + 1, close).trim().takeIf { it in OwnValues.all }?.let { out += OwnSeg.Value(it) }
            i = close + 1
        }
        return out
    }

    fun line(segs: List<OwnSeg>): String = segs.joinToString("") { if (it is OwnSeg.Words) plain(it.text) else "{" + (it as OwnSeg.Value).name + "}" }

    /** [lines] within the limits: three lines, forty letters of words a line, six values in all; empty lines go. */
    fun tidy(lines: List<String>): List<String> {
        var values = 0
        return lines.map { l ->
            var letters = 0
            line(segs(l).mapNotNull { seg ->
                when (seg) {
                    is OwnSeg.Value -> if (values < VALUES) { values++; seg } else null
                    is OwnSeg.Words -> seg.text.take(LETTERS - letters).takeIf { it.isNotEmpty() }?.let { letters += it.length; OwnSeg.Words(it) }
                }
            })
        }.filter { it.isNotBlank() }.take(LINES)
    }

    fun lines(p: OwnPiece): List<String> = (part(p)?.get("lines") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { v -> v.isString }?.content }?.let(::tidy).orEmpty()

    /** How large the words are: 0 small, 1 as usual, 2 large. */
    fun size(p: OwnPiece): Int = (part(p)?.int("size") ?: 1).coerceIn(0, 2)

    fun words(p: OwnPiece, lines: List<String>, size: Int = size(p)): OwnPiece =
        p.copy(parts = listOf(obj("type" to s(OwnKinds.WORDS), "lines" to JsonArray(tidy(lines).map(::JsonPrimitive)), "size" to JsonPrimitive(size.coerceIn(0, 2)))))

    // ---- one value with a face ----

    private fun colour(v: String?, or: String): String = v?.takeIf { it in COLOURS || LookDials.colour(it) != null } ?: or

    fun face(p: OwnPiece): OwnFace? {
        val o = part(p)?.takeIf { it.str("type") == OwnKinds.FACE } ?: return null
        return OwnFace(
            value = o.str("value")?.takeIf { it in OwnValues.measured } ?: OwnValues.BATTERY,
            face = o.str("face")?.takeIf { it in FACES } ?: "gauge",
            steps = (o.int("steps") ?: 0).coerceIn(0, 12),
            colour = colour(o.str("colour"), "mint"),
            warnAt = o.int("warnAt")?.coerceIn(1, 99),
            warnBelow = o.bool("warnBelow") ?: true,
            warnColour = colour(o.str("warnColour"), "peach"),
            label = o.str("label")?.let(::plain)?.take(LETTERS),
            fromEnd = o.bool("fromEnd") ?: false,
        )
    }

    fun face(p: OwnPiece, f: OwnFace): OwnPiece = p.copy(parts = listOf(obj(
        "type" to s(OwnKinds.FACE), "value" to s(f.value), "face" to s(f.face), "steps" to JsonPrimitive(f.steps), "colour" to s(f.colour),
        "warnAt" to f.warnAt?.let(::JsonPrimitive), "warnBelow" to JsonPrimitive(f.warnBelow), "warnColour" to s(f.warnColour),
        "label" to s(f.label?.let(::plain)?.take(LETTERS)), "fromEnd" to JsonPrimitive(f.fromEnd),
    )))

    /** The colour name a face wears at [share] (0..1) of its whole. */
    fun colourAt(f: OwnFace, share: Float?): String {
        val at = f.warnAt ?: return f.colour
        val s = share ?: return f.colour
        return if (if (f.warnBelow) s * 100f < at else s * 100f > at) f.warnColour else f.colour
    }

    // ---- a picture ----

    /** The picture's id in Tandem's own pictures, whether it moves, and how it is framed (x, y, zoom). */
    fun picture(p: OwnPiece): Triple<String?, Boolean, List<Float>?>? {
        val o = part(p)?.takeIf { it.str("type") == OwnKinds.PICTURE } ?: return null
        val frame = (o["frame"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.floatOrNull }?.takeIf { it.size == 3 && it.all { v -> v.isFinite() } }
        return Triple(o.str("of")?.takeIf(BottomIds::fileSafe), o.bool("gif") ?: false, frame)
    }

    fun picture(p: OwnPiece, of: String?, gif: Boolean, frame: List<Float>? = null): OwnPiece = p.copy(parts = listOf(obj(
        "type" to s(OwnKinds.PICTURE), "of" to s(of?.takeIf(BottomIds::fileSafe)), "gif" to JsonPrimitive(gif), "frame" to frame?.takeIf { it.size == 3 }?.let { f -> JsonArray(f.map(::JsonPrimitive)) },
    )))

    // ---- a sticker ----

    /** The sticker a placed piece of [Kinds.STICKER] is, by its dials. */
    fun sticker(p: Piece): OwnSticker =
        OwnSticker(p.dial("shape")?.takeIf { it in SHAPES } ?: "star", colour(p.dial("colour"), "butter"), ((p.dial("turn")?.toIntOrNull() ?: 0) % 360 + 360) % 360 / 15 * 15)

    fun sticker(p: Piece, st: OwnSticker): Piece =
        p.copy(dials = obj("shape" to s(st.shape), "colour" to s(st.colour), "turn" to s(st.turn.toString())))

    // ---- a group ----

    /** The pieces a group holds, from its own corner (0, 0): never another group, never a piece off the grid. */
    fun group(p: OwnPiece): List<Piece> {
        val o = part(p)?.takeIf { it.str("type") == OwnKinds.GROUP } ?: return emptyList()
        return (o["pieces"] as? JsonArray).orEmpty().mapNotNull { e ->
            val q = e as? JsonObject ?: return@mapNotNull null
            val kind = q.str("kind")?.take(BottomLimits.ID) ?: return@mapNotNull null
            val x = q.int("x") ?: 0; val y = q.int("y") ?: 0; val w = q.int("w") ?: 1; val h = q.int("h") ?: 1
            if (x < 0 || y < 0 || w < 1 || h < 1 || x + w > BottomGrid.COLUMNS || y + h > BottomGrid.ROWS) return@mapNotNull null
            Piece(id = "", kind = kind, x = x, y = y, w = w, h = h, style = q.str("style")?.take(BottomLimits.ID), dials = (q["dials"] as? JsonObject)?.takeIf { it.toString().length <= BottomLimits.DIALS })
        }.take(GROUP_PIECES)
    }

    /** [pieces] as a group, moved so its corner is (0, 0). */
    fun group(p: OwnPiece, pieces: List<Piece>): OwnPiece {
        val left = pieces.minOfOrNull { it.x } ?: 0
        val top = pieces.minOfOrNull { it.y } ?: 0
        return p.copy(parts = listOf(obj("type" to s(OwnKinds.GROUP), "pieces" to JsonArray(pieces.take(GROUP_PIECES).map { q ->
            obj("kind" to s(q.kind), "x" to JsonPrimitive(q.x - left), "y" to JsonPrimitive(q.y - top), "w" to JsonPrimitive(q.w), "h" to JsonPrimitive(q.h), "style" to s(q.style), "dials" to q.dials)
        }))))
    }

    /** The squares a group takes: across and down. */
    fun span(pieces: List<Piece>): Pair<Int, Int> = (pieces.maxOfOrNull { it.x + it.w } ?: 1) to (pieces.maxOfOrNull { it.y + it.h } ?: 1)

    /**
     * [page] with the group's pieces in the first place its whole span is free, sharing a new [tag]; null when there
     * is no such place or the page would hold too many pieces.
     */
    fun place(page: Page, group: List<Piece>, tag: String, ids: () -> String): Page? {
        if (group.isEmpty() || page.pieces.count { it.kind != Kinds.STICKER } + group.size > BottomGrid.CALM_PIECES) return null
        val (w, h) = span(group)
        for (y in 0..BottomGrid.ROWS - h) for (x in 0..BottomGrid.COLUMNS - w) {
            val moved = group.map { it.copy(id = ids(), x = it.x + x, y = it.y + y, group = tag) }
            if (moved.none { a -> page.pieces.any { b -> a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h } }) return page.copy(pieces = page.pieces + moved)
        }
        return null
    }

    /**
     * [page] with the piece [id] and all that share its group moved by ([dx], [dy]); null when any of them would
     * leave the grid or land on a piece outside the group.
     */
    fun moveGroup(page: Page, id: String, dx: Int, dy: Int): Page? {
        val p = page.pieces.firstOrNull { it.id == id } ?: return null
        val tag = p.group
        val ours = page.pieces.filter { it.id == id || (tag != null && it.group == tag) }
        val moved = ours.map { it.copy(x = it.x + dx, y = it.y + dy) }
        if (moved.any { it.x < 0 || it.y < 0 || it.x + it.w > BottomGrid.COLUMNS || it.y + it.h > BottomGrid.ROWS }) return null
        val others = page.pieces.filter { o -> ours.none { it.id == o.id } }
        if (moved.any { a -> others.any { b -> a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h } }) return null
        return page.copy(pieces = page.pieces.map { o -> moved.firstOrNull { it.id == o.id } ?: o })
    }

    // ---- all kinds ----

    /** The piece a kind starts as: something that already works, to change from there. */
    fun start(kind: String, id: String, name: String): OwnPiece {
        val p = OwnPiece(id = id, name = name.take(BottomLimits.NAME))
        return when (kind) {
            OwnKinds.WORDS -> words(p, listOf("{game}", "{run}"))
            OwnKinds.FACE -> face(p, OwnFace())
            OwnKinds.PICTURE -> picture(p, null, false)
            else -> group(p, emptyList())
        }
    }

    /** The squares a new piece of [kind] takes. */
    fun squares(kind: String): Pair<Int, Int> = when (kind) { OwnKinds.WORDS -> 2 to 1; OwnKinds.FACE -> 2 to 1; OwnKinds.PICTURE -> 2 to 2; else -> 1 to 1 }

    /** The values [p] shows. */
    fun values(p: OwnPiece): List<String> = when (kind(p)) {
        OwnKinds.WORDS -> lines(p).flatMap { segs(it) }.filterIsInstance<OwnSeg.Value>().map { it.name }
        OwnKinds.FACE -> listOfNotNull(face(p)?.value)
        else -> emptyList()
    }

    /** How often [p] can change, as its fastest value does ([OwnValues.pace]): never faster than each second. */
    fun pace(p: OwnPiece): Int = values(p).maxOfOrNull(OwnValues::pace) ?: 0

    /** [p] as it is kept: its one part read and written again, so nothing unknown or over a limit stays in. */
    fun tidy(p: OwnPiece): OwnPiece? = when (kind(p)) {
        OwnKinds.WORDS -> words(p, lines(p))
        OwnKinds.FACE -> face(p, face(p) ?: OwnFace())
        OwnKinds.PICTURE -> picture(p)?.let { (of, gif, frame) -> picture(p, of, gif, frame) }
        OwnKinds.GROUP -> group(p, group(p))
        else -> null
    }?.copy(tick = when (pace(p)) { 2 -> "second"; 1 -> "minute"; else -> "still" })
}
