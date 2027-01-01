package io.github.zahakj.tandem.bottom

import io.github.zahakj.tandem.data.LookFile
import io.github.zahakj.tandem.data.LookFileException
import io.github.zahakj.tandem.data.LookManifest
import io.github.zahakj.tandem.data.LookProblem
import io.github.zahakj.tandem.data.WebpAnim
import io.github.zahakj.tandem.data.ZipShape
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The bottom screen's part of a `.tandem` file: what goes in, what comes out, and files made to cause harm. */
class BottomShareTest {
    @get:Rule val tmp = TemporaryFolder()

    private val m = OwnMake
    private fun o(vararg p: Pair<String, Any?>): JsonObject = JsonObject(p.mapNotNull { (k, v) -> v?.let { k to el(it) } }.toMap())
    private fun el(v: Any): JsonElement = when (v) { is JsonElement -> v; is Number -> JsonPrimitive(v); is Boolean -> JsonPrimitive(v); is List<*> -> JsonArray(v.map { el(it!!) }); else -> JsonPrimitive(v.toString()) }

    // ---- pictures without Android: a WebP's outside, which is all that is looked at here ----

    private fun le(v: Long, n: Int) = ByteArray(n) { (v shr (8 * it)).toByte() }
    private fun chunk(name: String, data: ByteArray) = name.toByteArray() + le(data.size.toLong(), 4) + data + ByteArray(data.size and 1)
    private fun riff(vararg chunks: ByteArray): ByteArray { val b = chunks.fold("WEBP".toByteArray()) { a, c -> a + c }; return "RIFF".toByteArray() + le(b.size.toLong(), 4) + b }
    private fun vp8l(w: Int, h: Int, tail: Int = 20) = chunk("VP8L", byteArrayOf(0x2F) + le((w - 1).toLong() or ((h - 1).toLong() shl 14), 4) + ByteArray(tail) { 7 })
    private fun still(w: Int = 64, h: Int = 48) = riff(vp8l(w, h))
    private fun moving(w: Int = 64, h: Int = 48, frames: Int = 3, ms: Int = 83) = WebpAnim.write(WebpAnim.Moving(w, h, List(frames) { WebpAnim.frame(still(w, h), ms)!! }))
    private fun file(b: ByteArray): File = tmp.newFile().apply { writeBytes(b) }

    // ---- files ----

    private val theme = """{"name":"Plain","base":"pastel-night","colors":{"background":"#101020","card":"#202040","text":"#FFFFFF"},"shape":{"corner":18}}"""

    private fun write(p: BottomShare.Packed, pictures: Map<String, ByteArray> = emptyMap()): ByteArray {
        val out = ByteArrayOutputStream()
        val themeJson = if (p.theme == null) theme else JsonObject((Json.parseToJsonElement(theme) as JsonObject) + ("bottom" to p.theme!!)).toString()
        LookFile.write(out, LookManifest(name = p.content.name.orEmpty(), author = "Pip", holds = listOf(p.content.holds)), themeJson, p.numbers.map { (id, n) -> LookFile.bottomPicture(n) to file(pictures.getValue(id)) }.toMap(), bottom = p.bottom)
        return out.toByteArray()
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> for ((n, b) in entries) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return out.toByteArray()
    }
    private val look get() = "look.json" to """{"format":"tandem-look","version":1,"name":"X"}""".toByteArray()
    private fun file(bottom: String, vararg more: Pair<String, ByteArray>, theme: String = this.theme) = zip(look, "theme.json" to theme.toByteArray(), ".bottom.json" to bottom.toByteArray(), *more)

    /** One list says what is in a file; the tools of the home are not taken from one for the bottom screen, whose card says nothing of them. */
    @Test fun toolLayoutsStayOutOfTheBottomScreensFiles() {
        val tools = ".tools.json" to """{"format":"tandem-tools","version":1,"playNext":{"layout":"tandem/list"}}""".toByteArray()
        val said = "look.json" to """{"format":"tandem-look","version":1,"name":"X","holds":["bottom-setup","tools","other"]}""".toByteArray()
        val bottom = ".bottom.json" to """{"format":"tandem-bottom","version":1,"pages":[{"pieces":[]}]}""".toByteArray()
        val got = open(zip(said, "theme.json" to theme.toByteArray(), tools, bottom))
        assertEquals(listOf("bottom-setup"), got.manifest.holds)
        assertTrue(got.tools == null && !got.file(".tools.json").exists())
    }

    private var n = 0
    private fun open(b: ByteArray): LookFile.Unpacked = LookFile.read(ByteArrayInputStream(b), File(tmp.root, "in${n++}"))
    private fun content(b: ByteArray) = open(b).bottom!!
    private fun refused(why: LookProblem, b: ByteArray, what: String = "") {
        val dir = File(tmp.root, "no${n++}")
        try { LookFile.read(ByteArrayInputStream(b), dir); fail("opened: $why $what") } catch (e: LookFileException) { assertEquals(what, why, e.problem) }
        assertFalse("nothing of a refused file stays", dir.exists())
    }
    private fun unzip(b: ByteArray): Map<String, ByteArray> = LinkedHashMap<String, ByteArray>().also { out -> ZipInputStream(ByteArrayInputStream(b)).use { z -> while (true) { val e = z.nextEntry ?: break; out[e.name] = z.readBytes() } } }

    // ---- a shelf with something of everything ----

    private val laps = m.tidy(m.words(OwnPiece(id = "plaps", name = "Lap counter"), listOf("Lap {trophies}", "{run}")))!!
    private val dial = m.tidy(m.face(OwnPiece(id = "pdial"), OwnFace(OwnValues.GPU, "bar", 8, "sky", 80, false, "peach", "Load")))!!
    private val photo = m.tidy(m.picture(OwnPiece(id = "pphoto", name = "Kite"), "pkite", false, listOf(0.5f, 0.5f, 1.5f)))!!
    private val film = m.tidy(m.picture(OwnPiece(id = "pfilm"), "pgif", true))!!
    private val corner = m.tidy(m.group(OwnPiece(id = "pgroup", name = "Race corner"), listOf(Piece("a", m.kindId("pdial"), 0, 0, 2, 1), Piece("b", Kinds.CLOCK, 0, 1, 2, 1, "digital"), Piece("c", Kinds.PICTURE, 2, 0, 1, 1, dials = o("of" to "pkite")))))!!
    private val sunset = OwnTheme(id = "mysunset", name = "Sunset", values = o("base" to "tandem/coral", "background" to "#2B1055", "card" to "#1D1038", "corner" to "10", "edge" to "pop", "glass" to "0.72", "type" to "mono", "dials" to "blocks", "graph" to "line"))
    private val slide = OwnMove(id = "slide", name = "Slide", dials = o("leaves" to "fade", "speed" to 240))
    private val shelf = BottomShare.Shelf({ id -> listOf(laps, dial, photo, film, corner).firstOrNull { it.id == id } }, { if (it == "mysunset") sunset else BuiltInLooks.of(it)?.theme }, { if (it == "slide") slide else null })
    private val shots = mapOf("pkite" to still(), "pgif" to moving(), "pback" to still(100, 80))

