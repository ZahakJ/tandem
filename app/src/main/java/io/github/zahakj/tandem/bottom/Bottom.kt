package io.github.zahakj.tandem.bottom

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/*
 * The bottom screen during a game, as data: pages of pieces on a grid, with a look, a background and motion. Four
 * blocks, each read and written without the others, so one can be taken from another setup alone. Pure: no Android,
 * no drawing (ui/BottomPages.kt draws; BottomFiles.kt reads and writes).
 *
 * Everything that names something is an open string. A piece's kind is "tandem/<name>" for the built-in ones and
 * "own/<id>" for one made of data; a kind this build doesn't know is kept as it came and saved again, never dropped.
 */

/** The grid every page is laid on. */
object BottomGrid {
    const val COLUMNS = 6
    const val ROWS = 5
    const val MAX_PAGES = 5
    /** More than a full page of single squares is never needed. */
    const val MAX_PIECES = COLUMNS * ROWS
    /** As many as the editor puts on one page: past this a page stops reading at a glance, and another page is the place. */
    const val CALM_PIECES = 12
    /** Stickers lie over the pieces and take no square from them; so many a page. */
    const val MAX_STICKERS = 12
}

/** The format's version, at the top of every file. A file from a later version is read for what is known in it. */
const val BOTTOM_VERSION = 1

/** How often a piece changes what it shows: redrawn on change only, once a second, or on every frame of the steady clock. */
enum class Tick { Still, Second, Live }

/**
 * One piece on a page: what it is, the squares it covers, and how it is set.
 * [id] is short and random, and stays with the piece wherever it moves. [group]: pieces put down together share a tag
 * and move together; they are ordinary pieces, never nested.
 */
@Serializable
data class Piece(
    val id: String,
    val kind: String,
    val x: Int = 0,
    val y: Int = 0,
    val w: Int = 1,
    val h: Int = 1,
    val style: String? = null,
    val dials: JsonObject? = null,
    val group: String? = null,
) {
    fun dial(name: String): String? = (dials?.get(name) as? JsonPrimitive)?.content
}

/**
 * A page. [measure]: how its rows are measured. "squares" is the grid's equal squares; "classic" keeps each row as
 * tall as its piece has always been, and belongs to the built-in pages as they ship. "fit" is the same squares with rows
 * as tall as what is in them ([FitRows]), for pages without boxes. Anything else reads as squares.
 */
@Serializable
data class Page(
    val id: String,
    val name: String? = null,
    val measure: String? = null,
    val pieces: List<Piece> = emptyList(),
    /** "art": this page stands on the game's art whatever the setup's look (a game page kept among others from before looks had one). */
    val ground: String? = null,
) {
    val classic: Boolean get() = measure == MEASURE_CLASSIC

    /** Its rows are as tall as what is in them. */
    val fits: Boolean get() = measure == MEASURE_FIT

    /** Nothing on it changes by the second, so no clock need run for it. */
    val quiet: Boolean get() = fits && pieces.all { it.kind == Kinds.TITLE || Kinds.tick(it) == Tick.Still }

    /** The measure this page has once a piece of it is changed. */
    val onGrid: String get() = if (fits) MEASURE_FIT else MEASURE_SQUARES

    /** The rows of the page, top to bottom, each from the start side. */
    fun rows(): List<List<Piece>> = pieces.groupBy { it.y }.toSortedMap().values.map { r -> r.sortedBy { it.x } }

    fun has(kind: String): Boolean = pieces.any { it.kind == kind }

    companion object {
        const val MEASURE_CLASSIC = "classic"
        const val MEASURE_SQUARES = "squares"
        const val MEASURE_FIT = "fit"
        const val GROUND_ART = "art"
    }
}

/** The look block: a theme by its id, and only what differs from it. */
@Serializable
data class LookRef(val theme: String = BottomIds.THEME_HOME, val over: JsonObject? = null)

/** The background block: "plain", "gradient", "grid" (faint lines), "art" (the game's), "top" (the game's along the top, fading into a ground made from it), "picture" or "gif", the last two with a picture kept in Tandem's files. */
@Serializable
data class Background(val kind: String = "plain", val picture: String? = null, val dim: Float? = null, /** A gradient's direction in degrees: 0 across, 90 down. */ val angle: Int? = null,
    /** A gradient's two or three colours, "#RRGGBB"; null: a pair from the look. */ val colours: List<String>? = null,
    /** How an own picture is framed: x, y, zoom; null: filled from its middle. */ val frame: List<Float>? = null,
)

/**
 * The motion block: a move's id for each moment, written as { "<moment>": "<move id>", "soundInGame": false }. A moment
 * that isn't named keeps the classic move.
 */
@Serializable(with = MotionSerializer::class)
data class Motion(val moves: Map<String, String> = emptyMap(), val soundInGame: Boolean = false) {
    fun moveFor(moment: String): String = moves[moment] ?: BottomIds.MOVE_CLASSIC
}

internal object MotionSerializer : kotlinx.serialization.KSerializer<Motion> {
    private const val SOUND = "soundInGame"
    override val descriptor = JsonObject.serializer().descriptor
    override fun serialize(encoder: kotlinx.serialization.encoding.Encoder, value: Motion) = encoder.encodeSerializableValue(
        JsonObject.serializer(),
        JsonObject(value.moves.mapValues { JsonPrimitive(it.value) } + (SOUND to JsonPrimitive(value.soundInGame))),
    )
    override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): Motion {
        val o = decoder.decodeSerializableValue(JsonObject.serializer())
        return Motion(
            o.filter { it.key != SOUND && (it.value as? JsonPrimitive)?.isString == true }.mapValues { (it.value as JsonPrimitive).content },
            (o[SOUND] as? JsonPrimitive)?.booleanOrNull ?: false,
        )
    }
}

/**
 * A setup: a name and the four blocks. A block left out is the built-in one, so a setup can be only a look, or only
 * pages.
 */
