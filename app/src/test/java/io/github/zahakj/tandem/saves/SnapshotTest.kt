package io.github.zahakj.tandem.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotTest {
    private fun f(path: String, body: String) = SaveFile(path, body.length.toLong(), Hashes.sha(body))

    @Test fun theHashIsOfContentWhateverTheOrder() {
        val a = Snapshot("test.plain", listOf(f("user/a", "one"), f("user/b/c", "two"), f("device", "three")))
        val b = Snapshot("test.plain", listOf(f("device", "three"), f("user/b/c", "two"), f("user/a", "one")))
        assertEquals(a.hash, b.hash)
        assertNotEquals(a.hash, Snapshot("test.other", a.files).hash)
        assertNotEquals(a.hash, Snapshot("test.plain", a.files.dropLast(1)).hash)
        assertNotEquals(a.hash, Snapshot("test.plain", listOf(f("user/a", "one!"), f("user/b/c", "two"), f("device", "three"))).hash)
        assertNotEquals(a.hash, Snapshot("test.plain", listOf(f("user/A2", "one"), f("user/b/c", "two"), f("device", "three"))).hash)
        assertTrue(Hashes.isSha(a.hash))
    }

    @Test fun emptyIsNoFilesOrNothingInThem() {
        assertTrue(Snapshot("test.plain", emptyList()).empty)
        assertTrue(Snapshot("test.plain", listOf(f("user/a", ""), f("user/b", ""))).empty)
        assertFalse(Snapshot("test.plain", listOf(f("user/a", ""), f("user/b", "x"))).empty)
    }

    @Test fun unsafePathsAndCaseTwinsAreRefused() {
        for (bad in listOf("../a", "/a", "a/../b", "a//b", "", "a\\b", "con", "a/nul.txt", "a\nb", "a/ b", "a/b.", "a:b")) {
            assertTrue(bad, runCatching { Snapshot("test.plain", listOf(f(bad, "x"))) }.exceptionOrNull() is SaveDamaged)
        }
        assertTrue(runCatching { Snapshot("test.plain", listOf(f("user/a", "x"), f("user/A", "y"))) }.exceptionOrNull() is SaveDamaged)
        assertTrue(runCatching { Snapshot("test.plain", listOf(f("user/a", "x"), f("User/b", "y"), f("user", "z"))) }.exceptionOrNull() is SaveDamaged)
        assertTrue(runCatching { Snapshot("Bad Kind", emptyList()) }.exceptionOrNull() is SaveDamaged)
        assertNull(Snapshot.problem(listOf(f("user/a", "x"), f("user/b", "y"))))
    }

    @Test fun aDescriptionReadsBackOnlyAsItself() {
        val s = Snapshot("test.plain", listOf(f("user/a b", "one"), f("device", "three")))
        val v = Version(s, "aaaaaaaa", "My Thor", 1234)
        val back = Version.parse(v.text(), s.hash)
        assertEquals(s.hash, back.snapshot.hash); assertEquals("My Thor", back.deviceName); assertEquals(1234, back.time); assertEquals("aaaaaaaa", back.device)
        assertEquals(s.files, back.snapshot.files)
        fun bad(text: String, hash: String = s.hash) = assertTrue(text.take(30), runCatching { Version.parse(text, hash) }.exceptionOrNull() is SaveDamaged)
        bad(v.text(), "0".repeat(64))
        bad(v.text().dropLast(5))
        bad(v.text().replace("user/a b", "user/../x"))
        bad(v.text().replace("tandem-save 1", "tandem-save 2"))
        bad(v.text() + "file ${Hashes.sha("x")} 1 user/z\n")
        bad("")
    }

    @Test fun aClaimIsItsNameAndItsBody() {
        val body = Claim.body("aaaaaaaa", "1".repeat(64), listOf("2".repeat(16)), "n1")
        val c = Claim(7, Claim.id(body), "aaaaaaaa", "1".repeat(64), listOf("2".repeat(16)))
        assertEquals(c, Claim.parse(c.name))
        assertEquals(c.name, c.name.lowercase())
        assertTrue(Claim.checks(c, body))
        assertFalse(Claim.checks(c, ""))
        assertFalse(Claim.checks(c, body.dropLast(3)))
        assertFalse(Claim.checks(c.copy(hash = "3".repeat(64)), body))
        assertFalse(Claim.checks(c, Claim.body("aaaaaaaa", "1".repeat(64), emptyList(), "n1")))
        for (bad in listOf("", "x", c.name + ".part", c.name.uppercase().replace("A", "G"), "7-${c.id}-aaaaaaaa-${c.hash}", c.name + "-zz")) assertNull(bad, Claim.parse(bad))
        val heads = View(listOf(c, c.copy(order = 8, id = "4".repeat(16), after = listOf(c.id)), c.copy(order = 3, id = "5".repeat(16), after = emptyList()))).heads
        assertEquals(listOf("4".repeat(16), "5".repeat(16)), heads.map { it.id })
    }

    @Test fun accountIdsInPathsAreMappedNotCopied() {
        val a = AccountMap(mapOf("account" to "ABCDEF0123456789"))
        val b = AccountMap(mapOf("account" to "1111222233334444"))
        assertEquals("@account/slot/x.bin", a.out("abcdef0123456789/slot/x.bin"))
        assertEquals("1111222233334444/slot/x.bin", b.back(a.out("ABCDEF0123456789/slot/x.bin")))
        assertEquals("plain/x.bin", a.out("plain/x.bin"))
        assertEquals(Refusal.NoAccount, (runCatching { AccountMap().back("@account/x") }.exceptionOrNull() as SaveRefusal).why)
        assertEquals(Refusal.UnsafeNames, (runCatching { a.out("@account/x") }.exceptionOrNull() as SaveRefusal).why)
    }
}