    private val race = Setup(
        id = "myrace", name = "Race night",
        pages = listOf(
            Page("xk2", "Race", pieces = listOf(
                Piece("q1", Kinds.TITLE, 0, 0, 4, 1), Piece("q2", m.kindId("plaps"), 4, 0, 2, 1), Piece("q3", m.kindId("pdial"), 0, 1, 2, 1, group = "gg"), Piece("q4", Kinds.CLOCK, 2, 1, 2, 1, "hands", o("date" to "on"), "gg"),
                Piece("q5", m.kindId("pphoto"), 4, 1, 2, 2), Piece("q6", m.kindId("pfilm"), 0, 2, 2, 2), m.sticker(Piece("q7", Kinds.STICKER, 1, 0), OwnSticker("moon", "sky", 45)), Piece("q8", Kinds.PICTURE, 2, 2, 2, 2, dials = o("of" to "pkite")),
            )),
            Page("yy9", pieces = listOf(Piece("w1", Kinds.READINGS, 0, 0, 6, 1, "ring", o("of" to "gpu,heat")), Piece("w2", Kinds.BUTTONS, 0, 1, 6, 1, "tiles", o("set" to "game")))),
        ),
        look = LookRef("mysunset", o("corner" to "22")), background = Background("picture", "pback", 0.4f, frame = listOf(0.5f, 0.4f, 1.2f)), motion = Motion(mapOf("pages" to "slide", "off" to "tandem/classic")),
    )

    // ---- out and in ----

    @Test fun aWholeSetupGoesOutAndIn() {
        val packed = BottomShare.pack(race, "Race night", shelf)
        val bytes = write(packed, shots)
        val got = open(bytes)
        val c = got.bottom!!
        assertEquals(BottomShare.HOLDS_SETUP, c.holds); assertEquals(listOf("bottom-setup"), got.manifest.holds)
        assertEquals("Race night", c.name); assertEquals(0, c.lostPieces); assertFalse(c.lostParts); assertFalse(c.newer)
        val (r, pics) = BottomShare.renamed(c)
        val s = r.setup!!
        // The same places, kinds, styles and settings; every id new.
        val mine = { p: Piece -> if (p.kind.startsWith("own/")) "own" else p.kind }
        for ((a, b) in race.pages!!.zip(s.pages!!)) {
            assertEquals(a.name, b.name)
            assertEquals(a.pieces.map { listOf(mine(it), it.x, it.y, it.w, it.h, it.style) }, b.pieces.map { listOf(mine(it), it.x, it.y, it.w, it.h, it.style) })
        }
        val one = s.pages!![0].pieces
        assertEquals("on", one[3].dial("date")); assertEquals(m.sticker(race.pages!![0].pieces[6]), m.sticker(one[6])); assertEquals("gpu,heat", s.pages!![1].pieces[0].dial("of"))
        assertNotNull(one[2].group); assertEquals(one[2].group, one[3].group)
        fun own(p: Piece) = r.pieces.first { it.id == m.idOf(p.kind) }
        assertEquals("Lap counter", own(one[1]).name); assertEquals(m.lines(laps), m.lines(own(one[1])))
        assertEquals(m.face(dial), m.face(own(one[2]))); assertNull(own(one[2]).name)
        assertEquals(pics.getValue("1"), pics.values.first())
        assertEquals(true, m.picture(own(one[5]))!!.second); assertEquals(listOf(0.5f, 0.5f, 1.5f), m.picture(own(one[4]))!!.third)
        // One picture used twice is in the file once.
        assertEquals(m.picture(own(one[4]))!!.first, one[7].dial("of")); assertEquals(3, r.pictures.size)
        assertEquals(sunset.values!!.filterKeys { it != "base" }.mapValues { (it.value as JsonPrimitive).content }, r.theme!!.values!!.filterKeys { it != "base" }.mapValues { (it.value as JsonPrimitive).content })
        assertEquals("Sunset", r.theme!!.name); assertEquals(r.theme!!.id, s.look!!.theme); assertEquals("22", (s.look!!.over!!["corner"] as JsonPrimitive).content)
        assertEquals("picture", s.background!!.kind); assertEquals(0.4f, s.background!!.dim!!, 0f); assertTrue(s.background!!.picture in r.pictures.keys)
        assertEquals(r.moves.single().id, s.motion!!.moves["pages"]); assertEquals("tandem/classic", s.motion!!.moves["off"])
        for (id in listOf(s.id, r.theme!!.id) + r.pieces.map { it.id } + r.moves.map { it.id } + r.pictures.keys) assertTrue(id, BottomIds.fileSafe(id))
        // The same setup makes the same bytes.
        assertArrayEquals(bytes, write(BottomShare.pack(race, "Race night", shelf), shots))
        // And what came in goes out again just the same.
        val again = BottomShare.pack(s, "Race night", BottomShare.Shelf({ id -> r.pieces.firstOrNull { it.id == id } }, { r.theme }, { id -> r.moves.firstOrNull { it.id == id } }))
        assertEquals(packed.bottom, again.bottom)
    }

    @Test fun tandemsOwnSetupsGoThrough() {
        for (s in BuiltIn.setups) {
            val c = content(write(BottomShare.pack(s, "Mine", shelf)))
            val back = BottomShare.renamed(c).first.setup!!
            assertEquals(s.id, s.pages!!.map { p -> p.pieces.map { it.copy(id = "") } }, back.pages!!.map { p -> p.pieces.map { it.copy(id = "") } })
            assertEquals(s.id, s.pages!!.map { it.classic }, back.pages!!.map { it.classic })
            assertEquals(s.look!!.theme, back.look!!.theme); assertEquals(s.background!!.kind, back.background!!.kind)
            assertEquals(0, c.lostPieces); assertFalse(c.lostParts)
        }
        // A Game page that keeps the art under it among pages of another look arrives so.
        val among = Setup(id = "mine", pages = listOf(BuiltIn.openGame.copy(ground = Page.GROUND_ART), PageEdit.starter("own1")), look = LookRef("tandem/oled"))
        assertEquals(listOf(Page.GROUND_ART, null), content(write(BottomShare.pack(among, "Mine", shelf))).setup!!.pages!!.map { it.ground })
    }

