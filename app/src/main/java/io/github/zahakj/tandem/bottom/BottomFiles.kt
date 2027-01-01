package io.github.zahakj.tandem.bottom

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/*
 * The bottom screen's files, in Tandem's own folder:
 *
 *   bottom.json                 which setup is on, and for which system or game another one (never in a shared file)
 *   bottom/setups/<id>.json     a setup: version, name, and the blocks pages, look, background, motion
 *   bottom/themes/<id>.json     a theme of one's own
 *   bottom/moves/<id>.json      a move of one's own
 *   bottom/pieces/<id>.json     a piece made of data
 *
 * A setup's file is { "version", "name", "pages": [..], "look": {..}, "background": {..}, "motion": {..} }.
 * Each block of a setup is read by itself: one that can't be read is left out (the built-in one shows) and the others
 * stay. Whatever comes from a file is brought within the limits below before it is used; nothing in a file is an
 * error. What is shared, with its own limits, is in BottomShare.kt.
 */
object BottomLimits {
    /** A file larger than this is not read at all. */
    const val FILE_BYTES = 256 * 1024
    const val NAME = 40
    const val ID = 64
    /** A piece's dials, as text. */
    const val DIALS = 4 * 1024
    /** Own pieces and moves that travel in one shared file. */
    const val SHARED_PIECES = 40
    const val SHARED_MOVES = 12
    const val PARTS = 40
}

object BottomCodec {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    private fun <T> JsonObject.block(key: String, s: KSerializer<T>): T? =
        (this[key] as? JsonObject)?.let { runCatching { json.decodeFromJsonElement(s, it) }.getOrNull() }

    private fun String.cut(n: Int) = if (length > n) substring(0, n) else this

    private fun JsonObject?.within(bytes: Int): JsonObject? = this?.takeIf { it.toString().length <= bytes }

    /** [p] within the grid and the limits, its id made anew when it has none that will do or [taken] has it already. */
    fun tidy(p: Piece, taken: MutableSet<String>): Piece {
        val x = p.x.coerceIn(0, BottomGrid.COLUMNS - 1)
        val y = p.y.coerceIn(0, BottomGrid.ROWS - 1)
        var id = p.id.takeIf { BottomIds.fileSafe(it) && it.length <= 12 && it !in taken }
        while (id == null) id = BottomIds.newPieceId().takeIf { it !in taken }
        taken += id
        return p.copy(
            id = id, kind = p.kind.cut(BottomLimits.ID), x = x, y = y,
            w = p.w.coerceIn(1, BottomGrid.COLUMNS - x), h = p.h.coerceIn(1, BottomGrid.ROWS - y),
            style = p.style?.cut(BottomLimits.ID), dials = p.dials.within(BottomLimits.DIALS), group = p.group?.takeIf(BottomIds::fileSafe),
        )
    }

    fun tidy(pages: List<Page>): List<Page> {
        val taken = HashSet<String>()
        val ids = HashSet<String>()
        return (
            pages.filter { it.id.isNotEmpty() && ids.add(it.id.cut(BottomLimits.ID)) }.take(BottomGrid.MAX_PAGES).map { page ->
                page.copy(
                    id = page.id.cut(BottomLimits.ID), name = page.name?.cut(BottomLimits.NAME),
                    // Only a built-in page, as it ships, keeps its own measure.
                    measure = if (page.fits) Page.MEASURE_FIT else page.measure?.takeIf { it == Page.MEASURE_CLASSIC && (if (page.id == BottomIds.PAGE_PLAY) BuiltIn.oldPlay else BuiltIn.page(page.id))?.let { b -> same(b, page) } == true }, ground = page.ground?.takeIf { it == Page.GROUND_ART },
                    pieces = run { var stickers = 0; var others = 0; page.pieces.filter { if (it.kind == Kinds.STICKER) stickers++ < BottomGrid.MAX_STICKERS else others++ < BottomGrid.MAX_PIECES } }.map { tidy(it, taken) },
                )
            }
        )
    }

    /** Whether [page] has the pieces of the built-in [b] where they shipped; styles and dials may differ. */
    private fun same(b: Page, page: Page): Boolean =
        b.pieces.map { listOf(it.kind, it.x, it.y, it.w, it.h, it.dial("set"), it.dial("face")) } == page.pieces.map { listOf(it.kind, it.x, it.y, it.w, it.h, it.dial("set"), it.dial("face")) }

    private fun tidy(look: LookRef) = look.copy(theme = look.theme.cut(BottomLimits.ID), over = look.over.within(BottomLimits.DIALS))

