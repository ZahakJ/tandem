package io.github.zahakj.tandem.access

import org.junit.Assert.assertEquals
import org.junit.Test

/** The helper reads back what it may still do, and doesn't go on with a right too many (access/Rights.kt). */
class RightsTest {
    private fun status(uid: String = "2000", gid: String = "2000", groups: String = Rights.GROUPS.joinToString(" "), cap: String = "0000000000000000", eff: String = cap, nnp: String = "1") = """
        Name:	app_process64
        Umask:	0077
        Uid:	$uid	$uid	$uid	$uid
        Gid:	$gid	$gid	$gid	$gid
        Groups:	$groups 
        CapInh:	0000000000000000
        CapPrm:	$cap
        CapEff:	$eff
        CapBnd:	$cap
        CapAmb:	0000000000000000
        NoNewPrivs:	$nnp
        Seccomp:	0
    """.trimIndent()

    @Test fun theShellsRightsAndNoMore() {
        assertEquals(null, Rights.wrong(status(), true))
        assertEquals("Uid", Rights.wrong(status(uid = "0"), true))
        assertEquals("Uid", Rights.wrong(status().replace("Uid:\t2000\t2000", "Uid:\t2000\t0"), true))
        assertEquals("Gid", Rights.wrong(status(gid = "0"), true))
        assertEquals("Groups", Rights.wrong(status(groups = "0"), true))
        assertEquals("Groups", Rights.wrong(status(groups = Rights.GROUPS.joinToString(" ") + " 1000"), true))
        assertEquals("CapPrm", Rights.wrong(status(cap = "000001ffffffffff"), true))
        assertEquals("CapEff", Rights.wrong(status(eff = "0000000000000001"), true))
        assertEquals("NoNewPrivs", Rights.wrong(status(nnp = "0"), true))
    }

    /** What can't be read isn't taken for right. */
    @Test fun whatIsMissingIsWrong() {
        assertEquals("NoNewPrivs", Rights.wrong("", true))
        assertEquals("CapBnd", Rights.wrong(status().lines().filterNot { it.startsWith("CapBnd") }.joinToString("\n"), true))
        assertEquals("Uid", Rights.wrong(status().replace(Regex("Uid:.*"), "Uid:\tx"), true))
    }

    @Test fun theRootPartKeepsFilesAndSignals() {
        val kept = "%016x".format(Rights.KEPT_MASK)
        assertEquals("000000000000003f", kept)
        assertEquals(null, Rights.wrong(status(uid = "0", gid = "0", groups = "3009", cap = kept), false))
        assertEquals("CapPrm", Rights.wrong(status(uid = "0", gid = "0", groups = "3009", cap = "000001ffffffffff"), false))
        assertEquals("Uid", Rights.wrong(status(cap = kept), false))
        assertEquals("Groups", Rights.wrong(status(uid = "0", gid = "0", groups = "3009 3003", cap = kept), false))
        assertEquals("Groups", Rights.wrong(status(uid = "0", gid = "0", groups = "", cap = kept), false))
    }
}

/** Whom the helper answers (access/Helper.kt): Tandem, and nobody else, however they know of it. */
class CallerTest {
    private val me = io.github.zahakj.tandem.BuildConfig.APPLICATION_ID
    private val apps = hashMapOf(
        me to Installed(10_150, "/data/app/a/base.apk", "/data/app/a/lib/arm64", "ours"),
        "com.other" to Installed(10_151, "/data/app/b/base.apk", null, "theirs"),
        "android.own" to Installed(1000, "/system/x.apk", null, "maker"),
    )
    private fun refused(t: Tandem, uid: Int) = org.junit.Assert.assertThrows(SecurityException::class.java) { t.check(uid) }

    @Test fun onlyTandem() {
        val t = Tandem({ apps[it] })
        t.check(10_150)
        for (uid in listOf(10_151, 0, 1000, 2000, 110_150, -1)) refused(t, uid)
    }

    /** Tandem removed, and its number given to another app; or installed again by somebody else's key. */
    @Test fun notWhoComesAfterIt() {
        val t = Tandem({ apps[it] })
        val was = apps.remove(me)!!
        refused(t, 10_150)
        apps[me] = Installed(10_150, was.apk, was.programs, "somebody else's")
        refused(t, 10_150)
        apps[me] = Installed(10_177, was.apk, was.programs, "ours")
        refused(t, 10_150); refused(t, 10_177)
        // An update keeps the number and the key.
        apps[me] = Installed(10_150, "/data/app/new/base.apk", was.programs, "ours")
        t.check(10_150)
    }

    @Test fun withoutTandemThereIsNothing() {
        val t = Tandem({ null })
        assertEquals(false, t.there)
        refused(t, 10_150); refused(t, 0)
        assertEquals(false, Tandem({ Installed(10_150, "/x", null, null) }).there)
    }