    @Test fun aLookAloneAndAPieceAlone() {
        val c = content(write(BottomShare.look(race.look!!, race.background, "Sunset", shelf), shots))
        assertEquals(BottomShare.HOLDS_LOOK, c.holds); assertNull(c.setup!!.pages); assertTrue(c.pieces.isEmpty()); assertEquals(1, c.pictures.size)
        assertEquals("Sunset", BottomShare.renamed(c).first.theme!!.name)
        for (l in BuiltInLooks.list) assertEquals(l.theme.id, content(write(BottomShare.look(LookRef(l.theme.id), l.background, "A", shelf))).setup!!.look!!.theme)
        // A group brings the pieces it is made of, and their pictures; it is the first one, the one shared.
        val g = content(write(BottomShare.piece(corner, "Race corner", shelf), shots))
        assertEquals(BottomShare.HOLDS_PIECE, g.holds); assertNull(g.setup); assertEquals(2, g.pieces.size); assertEquals(1, g.pictures.size)
        val r = BottomShare.renamed(g).first
        assertEquals("Race corner", r.pieces[0].name); assertNull(r.pieces[1].name)
        val inside = m.group(r.pieces[0])
        assertEquals(m.kindId(r.pieces[1].id), inside[0].kind); assertEquals(r.pictures.keys.single(), inside[2].dial("of"))
        // A plain theme is a look too.
        val plain = content(file("""{"format":"tandem-bottom"}"""))
        assertEquals("#101020", (plain.theme!!.values!!["background"] as JsonPrimitive).content); assertEquals("tandem/pastel-night", (plain.theme!!.values!!["base"] as JsonPrimitive).content)
        assertEquals(plain.theme!!.id, plain.setup!!.look!!.theme)
    }

    @Test fun aMoveAlone() {
        val c = content(write(BottomShare.move(slide, "Slide home", shelf)))
        assertEquals(BottomShare.HOLDS_MOVE, c.holds); assertNull(c.setup); assertNull(c.theme); assertTrue(c.pieces.isEmpty())
        val v = BottomShare.renamed(c).first.moves.single()
        // Called what it was passed on as; its dials as they were, its id new.
        assertEquals("Slide home", v.name); assertEquals(slide.dials, v.dials); assertTrue(v.id != "slide" && BottomIds.fileSafe(v.id))
        assertEquals("Dusk", content(write(BottomShare.look(race.look!!, race.background, "Dusk", shelf), shots)).theme!!.name)
        assertEquals("Corner", content(write(BottomShare.piece(corner, "Corner", shelf), shots)).pieces[0].name)
    }

    @Test fun whatIsLeftOutLeavesNoHole() {
        fun p(id: String, x: Int, y: Int, w: Int, h: Int, kind: String = Kinds.CLOCK) = Piece(id, kind, x, y, w, h)
        fun left(vararg all: Piece, out: Set<String>) = BottomShare.closed(all.toList()) { q -> q.takeIf { it.id !in out } }.associate { it.id to listOf(it.x, it.y, it.w, it.h) }
        // From above first, then below, then the sides; nothing else moves.
        assertEquals(mapOf("a" to listOf(0, 0, 6, 3), "c" to listOf(0, 3, 6, 2)), left(p("a", 0, 0, 6, 1), p("b", 0, 1, 6, 2), p("c", 0, 3, 6, 2), out = setOf("b")))
        assertEquals(mapOf("c" to listOf(0, 0, 6, 5)), left(p("b", 0, 0, 6, 2), p("c", 0, 2, 6, 3), out = setOf("b")))
        assertEquals(mapOf("t" to listOf(0, 0, 6, 1), "a" to listOf(0, 1, 4, 1), "c" to listOf(4, 1, 2, 1)), left(p("t", 0, 0, 6, 1), p("a", 0, 1, 2, 1), p("b", 2, 1, 2, 1), p("c", 4, 1, 2, 1), out = setOf("b")))
        // Two lost one under the other are one room; a sticker neither takes nor leaves any; nobody lies on another.
        val all = arrayOf(p("a", 0, 0, 3, 1), p("b", 0, 1, 3, 2), p("c", 0, 3, 3, 2), p("d", 3, 0, 3, 5), p("s", 1, 1, 1, 1, Kinds.STICKER))
        val got = left(*all, out = setOf("b", "c"))
        assertEquals(listOf(0, 0, 3, 5), got["a"]); assertEquals(listOf(1, 1, 1, 1), got["s"]); assertEquals(listOf(3, 0, 3, 5), got["d"])
        assertEquals(all.toList(), BottomShare.closed(all.toList()) { it })
        assertFalse(Squares.overlaps(Page("p", pieces = BottomShare.closed(all.toList()) { q -> q.takeIf { it.id != "s" && it.id != "d" } })))
    }

    // ---- nothing of the player's ----