    private fun tidy(b: Background) = b.copy(kind = b.kind.cut(BottomLimits.ID), picture = b.picture?.takeIf(BottomIds::fileSafe), dim = b.dim?.takeIf { it.isFinite() }?.coerceIn(0f, 1f), angle = b.angle?.coerceIn(0, 359),
        colours = b.colours?.filter { LookDials.colour(it) != null }?.take(3)?.takeIf { it.isNotEmpty() },
        frame = b.frame?.takeIf { it.size == 3 && it.all(Float::isFinite) }?.let { listOf(it[0].coerceIn(-1f, 2f), it[1].coerceIn(-1f, 2f), it[2].coerceIn(0.02f, 4f)) },
    )

    private fun tidy(m: Motion) = m.copy(moves = m.moves.filterKeys { it in BottomIds.MOMENTS }.mapValues { it.value.cut(BottomLimits.ID) })

    /** The pages of [o], each read by itself: one that can't be read is left out. */
    private fun pages(o: JsonObject): List<Page>? =
        (o["pages"] as? JsonArray)?.mapNotNull { runCatching { json.decodeFromJsonElement(Page.serializer(), it) }.getOrNull() }

    fun parse(text: String): JsonObject? =
        if (text.length > BottomLimits.FILE_BYTES) null else runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

    private fun version(o: JsonObject): Int = (o["version"] as? JsonPrimitive)?.intOrNull ?: BOTTOM_VERSION

    /** A setup from [o], block by block. [id] is the file's own name when it comes from one. */
    fun setup(o: JsonObject, id: String? = null): Setup? {
        val own = id ?: (o["id"] as? JsonPrimitive)?.content?.takeIf(BottomIds::fileSafe) ?: return null
        return Setup(
            version = version(o), id = own, name = (o["name"] as? JsonPrimitive)?.content?.cut(BottomLimits.NAME),
            pages = pages(o)?.let(::tidy)?.map { if (oldPlay(it)) BuiltIn.openGame.copy(name = it.name, ground = Page.GROUND_ART) else it }, look = o.block("look", LookRef.serializer())?.let(::tidy),
            background = o.block("background", Background.serializer())?.let(::tidy), motion = o.block("motion", Motion.serializer())?.let(::tidy),
        ).let { s ->
            // Alone, the look is the page's own from now on, so it can be changed like any; among other pages theirs stays.
            if (s.pages?.isNotEmpty() == true && s.pages.all { it.ground == Page.GROUND_ART }) s.copy(pages = s.pages.map { it.copy(ground = null) }, look = LookRef(BottomIds.THEME_ART), background = Background("top")) else s
        }
    }

    /** The game's page as it was kept before it was made of its own pieces; it looked as [BuiltIn.openGame] does. */
    private fun oldPlay(p: Page) = p.classic && p.id == BottomIds.PAGE_PLAY

    fun setup(text: String, id: String? = null): Setup? = parse(text)?.let { setup(it, id) }

    fun text(s: Setup): String = json.encodeToString(Setup.serializer(), s)

    fun chosen(text: String): Chosen? = parse(text)?.let { o ->
        runCatching { json.decodeFromJsonElement(Chosen.serializer(), o) }.getOrNull()?.let { c ->
            c.copy(setup = c.setup.cut(BottomLimits.ID), scopes = c.scopes.entries.take(2000).associate { it.key.cut(200) to it.value.cut(BottomLimits.ID) })
        }
    }

    fun theme(o: JsonObject, id: String? = null): OwnTheme? = runCatching { json.decodeFromJsonElement(OwnTheme.serializer(), o) }.getOrNull()
        ?.let { t -> (id ?: t.id).takeIf(BottomIds::fileSafe)?.let { t.copy(id = it, name = t.name?.cut(BottomLimits.NAME), values = t.values.within(BottomLimits.DIALS), background = t.background?.let(::tidy)) } }

    fun move(o: JsonObject, id: String? = null): OwnMove? = runCatching { json.decodeFromJsonElement(OwnMove.serializer(), o) }.getOrNull()
        ?.let { m -> (id ?: m.id).takeIf(BottomIds::fileSafe)?.let { m.copy(id = it, name = m.name?.cut(BottomLimits.NAME), dials = m.dials.within(BottomLimits.DIALS)) } }

    fun piece(o: JsonObject, id: String? = null): OwnPiece? = runCatching { json.decodeFromJsonElement(OwnPiece.serializer(), o) }.getOrNull()
        ?.let { p ->
            (id ?: p.id).takeIf(BottomIds::fileSafe)?.let {
                p.copy(id = it, name = p.name?.cut(BottomLimits.NAME), tick = p.tick?.cut(BottomLimits.ID), parts = p.parts.take(BottomLimits.PARTS).filter { part -> part.toString().length <= BottomLimits.DIALS })
            }
        }

