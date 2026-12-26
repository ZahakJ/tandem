package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureNamesTest {
    private val words = listOf("Moon", "Hop", "Harbour", "The", "Échos", "of", "Kite", "2", "3", "II", "Aa", "BB", "Night-Run", "Über")
    private val list = List(3_000) { i -> listOf(words[i % 14], words[i / 14 % 14], words[i / 196 % 14], words[i * 7 % 14]).joinToString(" ") + listOf(" (USA)", " (Europe) (En,Fr)", " (Japan)")[i % 3] }.shuffled(java.util.Random(4))
    private val names = PictureNames(list + list.take(5))

    @Test fun findsWhatLookingAtEveryNameFinds() {
        val all = list.distinct().sorted()
        assertEquals(all.size, names.size)
        for (n in list.take(200)) {
            assertTrue(n in names)
            assertEquals(all.filter { Match.key(it) == Match.key(n) }, names.titled(Match.key(n)))
            val w = Match.tokens(n).toSet() + "extra"
            val near = all.mapNotNull { o -> val t = Match.tokens(o).toSet(); (2f * t.intersect(w).size / (t.size + w.size)).takeIf { it >= 0.8f }?.let { o to it } }
            assertEquals(near, names.near(w, 0.8f))
        }
    }

    @Test fun wordsWithOneHashAreToldApart() {
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val two = PictureNames(listOf("aa", "bb", "Aa Moon", "BB Moon"))
        assertEquals(listOf("BB Moon"), two.titled(Match.key("bb moon")))
        assertFalse("cc" in two)
        assertEquals(emptyList<String>(), two.titled("cc"))
    }

    @Test fun onlyTheListsUsedLastAreHeldAndOnesNotOnTheDiskStay() {
        fun known(n: Int) = PictureListCache.Known(PictureNames(List(n) { "Name $it" }))
        val c = PictureListCache(most = 100) { it != "kept" }
        c["kept"] = known(40); c["a"] = known(30); c["none"] = PictureListCache.Known(null); c["b"] = known(30)
        assertNotNull(c["a"])
        c["c"] = known(30)
        assertNull("used longest ago", c["b"])
        assertNotNull(c["a"]); assertNotNull(c["kept"]); assertNotNull("nothing to let go of", c["none"])
        assertEquals(100, c.names)
        c["big"] = known(500)
        assertNotNull("one bigger than all the room is still used", c["big"])
    }
}
