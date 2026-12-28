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
        for ((w, h) in listOf(832 to 358, 832 to 260, 537 to 394, 468 to 464)) for (size in OneRow.SIZES) for (name in OneRow.NAMES) for (under in OneRow.PARTS) for (above in OneRow.PARTS) for (at in OneRow.NAME_AT) for (covers in OneRow.SIZES) for (place in OneRow.PLACES) for (n in OneRow.NEIGHBOURS) {
            val r = OneRow(place = place, neighbours = n, size = size, name = name, under = under, covers = covers, above = above, nameAt = at).known()
            val p = RowPlan.of(w.dp, h.dp, r)
            val used = p.textTop + (if (p.nameAbove) 0.dp else p.name + p.facts) + (if (p.under > 0.dp) p.under + RowPlan.SPACE else 0.dp)
            if (p.aboveH > 0.dp) assertTrue("$r on $w x $h is clear of the strip: ${p.aboveTop}", p.aboveTop >= RowPlan.CLEAR - 0.01.dp)
            assertTrue("$r: the ring has its room", p.pad > p.room)
            assertTrue("$r on $w x $h takes $used", used <= h.dp + 0.5.dp)
            assertTrue("$r on $w x $h has a chosen icon worth the name: ${p.chosen}", p.chosen >= 72.dp)
            assertTrue(p.lead >= 0.dp && p.tail >= 0.dp)
        }
    }

    /** The plan as it was with only one place, under the icons: top, chosen icon, name, facts, what is under. */
    private fun before(w: Float, h: Float, size: String, name: String, facts: Boolean, under: String, covers: String): List<Float> {
        val share = when (size) { "s" -> 0.36f; "l" -> 0.56f; else -> 0.445f }
        var n = when (name) { "large" -> 42f; "logo" -> 56f; "small" -> 28f; else -> 0f }
        var f = if (facts && under != "facts") 22f else 0f
        var u = when (under) { "inside" -> h * (when (covers) { "s" -> 0.17f; "l" -> 0.28f; else -> 0.22f }); "facts" -> 58f; else -> 0f }
        fun left() = h - (if (u > 0f) u + 8f else 0f) - n - f - 4f
        fun fit() = minOf(h * share, (left() - 24f) / 1.1f)
        if (size == "l" && u > 0f) u = (u - (h * share * 1.1f + 24f - left()).coerceAtLeast(0f)).coerceAtLeast(u * 0.65f)
        if (fit() < 84f) u = 0f
        if (fit() < 84f && n > 28f) n = 28f
        if (fit() < 84f) f = 0f
        val chosen = minOf(fit(), w * 0.42f).coerceAtLeast(48f)
        val used = chosen + (chosen * 0.05f + 12f) * 2 + n + f + (if (u > 0f) u + 8f else 0f)
        return listOf(((h - used) * 0.7f).coerceAtLeast(0f), chosen, n, f, u)
    }

    @Test fun aRowFromBeforeStandsWhereItStood() {
        for ((w, h) in listOf(832f to 358f, 832f to 260f, 537f to 394f, 468f to 464f)) for (size in OneRow.SIZES) for (name in OneRow.NAMES) for (facts in listOf(true, false))
            for (under in listOf("inside", "facts", "none")) for (covers in OneRow.SIZES) {
                val p = RowPlan.of(w.dp, h.dp, OneRow(size = size, name = name, facts = facts, under = under, covers = covers))
                val now = listOf(p.top, p.chosen, p.name, p.facts, p.under).map { it.value }
                for ((a, b) in before(w, h, size, name, facts, under, covers).zip(now)) assertEquals("$size $name $facts $under $covers on $w x $h: $now", a, b, 0.01f)
                assertEquals(0.dp, p.aboveH)
            }
    }

    @Test fun whatStandsAboveSendsTheRowDown() {
        val was = RowPlan.of(832.dp, 358.dp, OneRow.SHOWCASE)
        for (r in listOf(OneRow.MARQUEE, OneRow.PANORAMA)) {
            val p = RowPlan.of(832.dp, 358.dp, r)
            assertTrue("$r: ${p.middle} from ${was.middle}", p.middle > was.middle + 30.dp)
            assertTrue(p.above > 0.dp && p.under == 0.dp)
            val foot = 358.dp - (p.textTop + p.name + p.facts)
            assertEquals("$r: as much room over it as under it", p.aboveTop.value, foot.value, 3f)
        }
    }

    /** With less and less room: both parts get smaller, then the one below goes, then the one above; the icon and its name stay. */
    @Test fun whatDoesNotFitGivesWayInOrder() {
        val r = OneRow(above = "banner")
        val seen = (420 downTo 150).map { h -> RowPlan.of(832.dp, h.dp, r).let { listOf(it.under > 0.dp, it.above > 0.dp, it.facts > 0.dp) } }
            .let { all -> all.filterIndexed { i, one -> i == 0 || all[i - 1] != one } }
        assertEquals(listOf(listOf(true, true, true), listOf(false, true, true), listOf(false, false, true), listOf(false, false, false)), seen)
    }

    // ---- What stands where ----

    @Test fun aPartIsInOnePlaceAndTradesIt() {
        assertEquals("the games go above, and leave their place", OneRow(above = "inside", under = "none"), OneRow().with(true, "inside"))
        assertEquals("inside" to "banner", OneRow(above = "banner").with(true, "inside").let { it.above to it.under })
        assertEquals("none" to "none", OneRow().with(false, "none").let { it.above to it.under })
        assertEquals("a file that has one twice", "none" to "inside", OneRow(above = "inside").known().let { it.above to it.under })
        assertEquals("none", OneRow(above = "a fountain").known().above)
        for (above in OneRow.PARTS) for (under in OneRow.PARTS) for (part in OneRow.PARTS) for (place in listOf(true, false)) {
            val now = OneRow(above = above, under = under).known().with(place, part)
            assertEquals("the choice is what stands there", part, now.part(place))
            assertEquals("and there is nothing twice", now, now.known())
        }
    }

    // ---- The banner's game ----

    private fun BannerPicks.at(now: Long, games: List<String> = ('a'..'z').map { "$it" }, tile: String = "s:snes", hidden: Set<String> = emptySet(), art: Set<String>? = null) =
        of(tile, games, now, { it }, { it !in hidden }, { art == null || it in art })

    @Test fun theBannerStaysWhileYouDoAndForAStepAside() {
        val picks = BannerPicks(kotlin.random.Random(4))
        val first = picks.at(0)
        assertEquals("hours of looking at it", first, picks.at(9_000_000))
        picks.left("s:snes", 9_000_000)
        assertEquals("a step aside", first, picks.at(9_000_000 + BannerPicks.AWAY - 1))
        picks.left("s:snes", 20_000_000)
        assertNull("another is due", picks.still("s:snes", 20_000_000 + BannerPicks.AWAY))
        assertTrue("and it is another", picks.at(20_000_000 + BannerPicks.AWAY) != first)
    }

    @Test fun aHiddenGameIsNeverOnTheBanner() {
        val picks = BannerPicks(kotlin.random.Random(7))
        val most = ('a'..'z').map { "$it" }.toSet() - "q"
        assertEquals("the only one not hidden", "q", picks.at(0, hidden = most))
        assertEquals("hidden while it is shown", "r", picks.at(1, hidden = most - "r" + "q"))
        assertNull(picks.at(2, hidden = most + "q"))
        assertNull(picks.at(3, games = emptyList()))
    }

    @Test fun aGameWithArtGoesFirst() {
        val art = ('a'..'m').map { "$it" }.toSet()
        val got = (0 until 60).count { BannerPicks(kotlin.random.Random(it)).at(0, art = art) in art }
        assertTrue("$got of 60", got >= 57)
        assertNotNull("and one without where none has any", BannerPicks().at(0, art = emptySet()))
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

    /** What Tandem wrote before there was a place above the icons, setting for setting: read as it was, and the same presets. */
    @Test fun aRowWrittenBeforeReadsAsItWas() {
        fun read(row: String) = Store.json.decodeFromString<Look>("""{"homeLayout":"grid","gridRows":1,"oneRow":$row}""").oneRow!!
        val showcase = read("""{"classic":false,"place":"middle","size":"m","neighbours":"dimmed","gap":"normal","name":"large","facts":true,"under":"inside","covers":"m","glowTop":"full","glowBottom":"soft","art":true,"bottom":"continue"}""")
        assertEquals(OneRow.SHOWCASE, showcase)
        assertEquals("showcase", showcase.presetId)
        val lineup = read("""{"classic":false,"place":"start","size":"m","neighbours":"same","gap":"normal","name":"small","facts":true,"under":"inside","covers":"l","glowTop":"soft","glowBottom":"off","art":true,"bottom":"continue"}""")
        assertEquals("lineup", lineup.presetId)
        assertEquals("classic", read("""{"classic":true}""").presetId)
        val own = read("""{"size":"l","name":"logo","facts":false,"under":"facts"}""")
        assertEquals(own, own.known())
        assertEquals("nothing above it, its name below", "none" to "below", own.above to own.nameAt)
        assertNull(own.presetId)
        // A shared look's file, the same way.
        val shared = Store.json.decodeFromString<SharedLook>("""{"gridRows":1,"oneRow":{"place":"start","neighbours":"same","name":"small","covers":"l","glowTop":"soft","glowBottom":"off"}}""")
        assertEquals(OneRow.LINEUP, shared.sanitized().applyTo(Look()).oneRow)
    }

    @Test fun theNewLooksTravelInAFile() {
        for (r in listOf(OneRow.MARQUEE, OneRow.PANORAMA)) {
            val back = Store.json.decodeFromString<SharedLook>(Store.json.encodeToString(SharedLook(oneRow = r))).sanitized().applyTo(Look())
            assertEquals(r, back.oneRow)
        }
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
        assertEquals("marquee", OneRow.MARQUEE.presetId)
        assertEquals("panorama", OneRow.PANORAMA.presetId)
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