@Serializable
data class Setup(
    val version: Int = BOTTOM_VERSION,
    val id: String,
    val name: String? = null,
    val pages: List<Page>? = null,
    val look: LookRef? = null,
    val background: Background? = null,
    val motion: Motion? = null,
) {
    /** This setup with the named blocks of [other]: "pieces" (its pages), "look" (with its background) or "motion". */
    fun taking(other: Setup, vararg parts: String): Setup = copy(
        pages = if (PART_PIECES in parts) other.pages else pages,
        look = if (PART_LOOK in parts) other.look else look,
        background = if (PART_LOOK in parts) other.background else background,
        motion = if (PART_MOTION in parts) other.motion else motion,
    )

    companion object {
        const val PART_PIECES = "pieces"
        const val PART_LOOK = "look"
        const val PART_MOTION = "motion"
    }
}

/** A theme of one's own: a name and its values, by name (colours as #RRGGBB, numbers as they are), and the background it was kept with. */
@Serializable
data class OwnTheme(val version: Int = BOTTOM_VERSION, val id: String = "", val name: String? = null, val values: JsonObject? = null, val background: Background? = null)

/** A finished look of Tandem's, with the background it is shown on. */
class BuiltInLook(val theme: OwnTheme, val background: Background)

/** Four finished looks, to start from. None frames its cards: an edge is a choice, and the blueprint's thin line is the one that comes with a look. */
object BuiltInLooks {
    private fun look(id: String, base: String, background: Background, vararg values: Pair<String, String>) =
        BuiltInLook(OwnTheme(id = id, values = JsonObject((values.toList() + (LookDials.BASE to base)).associate { it.first to JsonPrimitive(it.second) })), background)

    val list = listOf(
        look(
            "tandem/look-arcade", "tandem/pastel-night", Background(kind = "gradient", angle = 90, colours = listOf("#2B1055", "#7A2A6B", "#FF7A59")),
            "background" to "#1A0B33", "card" to "#1D1038", "text" to "#FFF4E6", "accent" to "#FFC857", "mint" to "#5EF2C2", "peach" to "#FF5DA2", "lavender" to "#B28DFF",
            "sky" to "#6BD0FF", "butter" to "#FFC857", "corner" to "10", "edge" to "none", "type" to "mono", "graph" to "line", "dials" to "blocks", "glass" to "solid",
        ),
        look(
            "tandem/look-blueprint", "tandem/coral", Background(kind = "grid", colours = listOf("#3C6CB0")),
            "background" to "#0E3A73", "card" to "#0E3A73", "text" to "#F2F8FF", "accent" to "#FFFFFF", "mint" to "#9BF0E1", "peach" to "#FFB38A", "lavender" to "#C9C2FF",
            "sky" to "#9BD1FF", "butter" to "#FFE08A", "corner" to "0", "edge" to "line", "edgeColour" to "#DCEBFF", "type" to "mono", "graph" to "line", "dials" to "needle", "glass" to "none",
        ),
        look(
            "tandem/look-mint", "tandem/paper", Background(),
            "background" to "#DDF0E4", "card" to "#FFFFFF", "text" to "#173B2D", "accent" to "#E4572E", "mint" to "#1F7A55", "peach" to "#E4572E", "lavender" to "#6C4FB3",
            "sky" to "#1F6F9C", "butter" to "#B07A00", "corner" to "22", "edge" to "none", "type" to "serif", "graph" to "dots", "dials" to "arc", "glass" to "solid",
        ),
        look(
            "tandem/look-gum", "tandem/mist", Background(kind = "gradient", angle = 0, colours = listOf("#FFC2E2", "#D9C7FF", "#BFE3FF")),
            "background" to "#FFD6EC", "card" to "#FFFFFF", "text" to "#4A2545", "accent" to "#FF4F9A", "mint" to "#12997A", "peach" to "#FF4F9A", "lavender" to "#7B5BD6",
            "sky" to "#2D8FD1", "butter" to "#C98500", "corner" to "36", "edge" to "none", "type" to "rounded", "graph" to "bars", "dials" to "arc", "glass" to "0.72",
        ),
    )

    fun of(id: String): BuiltInLook? = list.firstOrNull { it.theme.id == id }
}

/** A move of one's own: its dials (leaves, arrives, pieces, direction, speed, feel, sound), by name. */
@Serializable
data class OwnMove(val version: Int = BOTTOM_VERSION, val id: String = "", val name: String? = null, val dials: JsonObject? = null)

/** A piece made of data: a name, how often it changes, and the parts it is drawn from. */
@Serializable
data class OwnPiece(val version: Int = BOTTOM_VERSION, val id: String = "", val name: String? = null, val tick: String? = null, val parts: List<JsonObject> = emptyList())

/** Which setup is on, and what differs for one system ("system/<id>") or one game ("game/<key>"): a setup's id each. */
@Serializable
data class Chosen(val version: Int = BOTTOM_VERSION, val setup: String = BottomIds.SETUP_CLASSIC, val scopes: Map<String, String> = emptyMap()) {
    /** The nearest wins: the game, then its system, then every game. */
    fun setupFor(system: String?, game: String?): String =
        game?.let { scopes["game/$it"] } ?: system?.let { scopes["system/$it"] } ?: setup
}

/** The fixed ids of what Tandem ships. */
object BottomIds {
    const val SETUP_CLASSIC = "tandem/classic"
    const val PAGE_COMPANION = "tandem/companion"
    const val PAGE_MONITOR = "tandem/monitor"
    const val PAGE_PLAY = "tandem/play/1"
    /** The home's own theme, whatever it is. */
    const val THEME_HOME = "tandem/home"
    const val THEME_NIGHT = "tandem/night"
    /** Made from the game's art: its tone in the ground, on the home's theme. */
    const val THEME_ART = "tandem/art"
    const val PAGE_OPEN_MONITOR = "tandem/native/2"
    const val SETUP_NATIVE = "tandem/native"
    const val MOVE_CLASSIC = "tandem/classic"

    /** The five moments a move belongs to. */
    val MOMENTS = listOf("pages", "game", "monitor", "off", "wake")

    private val own = Regex("[A-Za-z0-9]{1,24}")

    /** Whether [id] may name a file: short, letters and digits only. Checked before any id from a file becomes a path. */
    fun fileSafe(id: String): Boolean = own.matches(id)

