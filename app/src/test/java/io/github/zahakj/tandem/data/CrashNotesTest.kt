package io.github.zahakj.tandem.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

/** What Tandem notes when it closes by itself (CrashNotes), and what a bug report makes of it and of Android's own list. */
class CrashNotesTest {
    private lateinit var dir: File
    private lateinit var file: File
    private var now = 1_766_000_000_000L

    @Before fun setUp() { dir = Files.createTempDirectory("notes").toFile(); file = File(dir, "crashes.txt") }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun notes(f: File = file) = CrashNotes(f, "9.9.9 (99)") { now++ }
    private val me = Thread.currentThread()

    @Test fun aCrashIsKeptWithWhatWhereAndWhen() {
        notes().note(me, IllegalStateException("outer\nsecond line", java.io.IOException("inner ü")))
        val n = CrashNotes.read(file).single()
        assertEquals(1_766_000_000_000L, n.time)
        assertTrue(n.text, n.text.startsWith("Tandem 9.9.9 (99), thread ${me.name}, memory "))
        assertTrue(n.text.contains("java.lang.IllegalStateException: outer\n  at io.github.zahakj.tandem.data.CrashNotesTest."))
        assertFalse(n.text.contains("second line"))
        assertTrue(n.text.contains("Caused by: java.io.IOException: inner ü\n"))
        assertTrue(Regex("""CrashNotesTest\.\S+\(CrashNotesTest\.kt:\d+\)""").containsMatchIn(n.text))
    }

    @Test fun onlyTheLastFewStayAndTheFileStaysSmall() {
        for (i in 1..8) CrashNotes(file, "1") { now++ }.note(me, RuntimeException("number $i " + "x".repeat(100_000)))
        val all = CrashNotes.read(file)
        assertEquals(listOf(8, 7, 6), all.map { Regex("number (\\d)").find(it.text)!!.groupValues[1].toInt() })
        assertEquals((CrashNotes.SLOTS * CrashNotes.SLOT).toLong(), file.length())
    }

    @Test fun theEarlierHandlerAlwaysHearsOfIt() {
        val heard = ArrayList<Throwable>()
        val earlier = Thread.UncaughtExceptionHandler { _, e -> heard += e }
        val plain = RuntimeException("x")
        notes().handler(earlier).uncaughtException(me, plain)
        // Nowhere to write, and an exception that breaks when it is asked anything.
        val bad = object : RuntimeException() {
            override val message: String get() = throw OutOfMemoryError()
            override fun getStackTrace(): Array<StackTraceElement> = throw IllegalStateException()
        }
        notes(File(dir, "no/such/folder/x")).handler(earlier).uncaughtException(me, plain)
        notes().handler(earlier).uncaughtException(me, bad)
        notes().handler(null).uncaughtException(me, plain)
        assertEquals(3, heard.size)
        assertSame(plain, heard[0]); assertSame(bad, heard[2])
        // What could be said of the bad one is there.
        assertTrue(CrashNotes.read(file).any { "CrashNotesTest" in it.text && "memory" in it.text })
    }

    @Test fun causesInACircleAndDeepOnesEnd() {
        val a = RuntimeException("a"); val b = RuntimeException("b", a); a.initCause(b)
        notes().note(me, a)
        fun deep(n: Int): Int = if (n < 0) 0 else 1 + deep(n + 1)
        val e = runCatching { deep(0) }.exceptionOrNull()!!
        notes().note(me, e)
        assertEquals(2, CrashNotes.read(file).size)
        assertTrue(CrashNotes.read(file)[0].text.contains("StackOverflowError"))
    }

    @Test fun aNoteAsksForNextToNoMemory() {
        val n = notes()
        val e = OutOfMemoryError("Failed to allocate")
        n.note(me, e)
        val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val count = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        val from = count.invoke(bean, me.id) as Long
        n.note(me, e)
        val made = (count.invoke(bean, me.id) as Long) - from
        assertTrue("$made bytes", made < 64 * 1024)
    }

    @Test fun aBrokenFileIsNoTrouble() {
        assertTrue(CrashNotes.read(file).isEmpty())
        file.writeText("nonsense")
        assertTrue(CrashNotes.read(file).isEmpty())
        notes().note(me, RuntimeException("after"))
        assertEquals(1, CrashNotes.read(file).size)
    }

    private val redactor = Redactor(safeNames = listOf("ps2"), games = listOf("ps2/Moon Hop.iso"), titles = listOf("Moon Hop"))