    /** Every free place in a setup and what it is drawn from, filled with something that must stay home. */
    @Test fun aFullProfileLeavesNothingOfThePlayers() {
        val bad = "SECRET"
        val dials = o("of" to "SECRET-art", "set" to "SECRET-set", "app" to "com.SECRET.app", "game" to "snes/SECRET.sfc", "face" to "SECRET", "date" to "SECRET", "note" to "SECRET note", "path" to "/storage/emulated/0/SECRET", "shape" to "SECRET", "colour" to "SECRET", "deep" to o("device" to "SECRET"))
        val page = Page("SECRETpage", pieces = (Kinds.all + Kinds.STICKER + "tandem/later" + "SECRET/kind" + "own/SECRETid").mapIndexed { i, k -> Piece("SECRET$i", k, i % 6, i / 6, 1, 1, "SECRET-style", dials, "SECRETgroup") } + Piece("SECRETo", m.kindId("SECRETown"), 0, 4) + Piece("SECRETg", m.kindId("SECRETgrp"), 1, 4))
        val own = OwnPiece(id = "SECRETown", name = "Lap /storage/emulated/0/SECRET", tick = "SECRET", parts = listOf(o("type" to "words", "lines" to listOf("Go https://SECRET.example/x C:\\SECRET\\y {SECRET} on"), "app" to "SECRET"), o("type" to "SECRET")))
        val group = OwnPiece(id = "SECRETgrp", parts = listOf(o("type" to "group", "SECRET" to 1, "pieces" to listOf(o("kind" to Kinds.PICTURE, "style" to "SECRET", "dials" to dials), o("kind" to "tandem/SECRET"), o("kind" to "own/SECRETown", "x" to 1, "dials" to dials)))))
        val worn = OwnTheme(id = "SECRETtheme", name = "Mine", values = o("base" to "pack:SECRET", "SECRET" to "SECRET", "accent" to "SECRET", "edge" to "SECRET", "background" to "#102030"))
        val moves = OwnMove(id = "SECRETmove", name = "Mine", dials = o("leaves" to "SECRET thing", "SECRET" to 1, "speed" to 200))
        val s = Setup(
            id = "SECRETsetup", name = "Mine", pages = listOf(page), look = LookRef("SECRETtheme", o("SECRET" to "x", "type" to "SECRET", "corner" to 12)),
            background = Background("art", "SECRETpicture", colours = listOf("SECRET", "#112233")), motion = Motion(mapOf("pages" to "SECRETmove", "SECRET" to "tandem/classic", "off" to "SECRETgone"), true),
        )
        val profile = BottomShare.Shelf({ listOf(own, group).firstOrNull { p -> p.id == it } }, { worn.takeIf { w -> w.id == it } }, { moves.takeIf { w -> w.id == it } })
        val packed = BottomShare.pack(s, "Mine", profile)
        // "SECRET-art" could be a picture's name to Tandem only if a file may be called that: it may not.
        assertTrue(packed.numbers.toString(), packed.numbers.isEmpty())
        val all = unzip(write(packed)).map { (k, v) -> k + String(v) }.joinToString("\n")
        assertFalse(all, bad in all); assertFalse(all, "storage" in all || "example" in all || "com." in all || "scopes" in all)
        // And by the list itself: every key anywhere in the file is one of these.
        val keys = HashSet<String>()
        fun walk(e: JsonElement) { when (e) { is JsonObject -> e.forEach { (k, v) -> keys += k; walk(v) }; is JsonArray -> e.forEach(::walk); else -> Unit } }
        walk(packed.bottom); walk(packed.theme!!)
        val allowed = setOf(
            "format", "version", "name", "pages", "look", "background", "motion", "pieces", "moves", "id", "measure", "kind", "x", "y", "w", "h", "style", "dials", "group",
            "theme", "over", "picture", "dim", "angle", "colours", "frame", "soundInGame", "tick", "parts", "type", "lines", "size", "values", "speed",
            "shape", "colour", "turn", "of", "set", "face", "close", "date", "corner",
        ) + LookDials.COLOURS + BottomIds.MOMENTS + (1..40).flatMap { listOf("o$it", "m$it") }
        assertTrue("unexpected: ${keys - allowed}", allowed.containsAll(keys))
        assertEquals(setOf("look.json", "theme.json", ".bottom.json"), unzip(write(packed)).keys)
    }

    @Test fun wordsLoseLinksPathsAndMarks() {
        val w = BottomShare::words
        assertEquals("Lap 3 / 5 at 23/48", w("Lap 3 / 5 at 23/48")); assertEquals("60 km/h", w("60 km/h")); assertEquals("12/05/2026", w("12/05/2026")); assertEquals("よるのレース 🏁", w("よるのレース 🏁"))
        assertEquals("see  now", w("see https://x.example/a?b now")); assertEquals("", w("www.example.org")); assertEquals("", w("example.com")); assertEquals("", w("content://media/1")); assertEquals("", w("kite.example/x"))
        assertEquals("", w("/storage/emulated/0/x")); assertEquals("", w("~/games/x")); assertEquals("", w("ROMs/snes/a.sfc")); assertEquals("", w("C:\\Users\\x"))
        assertEquals("abc", w("a\u0000b\u202Ec\n")); assertEquals("abc", w("a\u2066b\u200Bc\u0085"))
        // However long, it is looked at in no time.
        val start = System.nanoTime(); w("a.".repeat(130_000)); w("a/".repeat(130_000)); w("-".repeat(260_000)); assertTrue((System.nanoTime() - start) / 1e9 < 1.0)
    }

    // ---- limits: at one it opens, over it the file is refused whole ----

    private fun pieces(n: Int, kind: String = "tandem/clock") = (0 until n).joinToString(",") { """{"id":"a$it","kind":"$kind","x":${it % 6},"y":${it / 6 % 5}}""" }
    private fun bottom(vararg parts: String) = """{"format":"tandem-bottom","version":1${parts.joinToString("") { ",$it" }}}"""