    /** A piece's stable id: six letters and digits. */
    fun newPieceId(random: kotlin.random.Random = kotlin.random.Random.Default): String =
        buildString { repeat(6) { append("abcdefghijklmnopqrstuvwxyz0123456789"[random.nextInt(36)]) } }

    /** The file id behind "own/<id>", or null when [kind] is no such kind or its id may not name a file. */
    fun ownId(kind: String): String? = kind.removePrefix("own/").takeIf { kind.startsWith("own/") && fileSafe(it) }
}

/** The kinds of piece Tandem draws today. */
object Kinds {
    /** The game's card: Pip, its name and how long. Dial "face": "companion" (with Pip beside it) or "monitor". */
    const val TITLE = "tandem/title"
    /** Buttons. Dial "set": "game" (the Monitor and this game's tools), "apps", "levels", "chips", "bar". Dial "tint": "one" draws every mark in the look's accent. Dial "part" of "game" without a box: "captures" (Screenshot and Clip) or "rest" (all else there is to do). */
    const val BUTTONS = "tandem/buttons"
    const val FRAMES = "tandem/frames"
    const val GRAPH = "tandem/graph"
    /** Readings. Dial "of": the ones shown, in order, of gpu, cpu, heat, power, memory, fan; none named is all of them. */
    const val READINGS = "tandem/readings"
    /** Pip and a word on how the game runs. */
    const val PIP = "tandem/pip"
    /** Style "digital", "bare" (no card) or "hands"; dial "date": "on". */
    const val CLOCK = "tandem/clock"
    const val BATTERY = "tandem/battery"
    /** This run and the total; style "week": the last seven days as bars. */
    const val PLAYTIME = "tandem/playtime"
    const val NOTES = "tandem/notes"
    /** Dial "of": "art" (the game's), "box", "latest" (the player's own latest of the game) or the id of a picture of one's own. */
    const val PICTURE = "tandem/picture"
    const val TROPHIES = "tandem/trophies"
    const val MUSIC = "tandem/music"
    /** The game's logo, or its name where it has none. */
    const val LOGO = "tandem/logo"
    /** A drawing that lies over the page, in a colour, turned (dials "shape", "colour", "turn"). */
    const val STICKER = "tandem/sticker"

    val all = listOf(TITLE, LOGO, BUTTONS, FRAMES, GRAPH, READINGS, PIP, CLOCK, BATTERY, PLAYTIME, NOTES, PICTURE, TROPHIES, MUSIC)

    /** The readings a piece can show, in their usual order. */
    val READS = listOf("gpu", "cpu", "heat", "power", "memory", "fan")

    /** What only the open readings show: how long a frame takes, the slowest hundredth, this run. */
    val MORE_READS = listOf("frame", "low", "run")

    fun reads(p: Piece): List<String> = p.dial("of")?.split(',')?.map { it.trim() }?.filter { it in READS || it in MORE_READS }?.distinct()?.takeIf { it.isNotEmpty() } ?: READS

    /** How often each built-in kind changes; anything else is still until it says otherwise. */
    fun tick(p: Piece): Tick = when (p.kind) {
        GRAPH -> Tick.Live
        TITLE, FRAMES, READINGS, PIP, CLOCK, BATTERY, PLAYTIME -> Tick.Second
        else -> Tick.Still
    }

    /** Whether [p] shows something the Monitor reads: the page samples only while one of these is on it. */
    fun sampled(kind: String): Boolean = kind == FRAMES || kind == GRAPH || kind == READINGS || kind == PIP

/** Whether [p] closes the game itself; a page with none gets the frame's own small Close game. A title under three squares wide has no room for it. */
    fun closesGame(p: Piece): Boolean =
        (p.kind == TITLE && !OpenStyle.has(p) && p.w >= 3 && p.dial("face") != "monitor" && p.dial("close") != "off") || (p.kind == BUTTONS && (p.dial("set") == "close" || (p.dial("set") == "game" && OpenStyle.has(p) && p.dial("part") != "captures")))
}

/** What Tandem ships: the classic setup, whose two pages are today's Companion and Monitor. */
object BuiltIn {
    private fun dials(vararg pairs: Pair<String, String>) = JsonObject(pairs.associate { it.first to JsonPrimitive(it.second) })

    val companion = Page(
        BottomIds.PAGE_COMPANION, measure = Page.MEASURE_CLASSIC,
        pieces = listOf(
            Piece("cotitl", Kinds.TITLE, 0, 0, 6, 1, dials = dials("face" to "companion")),
            Piece("cogame", Kinds.BUTTONS, 0, 1, 6, 2, style = "tiles", dials = dials("set" to "game")),
            Piece("coapps", Kinds.BUTTONS, 0, 3, 6, 1, style = "tiles", dials = dials("set" to "apps")),
            Piece("colevl", Kinds.BUTTONS, 0, 4, 6, 1, style = "pills", dials = dials("set" to "levels")),
        ),
    )

    val monitor = Page(
        BottomIds.PAGE_MONITOR, measure = Page.MEASURE_CLASSIC,
        pieces = listOf(
            Piece("motitl", Kinds.TITLE, 0, 0, 6, 1, dials = dials("face" to "monitor")),
            Piece("mofram", Kinds.FRAMES, 0, 1, 2, 1, style = "number"),
            Piece("mochip", Kinds.BUTTONS, 2, 1, 4, 1, style = "pills", dials = dials("set" to "chips")),
            Piece("mograf", Kinds.GRAPH, 0, 2, 6, 1, style = "bars"),
            Piece("moread", Kinds.READINGS, 0, 3, 6, 1, style = "bar"),
            Piece("mobar0", Kinds.BUTTONS, 0, 4, 6, 1, style = "tiles", dials = dials("set" to "bar")),
        ),
    )

    val classic = Setup(id = BottomIds.SETUP_CLASSIC, pages = listOf(companion, monitor), look = LookRef(), background = Background(), motion = Motion())

    fun page(id: String): Page? = setups.firstNotNullOfOrNull { s -> s.pages.orEmpty().firstOrNull { it.id == id } }

    private fun p(id: String, kind: String, x: Int, y: Int, w: Int, h: Int, style: String? = null, vararg d: Pair<String, String>) =
        Piece(id, kind, x, y, w, h, style, if (d.isEmpty()) null else dials(*d))