    /** Right after a crash the library may not be read yet, and a game may be gone since. */
    @Test fun aGameNoLongerListedIsNotNamedEither() {
        val meta = mapOf("ps2/Moon Hop (USA).iso" to GameMeta(), "ps2/x1.iso" to GameMeta(title = "Kite Bay"))
        val r = Redactor(titles = Redactor.names(meta))
        assertEquals("a.B: no picture for <game> and <game>", r.crash("a.B: no picture for Moon Hop and Kite Bay"))
        assertEquals("a.B: <game> is odd", r.crash("a.B: Moon Hop (USA) is odd"))
        // Cut off in the middle of a name.
        assertEquals("a.B: no \"icon.png\" for \"<text>", r.crash("a.B: no \"icon.png\" for \"Kite B"))
    }

    /** Names Tandem doesn't know, between quotes: each quote belongs to its own partner. */
    @Test fun quotesAreTakenInPairs() {
        val r = Redactor()
        assertEquals("a.B: no \"icon.png\" for \"<text>\"", r.crash("a.B: no \"icon.png\" for \"Kite Bay\""))
        assertEquals("a.B: can't open \"<text>\" or '<text>'", r.crash("a.B: can't open \"Kite Bay\" or 'Moon's Hop'"))
        assertEquals("a.B: “<text>” isn't 'here'", r.crash("a.B: “Kite Bay” isn't 'here'"))
        assertEquals("a.B: 'it' and '<text>", r.crash("a.B: 'it' and 'Kite B"))
        assertEquals("a.B: '<text>'", r.crash("a.B: 'Players' Kite Bay'"))
        assertEquals("a.B: '<text>'", r.crash("a.B: 'L'été de Kite'"))
        assertEquals("a.B: \"<text>\"", r.crash("a.B: \"<game> and Kite Bay by <game>\""))
    }

    @Test fun theReportNamesNothing() {
        notes().note(me, IllegalArgumentException("Key \"/storage/emulated/0/ROMs/downloaded_media/ps2/icon/Moon Hop.jpg\" was already used"))
        notes().note(me, RuntimeException("Moon Hop broke at http://192.168.1.4/x?token=abc for sam@example.com"))
        val exits = listOf(
            Exit(now, "Tandem", Exit.CRASH, 0, 100, 210, 400, "crash of Moon Hop"),
            Exit(now, ":monitor", 12, 0, 100, 1, 2, "depends on provider com.example.secret.app/.Files in dying proc com.secretapp"),
            Exit(now, "Tandem", 3, 9, 400, 1, 2, null),
        )
        val t = CrashReport.text(CrashNotes.read(file), exits, redactor) { "then" }
        for (w in listOf("Moon Hop", "192.168", "abc", "sam@", "com.example", "secretapp")) assertFalse("$w in\n$t", t.contains(w))
        assertTrue(t, t.contains("icon/<name>.jpg\" was already used"))
        assertTrue(t.contains("then  Tandem: crash (4), status 0, importance 100, 210 MB (400 MB resident), crash of <game>"))
        assertTrue(t.contains("then  Tandem: low memory (3), status 9"))
        assertTrue(CrashReport.text(emptyList(), null, redactor) { "" }.contains("Android gave no answer"))
    }

