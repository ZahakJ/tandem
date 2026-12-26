package io.github.zahakj.tandem.ui

import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.LiveLook
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.SharedLook
import io.github.zahakj.tandem.data.Store
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The one-row view's arithmetic (RowMath, RowPlan) and how its choices are kept (Look.oneRow, SharedLook). */
class OneRowTest {
    private val s0 = 1.6f
    private val s1 = 1.2f

    @Test fun everyGapIsTheSameAtRest() {
        // Slots of 100 with 20 between: the edges of what is drawn, with the highlight on slot 5.
        fun middle(i: Int): Float { val d = i - 5f; return i * 120f + (if (d < 0) -1 else 1) * RowMath.aside(abs(d), s0, s1) * 100f }
        fun half(i: Int) = RowMath.size(abs(i - 5f), s0, s1) * 50f
        for (i in 0 until 11) assertEquals("between $i and ${i + 1}", 20f, (middle(i + 1) - half(i + 1)) - (middle(i) + half(i)), 0.01f)
    }

    @Test fun sizesOnlyFallWithDistance() {
        var last = Float.MAX_VALUE
        var light = Float.MAX_VALUE
        for (k in 0..60) {
            val d = k / 10f
            assertTrue(RowMath.size(d, s0, s1) <= last); last = RowMath.size(d, s0, s1)
            assertTrue(RowMath.light(d) <= light); light = RowMath.light(d)
        }
        assertEquals(1f, last, 0f)
    }

    /** Quick presses both ways, a new target now and then in the middle of a glide: the highlight is where the row is, always. */
    @Test fun theHighlightNeverPartsFromTheRow() {
        var scroll = 0f
        var at = 0f
        var target = 0
        val turns = listOf(1, 1, -1, 1, 1, 1, -1, -1, 1, -1, 1, 1, 1, 1, -1)
        for ((n, turn) in turns.withIndex()) {
            target = (target + turn).coerceAtLeast(0)
            val from = scroll
            repeat(1 + n % 4) {
                val left = target - scroll
                // The grid scrolls by whole px.
                val went = Math.round(GridFollow.step(left * 120f, GridFollow.FRAME_NANOS, false) + 0f) / 120f
                val by = if (abs(went) > abs(left)) left else went
                scroll += by
                at = RowMath.at(at, target.toFloat(), left, target - scroll)
                assertEquals("press $n", scroll, at, 1e-3f)
            }
            assertTrue("press $n never passes its tile", if (target >= from) scroll <= target + 1e-3f else scroll >= target - 1e-3f)
        }
    }

    @Test fun aRowMovedByAFingerBringsItsHighlightBackWithoutPassing() {
        var at = 2f
        var left = -6f
        repeat(40) {
            val next = left * 0.7f
            val now = RowMath.at(at, 3f, left, next)
            assertTrue(now in at..3f)
            at = now; left = next
        }
        assertEquals(3f, at, 0.01f)
    }

    @Test fun everySizeAndCoverSizeIsPlainlyAnother() {
        for (covers in OneRow.SIZES) {
            val s = OneRow.SIZES.map { RowPlan.of(832.dp, 358.dp, OneRow.SHOWCASE.copy(size = it, covers = covers)).chosen }
            for ((a, b) in s.zipWithNext()) assertTrue("covers $covers: $s", abs(b / a - 1f) > 0.08f)
        }
        for (size in OneRow.SIZES) {
            val s = OneRow.SIZES.map { RowPlan.of(832.dp, 358.dp, OneRow.SHOWCASE.copy(size = size, covers = it)).under }
            for ((a, b) in s.zipWithNext()) assertTrue("icon $size: $s", abs(b / a - 1f) > 0.15f)
        }
    }

    @Test fun everyChoiceFitsBothScreens() {
        for ((w, h) in listOf(832 to 358, 832 to 260, 537 to 394, 468 to 464)) for (size in OneRow.SIZES) for (name in OneRow.NAMES) for (under in OneRow.UNDER) for (covers in OneRow.SIZES) for (place in OneRow.PLACES) for (n in OneRow.NEIGHBOURS) {
            val r = OneRow(place = place, neighbours = n, size = size, name = name, under = under, covers = covers)
            val p = RowPlan.of(w.dp, h.dp, r)
            val used = p.textTop + p.name + p.facts + (if (p.under > 0.dp) p.under + RowPlan.SPACE else 0.dp)
            assertTrue("$r on $w x $h takes $used", used <= h.dp + 0.5.dp)
            assertTrue("$r on $w x $h has a chosen icon worth the name: ${p.chosen}", p.chosen >= 72.dp)
            assertTrue(p.lead >= 0.dp && p.tail >= 0.dp)
        }
    }