    private fun one(id: String, theme: String, pieces: List<Piece>, background: Background = Background(), over: JsonObject? = null) = Setup(
        id = "tandem/$id", pages = listOf(Page("tandem/$id/1", pieces = pieces)), look = LookRef("tandem/$theme", over), background = background, motion = Motion(),
    )

    /** How the game runs, in three rows: the frames large with their graph, the readings, the switches. */
    val tuner = one("tuner", "oled", listOf(
        p("tugraf", Kinds.GRAPH, 0, 0, 6, 2, "bars", "figure" to "on"),
        p("turead", Kinds.READINGS, 0, 2, 6, 2, "ring"), p("tuchip", Kinds.BUTTONS, 0, 4, 6, 1, "cards", "set" to "chips"),
    ))

    /** A picture and notes, side by side. */
    val desk = one("desk", "paper", listOf(
        p("depict", Kinds.PICTURE, 0, 0, 4, 4, null, "of" to "art"), p("denote", Kinds.NOTES, 4, 0, 2, 4),
        p("degame", Kinds.BUTTONS, 0, 4, 4, 1, "tiles", "set" to "game", "tint" to "one"), p("declok", Kinds.CLOCK, 4, 4, 2, 1, "digital"),
    ))

    /** A clock, the week, the levels. */
    val night = one("night", "coral", listOf(
        p("niclok", Kinds.CLOCK, 0, 0, 6, 2, "bare", "date" to "on"), p("niweek", Kinds.PLAYTIME, 0, 2, 6, 2, "week"),
        p("nilevl", Kinds.BUTTONS, 0, 4, 6, 1, "cards", "set" to "levels", "tint" to "one"),
    ), Background(kind = "art", dim = 0.38f), JsonObject(mapOf("glass" to JsonPrimitive(0.95f))))

    /** The game's art and nothing in its way. */
    val frame = one("frame", "pastel-night", listOf(
        p("frclok", Kinds.CLOCK, 0, 0, 2, 1, "bare"), p("frlogo", Kinds.LOGO, 0, 2, 6, 2),
        p("frplay", Kinds.PLAYTIME, 0, 4, 2, 1), p("frfram", Kinds.FRAMES, 2, 4, 1, 1, "tag"),
    ), Background(kind = "art"), JsonObject(mapOf("glass" to JsonPrimitive(0.82f))))

    /** What is won, and what is left. */
    val trophies = one("trophies", "hearth", listOf(
        p("trtrop", Kinds.TROPHIES, 0, 0, 4, 4), p("trpict", Kinds.PICTURE, 4, 0, 2, 2, null, "of" to "box"),
        p("trplay", Kinds.PLAYTIME, 4, 2, 2, 2, "week"), p("trtitl", Kinds.TITLE, 0, 4, 6, 1, null, "close" to "off"),
    ))

    /** The time, the notes, the game's buttons and the levels: four cards, in one tint. */
    val cosy = one("cosy", "pastel-night", listOf(
        p("coclok", Kinds.CLOCK, 0, 0, 2, 3, "hands"), p("conote", Kinds.NOTES, 2, 0, 4, 3),
        p("cogam2", Kinds.BUTTONS, 0, 3, 6, 1, "tiles", "set" to "game", "tint" to "one"), p("colevl", Kinds.BUTTONS, 0, 4, 6, 1, "cards", "set" to "levels", "tint" to "one"),
    ))

    /** The game's page as it was kept before it was made of its own pieces: a stored one is that page now (BottomCodec). */
    internal val oldPlay = Page(BottomIds.PAGE_PLAY, measure = Page.MEASURE_CLASSIC, pieces = listOf(
        p("plpict", Kinds.PICTURE, 0, 0, 4, 2, null, "of" to "art"), p("plplay", Kinds.PLAYTIME, 4, 0, 2, 2), p("pltitl", Kinds.TITLE, 0, 2, 6, 1),
        p("plgame", Kinds.BUTTONS, 0, 3, 6, 1, "tiles", "set" to "game"), p("pllevl", Kinds.BUTTONS, 0, 4, 6, 1, "cards", "set" to "levels"),
    ))

    /**
     * The game's page without boxes, made of pieces: the title on the art, the two captures side by side, the rest of
     * what there is to do in a list beside the latest pictures, the levels as lines.
     */
    val openGame = Page(BottomIds.PAGE_PLAY, measure = Page.MEASURE_FIT, pieces = listOf(
        p("pltitl", Kinds.TITLE, 0, 0, 6, 1, OpenStyle.OPEN),
        p("plcapt", Kinds.BUTTONS, 0, 1, 6, 1, OpenStyle.WIDE, "set" to "game", "part" to "captures"),
        p("plgame", Kinds.BUTTONS, 0, 2, 4, 2, OpenStyle.ROWS, "set" to "game", "part" to "rest"),
        p("plpict", Kinds.PICTURE, 4, 2, 2, 2, OpenStyle.OPEN, "of" to "latest"),
        p("pllevl", Kinds.BUTTONS, 0, 4, 6, 1, OpenStyle.LINES, "set" to "levels"),
    ))

    /** The Monitor the same way: today's readings, switches and buttons, the frame rate large on the art. */
    val openMonitor = Page(BottomIds.PAGE_OPEN_MONITOR, measure = Page.MEASURE_FIT, pieces = listOf(
        p("nmtitl", Kinds.TITLE, 0, 0, 4, 1, OpenStyle.OPEN),
        p("nmfram", Kinds.FRAMES, 4, 0, 2, 1, OpenStyle.LARGE),
        p("nmchip", Kinds.BUTTONS, 0, 1, 6, 1, OpenStyle.WIDE, "set" to "chips"),
        p("nmgraf", Kinds.GRAPH, 0, 2, 6, 1, OpenStyle.OPEN),
        p("nmread", Kinds.READINGS, 0, 3, 6, 1, OpenStyle.OPEN, "of" to "frame,low,gpu,cpu,heat,power,memory,run"),
        p("nmbar0", Kinds.BUTTONS, 0, 4, 6, 1, OpenStyle.ROWS, "set" to "bar"),
    ))