    @Test fun rootTouchesOrdinaryAppsOnly() {
        val t = Tandem({ apps[it] })
        assertEquals(listOf(true, false, false, false), listOf("com.other", me, "android.own", "com.none").map { t.ordinary(it) })
        assertEquals(false, Tandem({ if (it == me) apps[me] else Installed(10_160, "/x", null, "maker", system = true) }).ordinary("com.preinstalled"))
        // By number: every app that shares it, of the same player, and only when Android says which.
        val by = mapOf(10_151 to listOf("com.other"), 10_152 to listOf("com.other", "android.own"), 10_153 to emptyList(), 1_010_151 to listOf("com.other"), 10_150 to listOf("com.other"))
        val u = Tandem({ apps[it] }, { by[it] })
        assertEquals(listOf(10_151), listOf(10_151, 10_152, 10_153, 10_154, 1_010_151, 10_150, 0, 1000).filter { u.ordinary(it) })
        assertEquals(listOf(true, true, false, false, false), listOf(10_000, 1_019_999, 1000, 2000, 99_010).map(Tandem::isApp))
    }
}

/** Pausing a game touches that game only (access/Helper.kt): what can't be told, or changes meanwhile, is left alone. */
class SignalsTest {
    private val sent = ArrayList<Pair<Int, Int>>()
    private val there = hashMapOf(1 to (0 to "0"), 50 to (10_151 to "100"), 51 to (10_151 to "101"), 60 to (1000 to "102"))
    private fun signals(look: (Int) -> Pair<Int, String>? = { there[it] }) = Signals({ it == 10_151 }, look) { p, s -> sent += p to s }

    @Test fun aGameIsPausedAndGoesOn() {
        assertEquals(2, signals().send(true, listOf(50, 51))); assertEquals(1, signals().send(false, listOf(50, 77)))
        assertEquals(listOf(50 to 19, 51 to 19, 50 to 18), sent)
    }

    @Test fun androidsOwnAreLeftOut() {
        assertEquals(1, signals().send(true, listOf(50, 60))); assertEquals(listOf(50 to 19), sent); sent.clear()
        assertEquals(null, signals().send(true, listOf(60))); assertEquals(null, signals().send(true, listOf(1))); assertEquals(null, signals().send(true, listOf(77)))
        assertEquals(emptyList<Any>(), sent)
    }

    /** Paused, running, ended, or not to be told: only the second and third go on. */
    @Test fun whoGoesOn() {
        val proc = java.nio.file.Files.createTempDirectory("proc").toFile()
        try {
            for ((p, s) in listOf("50" to "50 (a) b) T 1 2", "51" to "51 (a T) S 1 2", "1" to "1 (init) S 0 0")) java.io.File(proc, p).apply { mkdirs() }.resolve("stat").writeText(s)
            java.io.File(proc, "52").mkdirs()
            assertEquals(listOf(51, 53), listOf(50, 51, 52, 53).filter { Signals.goesOn(it, proc) })
            java.io.File(proc, "1").deleteRecursively()
            assertEquals("others are hidden", false, Signals.goesOn(53, proc))
        } finally { proc.deleteRecursively() }
    }

    /** A step may take longer the more there is to copy, and never for ever. */
    @Test fun theLimitGrowsWithTheSave() {
        val d = java.nio.file.Files.createTempDirectory("save").toFile()
        try {
            assertEquals(Helper.ROOT_LONGEST_MS, Helper.longest(listOf("age", d.path)))
            java.io.RandomAccessFile(java.io.File(d, "big"), "rw").use { it.setLength(400_000_000) }
            assertEquals(Helper.ROOT_LONGEST_MS + 100_000, Helper.longest(listOf("install", d.path, d.path + "-none", "/x", "none")))
            java.io.RandomAccessFile(java.io.File(d, "big"), "rw").use { it.setLength(400_000_000_000) }
            assertEquals(30 * 60_000L, Helper.longest(listOf("install", d.path)))
        } finally { d.deleteRecursively() }
    }

    /** Not seen is not gone. */
    @Test fun whatCantBeReadIsNotTouched() {
        assertEquals(null, signals { if (it == 51) error("hidden") else there[it] }.send(true, listOf(50, 51)))
        assertEquals(null, signals { if (it == 1) error("hidden") else null }.send(true, listOf(50)))
        assertEquals(emptyList<Any>(), sent)
    }

    @Test fun aNumberThatChangedHands() {
        // Before the pause: left alone. Just after: the other one goes on at once.
        var n = 0
        assertEquals(0, signals { if (it == 50 && ++n > 1) 1000 to "900" else there[it] }.send(true, listOf(50)))
        assertEquals(emptyList<Any>(), sent)
        n = 0
        signals { if (it == 50 && ++n > 2) 1000 to "900" else there[it] }.send(true, listOf(50))
        assertEquals(listOf(50 to 19, 50 to 18), sent)
        // Can't be told any more: taken back too.
        n = 0; sent.clear()
        assertEquals(0, signals { if (it == 50 && ++n > 2) error("hidden") else there[it] }.send(true, listOf(50)))
        assertEquals(listOf(50 to 19, 50 to 18), sent)
    }
}
