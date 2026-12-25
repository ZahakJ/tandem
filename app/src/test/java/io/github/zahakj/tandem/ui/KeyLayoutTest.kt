package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.ui.KeyLayout.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyboards' keys and the D-pad's moves over their staggered rows (Keyboard.kt). */
class KeyLayoutTest {
    private val en = KeyLayout.full("en")
    private val fr = KeyLayout.full("fr")
    private val all = listOf("en", "fr").flatMap { l ->
        listOf(KeyLayout.full(l), KeyLayout.full(l, upper = true), KeyLayout.full(l, symbols = true), KeyLayout.search(l))
    }

    private fun KeyLayout.walk(from: String, vararg moves: Move) = moves.fold(from) { at, m -> next(at, m) }

    @Test fun lettersInTheLanguagesOrder() {
        fun row(l: KeyLayout, r: Int) = l.rows[r].map { it.id }.filter { it.length == 1 && it[0].isLetter() }.joinToString("")
        assertEquals(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), (1..3).map { row(en, it) })
        assertEquals(listOf("azertyuiop", "qsdfghjklm", "wxcvbn"), (1..3).map { row(fr, it) })
        // No other language offered has a layout of its own.
        for (l in listOf("ar", "es", "ja", "pt", "zh")) assertEquals(en.rows.flatten().map { it.id }, KeyLayout.full(l).rows.flatten().map { it.id })
    }

    @Test fun rowsLineUpAndNoKeyIsThereTwice() {
        for (l in all) {
            val ids = l.rows.flatten().map { it.id }
            assertEquals(ids.toSet().size, ids.size)
            for (r in l.rows) r.zipWithNext { a, b -> assertEquals(a.x + a.w, b.x, 0.001f) }
        }
        // The big keyboard's rows all end at one edge.
        for (l in listOf(en, fr)) for (r in l.rows) assertEquals(12f, r.last().x + r.last().w, 0.001f)
    }

    @Test fun loginsNeedNoSecondPage() {
        for (l in listOf(en, fr)) for (c in "@.-_/:0123456789") assertNotNull("$c", l.key("$c"))
    }

    @Test fun everyPasswordCharacterIsOnOneOfTheTwoPages() {
        for (lang in listOf("en", "fr")) {
            val typed = listOf(KeyLayout.full(lang), KeyLayout.full(lang, upper = true), KeyLayout.full(lang, symbols = true)).flatMap { it.rows.flatten() }.map { it.id }.toSet()
            for (c in '!'..'~') assertTrue("$c in $lang", "$c" in typed)
        }
    }

    @Test fun pagesKeepEveryKeysPlace() {
        // Focus stays where it is through Shift and the symbols: the same keys in the same places.
        for (lang in listOf("en", "fr")) {
            val shapes = listOf(KeyLayout.full(lang), KeyLayout.full(lang, upper = true), KeyLayout.full(lang, symbols = true)).map { l -> l.rows.map { r -> r.map { it.x to it.w } } }
            assertEquals(1, shapes.toSet().size)
        }
    }

    @Test fun opensOnTheMiddle() {
        for (l in all.filter { l -> l.key("⇧") == null || l.key("g") != null }) {
            val first = l.focusKeys.first().removePrefix("key:")
            assertEquals(2, l.rowOf(first))
            assertTrue(first, l.key(first)!!.mid in l.width * 0.35f..l.width * 0.55f)
            assertEquals(l.rows.flatten().size, l.focusKeys.toSet().size)
        }
    }

    @Test fun upAndDownGoToTheNearestKey() {
        assertEquals("t", en.next("g", Move.Up))
        assertEquals("v", en.next("g", Move.Down))
        assertEquals("5", en.next("t", Move.Up))
        for (l in all) for ((r, row) in l.rows.withIndex()) for (k in row) for ((move, by) in listOf(Move.Up to -1, Move.Down to 1)) {
            val to = l.key(l.next(k.id, move))!!
            val there = l.rows[Math.floorMod(r + by, l.rows.size)]
            assertTrue(to in there)
            // Never further than the key over it, or, past a row's end, that row's last one.
            assertTrue("${k.id} $move ${to.id}", k.mid in to.x..to.x + to.w || to == there.first() || to == there.last())
        }
    }

    @Test fun edgesWrap() {
        assertEquals("@", en.next("q", Move.Left))
        assertEquals("q", en.next("@", Move.Right))
        assertEquals(Keys.DELETE, en.next("1", Move.Left))
        assertEquals(Keys.SPACE, en.next("6", Move.Up))
        assertEquals(2, en.rowOf(en.walk("g", Move.Up, Move.Up, Move.Up, Move.Up, Move.Up)))
        for (l in all) for (row in l.rows) for (k in row) assertEquals(k.id, row.fold(k.id) { at, _ -> l.next(at, Move.Right) })
    }

    @Test fun aWalkThroughSpaceKeepsItsColumn() {
        val walk = Walk()
        var at = "v"
        walk.on(en, at)
        repeat(5) { at = en.next(at, Move.Down, walk.aim(en, at)); walk.on(en, at) }
        assertEquals("v", at)
        // A step sideways starts a new column.
        at = en.next(at, Move.Right); walk.on(en, at)
        assertEquals(en.key("b")!!.mid, walk.aim(en, at)!!, 0.001f)
    }

    @Test fun soundbiteDelaysKeepOldValues() {
        assertEquals(listOf(350, 350, 600, 600, 1500, 1500), listOf(0, 400, 500, 1000, 1100, 2000).map(::nearestDelay))
    }

    @Test fun theSymbolsKeySaysWhatItBrings() {
        assertEquals("abc", Keys.face(Keys.SYMBOLS, on = true))
        // In its own order inside a right-to-left line.
        assertEquals(ltr(Keys.SYMBOLS), Keys.face(Keys.SYMBOLS, on = false))
    }

    @Test fun aHeldPadStepsSteadilyAndStopsAtTheEdge() {
        val pad = Any()
        fun steps(from: String, m: Move, repeats: Int): String {
            var at = from
            KeyHold.on(pad) { en to at }
            for (n in 1..repeats) if (!KeyHold.rests(m, n)) at = en.next(at, m)
            KeyHold.off(pad)
            return at
        }
        assertEquals("e", steps("q", Move.Right, 4)) // every other repeat
        // However long it is held, it never goes round.
        for (l in en.rows) {
            assertEquals(l.last().id, steps(l.first().id, Move.Right, 200))
            assertEquals(l.first().id, steps(l.last().id, Move.Left, 200))
        }
        assertEquals(en.rows.size - 1, en.rowOf(steps("5", Move.Down, 200)))
        assertEquals(0, en.rowOf(steps("b", Move.Up, 200)))
        // A new press does, and away from the keyboard nothing is held back.
        assertEquals(en.rows[1].first().id, en.next(en.rows[1].last().id, Move.Right))
        assertTrue(!KeyHold.onKeys && (1..50).none { KeyHold.rests(Move.Right, it) })
    }

    @Test fun aHeldXDeletesThenSpeedsUp() {
        assertEquals(12, (1..24).count { KeyHold.deletes(it) })
        assertEquals(20, (25..44).count { KeyHold.deletes(it) })
    }
}