    /** The two together: the game's page, and the Monitor a step on. */
    val native = Setup(id = BottomIds.SETUP_NATIVE, pages = listOf(openGame, openMonitor), look = LookRef(BottomIds.THEME_ART), background = Background("top"), motion = Motion())

    /** The game's own page alone. */
    val play = native.copy(id = "tandem/play", pages = listOf(openGame))

    /** Tandem's setups: today's, then the six made of squares, then the game's own page, alone and with its Monitor. */
    val setups = listOf(classic, tuner, desk, night, frame, trophies, cosy, play, native)

    fun setup(id: String): Setup? = setups.firstOrNull { it.id == id }
}

/** The first change to a built-in page: its pieces, in their order, on whole squares. */
object Squares {
    /**
     * Where a graph's dot of radius [r] sits in a drawing [height] tall, for a frame that took [share] of the scale:
     * whole inside the drawing; in one too short for a whole dot (a graph of one square, under a caption), its middle.
     */
    fun dotY(height: Float, r: Float, share: Float): Float = if (height < r * 2f) height / 2f else (height * (1f - share)).coerceIn(r, height - r)

    /** [page] as a page of squares; one that is already is given back as it is. Pieces keep their ids, styles and dials. */
    fun of(page: Page): Page {
        if (!page.classic) return page
        val places = when (page.id) {
            BottomIds.PAGE_COMPANION -> mapOf("cotitl" to intArrayOf(0, 0, 6, 1), "cogame" to intArrayOf(0, 1, 6, 1), "coapps" to intArrayOf(0, 2, 6, 1), "colevl" to intArrayOf(0, 4, 6, 1))
            BottomIds.PAGE_MONITOR -> mapOf(
                "motitl" to intArrayOf(0, 0, 4, 1), "mofram" to intArrayOf(4, 0, 2, 1), "mochip" to intArrayOf(0, 4, 6, 1),
                "mograf" to intArrayOf(0, 1, 6, 2), "moread" to intArrayOf(0, 3, 6, 1),
            )
            else -> emptyMap()
        }
        // The Monitor's bar was its way back and to Controls: on squares the strip has the way back.
        return page.copy(measure = Page.MEASURE_SQUARES, pieces = page.pieces.filter { it.dial("set") != "bar" }.map { p -> places[p.id]?.let { p.copy(x = it[0], y = it[1], w = it[2], h = it[3]) } ?: p })
    }

    /**
     * The pieces to draw when those in [gone] have nothing to show: they are left out, and a piece right above grows down
     * into the rows they leave, as far as all of its own columns are freed; what is left then goes to the piece below. Nothing is stored: the page stays as made.
     */
    fun settled(pieces: List<Piece>, gone: Set<String>): List<Piece> = settle(pieces, gone)

    /** The pieces whose place is not the same with [a] gone as with [b] gone: left out by one, or of another size. */
    fun unsure(pieces: List<Piece>, a: Set<String>, b: Set<String>): Set<String> {
        val x = settled(pieces, a).associateBy { it.id }
        val y = settled(pieces, b).associateBy { it.id }
        return pieces.filter { x[it.id] != y[it.id] }.map { it.id }.toSet()
    }

    /**
     * What a page draws when [maybe] leave only if [answer] says so. Not answered yet (null): the pieces whose place
     * hangs on it wait, their room stays empty, so no piece is ever laid out in one place and then in another.
     */
    fun drawn(pieces: List<Piece>, gone: Set<String>, maybe: Set<String>, answer: Boolean?): List<Piece> = when (answer) {
        true -> settled(pieces, gone + maybe)
        false -> settled(pieces, gone)
        null -> unsure(pieces, gone, gone + maybe).let { wait -> settled(pieces, gone).let { all -> if (wait.isEmpty()) all else all.filter { it.id !in wait } } }
    }

    private fun settle(pieces: List<Piece>, gone: Set<String>): List<Piece> {
        if (gone.isEmpty() || pieces.none { it.id in gone }) return pieces
        val away = pieces.filter { it.id in gone }
        fun freed(x: Int, y: Int) = away.any { x >= it.x && x < it.x + it.w && y >= it.y && y < it.y + it.h }
        val taken = HashSet<Int>()
        // First sideways: a piece beside the room takes it, where all of its own rows are freed (a picture beside empty
        // notes). Only a piece taller than one row: a row of small things stays the size it was made for.
        val wide = pieces.filter { it.id !in gone }.map { p ->
            var w = p.w
            while (p.h > 1 && p.x + w < BottomGrid.COLUMNS && (p.y until p.y + p.h).all { freed(p.x + w, it) && it * BottomGrid.COLUMNS + p.x + w !in taken }) { for (y in p.y until p.y + p.h) taken.add(y * BottomGrid.COLUMNS + p.x + w); w++ }
            if (w == p.w) p else p.copy(w = w)
        }
        // Then to the other side, the same way: notes beside a picture that is not there.
        val both = wide.map { p ->
            var x = p.x
            while (p.h > 1 && x > 0 && (p.y until p.y + p.h).all { freed(x - 1, it) && it * BottomGrid.COLUMNS + x - 1 !in taken }) { for (y in p.y until p.y + p.h) taken.add(y * BottomGrid.COLUMNS + x - 1); x-- }
            if (x == p.x) p else p.copy(x = x, w = p.w + p.x - x)
        }
        val down = both.map { p ->
            var h = p.h
            while (p.y + h < BottomGrid.ROWS && (p.x until p.x + p.w).all { freed(it, p.y + h) && (p.y + h) * BottomGrid.COLUMNS + it !in taken }) { for (x in p.x until p.x + p.w) taken.add((p.y + h) * BottomGrid.COLUMNS + x); h++ }
            if (h == p.h) p else p.copy(h = h)
        }
        // What nothing above took goes to the piece right below.
        return down.map { p ->
            var y = p.y
            while (y > 0 && (p.x until p.x + p.w).all { freed(it, y - 1) && (y - 1) * BottomGrid.COLUMNS + it !in taken }) y--
            if (y == p.y) p else p.copy(y = y, h = p.h + p.y - y)
        }
    }

