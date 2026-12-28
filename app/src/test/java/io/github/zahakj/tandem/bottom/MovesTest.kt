package io.github.zahakj.tandem.bottom

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovesTest {
    @Test fun noMoveIsLongerThanItsLimit() {
        for ((_, m) in Moves.builtIn) assertTrue(Moves.ms(m) <= Moves.MAX_MS)
        for (s in Moves.SPEEDS + "glacial") assertTrue(Moves.ms(MoveSpec(speed = s)) in 150..Moves.MAX_MS)
    }

    @Test fun tandemsMovesAllDiffer() {
        assertEquals(6, Moves.builtIn.size)
        assertEquals(6, Moves.builtIn.values.toSet().size)
        for ((id, moment) in Moves.madeFor) { assertTrue(id in Moves.builtIn); assertTrue(moment in BottomIds.MOMENTS) }
    }

    @Test fun everyDialValueOfTandemsMovesIsOffered() {
        for (m in Moves.builtIn.values) {
            assertTrue(m.leaves in Moves.LEAVES); assertTrue(m.arrives in Moves.ARRIVES); assertTrue(m.pieces in Moves.PIECES); assertTrue(m.direction in Moves.DIRECTIONS)
            assertTrue(m.speed in Moves.SPEEDS); assertTrue(m.feel in Moves.FEELS); assertTrue(m.sound in Moves.SOUNDS)
        }
    }

    @Test fun anOwnMoveKeepsItsDialsAndUnknownOnesReadAsTheFirst() {
        val spec = MoveSpec("blinds", "rise", "middle", "tile", "snap", "crisp", "hum")
        val own = Moves.own(OwnMove(id = "abc"), spec)
        assertEquals(spec, Moves.of(own))
        val back = BottomCodec.json.decodeFromString(OwnMove.serializer(), BottomCodec.json.encodeToString(OwnMove.serializer(), own))
        assertEquals(spec, Moves.of(back))
        val odd = OwnMove(id = "x", dials = JsonObject(mapOf("leaves" to JsonPrimitive("explode"), "speed" to JsonPrimitive(7), "feel" to JsonPrimitive("crisp"))))
        assertEquals(MoveSpec("slide", "slide", "together", "left", "snap", "crisp", "none"), Moves.of(odd))
        assertEquals(MoveSpec("slide", "slide", "together", "left", "snap", "soft", "none"), Moves.of(OwnMove(id = "y")))
    }

    @Test fun aMoveIsFoundByItsIdAndClassicNoneAndGoneAreNotDrawn() {
        val mine = Moves.own(OwnMove(id = "abc"), MoveSpec(leaves = "fold"))
        val find = { id: String -> mine.takeIf { id == "abc" } }
        assertEquals(Moves.builtIn[Moves.GLIDE], Moves.spec(Moves.GLIDE, find))
        assertEquals("fold", Moves.spec("own/abc", find)!!.leaves)
        assertNull(Moves.spec("own/gone", find))
        assertNull(Moves.spec("own/../x", find))
        assertNull(Moves.spec(BottomIds.MOVE_CLASSIC, find))
        assertNull(Moves.spec(Moves.NONE, find))
    }

    @Test fun puttingAMoveOnAMoment() {
        var m = Moves.put(Motion(), "pages", Moves.GLIDE)
        assertEquals(Moves.GLIDE, m.moveFor("pages"))
        assertEquals(BottomIds.MOVE_CLASSIC, m.moveFor("wake"))
        m = Moves.put(m, "wake", "own/abc")
        assertEquals(listOf("abc"), Moves.owned(m))
        m = Moves.put(m, "pages", BottomIds.MOVE_CLASSIC)
        assertEquals(mapOf("wake" to "own/abc"), m.moves)
        assertEquals(m, Moves.put(m, "nonsense", Moves.GLIDE))
        assertEquals(Motion(), Moves.put(m, "wake", BottomIds.MOVE_CLASSIC))
    }

    @Test fun theLayersStartThereAndEndAtRest() {
        for (leaves in Moves.LEAVES) for (arrives in Moves.ARRIVES) {
            val s = MoveSpec(leaves, arrives)
            assertEquals(0f, Moves.left(s, 0f), 0f); assertEquals(1f, Moves.left(s, 1f), 0f)
            assertEquals(0f, Moves.arrived(s, 0f), 0f); assertEquals(1f, Moves.arrived(s, 1f), 0f)
            var was = 0f
            for (i in 0..20) { val a = Moves.arrived(s, i / 20f); assertTrue(a >= was); was = a }
        }
        // A fold leaves before the next page comes; a slide moves both at once.
        assertEquals(0f, Moves.arrived(MoveSpec("fold", "fold"), 0.5f), 0f)
        assertEquals(0.5f, Moves.arrived(MoveSpec("slide", "slide"), 0.5f), 0f)
    }

    @Test fun everyPieceHasArrivedWhenThePageHas() {
        for (pieces in Moves.PIECES) for (count in listOf(1, 2, 30)) for (i in 0 until count) {
            val (start, len) = Moves.turn(MoveSpec(pieces = pieces), i, count, i / 30f)
            assertTrue(start >= 0f && len > 0f && start + len <= 1.0001f)
        }
        val first = Moves.turn(MoveSpec(pieces = "onebyone"), 0, 5, 0f)
        val last = Moves.turn(MoveSpec(pieces = "onebyone"), 4, 5, 0f)
        assertTrue(first.first < last.first)
    }

    @Test fun aGraphsDotsFitADrawingShorterThanADot() {
        // A graph of one square leaves its drawing a few pixels under the caption, or none: less than a dot is tall.
        for (h in listOf(0f, 1f, 4f, 5.9f)) for (share in listOf(0.04f, 0.5f, 1f)) assertEquals(h / 2f, Squares.dotY(h, 3f, share), 0f)
        // With room the dot stays whole inside, at its height.
        assertEquals(3f, Squares.dotY(40f, 3f, 1f), 0f)
        assertEquals(37f, Squares.dotY(40f, 3f, 0.04f), 0f)
        assertEquals(20f, Squares.dotY(40f, 3f, 0.5f), 0f)
        assertEquals(3f, Squares.dotY(6f, 3f, 0.5f), 0f)
    }

    @Test fun aNewSecondIsTakenAFewPiecesAFrame() {
        val all = Int.MAX_VALUE
        val s = io.github.zahakj.tandem.ui.Spread(1000L)
        assertEquals(all, s.next(all, all, true, 1000L)); assertTrue(s.settled)
        // A new second: a few pieces first, the others keep what they had until every piece has it.
        val first = s.next(all, all, true, 2000L)
        assertTrue(first in 1..8); assertFalse(s.settled)
        assertEquals(first + 6, s.next(all, first + 6, true, 2000L)); assertFalse(s.settled)
        assertEquals(all, s.next(all, all, true, 2000L)); assertTrue(s.settled)
        // Where a page is arranged, every piece at once.
        val editor = io.github.zahakj.tandem.ui.Spread(1000L)
        assertEquals(all, editor.next(all, all, false, 2000L)); assertTrue(editor.settled)
        // Out of sight nothing is taken, and coming into view the turn hands the readings out, not this.
        val away = io.github.zahakj.tandem.ui.Spread(1000L)
        assertEquals(all, away.next(0, all, true, 2000L)); assertFalse(away.settled)
        assertEquals(all, away.next(12, all, true, 2000L)); assertFalse(away.settled)
        assertEquals(all, away.next(all, all, true, 2000L)); assertTrue(away.settled)
        // Left in the middle of a second, the page settles on what it has.
        val left = io.github.zahakj.tandem.ui.Spread(1000L)
        val some = left.next(all, all, true, 2000L)
        assertEquals(all, left.next(0, some, true, 2000L)); assertTrue(left.settled)
    }
}