    @Test fun theThreeSizesDiffer() {
        val t = OneRow.SIZES.map { RowPlan.of(832.dp, 358.dp, OneRow(size = it, under = "none")).chosen }
        assertTrue(t[1] > t[0] * 1.15f && t[2] > t[1] * 1.15f)
    }

    // ---- How it is kept ----

    private fun live(l: Look) = LiveLook { l }

    @Test fun settingsFromBeforeAreClassic() {
        val old = Store.json.decodeFromString<Look>("""{"homeLayout":"grid","gridRows":1}""")
        assertNull(old.oneRow)
        assertNull(oneRowOf(live(old)))
    }

    @Test fun theDefaultsOfTheViewAreKeptToo() {
        val l = Look(homeLayout = "grid", gridRows = 1, oneRow = OneRow.SHOWCASE)
        val back = Store.json.decodeFromString<Look>(Store.json.encodeToString(l))
        assertEquals("Showcase is written though its values are the defaults", OneRow.SHOWCASE, back.oneRow)
        assertNotNull(oneRowOf(live(back)))
    }

    @Test fun onlyOneRowSidewaysOnTheGridIsAView() {
        val l = Look(homeLayout = "grid", gridRows = 1, oneRow = OneRow())
        assertNotNull(oneRowOf(live(l)))
        assertNull(oneRowOf(live(l.copy(gridRows = 2))))
        assertNull(oneRowOf(live(l.copy(homeLayout = "shelves"))))
        assertNull(oneRowOf(live(l.copy(gridScroll = "vertical"))))
        assertNull(oneRowOf(live(l.copy(oneRow = OneRow.CLASSIC))))
    }

    @Test fun aLookFileFromBeforeMeansClassic() {
        val mine = Look(gridRows = 1, oneRow = OneRow.LINEUP)
        assertNull(SharedLook(gridRows = 1).sanitized().applyTo(mine).oneRow)
        assertEquals("one that says nothing about the grid leaves the row alone", OneRow.LINEUP, SharedLook(accent = "#112233").sanitized().applyTo(mine).oneRow)
        assertNull("Classic, said out loud", SharedLook(gridRows = 1, oneRow = OneRow.CLASSIC).sanitized().applyTo(mine).oneRow)
        assertEquals(OneRow.SHOWCASE, SharedLook(oneRow = OneRow.SHOWCASE).sanitized().applyTo(mine).oneRow)
    }

    @Test fun aValueNotKnownIsTheDefault() {
        val odd = SharedLook(oneRow = OneRow(place = "ceiling", glowTop = "blinding", covers = "xxl", name = "small")).sanitized().oneRow!!
        assertEquals(OneRow(name = "small"), odd)
    }

    @Test fun thePresetsAreToldApart() {
        assertEquals("showcase", OneRow().presetId)
        assertEquals("lineup", OneRow.LINEUP.presetId)
        assertEquals("classic", OneRow(classic = true, size = "l").presetId)
        assertNull(OneRow(size = "l").presetId)
    }

    @Test fun aFirstStartGetsShowcaseAndAnOlderTandemDoesNot() {
        val dir = java.nio.file.Files.createTempDirectory("look").toFile()
        assertEquals(OneRow.SHOWCASE, Store.fallbackSettings(dir, io.github.zahakj.tandem.data.SafeJson.Outcome.Missing).look.oneRow)
        java.io.File(dir, "library.json").writeText("{}")
        assertNull(Store.fallbackSettings(dir, io.github.zahakj.tandem.data.SafeJson.Outcome.Missing).look.oneRow)
        assertEquals("Reset appearance is what a new setup gets", OneRow.SHOWCASE, resetLook(Look()).oneRow)
        dir.deleteRecursively()
    }
}