    /** Whether two pieces of [page] share a square. */
    fun overlaps(page: Page): Boolean = page.pieces.filter { it.kind != Kinds.STICKER }.let { all -> all.withIndex().any { (i, a) -> all.drop(i + 1).any { b -> a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h } } }
}

/** A setup with every block there: what is left out comes from the classic one. */
data class Whole(val id: String, val pages: List<Page>, val look: LookRef, val background: Background, val motion: Motion) {
    /** The page with [id]; the built-in one when this setup has none by that name, so a face is never empty. */
    fun page(id: String): Page = pages.firstOrNull { it.id == id } ?: BuiltIn.page(id) ?: BuiltIn.companion

    /**
     * The pages the companion steps through: all of them, but today's Monitor as it ships, which is one step inside the
     * companion as it has always been.
     */
    val faces: List<Page> get() = pages.filterNot { it.classic && it.id == BottomIds.PAGE_MONITOR }.ifEmpty { listOf(BuiltIn.companion) }

    fun face(index: Int): Page = faces.let { it[index.coerceIn(0, it.size - 1)] }

    companion object {
        fun of(s: Setup): Whole = Whole(
            s.id, s.pages?.takeIf { it.isNotEmpty() } ?: BuiltIn.classic.pages!!,
            s.look ?: LookRef(), s.background ?: Background(), s.motion ?: Motion(),
        )
    }
}

/** A piece as the editor offers it: a kind in one of its ways, and the squares it takes when added. */
data class Offer(val id: String, val kind: String, val w: Int, val h: Int, val style: String? = null, val set: String? = null, /** The rest of its dials. */ val more: Map<String, String> = emptyMap()) {
    /** The dials a piece made from this has; null for none. */
    val dials: JsonObject? get() = (listOfNotNull(set?.let { "set" to it }) + more.toList()).takeIf { it.isNotEmpty() }?.let { d -> JsonObject(d.associate { it.first to JsonPrimitive(it.second) }) }
}

/**
 * Changing a page of squares (the editor, ui/InGameStudio.kt). Every change gives a new page or null when it can't be
 * made; nothing here draws or saves.
 */
object PageEdit {
    /** What can be added, in the order the editor shows it. */
    val offers = listOf(
        Offer("title", Kinds.TITLE, 4, 1), Offer("frames", Kinds.FRAMES, 2, 2, "dial"), Offer("graph", Kinds.GRAPH, 4, 2, "bars"), Offer("readings", Kinds.READINGS, 6, 1, "ring"),
        Offer("clock", Kinds.CLOCK, 2, 1, "digital"), Offer("battery", Kinds.BATTERY, 2, 1, "ring"), Offer("playtime", Kinds.PLAYTIME, 2, 1), Offer("notes", Kinds.NOTES, 2, 3),
        Offer("picture", Kinds.PICTURE, 2, 2), Offer("trophies", Kinds.TROPHIES, 4, 3), Offer("pip", Kinds.PIP, 2, 1), Offer("logo", Kinds.LOGO, 4, 2),
        Offer("game", Kinds.BUTTONS, 4, 1, "tiles", "game"), Offer("apps", Kinds.BUTTONS, 4, 1, "tiles", "apps"), Offer("levels", Kinds.BUTTONS, 6, 1, "cards", "levels"),
        Offer("chips", Kinds.BUTTONS, 6, 1, "cards", "chips"), Offer("music", Kinds.MUSIC, 4, 2),
    )

    /** What a page without boxes is made of: Tandem's own two pages can be built again from these. */
    private val open = listOf(
        Offer("title", Kinds.TITLE, 4, 1, OpenStyle.OPEN), Offer("captures", Kinds.BUTTONS, 6, 1, OpenStyle.WIDE, "game", mapOf("part" to "captures")),
        Offer("game", Kinds.BUTTONS, 4, 2, OpenStyle.ROWS, "game", mapOf("part" to "rest")), Offer("latest", Kinds.PICTURE, 2, 2, OpenStyle.OPEN, more = mapOf("of" to "latest")),
        Offer("levels", Kinds.BUTTONS, 6, 1, OpenStyle.LINES, "levels"), Offer("frames", Kinds.FRAMES, 2, 1, OpenStyle.LARGE), Offer("chips", Kinds.BUTTONS, 6, 1, OpenStyle.WIDE, "chips"),
        Offer("graph", Kinds.GRAPH, 6, 1, OpenStyle.OPEN), Offer("readings", Kinds.READINGS, 6, 1, OpenStyle.OPEN, more = mapOf("of" to "frame,low,gpu,cpu,heat,power,memory,run")),
        Offer("bar", Kinds.BUTTONS, 6, 1, OpenStyle.ROWS, "bar"), Offer("trophies", Kinds.TROPHIES, 3, 1, OpenStyle.OPEN), Offer("pip", Kinds.PIP, 2, 1, OpenStyle.OPEN),
    )

    /** What can be added to [page]: on one without boxes those pieces first, then the kinds that only come in one. */
    fun offers(page: Page): List<Offer> = if (!page.fits) offers else open + offers.filter { o -> open.none { it.id == o.id } }

    /** The offer a piece was made from, by its kind and (for buttons) its set; on a page without boxes by its part too. */
    fun offer(p: Piece): Offer? = open.firstOrNull { OpenStyle.has(p) && it.kind == p.kind && it.set == p.dial("set") && (it.more["part"] ?: "") == (p.dial("part") ?: "") } ?: offers.firstOrNull { it.kind == p.kind && (p.kind != Kinds.BUTTONS || it.set == p.dial("set")) }

    /** The ways [p] can look, the ones without a box last; one way only gives an empty list. */
    fun styles(p: Piece): List<String> = styles(p.kind, p.dial("set"))

    fun styles(kind: String, set: String?): List<String> = (boxed(kind, set) + OpenStyle.of(kind, set)).takeIf { it.size > 1 }.orEmpty()

    /** The ways [p] can look on [page]: without a box only where the page is drawn that way (rows measured to fit). */
    fun styles(page: Page, p: Piece): List<String> = if (page.fits) styles(p) else styles(p.kind)

