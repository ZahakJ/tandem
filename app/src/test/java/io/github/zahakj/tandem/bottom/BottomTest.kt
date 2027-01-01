package io.github.zahakj.tandem.bottom

import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.CompanionTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BottomTest {
    @get:Rule val tmp = TemporaryFolder()

    private val tools = listOf(CompanionTool.Screenshot, CompanionTool.Clip, CompanionTool.Notes)
    private val apps = listOf("org.example.browser", "org.example.chat")

    @Test fun theBuiltInCompanionGivesTheRowsItAlwaysHad() {
        for (close in listOf(true, false)) for (t in listOf(tools, tools + CompanionTool.Manual + CompanionTool.Achievements + CompanionTool.Deck + CompanionTool.GameScreen))
            assertEquals(CompanionNav.rows(close, t, apps), CompanionNav.rows(BuiltIn.companion, close, t, apps))
    }

    @Test fun aPageWithoutAPieceHasNoRowForIt() {
        val page = BuiltIn.companion.copy(pieces = BuiltIn.companion.pieces.filter { it.dial("set") != "apps" })
        val rows = CompanionNav.rows(page, true, tools, apps)
        assertTrue(rows.flatten().none { it.onAppRow })
        assertEquals(CompanionItem.Level(0), rows.last().first())
    }

    @Test fun builtInPiecesLieOnTheGridWithIdsOfTheirOwn() {
        val all = BuiltIn.classic.pages!!.flatMap { it.pieces }
        assertEquals(all.size, all.map { it.id }.toSet().size)
        for (p in all) {
            assertTrue(p.id, BottomIds.fileSafe(p.id))
            assertTrue(p.id, p.x >= 0 && p.y >= 0 && p.x + p.w <= BottomGrid.COLUMNS && p.y + p.h <= BottomGrid.ROWS)
        }
        assertEquals(Tick.Live, Kinds.tick(BuiltIn.monitor.pieces.first { it.kind == Kinds.GRAPH }))
        assertEquals(1, BuiltIn.monitor.pieces.count { Kinds.tick(it) == Tick.Live })
    }

    @Test fun builtInPagesKeepTheirMeasureThroughAFile() {
        val back = BottomCodec.setup(BottomCodec.text(BuiltIn.classic.copy(id = "mine")))!!
        assertEquals(BuiltIn.classic.pages, back.pages)
        assertTrue(back.pages!!.all { it.classic })
        assertEquals(Motion(), back.motion)
        assertFalse(back.motion!!.soundInGame)
    }

    @Test fun aMovedPieceMakesThePageSquares() {
        val moved = BuiltIn.companion.copy(pieces = BuiltIn.companion.pieces.map { if (it.id == "coapps") it.copy(y = 4) else if (it.id == "colevl") it.copy(y = 3) else it })
        val back = BottomCodec.tidy(listOf(moved, BuiltIn.monitor))
        assertFalse(back[0].classic)
        assertTrue(back[1].classic)
        // A page of one's own never has the classic measure, whatever its file says; none or an unknown one is squares.
        val own = BottomCodec.setup("""{"id":"a1","pages":[{"id":"p1","measure":"classic","pieces":[]},{"id":"p2","measure":"spiral"},{"id":"p3"},"odd",{"name":"no id"}]}""")!!
        assertTrue(own.pages!!.none { it.classic })
    }

    @Test fun onlyTheLookKeepsTheClassicMeasure() {
        val other = Setup(id = "b2", look = LookRef(theme = "own/sea"), background = Background(kind = "art"), motion = Motion(moves = mapOf("pages" to "own/slide")))
        val mine = BuiltIn.classic.taking(other, Setup.PART_LOOK)
        assertEquals("own/sea", mine.look!!.theme)
        assertEquals("art", mine.background!!.kind)
        assertEquals(Motion(), mine.motion)
        assertTrue(mine.pages!!.all { it.classic })
        assertEquals("own/slide", BuiltIn.classic.taking(other, Setup.PART_MOTION).motion!!.moveFor("pages"))
        assertEquals(BottomIds.MOVE_CLASSIC, BuiltIn.classic.taking(other, Setup.PART_MOTION).motion!!.moveFor("wake"))
    }

    @Test fun anUnknownPieceIsKeptAndSavedAgain() {
        val text = """{"version":7,"id":"s1","later":true,"pages":[{"id":"p1","pieces":[
            {"id":"ab12cd","kind":"tandem/weather","x":1,"y":1,"w":2,"h":2,"style":"big","dials":{"place":"north","deep":{"a":[1,2]}},"group":"g1"},
            {"id":"ef34gh","kind":"own/meter","x":3,"y":0}]}]}"""
        val s = BottomCodec.setup(text)!!
        val p = s.pages!![0].pieces
        assertEquals(listOf("tandem/weather", "own/meter"), p.map { it.kind })
        assertEquals("north", p[0].dial("place"))
        assertEquals("g1", p[0].group)
        assertEquals("meter", BottomIds.ownId(p[1].kind))
        val again = BottomCodec.setup(BottomCodec.text(s))!!
        assertEquals(s.pages, again.pages)
        // No piece on it closes the game: the frame's own Close game is for such a page.
        assertTrue(p.none(Kinds::closesGame))
        assertTrue(BuiltIn.companion.pieces.any(Kinds::closesGame))
    }

    @Test fun eachBlockIsReadByItself() {
        val s = BottomCodec.setup("""{"id":"s2","pages":"nonsense","look":{"theme":"tandem/night","over":{"accent":"#88CCAA"}},"background":[1],"motion":{"pages":"own/slide","nowhere":"x","soundInGame":true}}""")!!
        assertNull(s.pages); assertNull(s.background)
        assertEquals("tandem/night", s.look!!.theme)
        assertEquals(mapOf("pages" to "own/slide"), s.motion!!.moves)
        val whole = Whole.of(s)
        assertEquals(BuiltIn.classic.pages!!, whole.pages)
        assertEquals(BuiltIn.monitor, whole.page(BottomIds.PAGE_MONITOR))
    }

    @Test fun whatAFileSaysIsBroughtWithinTheLimits() {
        val many = (0 until 50).joinToString(",") { """{"id":"same","kind":"tandem/clock","x":${it - 3},"y":9,"w":40,"h":-2}""" }
        val pages = (0 until 9).joinToString(",") { """{"id":"p$it","name":"${"n".repeat(300)}","pieces":[$many]}""" }
        val s = BottomCodec.setup("""{"id":"s3","pages":[$pages]}""")!!
        assertEquals(BottomGrid.MAX_PAGES, s.pages!!.size)
        val all = s.pages!!.flatMap { it.pieces }
        assertEquals(BottomGrid.MAX_PAGES * BottomGrid.MAX_PIECES, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.x in 0..5 && it.y in 0..4 && it.w >= 1 && it.h >= 1 && it.x + it.w <= 6 && it.y + it.h <= 5 })
        assertEquals(BottomLimits.NAME, s.pages!![0].name!!.length)
        assertNull(BottomCodec.setup("x".repeat(BottomLimits.FILE_BYTES + 1)))
        assertNull(BottomCodec.setup("not a file"))
        assertNull(BottomCodec.setup("""{"id":"../../etc"}"""))
    }

    @Test fun idsAreCheckedBeforeTheyNameAFile() {
        for (bad in listOf("", "..", "a/b", "a.b", "a b", "../x", "x".repeat(25), "é")) assertFalse(bad, BottomIds.fileSafe(bad))
        assertTrue(BottomIds.fileSafe("Sea2")); assertTrue(BottomIds.fileSafe(BottomIds.newPieceId()))
        assertNull(BottomIds.ownId("own/../x")); assertNull(BottomIds.ownId("tandem/clock"))
        val f = BottomFiles(tmp.root)
        assertFalse(f.save(Setup(id = "../out")))
        assertNull(f.setup("../out")); assertNull(f.theme("a/b"))
        assertEquals(emptyList<String>(), tmp.root.parentFile!!.list()!!.filter { it == "out" || it.startsWith("out.") })
    }

    @Test fun filesAndScopes() {
        val f = BottomFiles(tmp.root)
        // Nothing saved: the classic setup, for every game.
        assertEquals(Whole.of(BuiltIn.classic), f.whole("gba", "gba/pebble.gba"))
        val sea = Setup(id = "sea", name = "Sea", look = LookRef(theme = "own/deep"))
        assertTrue(f.save(sea)); assertTrue(f.save(OwnTheme(id = "deep", name = "Deep")))
        assertTrue(f.save(Chosen(scopes = mapOf("system/gba" to "sea", "game/gba/pebble.gba" to "gone"))))
        assertEquals(listOf("sea"), f.setups())
        assertEquals("own/deep", f.whole("gba", "gba/other.gba").look.theme)
        assertEquals(BottomIds.THEME_HOME, f.whole("snes", "snes/x.sfc").look.theme)
        // A scope whose setup is gone falls back to the one for every game, never to nothing.
        assertEquals(BottomIds.SETUP_CLASSIC, f.whole("gba", "gba/pebble.gba").id)
        assertNotNull(f.theme("deep"))
        // A broken file is as no file.
        java.io.File(tmp.root, "bottom.json").writeText("{{{")
        assertEquals(Chosen(), f.chosen())
    }


    @Test fun tandemsSetupsAreWholePagesOfSquares() {
        assertEquals(9, BuiltIn.setups.size)
        assertEquals(BuiltIn.setups.size, BuiltIn.setups.map { it.id }.toSet().size)
        val ids = HashMap<String, Piece>()
        for (s in BuiltIn.setups.drop(1)) for (page in s.pages!!) {
            // The game's own page and its Monitor are without boxes, on rows as tall as what is in them.
            assertFalse(s.id, page.classic)
            assertEquals(s.id, s.id == "tandem/play" || s.id == "tandem/native", page.fits)
            assertFalse(s.id, Squares.overlaps(page))
            for (p in page.pieces) {
                // The game's page is in two setups, the same in both.
                assertTrue(p.id, ids.put(p.id, p).let { it == null || it == p } && BottomIds.fileSafe(p.id))
                assertTrue(p.id, p.kind in Kinds.all)
                assertTrue(p.id, p.x >= 0 && p.y >= 0 && p.x + p.w <= BottomGrid.COLUMNS && p.y + p.h <= BottomGrid.ROWS)
            }
            // At most one live piece on a page.
            assertTrue(s.id, page.pieces.count { Kinds.tick(it) == Tick.Live } <= 1)
            // Through a file and back, still squares and the same.
            assertEquals(s.pages, BottomCodec.setup(BottomCodec.text(s.copy(id = "copy")))!!.pages)
        }
        // The companion as it was is not the game's page, and the page is found by its id.
        assertFalse(BuiltIn.classic.pages!!.any { it.fits })
        assertEquals(BuiltIn.play.pages!![0], BuiltIn.page(BottomIds.PAGE_PLAY))
        // Chosen by id, with nothing of the player's on disk.
        val f = BottomFiles(tmp.root)
        assertTrue(f.save(Chosen(setup = "tandem/tuner", scopes = mapOf("system/gba" to "tandem/night"))))
        assertEquals("tandem/tuner", f.whole("snes", "snes/a.sfc").id)
        assertEquals("tandem/night", f.whole("gba", "gba/a.gba").id)
        assertEquals(listOf(BuiltIn.night.pages!![0]), f.whole("gba", null).faces)
        assertEquals(BuiltIn.monitor, f.whole("gba", null).page(BottomIds.PAGE_MONITOR))
        assertEquals(listOf(BuiltIn.companion), Whole.of(BuiltIn.classic).faces)
    }

    @Test fun theFirstChangePutsABuiltInPageOnSquares() {
        for (page in listOf(BuiltIn.companion, BuiltIn.monitor)) {
            val sq = Squares.of(page)
            assertFalse(sq.classic)
            assertFalse(page.id, Squares.overlaps(sq))
            assertTrue(sq.pieces.all { it.x + it.w <= BottomGrid.COLUMNS && it.y + it.h <= BottomGrid.ROWS })
            assertEquals(sq, Squares.of(sq))
            // What was written with it reads back as squares; the built-in one is untouched (the way back).
            assertFalse(BottomCodec.tidy(listOf(sq))[0].classic)
            assertTrue(BuiltIn.page(page.id)!!.classic)
        }
        val sq = Squares.of(BuiltIn.companion)
        assertEquals(BuiltIn.companion.pieces.map { Triple(it.id, it.kind, it.dials) }, sq.pieces.map { Triple(it.id, it.kind, it.dials) })
        assertTrue(sq.pieces.any(Kinds::closesGame))
    }

    @Test fun theRowsOfAPageOfSquares() {
        val tuner = BuiltIn.tuner.pages!![0]
        val rows = CompanionNav.rows(tuner, canClose = true, tools, apps, chips = 3)
        // The Monitor once (the graph, not again from the readings), the switches; Close game is the frame's own, no piece holds it.
        assertEquals(listOf(listOf(CompanionItem.Monitor), List(3) { CompanionItem.Chip(it) }), rows)
        val desk = CompanionNav.rows(BuiltIn.desk.pages!![0], canClose = true, tools, apps)
        assertEquals(listOf(CompanionItem.Tool(CompanionTool.Notes)), desk[0])
        // Four squares of buttons: the Monitor and three tools, Notes not twice.
        assertEquals(listOf(CompanionItem.Monitor, CompanionItem.Tool(CompanionTool.Screenshot), CompanionItem.Tool(CompanionTool.Clip)), desk[1])
        assertEquals(listOf(CompanionItem.App("org.example.browser"), CompanionItem.AllApps, CompanionItem.EditApps), CompanionNav.appItems(apps, 3))
        assertEquals(listOf(CompanionItem.AllApps), CompanionNav.appItems(apps, 1))
    }

    @Test fun anOwnPieceKeepsItsPlaceWhileItsReadingIsOnTheWay() {
        // Before the page's first reading of the device nothing is decided: the piece keeps its place.
        for (v in listOf(OwnValues.FRAMES, OwnValues.HEAT, OwnValues.FAN, OwnValues.GPU, OwnValues.POWER)) assertFalse(v, OwnAbsent.never(v, sampled = false, access = false, power = false, asked = false))
        assertFalse(OwnAbsent.never(OwnValues.TROPHIES, sampled = true, access = true, power = true, asked = false))
        assertFalse(OwnAbsent.leftOut(nothing = true, shown = false, waiting = listOf(OwnValues.HEAT)))
        // Through a gap: frames between two timings on a device that gives them, power while charging, the battery between two askings.
        assertFalse(OwnAbsent.never(OwnValues.FRAMES, sampled = true, access = true, power = true, asked = true))
        assertFalse(OwnAbsent.never(OwnValues.POWER, sampled = true, access = true, power = true, asked = true))
        assertFalse(OwnAbsent.never(OwnValues.BATTERY, sampled = true, access = true, power = true, asked = true))
        // And whatever it misses, a piece that has shown something stays where it is.
        assertFalse(OwnAbsent.leftOut(nothing = true, shown = true, waiting = emptyList()))
    }

    @Test fun aPageSamplesForAnOwnPieceThatShowsAReading() {
        val m = OwnMake
        assertTrue(OwnAbsent.sampled(m.tidy(m.face(OwnPiece(id = "pheat"), OwnFace(OwnValues.HEAT, "bar")))!!))
        assertTrue(OwnAbsent.sampled(m.tidy(m.words(OwnPiece(id = "pfps"), listOf("{frames} fps")))!!))
        assertFalse(OwnAbsent.sampled(m.tidy(m.words(OwnPiece(id = "plap"), listOf("Lap {trophies}", "{run}")))!!))
        assertFalse(OwnAbsent.sampled(m.tidy(m.face(OwnPiece(id = "pbat"), OwnFace(OwnValues.BATTERY, "bar")))!!))
    }

    @Test fun anOwnPieceIsLeftOutOnlyWhenItsReadingCannotCome() {
        assertTrue(OwnAbsent.never(OwnValues.FRAMES, sampled = true, access = false, power = true, asked = true))
        assertTrue(OwnAbsent.never(OwnValues.POWER, sampled = true, access = true, power = false, asked = true))
        for (v in listOf(OwnValues.HEAT, OwnValues.FAN, OwnValues.GPU)) assertTrue(v, OwnAbsent.never(v, sampled = true, access = true, power = true, asked = true))
        assertTrue(OwnAbsent.never(OwnValues.TROPHIES, sampled = false, access = false, power = false, asked = true))
        assertTrue(OwnAbsent.leftOut(nothing = true, shown = false, waiting = emptyList()))
        assertFalse(OwnAbsent.leftOut(nothing = false, shown = false, waiting = emptyList()))
    }

    @Test fun notesTakeTheRoomOfAPictureThatIsNotThere() {
        val desk = BuiltIn.desk.pages!![0]
        val settled = Squares.settled(desk.pieces, setOf("depict"))
        val notes = settled.first { it.id == "denote" }
        assertEquals(listOf(0, 0, 6, 4), listOf(notes.x, notes.y, notes.w, notes.h))
        assertFalse(Squares.overlaps(desk.copy(pieces = settled)))
    }

    @Test fun aPieceWithNothingToShowGivesItsRoomAway() {
        val tuner = BuiltIn.tuner.pages!![0]
        val chips = tuner.pieces.first { it.kind == Kinds.BUTTONS && it.dial("set") == "chips" }
        val above = tuner.pieces.first { it.kind == Kinds.READINGS }
        val settled = Squares.settled(tuner.pieces, setOf(chips.id))
        assertEquals(tuner.pieces.size - 1, settled.size)
        assertEquals(above.h + chips.h, settled.first { it.id == above.id }.h)
        assertFalse(Squares.overlaps(tuner.copy(pieces = settled)))
        // Only the piece right above, and only where all of its columns are freed; with nothing gone, the page as made.
        val grown = Squares.settled(tuner.pieces, setOf(above.id)).filter { p -> tuner.pieces.first { it.id == p.id }.h != p.h }
        assertEquals(listOf(Kinds.GRAPH), grown.map { it.kind })
        assertTrue(Squares.settled(tuner.pieces, emptySet()) === tuner.pieces)
        // With nothing above it, the room goes to the piece below: the Trophy room's week takes the picture's.
        val room = BuiltIn.trophies.pages!![0]
        val week = Squares.settled(room.pieces, setOf("trpict")).first { it.id == "trplay" }
        assertEquals(listOf(0, 4), listOf(week.y, week.h))
        assertFalse(Squares.overlaps(room.copy(pieces = Squares.settled(room.pieces, setOf("trpict")))))
    }

    @Test fun noPieceIsLaidOutTwiceWhileTheTrophyAnswerIsOnItsWay() {
        val room = BuiltIn.trophies.pages!![0].pieces
        val box = setOf("trpict")
        // The first frames of a first visit, for both answers: every piece is laid out in one place only.
        for (answer in listOf(true, false)) {
            val frames = listOf<Boolean?>(null, null, answer, answer).map { Squares.drawn(room, emptySet(), box, it) }
            val places = frames.flatten().groupBy { it.id }.mapValues { (_, all) -> all.map { listOf(it.x, it.y, it.w, it.h) }.toSet().size }
            assertEquals("answer $answer", emptyMap<String, Int>(), places.filterValues { it != 1 })
            // What waits is what the answer moves, no more: the box and the week below it. Their room stays empty.
            assertEquals(setOf("trtrop", "trtitl"), frames[0].map { it.id }.toSet())
            assertFalse(Squares.overlaps(BuiltIn.trophies.pages!![0].copy(pieces = frames[0])))
            // And the answer's page is the settled one.
            assertEquals(Squares.settled(room, if (answer) box else emptySet()), frames[2])
        }
        // Nothing hangs on the answer where no box stands: the page as made, from the first frame.
        assertTrue(Squares.drawn(room, emptySet(), emptySet(), null) === room)
        // Asked once: the next visit knows from its first frame.
        assertEquals(null, NoSets.known("made-up/coral"))
        NoSets.learn("made-up/coral", true)
        assertEquals(true, NoSets.known("made-up/coral"))
        assertEquals(Squares.settled(room, box), Squares.drawn(room, emptySet(), box, NoSets.known("made-up/coral")))
    }

    @Test fun theEditorsChanges() {
        val empty = Page("mine", pieces = emptyList())
        // Added in the first free place, row by row, with an id of its own.
        val (one, clock) = PageEdit.add(empty, PageEdit.offers.first { it.id == "clock" }, kotlin.random.Random(1))!!
        val (two, notes) = PageEdit.add(one, PageEdit.offers.first { it.id == "notes" }, kotlin.random.Random(2))!!
        assertEquals(listOf(0, 0, 2, 1), two.pieces[0].let { listOf(it.x, it.y, it.w, it.h) })
        assertEquals(listOf(2, 0, 2, 3), two.pieces[1].let { listOf(it.x, it.y, it.w, it.h) })
        assertTrue(clock != notes && BottomIds.fileSafe(clock))
        assertFalse(two.classic)
        // Every offer can be drawn and found again from its piece.
        for (o in PageEdit.offers) {
            val p = PageEdit.add(empty, o)!!.first.pieces[0]
            assertTrue(o.id, p.kind in Kinds.all)
            assertEquals(o, PageEdit.offer(p))
        }
        // Moved onto another: that one makes room, nothing overlaps, the order stays.
        val moved = PageEdit.place(two, clock, 2, 0, 2, 1)!!
        assertEquals(listOf(clock, notes), moved.pieces.map { it.id })
        assertEquals(listOf(2, 0), moved.pieces[0].let { listOf(it.x, it.y) })
        assertFalse(Squares.overlaps(moved))
        // Kept on the grid; a page with no room left says so.
        assertEquals(listOf(4, 4), PageEdit.place(two, clock, 9, 9, 2, 1)!!.pieces[0].let { listOf(it.x, it.y) })
        val crowd = Page("crowd", pieces = List(BottomGrid.COLUMNS * BottomGrid.ROWS) { Piece("c$it", Kinds.PIP, it % BottomGrid.COLUMNS, it / BottomGrid.COLUMNS, 1, 1) })
        assertNull(PageEdit.place(crowd, "c0", 0, 0, 2, 1))
        // A page takes twelve pieces from the editor, then says it is full; a sticker lies over them and still goes on.
        var full = empty
        repeat(BottomGrid.CALM_PIECES) { full = PageEdit.add(full, Offer("x", Kinds.PIP, 1, 1))!!.first }
        assertTrue(PageEdit.full(full))
        assertNull(PageEdit.add(full, PageEdit.offers[0]))
        assertFalse(PageEdit.full(PageEdit.remove(full, full.pieces[7].id)))
        assertEquals(BottomGrid.CALM_PIECES + 1, PageEdit.add(full, Offer("s", Kinds.STICKER, 1, 1))!!.first.pieces.size)
        // A large piece is added smaller where only that fits.
        val nearly = Page("nearly", pieces = listOf(Piece("big", Kinds.NOTES, 0, 0, 6, 4)) + List(5) { Piece("n$it", Kinds.PIP, it, 4, 1, 1) })
        val tight = PageEdit.add(nearly, PageEdit.offers.first { it.id == "trophies" })!!.first
        assertEquals(listOf(5, 4, 1, 1), tight.pieces.last().let { listOf(it.x, it.y, it.w, it.h) })
        // Readings stay together: a second lot joins the first, which grows as wide as it can and shows them all.
        val gauges = Page("gauges", pieces = listOf(Piece("r", Kinds.READINGS, 0, 0, 2, 1, "ring", kotlinx.serialization.json.JsonObject(mapOf("of" to kotlinx.serialization.json.JsonPrimitive("gpu")))), Piece("k", Kinds.CLOCK, 0, 1, 2, 1)))
        val (joined, into) = PageEdit.add(gauges, PageEdit.offers.first { it.id == "readings" })!!
        assertEquals("r", into)
        assertEquals(2, joined.pieces.size)
        assertEquals(listOf(0, 0, 6, 1), joined.pieces[0].let { listOf(it.x, it.y, it.w, it.h) })
        assertEquals(Kinds.READS, Kinds.reads(joined.pieces[0]))
        // Tidy up: reading order, no gaps, every size kept; a tidy page is given back as it is.
        val loose = Page("loose", pieces = listOf(Piece("a", Kinds.CLOCK, 3, 0, 2, 1), Piece("b", Kinds.NOTES, 1, 2, 2, 3), Piece("c", Kinds.PIP, 5, 4, 1, 1)))
        val tidy = PageEdit.tidy(loose)
        assertEquals(listOf(listOf(0, 0, 2, 1), listOf(2, 0, 2, 3), listOf(4, 0, 1, 1)), tidy.pieces.map { listOf(it.x, it.y, it.w, it.h) })
        assertFalse(Squares.overlaps(tidy))
        assertTrue(PageEdit.tidy(tidy) === tidy)
        // A new page starts from a small arrangement, never empty, and what it holds can be drawn.
        val start = PageEdit.starter("abc123")
        assertTrue(start.pieces.size in 1..3 && !Squares.overlaps(start) && start.pieces.all { it.kind in Kinds.all && BottomIds.fileSafe(it.id) })
        // What Tandem ships is calm: seven pieces a page at most, led by a large one.
        for (s in BuiltIn.setups.filter { it.id != BottomIds.SETUP_CLASSIC }) for (pg in s.pages!!) {
            assertTrue(s.id, pg.pieces.size <= 7 && !Squares.overlaps(pg))
            // Rows measured to fit give the first one, the title on the art, all that is left: it leads whatever its squares say.
            if (pg.measure == Page.MEASURE_FIT) { assertTrue(s.id, pg.pieces[0].let { it.kind == Kinds.TITLE && it.style == OpenStyle.OPEN && it.y == 0 && it.x == 0 }); continue }
            val areas = pg.pieces.map { it.w * it.h }.sortedDescending()
            assertTrue(s.id, areas[0] >= 8 && areas[0] >= 2 * areas.last())
        }
        // No ready look frames its cards; the blueprint's thin line is the only edge that ships.
        assertEquals(listOf("none", "line", "none", "none"), BuiltInLooks.list.map { (it.theme.values!![LookDials.EDGE] as kotlinx.serialization.json.JsonPrimitive).content })
        // Sizes step and stop at the ends; styles go round; a kind with one way stays.
        assertEquals(2 to 1, PageEdit.size(1, 1, 1))
        assertEquals(1 to 1, PageEdit.size(1, 1, -1))
        assertEquals(6 to 3, PageEdit.size(6, 3, 1))
        assertEquals("bare", PageEdit.restyle(two, clock).pieces[0].style)
        assertEquals(two, PageEdit.restyle(two, notes))
        assertEquals(listOf(notes), PageEdit.remove(two, clock).pieces.map { it.id })
        assertEquals(notes, PageEdit.at(two, 3, 2)?.id)
        assertNull(PageEdit.at(two, 5, 4))
        // Tandem's own pages can all be edited: each piece has an offer.
        for (s in BuiltIn.setups.drop(1)) for (p in s.pages!![0].pieces) assertTrue(p.id, PageEdit.offer(p) != null)
    }

    @Test fun piecesOfOnesOwn() {
        val m = OwnMake
        val p = OwnPiece(id = "p1", name = "Game line")
        // Words and values: a line is words and named values; what is no value stays out; limits hold.
        assertEquals(listOf(OwnSeg.Words("Played "), OwnSeg.Value("playtime"), OwnSeg.Words(" today")), m.segs("Played {playtime} today"))
        assertEquals(listOf(OwnSeg.Words("Run ")), m.segs("Run {shell rm}"))
        assertEquals("ab", m.line(m.segs("a\u0007{b")))
        val long = "x".repeat(60)
        assertEquals(listOf("x".repeat(40)), m.tidy(listOf(long, "", "  ")))
        assertEquals(3, m.tidy(listOf("a", "b", "c", "d")).size)
        val many = m.tidy(listOf("{time}{date}{run}{game}", "{heat}{fan}{gpu}{power}"))
        assertEquals(6, many.sumOf { l -> m.segs(l).count { it is OwnSeg.Value } })
        val words = m.words(p, listOf("LAP {trophies}", "{run}"), 2)
        assertEquals(OwnKinds.WORDS, m.kind(words))
        assertEquals(listOf("LAP {trophies}", "{run}"), m.lines(words))
        assertEquals(2, m.size(words))
        assertEquals(listOf("trophies", "run"), m.values(words))
        // As fast as its fastest value, never faster than each second.
        assertEquals(2, m.pace(words))
        assertEquals(1, m.pace(m.words(p, listOf("{time} {date}"))))
        assertEquals(0, m.pace(m.words(p, listOf("{game}"))))
        assertEquals("second", m.tidy(words)!!.tick)
        // A face: every dial read back; a value that is no share of a whole, a face or a colour unknown fall back.
        val f = OwnFace(OwnValues.GPU, "bar", 8, "sky", 80, false, "peach", "Load", true)
        assertEquals(f, m.face(m.face(p, f)))
        val odd = BottomCodec.piece("""{"version":1,"parts":[{"type":"face","value":"game","face":"spiral","steps":99,"colour":"javascript:x","warnAt":400}]}""", "odd")!!
        assertEquals(OwnFace(OwnValues.BATTERY, "gauge", 12, "mint", 99), m.face(odd))
        assertEquals("peach", m.colourAt(f, 0.9f))
        assertEquals("sky", m.colourAt(f, 0.5f))
        assertEquals("sky", m.colourAt(f, null))
        assertEquals("peach", m.colourAt(OwnFace(warnAt = 20), 0.1f))
        // A picture by id only, never a path; a sticker of the shipped shapes, turned by fifteenths.
        assertEquals(Triple("pabc", true, listOf(0.5f, 0.5f, 2f)), m.picture(m.picture(p, "pabc", true, listOf(0.5f, 0.5f, 2f))))
        assertNull(m.picture(m.picture(p, "../../etc", false))!!.first)
        val st = Piece("s1", Kinds.STICKER, 1, 1)
        assertEquals(OwnSticker("moon", "sky", 45), m.sticker(m.sticker(st, OwnSticker("moon", "sky", 50))))
        assertEquals(OwnSticker(turn = 345), m.sticker(st.copy(dials = kotlinx.serialization.json.JsonObject(mapOf("shape" to kotlinx.serialization.json.JsonPrimitive("skull"), "colour" to kotlinx.serialization.json.JsonPrimitive("url(x)"), "turn" to kotlinx.serialization.json.JsonPrimitive("-15"))))))
        // A sticker lies over the pieces: it takes no square from them, nothing makes room for it, and it is the one picked up where it lies.
        val under = Page("st", pieces = listOf(Piece("t", Kinds.TITLE, 0, 0, 6, 1), st.copy(x = 0, y = 0)))
        assertTrue(!Squares.overlaps(under))
        assertEquals("s1", PageEdit.at(under, 0, 0)!!.id)
        assertEquals("t", PageEdit.at(under, 3, 0)!!.id)
        val slid = PageEdit.place(under, "s1", 5, 0, 1, 1)!!
        assertEquals(listOf(0 to 0, 5 to 0), slid.pieces.map { it.x to it.y })
        val crowded = Page("many", pieces = (0 until 20).map { Piece("k$it", Kinds.STICKER, it % 6, it / 6) })
        assertEquals(BottomGrid.MAX_STICKERS, BottomCodec.tidy(listOf(crowded)).single().pieces.size)
        assertEquals(24, m.SHAPES.size)
        assertEquals(12, OwnValues.all.size)
        // A group keeps its pieces from its own corner, is placed whole where its span is free, and moves as one.
        val a = Piece("a", Kinds.FRAMES, 2, 1, 2, 2, "dial"); val b = Piece("b", Kinds.CLOCK, 4, 1, 2, 1, "digital")
        val g = m.group(p, listOf(a, b))
        assertEquals(listOf(0 to 0, 2 to 0), m.group(g).map { it.x to it.y })
        assertEquals(4 to 2, m.span(m.group(g)))
        var n = 0
        val page = Page("pg", pieces = listOf(Piece("t", Kinds.TITLE, 0, 0, 6, 1)))
        val placed = m.place(page, m.group(g), "g1") { "n" + n++ }!!
        assertEquals(listOf(0 to 1, 2 to 1), placed.pieces.filter { it.group == "g1" }.map { it.x to it.y })
        val (first, second) = placed.pieces.filter { it.group == "g1" }.map { it.id }
        val down = m.moveGroup(placed, first, 1, 2)!!
        assertEquals(listOf(1 to 3, 3 to 3), down.pieces.filter { it.group == "g1" }.map { it.x to it.y })
        assertNull("off the grid", m.moveGroup(placed, first, 3, 0))
        assertNull("onto the title", m.moveGroup(placed, second, 0, -1))
        assertNull("no room", m.place(Page("full", pieces = (0 until 5).map { Piece("r$it", Kinds.TITLE, 0, it, 6, 1) }), m.group(g), "g2") { "x" })
        // A kind of piece this Tandem does not know is no piece of ours, and is left as it is.
        assertNull(m.kind(BottomCodec.piece("""{"parts":[{"type":"hologram"}]}""", "h")!!))
        assertNull(m.tidy(BottomCodec.piece("""{"parts":[{"type":"hologram"}]}""", "h")!!))
        assertEquals("abc", m.idOf("own/abc"))
        assertNull(m.idOf("own/../x"))
        assertNull(m.idOf("tandem/clock"))
        // Kept and read again from its file.
        val files = BottomFiles(tmp.newFolder())
        assertTrue(files.save(m.tidy(words)!!))
        assertEquals(listOf("p1"), files.pieces())
        assertEquals(m.lines(words), m.lines(files.piece("p1")!!))
        assertTrue(files.removePiece("p1"))
        assertEquals(emptyList<String>(), files.pieces())
    }

    @Test fun ownPicturesAreKeptSmallAndTidy() {
        val pictures = io.github.zahakj.tandem.ui.BottomPictures
        // A GIF's length is the sum of its frames' own delays; what is no GIF has none.
        fun gif(vararg hundredths: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            out.write("GIF89a".toByteArray(Charsets.US_ASCII)); out.write(byteArrayOf(1, 0, 1, 0, 0, 0, 0))
            for (d in hundredths) {
                if (d >= 0) out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0, (d and 0xFF).toByte(), (d shr 8).toByte(), 0, 0))
                out.write(byteArrayOf(0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0))
            }
            out.write(0x3B)
            return out.toByteArray()
        }
        assertEquals(0.9f, pictures.gifSeconds(gif(15, 15, 15, 15, 15, 15))!!, 0.001f)
        assertEquals(9f, pictures.gifSeconds(gif(300, 300, 300))!!, 0.001f)
        assertEquals("a delay under two hundredths shows as ten", 0.2f, pictures.gifSeconds(gif(0, 1))!!, 0.001f)
        assertEquals("a picture that says no time shows for ten", 50f, pictures.gifSeconds(gif(*IntArray(500) { -1 }))!!, 0.001f)
        assertNull(pictures.gifSeconds("not a gif at all".toByteArray()))
        // It moves only while the game is smooth and the companion awake.
        assertTrue(pictures.plays(smooth = true, awake = true))
        assertTrue(!pictures.plays(smooth = false, awake = true) && !pictures.plays(smooth = true, awake = false))
        // A picture brought in and not kept goes; one that is still used stays, and so does all that was never brought in.
        val dir = tmp.newFolder()
        for (n in listOf("pnew.webp", "pused.gif", "pold.webp", "notes.txt")) java.io.File(dir, n).writeText("x")
        assertEquals(1, pictures.sweep(dir, brought = setOf("pnew", "pused"), used = setOf("pused")))
        assertEquals(listOf("notes.txt", "pold.webp", "pused.gif"), dir.list()!!.sorted())
        assertEquals(0, pictures.sweep(dir, brought = emptySet(), used = emptySet()))
        assertEquals(3, dir.list()!!.size)
    }

    @Test fun theDialsOfALook() {
        // A setup's changes lie over its theme's values; a dial left alone is not written.
        var look = LookRef("tandem/coral")
        look = LookDials.set(look, LookDials.EDGE, "pop")
        look = LookDials.set(look, "accent", "#FF8800")
        assertEquals(mapOf("edge" to "pop", "accent" to "#FF8800"), LookDials.values(null, look.over))
        assertNull(LookDials.set(LookDials.set(LookRef(), LookDials.EDGE, "line"), LookDials.EDGE, null).over)
        // Kept as a theme of one's own, it remembers what it began from; a setup over it wins.
        val mine = LookDials.own("mylook", "Mine", look, null)
        assertEquals("tandem/coral", LookDials.values(mine, null)[LookDials.BASE])
        val over = LookDials.set(LookRef("mylook"), LookDials.EDGE, "glow")
        assertEquals("glow", LookDials.values(mine, over.over)[LookDials.EDGE])
        assertEquals("#FF8800", LookDials.values(mine, over.over)["accent"])
        assertEquals("tandem/coral", LookDials.values(LookDials.own("again", "Again", over, mine), null)[LookDials.BASE])
        // Colours and see-through read strictly; the first setups' number still reads.
        assertEquals(0xFFFF8800.toInt(), LookDials.colour("#FF8800"))
        assertNull(LookDials.colour("FF8800")); assertNull(LookDials.colour("#GG0000")); assertNull(LookDials.colour(null))
        assertEquals("#0A0B0C", LookDials.hex(0xFF0A0B0C.toInt()))
        assertEquals(0f, LookDials.glass("none")!!, 0f); assertEquals(1f, LookDials.glass("solid")!!, 0f); assertEquals(0.88f, LookDials.glass("0.88")!!, 0.001f)
        assertNull(LookDials.glass("frosted"))
        // A theme round trips through its file, and a setup with a gradient keeps its direction.
        val files = BottomFiles(tmp.newFolder())
        assertTrue(files.save(mine))
        assertEquals(mine, files.theme("mylook"))
        assertEquals(listOf("mylook"), files.themes())
        val s = Setup(id = "mygrad", pages = BuiltIn.night.pages, look = look, background = Background(kind = "gradient", angle = 45))
        assertTrue(files.save(s))
        assertEquals(45, files.setup("mygrad")?.background?.angle)
        assertEquals(look, files.setup("mygrad")?.look)
        // A gradient keeps two or three real colours and a picture its frame, both within bounds.
        val g = Setup(id = "mygrad2", pages = BuiltIn.night.pages, look = LookRef("tandem/look-arcade"), background = Background(kind = "gradient", colours = listOf("#112233", "nope", "#445566", "#778899", "#000000"), frame = listOf(0.5f, 9f, 99f)))
        assertTrue(files.save(g))
        assertEquals(listOf("#112233", "#445566", "#778899"), files.setup("mygrad2")?.background?.colours)
        assertEquals(listOf(0.5f, 2f, 4f), files.setup("mygrad2")?.background?.frame)
        // A setup of its own for a system or a game is written and read back; taken away, every game's is used again.
        val c = Chosen(setup = "mygrad", scopes = mapOf("system/snes" to "mygrad2"))
        assertTrue(files.save(c))
        assertEquals("mygrad2", files.chosen().setupFor("snes", "g1"))
        assertEquals("mygrad", files.chosen().setupFor("gba", "g1"))
        assertTrue(files.save(c.copy(scopes = c.scopes + ("game/g1" to "tandem/night"))))
        assertEquals("tandem/night", files.chosen().setupFor("snes", "g1"))
        // Tandem's finished looks set every dial and begin from one of its themes.
        for (l in BuiltInLooks.list) {
            val v = LookDials.values(l.theme, null)
            assertTrue(l.theme.id, v[LookDials.BASE]!!.startsWith("tandem/") && v[LookDials.EDGE] in LookDials.EDGES && v[LookDials.CORNER]!!.toInt() in LookDials.CORNERS)
            for (c in LookDials.COLOURS) assertTrue(l.theme.id + " " + c, LookDials.colour(v[c]) != null)
        }
    }

    @Test fun aFailedSaveKeepsTheOldFile() {
        val f = BottomFiles(tmp.root)
        assertTrue(f.save(Setup(id = "sea", name = "Sea")))
        // The setup's place is taken by a folder that isn't empty: the rename can't replace it.
        val file = java.io.File(tmp.root, "bottom/setups/reef.json").apply { mkdirs() }
        java.io.File(file, "kept").writeText("x")
        assertFalse(f.save(Setup(id = "reef")))
        assertTrue(java.io.File(file, "kept").isFile)
        assertEquals("Sea", f.setup("sea")!!.name)
    }
}