    fun theme(text: String, id: String?): OwnTheme? = parse(text)?.let { theme(it, id) }
    fun move(text: String, id: String?): OwnMove? = parse(text)?.let { move(it, id) }
    fun piece(text: String, id: String?): OwnPiece? = parse(text)?.let { piece(it, id) }
}

/** The files themselves. Reading is tolerant; writing goes through a temporary file, so a file is whole or as before. */
class BottomFiles(root: File) {
    private companion object { val FOLDERS = listOf("setups", "themes", "pieces", "moves") }

    private val dir = File(root, "bottom")

    private val on = File(root, "bottom.json")

    private fun file(folder: String, id: String): File? = if (!BottomIds.fileSafe(id)) null else File(File(dir, folder), "$id.json")

    private fun read(f: File?): String? = f?.takeIf { it.isFile && it.length() <= BottomLimits.FILE_BYTES }?.let { runCatching { it.readText() }.getOrNull() }

    private fun write(f: File?, text: String): Boolean {
        f ?: return false
        return runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(text)
            // A rename replaces the old file in one step. When it fails the old one stays as it was.
            if (!tmp.renameTo(f)) { tmp.delete(); error("not renamed") }
        }.isSuccess
    }

    fun chosen(): Chosen = read(on)?.let(BottomCodec::chosen) ?: Chosen()
    fun save(c: Chosen): Boolean = write(on, BottomCodec.json.encodeToString(Chosen.serializer(), c))

    /** The setup with [id]: a built-in one, or one of the player's own (ids there are file names). */
    fun setup(id: String): Setup? = BuiltIn.setup(id) ?: read(file("setups", id))?.let { BottomCodec.setup(it, id) }
    fun save(s: Setup): Boolean = write(file("setups", s.id), BottomCodec.text(s))
    fun setups(): List<String> = ids("setups")
    /** Takes the player's setup [id] away; true when it is gone. */
    fun remove(id: String): Boolean = file("setups", id)?.let { !it.exists() || it.delete() } == true

    fun theme(id: String): OwnTheme? = read(file("themes", id))?.let { BottomCodec.theme(it, id) }
    fun save(t: OwnTheme): Boolean = write(file("themes", t.id), BottomCodec.json.encodeToString(OwnTheme.serializer(), t))
    fun themes(): List<String> = ids("themes")
    fun removeTheme(id: String): Boolean = file("themes", id)?.let { !it.exists() || it.delete() } == true
    fun move(id: String): OwnMove? = read(file("moves", id))?.let { BottomCodec.move(it, id) }
    fun save(m: OwnMove): Boolean = write(file("moves", m.id), BottomCodec.json.encodeToString(OwnMove.serializer(), m))
    fun moves(): List<String> = ids("moves")
    fun removeMove(id: String): Boolean = file("moves", id)?.let { !it.exists() || it.delete() } == true
    /** Every setup, look, piece and move of the player's as one text, for a backup; null when there are none. */
    fun bundle(): String? {
        val all = FOLDERS.flatMap { folder -> ids(folder).mapNotNull { id -> read(file(folder, id))?.let(BottomCodec::parse)?.let { "$folder/$id" to it } } }.toMap()
        return if (all.isEmpty()) null else JsonObject(all).toString()
    }

    /** Puts back what a [bundle] holds, over what has the same id now; anything made since stays. */
    fun unbundle(text: String) {
        val all = runCatching { BottomCodec.json.parseToJsonElement(text) as JsonObject }.getOrNull() ?: return
        for ((path, e) in all) {
            val folder = path.substringBefore('/')
            if (folder in FOLDERS && e is JsonObject) write(file(folder, path.substringAfter('/', "")), e.toString())
        }
    }

    fun piece(id: String): OwnPiece? = read(file("pieces", id))?.let { BottomCodec.piece(it, id) }
    fun save(p: OwnPiece): Boolean = write(file("pieces", p.id), BottomCodec.json.encodeToString(OwnPiece.serializer(), p))
    fun pieces(): List<String> = ids("pieces")
    fun removePiece(id: String): Boolean = file("pieces", id)?.let { !it.exists() || it.delete() } == true

    private fun ids(folder: String): List<String> =
        File(dir, folder).list().orEmpty().filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }.filter(BottomIds::fileSafe).sorted()

    /** The setup that is on for [system] and [game], whole. Always something: the classic one when nothing else reads. */
    fun whole(system: String? = null, game: String? = null): Whole {
        val c = chosen()
        val s = setup(c.setupFor(system, game)) ?: setup(c.setup) ?: BuiltIn.classic
        return Whole.of(s)
    }
}
