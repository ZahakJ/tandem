package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverCacheTest {
    private fun entry(path: String, source: CoverSource = CoverSource.Box) = CoverCache.Entry(path, source, 600, 840, 12_345, 1_760_000_000_000)

    @Test
    fun theListsComeBackInOrder() {
        val games = mapOf(
            "nds/Games # 1.nds" to listOf(entry("/a/icon/x.png"), entry("/a/box2dfront/x (Europe).jpg", CoverSource.Scan)),
            "gb/لعبة.gb" to listOf(entry("/a/hero/لعبة.png", CoverSource.Key)),
        )
        assertEquals(games, CoverCache.read(CoverCache.text(games)))
    }

    @Test
    fun whatCannotBeReadIsLeftOut() {
        val good = mapOf("a" to listOf(entry("/a.png")))
        assertTrue(CoverCache.read(CoverCache.text(good).replace("covers 1", "covers 0")).isEmpty())
        assertTrue(CoverCache.read("").isEmpty())
        val text = CoverCache.text(good) + "b\tBox\t0\t840\t1\t1\t/b.png\nc\tPoster\t600\t840\t1\t1\t/c.png\nd\tBox\n"
        assertEquals(good, CoverCache.read(text))
        assertEquals(good, CoverCache.read(CoverCache.text(good + ("tab\there" to listOf(entry("/t.png"))) + ("none" to emptyList()))))
    }
}