    /** A made-up key Tandem knows, in an address that doesn't say it is one, wherever the message ends: no part of it is left. */
    @Test fun noPartOfAKeyIsLeftWhereAMessageIsCut() {
        val key = "madeUpKey" + "Qz7".repeat(4)
        val r = Redactor(secrets = listOf(key))
        fun clean(what: String, t: String) = assertFalse("$what:\n$t", t.contains("madeU"))
        for (before in (200..245) + (440..485)) {
            val address = "https://x.example/"
            val words = "no answer from ".padEnd(before - address.length - 1, 'o') + " " + address + key + "/list and more".repeat(30)
            file.delete()
            notes().note(me, RuntimeException(words))
            val t = CrashReport.text(CrashNotes.read(file), listOf(Exit(now, "Tandem", 13, 0, 100, 1, 2, words)), r) { "then" }
            clean("shown, $before", t)
            assertTrue(t, t.contains("RuntimeException: no answer from "))
            // In Tandem's own file it is whole, as something to clean, or not there.
            assertTrue("kept, $before", file.readText().let { "madeU" !in it || key in it })
            // As a build before wrote it: cut at 240 letters, whatever was there.
            clean("an older note, $before", CrashReport.text(listOf(CrashNotes.Note(1, "Tandem 1, thread main\na.B: ${words.take(240)}\n  at a.b.C.d(C.kt:1)")), emptyList(), r) { "then" })
        }
        // And one that ends with its place in the file, in both: many causes with long words.
        for (more in 0..60) {
            file.delete()
            var e = RuntimeException("x")
            for (i in 1..4) e = RuntimeException("w".repeat(more) + " https://x.example/$key/".repeat(12), e)
            notes().note(me, e)
            clean("full, $more", CrashReport.text(CrashNotes.read(file), emptyList(), r) { "then" })
            file.writeText(("1766000000000\nTandem 1, thread main\n" + "  at a.b.C.d(C.kt:1)\n".repeat(170) + "a.B: " + "w".repeat(more) + " https://x.example/$key/".repeat(12)).take(CrashNotes.SLOT))
            clean("an older full note, $more", CrashReport.text(CrashNotes.read(file), emptyList(), r) { "then" })
        }
        // What fits is whole, and a cut says so.
        fun shown(line: String) = CrashReport.text(listOf(CrashNotes.Note(1, line)), emptyList(), r) { "then" }.lines()[3]
        assertEquals("a.B: a b", shown("a.B: a b"))
        assertEquals("a.B: " + "word ".repeat(48) + "...", shown("a.B: " + "word ".repeat(60)))
    }

    @Test fun aFreezeSaysWhereTheMainThreadStood() {
        val trace = """
            ----- pid 5 at 2026 -----
            "Signal Catcher" daemon prio=10
              at nowhere(Native method)

            "main" prio=5 tid=1 Blocked
              | group="main" sCount=1
              native: #00 pc 000000000009c1a4  /apex/com.android.runtime/lib64/bionic/libc.so (__epoll_pwait+20)
              native: #01 pc 00000000000170d8  /data/app/~~aa==/x/base.apk!libutils.so (android::Looper::pollInner(int)+184) (BuildId: 0011)
              at io.github.zahakj.tandem.data.Store.updateAll(Store.kt:300)
              - waiting to lock <0x0a> (a java.lang.Object) held by thread 12

            "other" prio=5
              at elsewhere(Native method)
        """.trimIndent()
        val f = Exit.mainThread(trace.lineSequence())
        assertEquals("  #00 libc.so __epoll_pwait+20", f[0])
        assertTrue(f[1], f[1].startsWith("  #01 libutils.so"))
        assertEquals("  at io.github.zahakj.tandem.data.Store.updateAll(Store.kt:300)", f[2])
        assertEquals(4, f.size)
        assertTrue(Exit.mainThread(emptySequence()).isEmpty())
    }

    // A tombstone, made here as Android's format has it.
    private fun varint(n: Long) = ByteArrayOutputStream().also { o -> var x = n; while (x >= 128) { o.write((x and 127 or 128).toInt()); x = x ushr 7 }; o.write(x.toInt()) }.toByteArray()
    private fun num(field: Int, n: Long) = varint((field.toLong() shl 3)) + varint(n)
    private fun sub(field: Int, b: ByteArray) = varint((field.toLong() shl 3) or 2) + varint(b.size.toLong()) + b

    @Test fun aNativeCrashSaysItsFunctionsAndNothingElse() {
        fun frame(fn: String, lib: String) = sub(4, num(1, 0xabc) + num(2, 5) + sub(4, fn.toByteArray()) + num(5, 12) + sub(6, lib.toByteArray()))
        fun thread(id: Long, f: ByteArray) = sub(16, num(1, id) + sub(2, num(1, id) + sub(2, "main".toByteArray()) + f + sub(5, "Moon Hop in memory".toByteArray())))
        val b = sub(2, "fingerprint".toByteArray()) + num(5, 40) + num(6, 42) + sub(14, "abort Moon Hop".toByteArray()) +
            thread(41, frame("wrong", "/a/libx.so")) + thread(42, frame("decode", "/system/lib64/libhwui.so") + frame("", "/data/app/~~a/base.apk!libgame.so"))
        assertEquals(listOf("  #00 libhwui.so decode+12", "  #01 libgame.so abc"), Exit.tombstone(b))
        assertTrue(Exit.tombstone(ByteArray(0)).isEmpty())
    }
}
