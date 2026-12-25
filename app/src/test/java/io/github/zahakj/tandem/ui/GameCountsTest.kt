package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class GameCountsTest {
    private val plain = TileArt.Symbol(Glyph.Folder, Color.Red)

    @Test fun eachValueCountsItsFolders() {
        fun who(mode: String) = listOf(
            "system" to GameCounts.counts(TileKind.System, false, 5, mode), "smart" to GameCounts.counts(TileKind.Folder, true, 5, mode),
            "folder" to GameCounts.counts(TileKind.Folder, false, 5, mode), "collection" to GameCounts.counts(TileKind.Collection, false, 5, mode),
            "app" to GameCounts.counts(TileKind.App, false, 5, mode),
        ).filter { it.second }.map { it.first }
        assertEquals(emptyList<String>(), who(GameCounts.OFF))
        assertEquals(listOf("smart"), who(GameCounts.SMART))
        assertEquals(listOf("system", "smart", "folder"), who(GameCounts.ALL))
    }

    @Test fun anEmptyFolderShowsNone() {
        for (m in listOf(GameCounts.OFF, GameCounts.SMART, GameCounts.ALL)) assertTrue(!GameCounts.counts(TileKind.Folder, true, 0, m))
    }

    @Test fun anUnknownValueIsTheDefault() {
        assertEquals(GameCounts.SMART, GameCounts.of("lots"))
        for (m in listOf(GameCounts.OFF, GameCounts.SMART, GameCounts.ALL)) assertEquals(m, GameCounts.of(m))
    }

    @Test fun theNumberIsNeverOnTwice() {
        val once = GameCounts.on(plain, TileKind.System, false, 5, GameCounts.ALL)
        assertEquals(TileArt.Counted(plain, 5), once)
        assertEquals(TileArt.Counted(plain, 6), GameCounts.on(once, TileKind.System, false, 6, GameCounts.ALL))
        assertEquals(plain, GameCounts.on(once, TileKind.System, false, 5, GameCounts.OFF))
        assertEquals(plain, once.bare)
    }

    /** The end of the number, 0.18 of the tile high, stays inside the corner whatever its roundness. */
    @Test fun aRoundCornerNeverCutsTheNumber() {
        for (i in 0..50) {
            val c = i / 100f
            val at = 1f - GameCounts.inset(c) - 0.09f
            val mid = 1f - c
            val reach = if (at > mid) hypot(at - mid, at - mid) + 0.09f else 0f
            assertTrue("corner $c: $reach", at + 0.09f <= 0.931f && (reach == 0f || reach <= c - 0.029f))
        }
        assertEquals(0.07f, GameCounts.inset(0.2f), 0.0001f)
    }
}
