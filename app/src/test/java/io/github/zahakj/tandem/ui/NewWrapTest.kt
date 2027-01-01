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

    @Test fun aSetupFromBeforeHasItOff() = assertFalse(Look().wrapNew)
}
