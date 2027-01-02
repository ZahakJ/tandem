package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What each app really takes (MemoryShare.kt), on what two handhelds said (names and numbers of processes made up). */
class MemoryShareTest {
    private val self = "io.github.zahakj.tandem"
    private val mb = 1024L * 1024

    private class Handheld(file: String) {
        private val parts = MemoryShareTest::class.java.classLoader!!.getResource("memory/$file")!!.readText().split(Regex("(?m)^== ")).drop(1).associate { it.substringBefore('\n') to it.substringAfter('\n') }
        val mem = MemoryMap.parseMemInfo(parts.getValue("mem"))!!
        val ps = MemoryMap.parsePs(parts.getValue("ps"))
        val lru = MemoryMap.parseLru(parts.getValue("lru"))
        val dump = MemoryShares.parse(parts.getValue("dump"))!!
        val swap = MemoryShares.parseSwap(parts.getValue("swap"))
        fun shares(swap: Map<Int, Long> = this.swap) = MemoryShares.of(dump, swap, mem, ps, at = 0)
        fun apps(shares: MemoryShares = shares()) = MemoryShares.fit(MemoryMap.group(shares.now(ps), lru), mem)
    }

    private val small = Handheld("android16-swap.txt")
    private val large = Handheld("android13.txt")

    private fun List<AppMemory>.of(pkg: String) = first { it.pkg == pkg }.share!! / mb

    @Test fun togetherTheyAreWhatIsInUse() {
        for (h in listOf(small, large)) {
            // Counted in full, the apps alone are more than what is in use.
            assertTrue(h.ps.sumOf { it.rssKb } * 1024 > h.mem.used)
            val all = h.apps().sumOf { it.share!! }
            assertTrue("$all of ${h.mem.used}", all <= h.mem.used && all > h.mem.used - mb)
        }
    }

    @Test fun androidItselfIsBelievable() {
        // 2.7 GB was shown there, of 7.6.
        assertTrue(small.apps().of(MemoryMap.NATIVE) in 550..750)
        assertTrue(small.apps().of(self) in 265..285)
        assertTrue(small.apps().of(MemoryMap.KERNEL) in 600..950)
        assertEquals(small.apps().map { it.share }.sortedByDescending { it }, small.apps().map { it.share })
    }

    @Test fun theKernelIsNobodysApp() {
        val k = small.apps().first { it.pkg == MemoryMap.KERNEL }
        assertFalse(k.isApp)
        assertEquals(MemoryMap.Guard.Core, MemoryMap.guard(k, self, emptySet(), null))
        assertTrue(MemoryMap.bulkClose(listOf(k), emptySet(), self, emptySet(), null).isEmpty())
    }

    @Test fun swappedMemoryCountsAsWhatItTakesPacked() {
        val pss = small.dump.pss.values.sum()
        val saved = small.mem.swapUsed / 1024 - small.dump.swapHeldKb!!
        fun total(s: MemoryShares) = s.now(small.ps).sumOf { it.fairKb!! }.toDouble()
        assertEquals((pss - saved).toDouble(), total(small.shares()), pss * 0.02)
        // Where each one's can't be read, the same is taken off everybody.
        assertEquals((pss - saved).toDouble(), total(small.shares(emptyMap())), pss * 0.02)
        // Without swap it is Android's own count.
        val own = large.ps.first { it.name == self }
        assertEquals(large.dump.pss[own.pid], large.shares().now(large.ps).first { it.pid == own.pid }.fairKb)
    }

    @Test fun packedMemory() {
        val mem = MemInfo(8000 * mb, 4000 * mb, 1000 * mb, swapTotal = 4000 * mb, swapFree = 3000 * mb)
        assertEquals(0.25, MemoryShares.packed(250 * 1024, mem), 0.001)
        assertEquals("on the storage", 0.0, MemoryShares.packed(0, mem), 0.001)
        assertEquals(0.33, MemoryShares.packed(null, mem), 0.001)
        assertEquals(1.0, MemoryShares.packed(4, mem.copy(swapFree = 4000 * mb)), 0.001)
        assertEquals(1.0, MemoryShares.packed(4, null), 0.001)
    }