    /** The ways with a box. The first is how a piece looks that names none. */
    private fun boxed(kind: String, set: String?): List<String> = when (kind) {
        Kinds.BUTTONS -> if (set == "levels" || set == "chips") listOf("cards") else listOf("tiles")
        else -> styles(kind).ifEmpty { listOf("card") }
    }

    /** The ways a kind can look in a box. */
    fun styles(kind: String): List<String> = when (kind) {
        Kinds.FRAMES -> listOf("dial", "number", "tag")
        Kinds.CLOCK -> listOf("digital", "bare", "hands")
        Kinds.PLAYTIME -> listOf("plain", "week")
        Kinds.MUSIC -> listOf("card", "cover", "open")
        else -> emptyList()
    }

    /** The sizes the editor steps through, small to large. */
    val sizes = listOf(1 to 1, 2 to 1, 1 to 2, 2 to 2, 3 to 1, 3 to 2, 4 to 1, 2 to 3, 4 to 2, 6 to 1, 4 to 3, 6 to 2, 4 to 4, 6 to 3)

    /** A sticker is in nobody's way. */
    private fun hits(a: Piece, x: Int, y: Int, w: Int, h: Int) = a.kind != Kinds.STICKER && a.x < x + w && x < a.x + a.w && a.y < y + h && y < a.y + a.h

    /** The first free place for [w] by [h], row by row from the top; null when there is none. */
    fun free(pieces: List<Piece>, w: Int, h: Int): Pair<Int, Int>? {
        for (y in 0..BottomGrid.ROWS - h) for (x in 0..BottomGrid.COLUMNS - w) if (pieces.none { hits(it, x, y, w, h) }) return x to y
        return null
    }

    /**
     * [page] with a new piece from [offer] in the first free place, smaller when its usual size has no room; with the
     * new piece's id. Null when the page is full or holds as many pieces as a page may.
     */
    fun add(page: Page, offer: Offer, random: kotlin.random.Random = kotlin.random.Random.Default): Pair<Page, String>? {
        // Readings belong together: a second lot joins the first, which then shows all it can, as wide as there is room.
        if (offer.kind == Kinds.READINGS) page.pieces.firstOrNull { it.kind == Kinds.READINGS }?.let { r ->
            // Without a box they can show more than the boxed ones do, so there all is said by name and none is lost.
            val names = if (!OpenStyle.has(r)) null else (Kinds.reads(r) + Kinds.reads(BuiltIn.openMonitor.pieces.first { it.kind == Kinds.READINGS })).distinct().joinToString(",")
            val all = r.copy(dials = JsonObject(r.dials.orEmpty().filterKeys { it != "of" } + listOfNotNull(names?.let { "of" to JsonPrimitive(it) })).takeIf { it.isNotEmpty() })
            val wide = page.copy(measure = page.onGrid, pieces = page.pieces.map { if (it.id == r.id) all else it })
            return (if (r.w >= offer.w) wide else (offer.w downTo r.w + 1).firstNotNullOfOrNull { w -> place(wide, r.id, minOf(r.x, BottomGrid.COLUMNS - w), r.y, w, r.h)?.takeIf { p -> p.pieces.zip(wide.pieces).all { (a, b) -> a.id == r.id || a == b } } } ?: wide) to r.id
        }
        if (offer.kind != Kinds.STICKER && full(page)) return null
        val tries = listOf(offer.w to offer.h) + sizes.filter { it.first <= offer.w && it.second <= offer.h }.sortedByDescending { it.first * it.second }
        for ((w, h) in tries) {
            val at = free(page.pieces, w, h) ?: continue
            var id = BottomIds.newPieceId(random)
            while (page.pieces.any { it.id == id }) id = BottomIds.newPieceId(random)
            return page.copy(measure = page.onGrid, pieces = page.pieces + Piece(id, offer.kind, at.first, at.second, w, h, offer.style, offer.dials)) to id
        }
        return null
    }

    /**
     * [page] with the piece [id] at [x], [y] in the size [w] by [h] (kept on the grid). Pieces in its way make room:
     * each goes to the first free place, smaller if it must. Null when one of them finds none.
     */
    fun place(page: Page, id: String, x: Int, y: Int, w: Int, h: Int): Page? {
        val p = page.pieces.firstOrNull { it.id == id } ?: return null
        val nw = w.coerceIn(1, BottomGrid.COLUMNS)
        val nh = h.coerceIn(1, BottomGrid.ROWS)
        val moved = p.copy(x = x.coerceIn(0, BottomGrid.COLUMNS - nw), y = y.coerceIn(0, BottomGrid.ROWS - nh), w = nw, h = nh)
        // A sticker lies over the others: nothing makes room for it.
        if (p.kind == Kinds.STICKER) return page.copy(measure = page.onGrid, pieces = page.pieces.map { if (it.id == id) moved else it })
        val stay = page.pieces.filter { it.id != id && !hits(it, moved.x, moved.y, moved.w, moved.h) }
        val settled = (stay + moved).toMutableList()
        for (o in page.pieces.filter { it.id != id && hits(it, moved.x, moved.y, moved.w, moved.h) }) {
            val tries = listOf(o.w to o.h) + sizes.filter { it.first <= o.w && it.second <= o.h }.sortedByDescending { it.first * it.second }
            val fit = tries.firstNotNullOfOrNull { (ow, oh) -> free(settled, ow, oh)?.let { Triple(it, ow, oh) } } ?: return null
            settled.add(o.copy(x = fit.first.first, y = fit.first.second, w = fit.second, h = fit.third))
        }
        // In the page's own order, so nothing else changes about it.
        return page.copy(measure = page.onGrid, pieces = page.pieces.map { o -> settled.first { it.id == o.id } })
    }

    /** Whether [page] holds as many pieces as the editor puts on one (stickers lie over them and are not counted). */
    fun full(page: Page): Boolean = page.pieces.count { it.kind != Kinds.STICKER } >= BottomGrid.CALM_PIECES

