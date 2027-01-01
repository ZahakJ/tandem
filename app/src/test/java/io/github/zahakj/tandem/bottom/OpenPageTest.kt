package io.github.zahakj.tandem.bottom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenPageTest {
    /** What the game's page asks for: a line of buttons is 40 dp, its list has four lines and a little air. */
    private fun need(p: Piece): FitRows.Need = when {
        p.kind == Kinds.TITLE -> FitRows.Need(fixed = 132f, grows = true)
        p.dial("set") == "levels" -> FitRows.Need(fixed = 40f)
        p.dial("part") == "rest" -> FitRows.Need(units = 4, fixed = 12f)
        p.kind == Kinds.BUTTONS -> FitRows.Need(units = 1)
        else -> FitRows.Need()
    }

    @Test fun theGamePagesRowsLieWhereTheyDidWhenItWasDrawnByHand() {
        // The lower screen of the Thor, 470 dp high: art 184, captures 40, list 172 after 12, levels 40 after 8, 14 under them.
        val l = FitRows.of(BuiltIn.openGame.pieces, 470f, 40f, need = ::need)
        fun piece(id: String) = BuiltIn.openGame.pieces.first { it.id == id }
        assertEquals(184f, l.height(piece("pltitl")), 0.1f)
        assertEquals(184f, l.top(piece("plcapt")), 0.1f)
        assertEquals(236f, l.top(piece("plgame")), 0.1f)
        assertEquals(172f, l.height(piece("plgame")), 0.1f)
        assertEquals(416f, l.top(piece("pllevl")), 0.1f)
    }

    @Test fun onALowScreenLinesComeCloserAndNothingLeavesThePage() {
        for (high in listOf(470f, 420f, 360f, 300f, 200f)) for (page in listOf(BuiltIn.openGame, BuiltIn.openMonitor, Squares.of(BuiltIn.companion), BuiltIn.cosy.pages!![0])) {
            val l = FitRows.of(page.pieces, high, 40f, need = ::need)
            assertTrue(l.unit in 20f..40f)
            for (p in page.pieces) { assertTrue(l.top(p) >= 0f); assertTrue(l.height(p) >= 0f); assertTrue("$high ${p.id}", l.top(p) + l.height(p) <= high + 0.1f) }
            for (y in 1 until 5) assertTrue(l.tops[y] + 0.1f >= l.tops[y - 1] + l.heights[y - 1])
        }
    }

    @Test fun onlyTheTitleOnTheArtGoesUpBehindTheHeader() {
        val head = 50f
        fun laid(p: Page) = FitRows.of(p.pieces, 470f, 40f, head = head, need = ::need)
        assertEquals(0f, laid(BuiltIn.openGame).tops[0], 0f)
        // In a box, or gone, what is first begins under the header, and a gap parts it from the next row.
        val boxed = BuiltIn.openGame.copy(pieces = BuiltIn.openGame.pieces.map { if (it.kind == Kinds.TITLE) it.copy(style = null) else it })
        val l = laid(boxed)
        assertEquals(head, l.tops[0], 0.1f); assertEquals(l.tops[0] + l.heights[0] + FitRows.GAP, l.tops[1], 0.1f)
        val less = BuiltIn.openGame.copy(pieces = BuiltIn.openGame.pieces.filter { it.kind != Kinds.TITLE })
        for (p in less.pieces) assertTrue(p.id, laid(less).top(p) >= head)
        for (p in boxed.pieces) assertTrue(p.id, l.top(p) + l.height(p) <= 470f)
    }

    @Test fun aChangedPieceLeavesThePageAsItIs() {
        val page = BuiltIn.openGame
        for (p in page.pieces) {
            assertEquals(Page.MEASURE_FIT, PageEdit.restyle(page, p.id).measure)
            PageEdit.place(page, p.id, p.x, p.y, 2, 1)?.let { n ->
                assertTrue(n.fits)
                for (q in n.pieces) assertEquals(page.pieces.first { it.id == q.id }.style, q.style)
            }
            val less = PageEdit.remove(page, p.id)
            assertTrue(less.fits); assertEquals(page.pieces - p, less.pieces)
        }
    }

    @Test fun everyOpenStyleOfTheShippedPagesIsOffered() {
        for (p in BuiltIn.openGame.pieces + BuiltIn.openMonitor.pieces) { assertTrue(OpenStyle.has(p)); assertTrue(p.id, p.style in PageEdit.styles(p)) }
        assertFalse(Squares.overlaps(BuiltIn.openGame)); assertFalse(Squares.overlaps(BuiltIn.openMonitor))
    }

    @Test fun anOpenPageIsReadBackAsItWasWritten() {
        val mine = BuiltIn.native.copy(id = "mine01")
        assertEquals(mine, BottomCodec.setup(BottomCodec.text(mine), "mine01"))
        // A page kept by hand from the later format's other measures is squares, as an older Tandem reads this one.
        val odd = mine.copy(pages = mine.pages!!.map { it.copy(measure = "later") })
        assertTrue(BottomCodec.setup(BottomCodec.text(odd), "mine01")!!.pages!!.all { it.measure == null && it.pieces.isNotEmpty() })
    }

    @Test fun aGamePageKeptFromBeforeBecomesTheOneMadeOfPieces() {
        val old = BuiltIn.oldPlay
        val alone = BottomCodec.setup(BottomCodec.text(Setup(id = "mine01", name = "Mine", pages = listOf(old), look = LookRef("tandem/pastel-night"), background = Background())), "mine01")!!
        assertEquals(BuiltIn.play.copy(id = "mine01", name = "Mine"), alone.copy(motion = Motion()))
        // Among other pages theirs keep their look, and it stays on the game's art.
        val desk = BuiltIn.desk.pages!![0]
        val both = BottomCodec.setup(BottomCodec.text(Setup(id = "mine01", pages = listOf(desk, old), look = LookRef("tandem/paper"))), "mine01")!!
        assertEquals(listOf(desk, BuiltIn.openGame.copy(ground = Page.GROUND_ART)), both.pages)
        assertEquals("tandem/paper", both.look!!.theme)
        // And read again it is the same.
        assertEquals(both, BottomCodec.setup(BottomCodec.text(both), "mine01"))
        // One whose pieces were moved is squares, as it was drawn.
        val moved = BottomCodec.setup(BottomCodec.text(Setup(id = "mine01", pages = listOf(old.copy(pieces = old.pieces.drop(1))))), "mine01")!!.pages!![0]
        assertFalse(moved.fits); assertFalse(moved.classic)
    }

    /** What the player does to build [like] on [from]: takes its pieces off, adds each from what is offered, and puts it in its place. */
    private fun build(from: Page, like: Page): Page {
        var page = from
        for (p in from.pieces) page = PageEdit.remove(page, p.id)
        for (p in like.pieces) {
            val offer = PageEdit.offers(page).first { it.kind == p.kind && it.style == p.style && it.set == p.dial("set") && (it.more["part"] ?: "") == (p.dial("part") ?: "") }
            val (next, id) = PageEdit.add(page, offer) ?: error("no room for " + p.id)
            page = PageEdit.place(next, id, p.x, p.y, p.w, p.h) ?: error("no place for " + p.id)
        }
        return page
    }

    @Test fun bothPagesCanBeBuiltFromAnEmptyOne() {
        for (like in listOf(BuiltIn.openGame, BuiltIn.openMonitor)) {
            val mine = build(PageEdit.openStarter("mine"), like)
            fun looks(p: Page) = p.pieces.map { q -> listOf(q.kind, q.x, q.y, q.w, q.h, q.style, q.dials.toString()) }
            assertEquals(like.measure, mine.measure); assertEquals(looks(like), looks(mine))
        }
    }

    @Test fun thePagesWithoutBoxesSayHowTheGameCloses() {
        assertTrue(BuiltIn.openGame.pieces.any(Kinds::closesGame)); assertFalse(BuiltIn.openMonitor.pieces.any(Kinds::closesGame))
        assertTrue(BuiltIn.openGame.quiet); assertFalse(BuiltIn.openMonitor.quiet)
    }

    @Test fun aPieceGoesBackToHowItShippedAfterARestart() {
        val shipped = BuiltIn.tuner.pages!![0]
        var page = PageEdit.place(shipped, "turead", 0, 0, 4, 1)!!
        page = PageEdit.restyle(page, "turead")
        val read = BottomCodec.setup(BottomCodec.text(Setup(id = "mine01", pages = listOf(page))), "mine01")!!.pages!![0]
        assertNotNull(Original.back(read, "turead"))
        val back = Original.back(read, "turead")!!
        assertEquals(shipped.pieces.first { it.id == "turead" }, back.pieces.first { it.id == "turead" })
        assertFalse(Squares.overlaps(back))
        assertNull("already as it was", Original.back(back, "turead"))
        val (more, id) = PageEdit.add(PageEdit.remove(read, "tuchip"), PageEdit.offers.first { it.id == "clock" })!!
        assertNull("the player's own piece", Original.back(more, id))
    }

    @Test fun everyShippedPageComesBackWhateverWasChanged() {
        for (s in BuiltIn.setups) for (page in s.pages!!) {
            val changed = PageEdit.starter(page.id)
            val mine = Setup(id = "mine01", name = "Mine", pages = s.pages!!.map { if (it.id == page.id) changed else it }, look = LookRef("tandem/oled"), background = Background("grid"), motion = Motion(soundInGame = true))
            val read = BottomCodec.setup(BottomCodec.text(mine), "mine01")!!
            assertEquals(s.id, s, Original.back(read, page.id, "mine02"))
        }
    }

    @Test fun theOtherPagesStayWhenOneGoesBack() {
        val mine = Setup(id = "mine01", name = "Mine", pages = listOf(PageEdit.starter(BottomIds.PAGE_COMPANION), PageEdit.starter("own1")))
        val back = Original.back(mine, BottomIds.PAGE_COMPANION, "mine02")!!
        assertEquals("mine02", back.id)
        assertEquals(listOf(BuiltIn.companion, mine.pages!![1]), back.pages)
        assertNull(Original.back(mine, "own1", "mine02"))
    }

    /** The levels stand on the page's foot where their row is that, and nowhere else: beside a taller piece they stay with it. */
    @Test fun theLevelsStandOnTheFootOnlyWhereTheirRowIs() {
        fun foot(p: List<Piece>) = FitRows.onFoot(p, FitRows.of(p, 470f, 40f, need = { if (it.kind == Kinds.CLOCK) FitRows.Need(fixed = 104f) else need(it) }), 470f - FitRows.FOOT - 40f, 40f)?.id
        val all = BuiltIn.openGame.pieces
        assertEquals("pllevl", foot(all))
        assertEquals("narrower, alone in its row", "pllevl", foot(all.map { if (it.id == "pllevl") it.copy(w = 3) else it }))
        val few = all.filter { it.id == "pltitl" || it.id == "plcapt" }
        val levels = all.first { it.id == "pllevl" }.copy(y = 2, w = 3)
        assertNull("beside a clock", foot(few + levels + Piece("clock1", Kinds.CLOCK, 3, 2, 3, 1)))
        assertNull("none", foot(few))
    }

    @Test fun aGamePageChangedOnSquaresGetsItsPiecesOnSquaresBack() {
        val old = Squares.of(BuiltIn.oldPlay)
        // One that has several looks in a box, and the buttons, which have one there and would come back as a list without.
        val changed = PageEdit.restyle(old, "plplay").let { p -> p.copy(pieces = p.pieces.map { if (it.id == "plgame") it.copy(style = "cards") else it }) }
        for (id in listOf("plplay", "plgame")) {
            assertTrue(id, changed.pieces.first { it.id == id } != old.pieces.first { it.id == id })
            val back = Original.back(changed, id)!!
            assertEquals(id, old.pieces.first { it.id == id }, back.pieces.first { it.id == id })
            assertTrue(id, back.pieces.none { OpenStyle.has(it) })
        }
        assertNull("nothing changed", Original.back(old, "pltitl"))
        assertFalse("the page itself has its way back", Original.untouched(old))
    }

    @Test fun readingsAddedToOpenOnesTakeNoneAway() {
        val (page, id) = PageEdit.add(BuiltIn.openMonitor, PageEdit.offers.first { it.id == "readings" })!!
        assertEquals(Kinds.reads(BuiltIn.openMonitor.pieces.first { it.id == id }), Kinds.reads(page.pieces.first { it.id == id }))
    }

    @Test fun amongOtherPagesTheGamePageGoesBackAloneAndTheirLookStays() {
        val game = BuiltIn.openGame.copy(ground = Page.GROUND_ART)
        assertTrue(Original.untouched(game))
        val look = LookRef("tandem/oled")
        val mine = Setup(id = "mine01", pages = listOf(PageEdit.restyle(game, "plcapt"), PageEdit.starter("own1")), look = look, background = Background("grid"))
        val back = Original.back(mine, game.id, "mine02")!!
        assertEquals(listOf(game, mine.pages!![1]), back.pages)
        assertEquals(look, back.look); assertEquals("grid", back.background!!.kind)
    }

    @Test fun shippedPagesAreUntouchedUntilChanged() {
        for (s in BuiltIn.setups) for (p in s.pages!!) { assertTrue(p.id, Original.untouched(p)); assertFalse(Original.untouched(PageEdit.starter(p.id))) }
        assertTrue(Original.untouched(Squares.of(BuiltIn.companion)))
    }
}