    @Test fun readsOldAndNewForms() {
        // Once per process (PSS only), swap left out, and a name with a comma in it.
        val once = MemoryShares.parse("time,1,2\nproc,native,init,1,800,e\nproc,pers,system,20,9000,N/A,e\nproc,cached,a,b:c,30,500,120,a\noom,cached,500,N/A\nzram,40,100,20")!!
        assertEquals(mapOf(1 to 800L, 20 to 9000L, 30 to 500L), once.pss)
        assertEquals(40L, once.swapHeldKb)
        // Twice: the whole first, then the share.
        val twice = MemoryShares.parse("proc,native,init,1,8000,N/A,e\nproc,pers,x.y,2,90,N/A,e\nproc,fore,x.z,3,70,N/A,a\nproc,native,init,1,800,N/A,e\nproc,pers,x.y,2,9,N/A,e\nproc,fore,x.z,3,7,N/A,a\r")!!
        assertEquals(mapOf(1 to 800L, 2 to 9L, 3 to 7L), twice.pss)
        assertNull(twice.swapHeldKb)
        for (bad in listOf("", "Can't find service: meminfo", "proc,native,init,1,800,N/A,e", "Permission Denial: can't dump meminfo")) assertNull(bad, MemoryShares.parse(bad))
    }

    @Test fun nothingIsSaidWithoutAMeasuring() {
        val apps = MemoryShares.fit(MemoryMap.group(small.ps, small.lru), small.mem)
        assertTrue(apps.all { it.share == null })
        assertNull(apps.firstOrNull { it.pkg == MemoryMap.KERNEL })
    }

    @Test fun betweenMeasuringsItFollowsPs() {
        val shares = small.shares()
        val own = small.ps.first { it.name == self }
        val was = shares.now(small.ps).first { it.pid == own.pid }.fairKb!!
        fun now(ps: List<ProcLine>) = shares.now(ps)
        near((was * 1.5).toLong(), now(listOf(own.copy(rssKb = own.rssKb * 3 / 2))).single().fairKb!!)
        // Somebody new, also under a number that was another's: less than `ps` says, and never nothing known.
        val new = ProcLine(own.pid, 10_999, 300_000, "app.new")
        assertTrue(now(listOf(new)).single().fairKb!! in 1 until 200_000)
    }

    private fun near(a: Long, b: Long) = assertTrue("$a and $b", kotlin.math.abs(a - b) <= 2)

    @Test fun measuresSeldom() {
        val shares = small.shares()
        assertFalse(shares.due(small.ps, 3_000))
        assertFalse(shares.due(small.ps, 59_000))
        assertTrue(shares.due(small.ps, 60_000))
        // A game started, or grew: soon, but not at every look.
        val game = small.ps + ProcLine(99_999, 10_300, 900_000, "app.game")
        assertFalse(shares.due(game, 3_000))
        assertTrue(shares.due(game, 10_000))
        // A closed app alone is no reason: its row is gone with it.
        assertFalse(shares.due(small.ps.drop(1), 10_000))
    }

    /** One that failed after a good one was tried again at every look. */
    @Test fun aFailureIsNotAskedAgainAtOnce() {
        val good = small.shares()
        for (last in listOf(good, null)) {
            fun wanted(now: Long, failed: Boolean = true, asked: Long = 0) = MemoryShares.wanted(last, small.ps, now, tried = 100_000, failed = failed, asked = asked)
            assertFalse(wanted(103_000)); assertFalse(wanted(159_000)); assertTrue(wanted(160_000))
            // Select may ask at once, and is answered by one measuring.
            assertTrue(wanted(103_000, asked = 102_000)); assertFalse(wanted(103_000, asked = 99_000))
        }
        assertTrue("the first ever", MemoryShares.wanted(null, small.ps, 5_000, tried = 0, failed = false, asked = 0))
        assertFalse(MemoryShares.wanted(good, small.ps, 3_000, tried = 0, failed = false, asked = 0))
    }

    @Test fun neverMoreThanIsInUse() {
        val mem = MemInfo(total = 1000 * mb, available = 600 * mb, free = 100 * mb, kernel = 100 * mb)
        fun app(pkg: String, m: Long) = AppMemory(pkg, listOf(ProcLine(1, 10_001, 9_999_999, pkg, m * 1024)), ProcState.Background, 10_001)
        val apps = MemoryShares.fit(listOf(app("a.a", 400), app("b.b", 200)), mem)
        near(200, apps.of("a.a")); near(100, apps.of("b.b")); near(100, apps.of(MemoryMap.KERNEL))
        assertNotNull(MemoryShares.fit(listOf(app("a.a", 400)), null).single().share)
    }
}