    @Test fun limits() {
        fun pages(n: Int, inside: String) = "\"pages\":[" + (0 until n).joinToString(",") { """{"id":"p$it","pieces":[$inside]}""" } + "]"
        assertEquals(5, content(file(bottom(pages(5, pieces(30))))).setup!!.pages!!.size)
        refused(LookProblem.TooMuch, file(bottom(pages(6, ""))), "pages")
        assertEquals(42, content(file(bottom(pages(1, pieces(30) + "," + pieces(12, "tandem/sticker"))))).setup!!.pages!![0].pieces.size)
        refused(LookProblem.TooMuch, file(bottom(pages(1, pieces(31)))), "pieces")
        refused(LookProblem.TooMuch, file(bottom(pages(1, pieces(13, "tandem/sticker")))), "stickers")
        fun own(n: Int, part: String = """{"type":"words","lines":["x"]}""", name: String = "N") = "\"pieces\":{" + (0 until n).joinToString(",") { """"o$it":{"name":"$name","parts":[$part]}""" } + "}"
        assertEquals(40, content(file(bottom(own(40)))).pieces.size)
        refused(LookProblem.TooMuch, file(bottom(own(41))), "own pieces")
        fun moves(n: Int) = "\"moves\":{" + (0 until n).joinToString(",") { """"m$it":{"dials":{"speed":9}}""" } + "}"
        content(file(bottom(moves(12)))).let { assertEquals(12, it.moves.size); assertEquals(BottomShare.HOLDS_MOVE, it.holds); assertEquals("150", (it.moves[0].dials!!["speed"] as JsonPrimitive).content) }
        refused(LookProblem.TooMuch, file(bottom(moves(13))), "moves")
        fun themes(n: Int) = "\"themes\":{" + (0 until n).joinToString(",") { "\"t$it\":{}" } + "}"
        assertTrue(content(file(bottom(own(1), themes(8)))).lostParts)
        refused(LookProblem.TooMuch, file(bottom(own(1), themes(9))), "themes")
        fun lines(vararg l: String) = """{"type":"words","lines":[${l.joinToString(",") { "\"$it\"" }}]}"""
        assertEquals(3, m.lines(content(file(bottom(own(1, lines("a", "b", "c"))))).pieces[0]).size)
        refused(LookProblem.TooMuch, file(bottom(own(1, lines("a", "b", "c", "d")))), "lines")
        assertEquals("x".repeat(40), m.lines(content(file(bottom(own(1, lines("x".repeat(40)))))).pieces[0])[0])
        refused(LookProblem.TooMuch, file(bottom(own(1, lines("x".repeat(41))))), "letters")
        assertEquals(6, m.values(content(file(bottom(own(1, lines("{time}{date}{run}", "{gpu}{fan}{heat}"))))).pieces[0]).size)
        // Links clean away to nothing, so they are counted before: cleaning thousands of them kept a handheld busy for long.
        content(file(bottom(own(1, lines("x" + "www.a{x}".repeat(40))))))
        refused(LookProblem.TooMuch, file(bottom(own(1, lines("x" + "www.a{x}".repeat(47))))), "bits of a line")
        refused(LookProblem.TooMuch, file(bottom(own(1, lines("x www." + "a".repeat(400))))), "letters before they are cleaned")
        refused(LookProblem.TooMuch, file(bottom(own(1, List(41) { lines("x") }.joinToString(",")))), "parts")
        refused(LookProblem.TooMuch, file(bottom(own(1, lines("{time}{date}{run}{game}", "{gpu}{fan}{heat}")))), "values")
        refused(LookProblem.TooMuch, file(bottom(own(1, """{"type":"face","label":"${"x".repeat(41)}"}"""))), "label")
        refused(LookProblem.TooMuch, file(bottom(own(1, """{"type":"group","pieces":[${pieces(13)}]}"""))), "group")
        assertEquals("n".repeat(40), content(file(bottom(own(1, name = "n".repeat(40))))).pieces[0].name)
        refused(LookProblem.TooMuch, file(bottom(own(1, name = "n".repeat(41)))), "name")
        refused(LookProblem.TooMuch, file(bottom("\"name\":\"${"n".repeat(41)}\"", own(1))), "file's name")
        refused(LookProblem.TooMuch, file(bottom("\"pages\":[{\"id\":\"a\",\"name\":\"${"n".repeat(41)}\"}]")), "page's name")
        // Pictures: forty, each no more than 4096 a side; a moving one eight seconds, twelve a second, 320 a side.
        fun shots(n: Int, b: ByteArray = still()) = Array(n) { "bottom/pictures/.${it + 1}.webp" to b }
        open(file(bottom(own(1)), *shots(40)))
        refused(LookProblem.TooMuch, file(bottom(own(1)), *shots(41)), "pictures")
        open(file(bottom(own(1)), *shots(1, still(4096, 4096))))
        refused(LookProblem.ImageTooLarge, file(bottom(own(1)), *shots(1, still(4097, 10))), "side")
        open(file(bottom(own(1)), *shots(1, moving(320, 200, 96, 83))))
        refused(LookProblem.ImageTooLarge, file(bottom(own(1)), *shots(1, moving(321, 200))), "moving side")
        refused(LookProblem.ImageTooLarge, file(bottom(own(1)), *shots(1, moving(64, 48, 98, 20))), "moving frames")
        refused(LookProblem.ImageTooLarge, file(bottom(own(1)), *shots(1, moving(64, 48, 9, 1000))), "moving time")
        // And today's: a text over 256 KB, a picture over 8 MB, the file over 24 MB.
        refused(LookProblem.TooBig, file(bottom(own(1), "\"z\":\"${"z".repeat(256 * 1024)}\"")), "text")
        refused(LookProblem.ImageTooLarge, file(bottom(own(1)), "bottom/pictures/.1.webp" to riff(vp8l(9, 9, 8 shl 20))), "picture")
        val noise = ByteArray(7 shl 20).also { java.util.Random(1).nextBytes(it) }
        refused(LookProblem.TooBig, file(bottom(own(1)), *Array(4) { "bottom/pictures/.${it + 1}.webp" to riff(vp8l(9, 9), chunk("JUNK", noise)) }), "file")
    }

    // ---- hostile files ----

    @Test fun hostileFiles() {
        val one = bottom("\"pieces\":{\"o1\":{\"parts\":[{\"type\":\"picture\",\"of\":\"1\"}]}}")
        for (path in listOf("../bottom.json", "bottom/../../x.webp", "/bottom.json", "bottom\\pictures\\1.webp", "bottom/./pictures/1.webp", "bottom/pictures/../1.webp")) refused(LookProblem.BadPath, file(one, path to still()), path)
        for (path in listOf("bottom/pictures/0.webp", "bottom/pictures/100.webp", "bottom/pictures/a.webp", "bottom/pictures/1.gif", "bottom/pictures/1.webp/2.webp", "bottom/setups/x.json", "bottom/x.sh", "classes.dex")) refused(LookProblem.BadPath, file(one, path to still()), path)
        // The same thing twice, under both of its names, or one number for two pictures.
        refused(LookProblem.BadPath, file(one, "bottom.json" to one.toByteArray()), "twice")
        refused(LookProblem.BadPath, file(one, "bottom/pictures/.1.webp" to still(), "bottom/pictures/1.webp" to still()), "picture twice")
        refused(LookProblem.BadPath, file(one, "bottom/pictures/.1.webp" to still(), "bottom/pictures/.1.png" to png()), "number twice")
        // A link in a zip is a small file that holds where it leads: no picture, and no JSON.
        refused(LookProblem.BadImage, file(one, "bottom/pictures/.1.webp" to "/data/data/x/files/settings.json".toByteArray()), "link")
        refused(LookProblem.BadJson, file("/etc/hosts"), "link for the text")
        refused(LookProblem.BadImage, file(one, "bottom/pictures/.1.webp" to png()), "a PNG called WebP")
        refused(LookProblem.BadImage, file(one, "bottom/pictures/.1.webp" to "GIF89a".toByteArray() + ByteArray(40)), "a GIF")
        // A moving picture whose frames lie outside it, or say another size than they are, or that ends too soon.
        val film = moving()
        refused(LookProblem.BadImage, file(one, "bottom/pictures/.1.webp" to film.copyOf(film.size - 30)), "cut short")
        fun anim(w: Int, h: Int, fx: Int, fw: Int, inside: ByteArray) = riff(chunk("VP8X", byteArrayOf(2, 0, 0, 0) + le(w - 1L, 3) + le(h - 1L, 3)), chunk("ANIM", ByteArray(6)), chunk("ANMF", le(fx / 2L, 3) + le(0, 3) + le(fw - 1L, 3) + le(47, 3) + le(80, 3) + byteArrayOf(0) + inside))
        refused(LookProblem.BadImage, file(one, "bottom/pictures/.1.webp" to anim(64, 48, 20, 64, vp8l(64, 48))), "outside")
        refused(LookProblem.BadImage, file(one, "bottom/pictures/.1.webp" to anim(64, 48, 0, 64, vp8l(9000, 9000))), "another size")
        // Bombs: much of nothing in one entry, in many, or in one that is stepped over.
        val zeros = ByteArray(9 shl 20)
        refused(LookProblem.ImageTooLarge, file(one, "bottom/pictures/.1.webp" to zeros), "bomb")
        refused(LookProblem.TooBig, file(one, *Array(6) { "junk/.z$it" to zeros }), "stepped over bomb")
        refused(LookProblem.TooManyFiles, file(one, *Array(1300) { "junk/.z$it" to ByteArray(0) }), "many")
        // A text that is only brackets, one that is no object, one of another kind.
        refused(LookProblem.BadJson, file("[".repeat(100_000)), "deep")
        refused(LookProblem.BadJson, file("{\"a\":".repeat(40_000)), "deep objects")
        refused(LookProblem.BadJson, file("[]"), "a list")
        refused(LookProblem.NotALook, file("""{"format":"tandem-shelf"}"""), "another kind")
    }