    /**
     * [page] lined up: its pieces in reading order, each in the first free place from the top, as large as it was, so
     * no gap is left between them. Grouped pieces and stickers stay where they are.
     */
    fun tidy(page: Page): Page {
        val fixed = page.pieces.filter { it.kind == Kinds.STICKER || it.group != null }
        val settled = fixed.toMutableList()
        for (p in page.pieces.filter { it !in fixed }.sortedWith(compareBy({ it.y }, { it.x }))) {
            val at = free(settled, p.w, p.h) ?: (p.x to p.y)
            settled.add(p.copy(x = at.first, y = at.second))
        }
        val next = page.pieces.map { o -> settled.first { it.id == o.id } }
        return if (next == page.pieces) page else page.copy(measure = page.onGrid, pieces = next)
    }

    /** What a new page starts from: the time, large and bare, over the game's buttons. Never an empty lattice. */
    fun starter(id: String): Page = Page(id, measure = "squares", pieces = listOf(
        Piece("${id}c", Kinds.CLOCK, 0, 0, 6, 2, "bare", JsonObject(mapOf("date" to JsonPrimitive("on")))),
        Piece("${id}g", Kinds.BUTTONS, 0, 4, 6, 1, "tiles", JsonObject(mapOf("set" to JsonPrimitive("game")))),
    ))

    /** What a new page starts from beside pages without boxes: the title on the art, and what there is to do. */
    fun openStarter(id: String): Page = Page(id, measure = Page.MEASURE_FIT, pieces = open.let { all ->
        fun of(o: String, at: String, y: Int, w: Int) = all.first { it.id == o }.let { Piece(id + at, it.kind, 0, y, w, it.h, it.style, it.dials) }
        listOf(of("title", "t", 0, 6), of("game", "g", 1, 6))
    })

    /** The next size up ([step] 1) or down (-1) from [w] by [h]. */
    fun size(w: Int, h: Int, step: Int): Pair<Int, Int> {
        val at = sizes.indexOf(w to h).takeIf { it >= 0 } ?: sizes.indexOfFirst { it.first * it.second >= w * h }.coerceAtLeast(0)
        return sizes[(at + step).coerceIn(0, sizes.size - 1)]
    }

    /** [page] with the piece [id] in its kind's next way to look; the same page when it has only one. */
    fun restyle(page: Page, id: String): Page {
        val p = page.pieces.firstOrNull { it.id == id } ?: return page
        val all = styles(page, p).takeIf { it.isNotEmpty() } ?: return page
        val next = all[(all.indexOf(p.style) + 1).mod(all.size)]
        return page.copy(measure = page.onGrid, pieces = page.pieces.map { if (it.id == id) it.copy(style = next) else it })
    }

    fun remove(page: Page, id: String): Page = page.copy(measure = page.onGrid, pieces = page.pieces.filter { it.id != id })

    /** The piece on the square [x], [y]. */
    fun at(page: Page, x: Int, y: Int): Piece? =
        page.pieces.lastOrNull { it.kind == Kinds.STICKER && it.x <= x && x < it.x + it.w && it.y <= y && y < it.y + it.h } ?: page.pieces.firstOrNull { hits(it, x, y, 1, 1) }
}

/**
 * The dials of a look: what a theme of one's own holds ([OwnTheme.values]) and what a setup changes over its theme
 * ([LookRef.over]), by the same names. Colours are "#RRGGBB"; the rest are one of the words below, or a number.
 */
object LookDials {
    const val BASE = "base"
    val COLOURS = listOf("background", "card", "text", "accent", "mint", "peach", "lavender", "sky", "butter")
    const val CORNER = "corner"
    /** Square, Soft, Round, Rounder, Pill. */
    val CORNERS = listOf(0, 10, 22, 36, 60)
    /** The colour of a card's edge (Line, Glow, Pop); left out, the accent. */
    const val EDGE_COLOUR = "edgeColour"
    const val EDGE = "edge"
    val EDGES = listOf("none", "line", "glow", "pop")
    const val GLASS = "glass"
    val GLASSES = listOf("solid", "light", "medium", "strong", "none")
    const val TYPE = "type"
    val TYPES = listOf("rounded", "mono", "serif")
    const val DIALS = "dials"
    val DIAL_KINDS = listOf("arc", "ring", "needle", "blocks")
    const val GRAPH = "graph"
    val GRAPHS = listOf("bars", "line", "dots")

    /** How solid a card is, 0 to 1: one of [GLASSES], or a number as the first setups wrote it. */
    fun glass(v: String?): Float? = when (v) {
        "solid" -> 1f; "light" -> 0.82f; "medium" -> 0.62f; "strong" -> 0.4f; "none" -> 0f
        else -> v?.toFloatOrNull()?.coerceIn(0f, 1f)
    }

    /** "#RRGGBB" as an opaque colour, or null when it is not one. */
    fun colour(v: String?): Int? = v?.takeIf { it.length == 7 && it[0] == '#' }?.substring(1)?.toIntOrNull(16)?.let { it or (0xFF shl 24) }

    fun hex(argb: Int): String = "#" + (argb and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()

    private fun JsonObject?.words(): Map<String, String> = this?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.content?.let { k to it } }?.toMap().orEmpty()

    /** Every dial that is set: the theme's own, then what the setup changes over them. */
    fun values(theme: OwnTheme?, over: JsonObject?): Map<String, String> = theme?.values.words() + over.words()

    /** [look] with the dial [key] set to [value], or left to its theme when null. */
    fun set(look: LookRef, key: String, value: String?): LookRef {
        val next = look.over.orEmpty().toMutableMap()
        if (value == null) next.remove(key) else next[key] = JsonPrimitive(value)
        return look.copy(over = if (next.isEmpty()) null else JsonObject(next))
    }

    /** A theme of one's own from [look] as it stands: its theme's values and the setup's changes, over the built-in theme it began from. */
    fun own(id: String, name: String, look: LookRef, theme: OwnTheme?): OwnTheme {
        val all = values(theme, look.over).toMutableMap()
        if (BASE !in all) all[BASE] = look.theme
        return OwnTheme(id = id, name = name, values = JsonObject(all.mapValues { JsonPrimitive(it.value) }))
    }
}

/** Whether a game has no set of trophies, as last answered: kept while the app lives, so a page is right from its first frame. */
object NoSets {
    private val known = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    fun known(key: String): Boolean? = known[key]
    fun learn(key: String, none: Boolean) { known[key] = none }
}
