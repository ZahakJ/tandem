package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.data.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class NewWrapTest {
    private val snes = Platform("snes", "Super Nintendo", "SNES", listOf("snes"), setOf("sfc"), emptySet(), emptyList(), emptyList())
    private fun games(n: Int) = (1..n).map { Game(snes, File("/roms/snes/Game $it.sfc"), "Game $it", null) }

    @Test fun onlyGamesThatWereNeverThereAreWrapped() {
        val all = games(5)
        val had = all.take(3).map { it.key }.toSet()
        assertEquals(setOf(all[3].key, all[4].key), NewWrap.fresh(all, had, had))
        // A card put back in: gone from the library shown, but known from before.
        assertEquals(setOf(all[4].key), NewWrap.fresh(all, had, had + all[3].key))
        assertEquals(emptySet<String>(), NewWrap.fresh(all.take(3), had, had))
    }

    @Test fun aFirstLibraryAndAWholePileStayAsTheyAre() {
        val all = games(NewWrap.MOST + 2)
        assertEquals(emptySet<String>(), NewWrap.fresh(all, emptySet(), emptySet()))
        assertEquals(emptySet<String>(), NewWrap.fresh(all, setOf(all[0].key), emptySet()))
        assertEquals(NewWrap.MOST, NewWrap.fresh(all.dropLast(1), setOf(all[0].key), emptySet()).size)
    }

    /** A slow copy, a few games to a scan, while nobody looks: no more than [NewWrap.MOST] wait in all. */
    @Test fun aSlowCopyIsNoPileOfPresents() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        io.github.zahakj.tandem.data.Store.init(ctx)
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(wrapNew = true)) }
        val all = games(60)
        val had = all.take(1).mapTo(HashSet()) { it.key }
        fun scan(n: Int, first: Boolean = false) {
            NewWrap.arrived(ctx, listOf(io.github.zahakj.tandem.PlatformLibrary(snes, all.take(n), io.github.zahakj.tandem.ArtIndex(listOf("snes"), false, emptyList(), File("/none")))), had.toSet(), had.toSet(), first)
            all.take(n).forEach { had += it.key }
        }
        scan(6, first = true)
        assertEquals("the first library stays bare", emptySet<String>(), NewWrap.wrapped)
        for (n in 11..60 step 5) scan(n.coerceAtMost(60))
        assertEquals(20, NewWrap.wrapped.size)
        // One was played with its paper on, and the first five are gone: they hold no place for the next.
        io.github.zahakj.tandem.data.Store.updateAll(mapOf(all[20].key to { m: io.github.zahakj.tandem.data.GameMeta -> m.copy(playCount = 1) }))
        val more = (61..66).map { Game(snes, File("/roms/snes/Game $it.sfc"), "Game $it", null) }
        NewWrap.arrived(ctx, listOf(io.github.zahakj.tandem.PlatformLibrary(snes, all.drop(11) + more, io.github.zahakj.tandem.ArtIndex(listOf("snes"), false, emptyList(), File("/none")))), had.toSet(), had.toSet())
        assertTrue("a played one stays bare", all[20].key !in NewWrap.wrapped)
        assertTrue(NewWrap.wrapped.containsAll(more.map { it.key }))
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) }
    }

    /** A present doesn't say its name until it is opened. */
    @Test fun aPresentKeepsItsName() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        io.github.zahakj.tandem.data.Store.init(ctx)
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(wrapNew = true)) }
        val (old, new) = (71..72).map { Game(snes, File("/roms/snes/Game $it.sfc"), "Game $it", null) }
        NewWrap.arrived(ctx, listOf(io.github.zahakj.tandem.PlatformLibrary(snes, listOf(old, new), io.github.zahakj.tandem.ArtIndex(listOf("snes"), false, emptyList(), File("/none")))), setOf(old.key), setOf(old.key))
        assertEquals("Game 71", NewWrap.name(old)); assertEquals(ctx.getString(io.github.zahakj.tandem.R.string.tune_wrap_waits), NewWrap.name(new))
        NewWrap.started(ctx, new.key); assertEquals("Game 72", NewWrap.name(new))
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) }
    }

    @Test fun aSetupFromBeforeHasItOff() = assertFalse(Look().wrapNew)

    private fun frames(o: Opening, n: Int, from: Long = 1_000_000_000L) { for (i in 0 until n) o.tick(from + i * 8_333_333L) }

    /** Answered in the first frame; twice the same frame counts once; pressed again it only goes quicker. */
    @Test fun anOpeningKeepsItsOwnTime() {
        val o = Opening()
        o.tick(1_000L); assertTrue(o.ms > 0f)
        val at = o.ms; o.tick(1_000L); assertEquals(at, o.ms, 0f)
        val slow = Opening(); val quick = Opening().also { it.hurry() }
        frames(slow, 40); frames(quick, 40)
        assertTrue(quick.ms > slow.ms * 2)
        // A frame that came late doesn't jump over half of it.
        val late = Opening(); late.tick(1_000L); late.tick(2_000_000_000L); assertTrue(late.ms < 70f)
    }

    /** The last of a wave of 24 is open little over a second after the press. */
    @Test fun aWaveIsShort() {
        val last = Opening(wait = 460f, rate = 1.55f)
        frames(last, (1150 / 8.33f).toInt())
        assertTrue("${last.ms}", last.ms >= Opening.LENGTH)
        val first = Opening(wait = 460f); frames(first, 30); assertEquals(0f, first.ms, 0f)
        first.hurry(); frames(first, 2, 2_000_000_000L); assertTrue("pressed while it waits, it goes", first.ms > 0f)
    }

    /** A system's presents look like one collection, and a game's stays the same. */
    @Test fun papersGoTogether() {
        val p = Gift.papers(androidx.compose.ui.graphics.Color(0xFF8061C2), androidx.compose.ui.graphics.Color(0xFF55CCAA), dark = true)
        assertEquals(4, p.toSet().size)
        for (g in p) assertTrue("the ribbon stands out", androidx.core.graphics.ColorUtils.calculateContrast(g.ribbon, g.paper) > 2.0)
        val grey = Gift.papers(androidx.compose.ui.graphics.Color(0xFF808080), androidx.compose.ui.graphics.Color(0xFF808080), dark = false)
        val hsl = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(grey[0].paper, it) }
        assertTrue("grey stays grey", hsl[1] < 0.1f)
        val g = games(3); assertEquals(Gift.of(g[1]), Gift.of(g[1]))
    }
}