    private fun png() = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0, 0, 13) + "IHDR".toByteArray() + byteArrayOf(0, 0, 0, 9, 0, 0, 0, 9) + ByteArray(20)

    @Test fun absurdNumbersAndCrossedPiecesSettle() {
        val c = content(file(bottom(
            """"pages":[{"id":"p1","name":"A\u0007b\u202E","measure":"classic","pieces":[{"id":"a","kind":"tandem/clock","x":-99999999999,"y":1e300,"w":1e9,"h":-4},{"id":"a","kind":"tandem/frames","x":5,"y":4,"w":9,"h":9,"style":"rm -rf"},{"id":"../x","kind":"tandem/pip","x":"3","y":null},{"kind":7},{"id":"s","kind":"tandem/sticker","x":0,"y":4,"dials":{"turn":"1e9","shape":"skull"}},7]}]""",
            """"look":{"theme":"tandem/oled","over":{"corner":99999,"glass":"-3","accent":"red","background":"#zzzzzz"}}""", """"background":{"kind":"gradient","dim":1e40,"angle":-7000,"colours":["#112233","x",4]}""",
            """"motion":{"pages":"tandem/slide","soundInGame":true,"noon":"x"}""",
        )))
        val p = c.setup!!.pages!![0]
        assertEquals("Ab", p.name); assertFalse(p.classic); assertFalse(Squares.overlaps(p))
        assertEquals(p.pieces.size, p.pieces.map { it.id }.toSet().size)
        for (q in p.pieces) { assertTrue(q.toString(), q.x >= 0 && q.y >= 0 && q.w >= 1 && q.h >= 1 && q.x + q.w <= 6 && q.y + q.h <= 5 && BottomIds.fileSafe(q.id)); if (q.kind == Kinds.FRAMES) assertNull(q.style) }
        assertEquals(listOf(0, 4, 6, 1), p.pieces.first { it.kind == Kinds.CLOCK }.let { listOf(it.x, it.y, it.w, it.h) })
        assertEquals("two that are no piece", 2, c.lostPieces)
        assertEquals("60", (c.setup!!.look!!.over!!["corner"] as JsonPrimitive).content); assertEquals(setOf("corner", "glass"), c.setup!!.look!!.over!!.keys)
        assertNull(c.setup!!.background!!.dim); assertEquals(0, c.setup!!.background!!.angle); assertEquals(listOf("#112233"), c.setup!!.background!!.colours)
        assertFalse("a file never turns sounds in games on", c.setup!!.motion!!.soundInGame); assertEquals(mapOf("pages" to "tandem/slide"), c.setup!!.motion!!.moves)
        // Thirty on one square each find their own; what finds none is counted.
        val full = content(file(bottom(""""pages":[{"id":"p1","pieces":[{"id":"big","kind":"tandem/notes","w":6,"h":5},{"id":"b","kind":"tandem/pip"}]}]""")))
        assertEquals(1, full.setup!!.pages!![0].pieces.size); assertEquals(1, full.lostPieces)
    }

    @Test fun aLaterTandemsFileOpensWithoutWhatIsNew() {
        val c = content(file("""{"format":"tandem-bottom","version":9,"weather":{},"pages":[{"id":"p1","pieces":[{"id":"a","kind":"tandem/weather","x":0,"y":0,"w":2,"h":2,"style":"rainy","dials":{"town":"x"}},{"id":"b","kind":"tandem/clock","x":2,"y":0,"w":2,"h":1,"style":"liquid"},{"id":"c","kind":"own/o1","x":4,"y":0},{"id":"d","kind":"own/o2","x":5,"y":0}]}],"look":{"theme":"tandem/oled"},"background":{"kind":"hologram"},"pieces":{"o1":{"parts":[{"type":"hologram"}]},"o2":{"version":4,"later":1,"parts":[{"type":"words","lines":["{run}"],"glow":3}]}}}"""))
        assertTrue(c.newer); assertTrue(c.lostParts); assertEquals("the weather and the hologram", 2, c.lostPieces)
        val p = c.setup!!.pages!![0]
        // The unknown ones are left out, and the clock beside them has their room: no hole.
        assertEquals(listOf(Kinds.CLOCK, m.kindId("o2")), p.pieces.map { it.kind })
        assertEquals(listOf(0, 0, 5, 1), p.pieces[0].let { listOf(it.x, it.y, it.w, it.h) }); assertNull(p.pieces[0].style)
        assertEquals("plain", c.setup!!.background!!.kind); assertEquals(1, c.pieces.size)
        // A page of which nothing is left goes too, and so does an own group with nothing in it.
        val bare = content(file(bottom(""""pages":[{"id":"p1","pieces":[{"id":"a","kind":"tandem/weather","w":6,"h":5}]},{"id":"p2","pieces":[{"id":"a","kind":"tandem/pip"},{"id":"b","kind":"own/g1","x":1}]}]""", """"pieces":{"g1":{"parts":[{"type":"group","pieces":[{"kind":"tandem/weather"}]}]}}""")))
        assertEquals(listOf(listOf(Kinds.PIP)), bare.setup!!.pages!!.map { p2 -> p2.pieces.map { it.kind } }); assertEquals(3, bare.lostPieces)
        // A look, a picture or a move that isn't there: Tandem's own instead, and said.
        val gone = content(file(bottom(""""pages":[{"id":"p1","pieces":[{"id":"a","kind":"tandem/picture","dials":{"of":"7"}}]}]""", """"look":{"theme":"t9"}""", """"background":{"kind":"picture","picture":"3"}""", """"motion":{"pages":"m4"}""")))
        assertTrue(gone.lostParts); assertEquals(BottomIds.THEME_HOME, gone.setup!!.look!!.theme); assertEquals("plain", gone.setup!!.background!!.kind); assertTrue(gone.setup!!.motion!!.moves.isEmpty())
        assertNull(gone.setup!!.pages!![0].pieces[0].dials)
    }

    @Test fun aFilesIdsNeverReachTheShelf() {
        // Ids a file could use to write over something of the player's.
        val c = content(file(bottom(""""pages":[{"id":"p1","pieces":[{"id":"a","kind":"own/plaps"}]}]""", """"pieces":{"plaps":{"parts":[{"type":"words","lines":["x"]}]}}""", """"look":{"theme":"mysunset"}"""), theme = """{"bottom":{"id":"mysunset","name":"S","values":{"accent":"#FF0000"}}}"""))
        var i = 0
        val r = BottomShare.renamed(c) { "new${i++}" }.first
        val all = listOf(r.setup!!.id, r.theme!!.id) + r.pieces.map { it.id }
        assertTrue(all.toString(), all.all { "new" in it }); assertEquals("own/" + r.pieces[0].id, r.setup!!.pages!![0].pieces[0].kind); assertEquals(r.theme!!.id, r.setup!!.look!!.theme)
    }

    // ---- Tandem 0.16.0 ----

    /** 0.16.0's own reader (v0160/LookFile0160.kt) opens every kind of file as the plain theme it also is. */
    @Test fun tandem0160OpensThemAsAPlainTheme() {
        val files = listOf(write(BottomShare.pack(race, "Race night", shelf), shots), write(BottomShare.look(race.look!!, race.background, "Sunset", shelf), shots), write(BottomShare.piece(corner, "Race corner", shelf), shots))
        for (b in files) {
            val dir = File(tmp.root, "old${n++}")
            val old = io.github.zahakj.tandem.v0160.LookFile.read(ByteArrayInputStream(b), dir)
            assertEquals(1, old.manifest.version); assertEquals("Pip", old.manifest.author); assertEquals("pastel-night", (old.theme["base"] as JsonPrimitive).content)
            assertEquals("only the theme is unpacked", setOf("look.json", "theme.json"), dir.walk().filter { it.isFile }.map { it.name }.toSet())
            assertEquals("no home setting is changed", io.github.zahakj.tandem.v0160.SharedLook(), old.manifest.look)
        }
        // Named as the plan first had it, without the dot, 0.16.0 refuses the file.
        try { io.github.zahakj.tandem.v0160.LookFile.read(ByteArrayInputStream(zip(look, "theme.json" to theme.toByteArray(), "bottom.json" to "{}".toByteArray())), File(tmp.root, "old${n++}")); fail("0.16.0 took it") }
        catch (e: io.github.zahakj.tandem.v0160.LookFileException) { assertEquals(io.github.zahakj.tandem.v0160.LookProblem.BadPath, e.problem) }
        // This Tandem reads both names.
        assertNotNull(open(zip(look, "theme.json" to theme.toByteArray(), "bottom.json" to bottom("\"pages\":[{\"id\":\"a\"}]").toByteArray(), "bottom/pictures/1.webp" to still())).bottom)
        // A look of the home is what it was: nothing for the bottom screen in it.
        assertNull(open(zip(look, "theme.json" to theme.toByteArray())).bottom)
    }

    @Test fun movingPicturesAreRebuiltFromTheirFrames() {
        val a = moving(64, 48, 3, 83)
        val back = WebpAnim.read(a)!!
        assertEquals(listOf(64, 48, 3), listOf(back.width, back.height, back.frames.size)); assertEquals(249L, back.ms)
        assertArrayEquals(a, WebpAnim.write(back))
        // Notes about where a picture was taken don't come along.
        val noted = riff(chunk("VP8X", byteArrayOf(0x0A, 0, 0, 0) + le(63, 3) + le(47, 3)), chunk("ANIM", ByteArray(6)), chunk("ANMF", le(0, 3) + le(0, 3) + le(63, 3) + le(47, 3) + le(0, 3) + byteArrayOf(0) + vp8l(64, 48)), chunk("EXIF", "SECRET PLACE".toByteArray()))
        val f = open(file(bottom("\"pages\":[{\"id\":\"a\"}]"), "bottom/pictures/.1.webp" to noted)).file("bottom/pictures/1.webp")
        assertFalse("SECRET" in String(f.readBytes(), Charsets.ISO_8859_1)); assertEquals(20L, WebpAnim.read(f.readBytes())!!.ms)
        assertNull(WebpAnim.read(still())); assertNull(WebpAnim.frame(a, 5)); assertNull(WebpAnim.frame(ByteArray(3), 5)); assertFalse(WebpAnim.moves(ByteArray(30)))
    }

    @Test fun aRenamedThingLeavesItsOldNameBehind() {
        val old = "Birthday of Fern"
        val words = m.words(OwnPiece(id = "abc", name = old), listOf("hi"))
        for (p in listOf(BottomShare.piece(words, "Clock", shelf), BottomShare.move(slide.copy(name = old), "Clock", shelf), BottomShare.look(LookRef("t"), null, "Clock", BottomShare.Shelf({ null }, { OwnTheme(id = "t", name = old, values = sunset.values) })))) {
            val all = unzip(write(p)).values.joinToString("\n") { String(it, Charsets.ISO_8859_1) }
            assertFalse(p.content.holds, "Birthday" in all); assertTrue("Clock" in all)
        }
    }

    @Test fun everyNameAndWordThatGoesIsSaid() {
        val c = BottomShare.pack(race.copy(pages = race.pages!! + Page("z3", "Fern's page", pieces = listOf(Piece("k1", Kinds.CLOCK, 0, 0, 2, 1)))), "Race night", shelf).content
        val said = BottomShare.typed(c)
        for (w in listOf("Race", "Fern's page", "Sunset", "Slide", "Lap counter", "Lap ", "Load", "Kite")) assertTrue(w, w.trim() in said)
        // Nothing readable in the file is missing from it but its own name.
        val strings = ArrayList<String>()
        fun walk(e: JsonElement, key: String) { when (e) { is JsonObject -> e.forEach { (k, v) -> walk(v, k) }; is JsonArray -> e.forEach { walk(it, key) }; is JsonPrimitive -> if (key == "name" || key == "label") strings += e.content } }
        walk(BottomShare.pack(race, "Race night", shelf).bottom, "")
        assertTrue("$strings", strings.all { it == "Race night" || it in said })
        assertEquals(emptyList<String>(), BottomShare.typed(BottomShare.move(slide, "Slide", shelf).content))
    }

    // ---- pictures cut to what is seen ----

    @Test fun aPictureIsCutToItsFrame() {
        val size = { _: String -> 1000 to 1000 }
        fun ground(f: List<Float>?) = BottomShare.Content("x", Setup(id = "s", background = Background("picture", "1", frame = f)), pictures = mapOf("1" to false))
        // A square on a square, twice as near: the middle half goes, and then just fills the place.
        val c = ground(listOf(0.5f, 0.5f, 2f))
        val part = PictureCut.parts(c, 1f, size).getValue("1")
        assertEquals(listOf(250, 250, 500, 500), part.of(1000, 1000))
        assertNull(PictureCut.fitted(c, mapOf("1" to part), 1f, size).setup!!.background!!.frame)
        // Without a frame it fills the screen, and what the screen's shape leaves out stays here too.
        assertEquals(listOf(250, 0, 500, 1000), PictureCut.parts(ground(null), 0.5f, size).getValue("1").of(1000, 1000))
        // Seen whole: nothing is cut. Not read: nothing is said to be.
        assertTrue(PictureCut.parts(ground(null), 1f, size).isEmpty()); assertTrue(PictureCut.parts(c, 1f) { null }.isEmpty())
        // In two places it keeps what is seen in either, and each still shows the same.
        val two = BottomShare.Content("x", Setup(id = "s", background = Background("picture", "1", frame = listOf(0.2f, 0.2f, 4f))), pieces = listOf(m.picture(OwnPiece(id = "o1"), "1", false, listOf(0.6f, 0.6f, 4f))), pictures = mapOf("1" to false))
        val both = PictureCut.parts(two, 1f, size).getValue("1")
        assertEquals(listOf(75, 75, 650, 650), both.of(1000, 1000))
        val after = PictureCut.fitted(two, mapOf("1" to both), 1f, size)
        for ((was, now) in listOf(two.setup!!.background!!.frame to after.setup!!.background!!.frame, m.picture(two.pieces[0])!!.third to m.picture(after.pieces[0])!!.third)) {
            fun window(f: List<Float>?, side: Float) = io.github.zahakj.tandem.data.Framing.window(io.github.zahakj.tandem.data.ArtFrame(f!![0], f[1], f[2]), side, side, 1f)
            val a = window(was, 1000f); val b = window(now, 650f)
            for (i in 0..3) assertEquals(a[i], both.left + b[i] * 0.65f, 0.002f)
        }
    }

    // ---- one zip and nothing else ----

    private fun twoInOne() = file(bottom("\"name\":\"Hidden\",\"pieces\":{\"a\":{\"parts\":[{\"type\":\"words\",\"lines\":[\"hidden\"]}]}}")) to file(bottom("\"pieces\":{\"a\":{\"parts\":[{\"type\":\"words\",\"lines\":[\"nice\"]}]}}"))

    @Test fun aFileIsOneZipAndNothingElse() {
        val (a, b) = twoInOne()
        assertNotNull(content(a)); assertNotNull(content(b))
        refused(LookProblem.Unreadable, a + b, "two zips")
        // The same with the second list's places put right, as a careful hand would.
        fun u32(z: ByteArray, i: Int) = (0..3).fold(0L) { n, k -> n or ((z[i + k].toLong() and 0xFF) shl (8 * k)) }
        fun put(z: ByteArray, i: Int, v: Long) { for (k in 0..3) z[i + k] = (v shr (8 * k)).toByte() }
        fun moved(z: ByteArray, by: Int): ByteArray = z.copyOf().also { c -> val end = c.size - 22; var at = u32(c, end + 16).toInt(); put(c, end + 16, u32(c, end + 16) + by)
            while (at < end) { put(c, at + 42, u32(c, at + 42) + by); at += 46 + (c[at + 28].toInt() and 0xFF) + (c[at + 30].toInt() and 0xFF) + (c[at + 32].toInt() and 0xFF) } }
        refused(LookProblem.Unreadable, a + moved(b, a.size), "two zips, places right")
        refused(LookProblem.NotALook, ByteArray(9) { 1 } + moved(b, 9), "something first")
        refused(LookProblem.Unreadable, b + "more".toByteArray(), "something after")
        // Bytes between the files and the list.
        val list = u32(b, b.size - 6).toInt()
        val between = b.copyOf(list) + ByteArray(12) + b.copyOfRange(list, b.size).also { put(it, it.size - 6, list + 12L) }
        refused(LookProblem.Unreadable, between, "something between")
        // One file fewer in the list than there are; another name in it; a remark at the end.
        val fewer = b.copyOf().also { it[it.size - 14] = (it[it.size - 14] - 1).toByte(); it[it.size - 12] = (it[it.size - 12] - 1).toByte() }
        refused(LookProblem.Unreadable, fewer, "one not listed")
        refused(LookProblem.Unreadable, b.copyOf().also { it[list + 46] = 'b'.code.toByte() }, "another name")
        refused(LookProblem.Unreadable, b.copyOf().also { it[it.size - 2] = 4 } + "note".toByteArray(), "a remark")
        // Cut short anywhere, never opened and never a crash.
        for (n in 0 until b.size) assertNull(ZipShape.of(b.copyOf(n)))
    }

    @Test fun aFolderHoldsNothing() {
        assertNotNull(content(zip(look, "theme.json" to theme.toByteArray(), "bottom/" to ByteArray(0), ".bottom.json" to bottom("\"look\":{\"theme\":\"tandem/oled\"}").toByteArray())))
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((n, b) in listOf(look, "theme.json" to theme.toByteArray())) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() }
            z.putNextEntry(ZipEntry("x/")); repeat(256) { z.write(ByteArray(1 shl 20)) }; z.closeEntry()
        }
        val t = System.nanoTime()
        refused(LookProblem.BadPath, out.toByteArray(), "a folder with 256 MB in it")
        // Said to be empty, and not: read no further than its first letter.
        val lies = out.toByteArray().also { z -> val list = (0..3).fold(0) { n, k -> n or ((z[z.size - 6 + k].toInt() and 0xFF) shl (8 * k)) }; val at = (list until z.size).last { i -> i + 4 < z.size && z[i].toInt() == 0x50 && z[i + 1].toInt() == 0x4B && z[i + 2].toInt() == 1 }; for (k in 0..3) { z[at + 24 + k] = 0; z[list - 4 + k] = 0 } }
        refused(LookProblem.BadPath, lies, "a folder that lies")
        assertTrue("not unpacked", System.nanoTime() - t < 5_000_000_000)
        refused(LookProblem.TooManyFiles, zip(look, "theme.json" to theme.toByteArray(), *Array(1300) { "f$it/" to ByteArray(0) }), "folders without end")
    }

    /** The gallery writes a file again from what it checked (tools/gallery-template, scripts/gallery.py): that opens here just the same. */
    @Test fun aFileTheGalleryWroteAgainOpens() {
        val got = open(javaClass.getResourceAsStream("/gallery/stored.tandem")!!.readBytes())
        assertEquals("Dusk", got.manifest.name); assertEquals("Race", got.bottom!!.setup!!.pages!!.single().name); assertEquals(listOf("preview.webp"), got.images)
    }
}
