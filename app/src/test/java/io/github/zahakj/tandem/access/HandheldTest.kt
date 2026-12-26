package io.github.zahakj.tandem.access

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.access.Handheld.State
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** The handheld's own device access with a stand-in for the maker's service (access/Handheld.kt, MakerService.kt). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HandheldTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val lines = ArrayList<String>()
    private val held = CountDownLatch(1)

    @Before fun start() {
        ctx.applicationInfo.nativeLibraryDir = "/data/app/~~a==/${ctx.packageName}-b==/lib/arm64"
        Handheld.reset(); Access.reset()
        java.io.File(ctx.noBackupFilesDir, "device-access").delete()
        Handheld.takeMs = 600; Handheld.built = { true }
    }
    @After fun stop() { held.countDown(); Handheld.reset(); Access.reset() }

    /** A helper that only says hello. */
    private class Stand : Binder() {
        var gone: IBinder.DeathRecipient? = null
        @Volatile var ended = false
        override fun linkToDeath(r: IBinder.DeathRecipient, flags: Int) { gone = r }
        override fun isBinderAlive() = !ended
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean { if (code == Wire.END) ended = true; reply?.writeNoException(); return true }
        fun die() { ended = true; gone?.binderDied() }
    }

    private fun service(answer: (String) -> Boolean) = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            val words = data.createStringArray()!!
            assertEquals(0, code); assertEquals(2, words.size)
            synchronized(lines) { lines += words[0] }
            return answer(words[0])
        }
    }
    private fun maker(b: IBinder?) { Handheld.maker = MakerService({ b }, answerMs = 400) }
    private fun token(line: String) = Regex("libaccess\\.so [sr] \\d+ ([0-9a-f]+) ").find(line)!!.groupValues[1]
    private fun by(line: String) = if ("libaccess.so s " in line) 2000 else 0
    /** Starts [helpers] as a real service would: a moment later, from elsewhere. */
    private fun good(made: MutableList<Stand> = ArrayList()) = service { l -> thread { val h = Stand(); made += h; Handheld.take(by(l), token(l), h) }; true }

    @Test fun nothingHappensUntilItIsTurnedOn() {
        maker(good())
        Access.init(ctx); Shell.ready(); Shell.run("ps", "-A", "-o", "PID,NAME"); Access.rootHelper()
        Thread.sleep(200)
        assertEquals(emptyList<String>(), lines)
        assertNull(Access.way(ctx))
        // Whoever uses Shizuku stays with it, and still nothing is asked of the handheld.
        Access.choose(ctx, Access.Way.Shizuku); Access.init(ctx); Shell.ready(); Thread.sleep(200)
        assertEquals(emptyList<String>(), lines)
    }

    @Test fun turnedOnItComesUpAndBackByItself() {
        val made = ArrayList<Stand>(); maker(good(made))
        assertTrue(Access.turnOn(ctx))
        assertEquals(State.On, Handheld.state); assertTrue(Shell.ready()); assertTrue(Shell.root())
        assertEquals(1, lines.size); assertTrue(lines[0], "libaccess.so s " in lines[0])
        // Tandem's process starts again (after an update, or the handheld's restart): the choice is there.
        Handheld.reset(); Handheld.takeMs = 600; maker(good(made)); Access.reset()
        Access.init(ctx)
        val until = System.nanoTime() + 3_000_000_000; while (Handheld.state != State.On && System.nanoTime() < until) Thread.sleep(20)
        assertEquals(State.On, Handheld.state)
        assertNotEquals("each start has a token of its own", token(lines[0]), token(lines[1]))
    }

    @Test fun turnedOffItEndsAtOnce() {
        val made = ArrayList<Stand>(); maker(good(made))
        Access.turnOn(ctx); assertEquals(State.On, Handheld.state)
        var told = 0; Handheld.watches += { told++ }
        Access.choose(ctx, Access.Way.Off)
        assertFalse(Shell.ready()); assertEquals(State.Off, Handheld.state)
        val until = System.nanoTime() + 2_000_000_000; while (!made[0].ended && System.nanoTime() < until) Thread.sleep(10)
        assertTrue(made[0].ended); assertEquals("a watch over a game ends too", 1, told)
        // Off is off: root isn't asked for either.
        assertFalse(Access.maySu()); assertNull(Shell.run("ps", "-A", "-o", "PID,NAME"))
        assertEquals(1, lines.size)
    }

    /** What Tandem changed is put back while there is still a way to, and a wait for it has an end. */
    @Test fun leavingPutsThingsBackFirst() {
        val made = ArrayList<Stand>(); maker(good(made)); Access.turnOn(ctx)
        val before = Access.farewell
        val go = CountDownLatch(1); var upThen = false
        try {
            Access.farewell = { upThen = Shell.ready() && !made[0].ended; go.await(5, TimeUnit.SECONDS) }
            Access.leave(ctx, Access.Way.Off)
            assertEquals(Access.Way.Off, Access.leaving); assertTrue("not off before that is done", Access.handheld(ctx))
            go.countDown()
            val until = System.nanoTime() + 3_000_000_000; while (Access.leaving != null && System.nanoTime() < until) Thread.sleep(10)
            assertTrue(upThen); assertTrue(Access.off(ctx)); assertFalse(Shell.ready())
        } finally { Access.farewell = before }
    }

    @Test fun aServiceThatHangsIsLeftAlone() {
        maker(service { held.await(5, TimeUnit.SECONDS); true })
        val t = System.nanoTime()
        assertFalse(Access.turnOn(ctx))
        assertTrue("waited too long", System.nanoTime() - t < 2_000_000_000)
        assertEquals(State.Silent, Handheld.state)
        // Asked once; every further wish is answered at once, without asking again.
        Shell.ready(); Access.turnOn(ctx); Access.init(ctx); Thread.sleep(200)
        assertEquals(1, lines.size); assertEquals(State.Silent, Handheld.state)
    }

    /** Only slow, as when the handheld has just started: once it did answer, it is asked again. */
    @Test fun aServiceThatAnswersLate() {
        val first = java.util.concurrent.atomic.AtomicBoolean(true)
        maker(service { l -> if (first.getAndSet(false)) { held.await(5, TimeUnit.SECONDS); true } else { thread { Handheld.take(by(l), token(l), Stand()) }; true } })
        assertFalse(Access.turnOn(ctx)); assertEquals(State.Silent, Handheld.state)
        held.countDown(); Thread.sleep(200)
        Shell.ready()
        val until = System.nanoTime() + 2_000_000_000; while (Handheld.state != State.On && System.nanoTime() < until) Thread.sleep(10)
        assertEquals(State.On, Handheld.state); assertEquals(2, lines.size)
    }

    @Test fun aServiceThatRefusesDiesOrIsGone() {
        for (b in listOf(service { throw SecurityException("no") }, service { false }, service { throw IllegalStateException("died") }, null)) {
            Handheld.reset(); Handheld.takeMs = 200; maker(b)
            assertFalse(Access.turnOn(ctx)); assertEquals(State.Refused, Handheld.state); assertFalse(Shell.ready())
        }
    }

    /** It says it did it, whatever it answers, but no helper comes: that alone counts. */
    @Test fun aServiceThatAnswersRubbish() {
        maker(service { true })
        assertFalse(Access.turnOn(ctx)); assertEquals(State.Refused, Handheld.state)
    }

    /** The service does as it is asked, but the system won't let the program run, as one with stricter rules may. */
    @Test fun aProgramThatMayNotRun() {
        val dir = java.nio.file.Files.createTempDirectory("lib").toFile(); val program = java.io.File(dir, "libaccess.so").apply { writeText("#!/bin/sh\necho ran\n"); setExecutable(false, false) }
        val ends = ArrayList<Int>()
        try {
            maker(service { l ->
                // Without the last &, which would keep how it ended to itself.
                val line = l.replace(Regex("\\S*libaccess\\.so"), program.path).removeSuffix("&")
                assertTrue(line, program.path in line)
                ends += ProcessBuilder("sh", "-c", line).redirectErrorStream(true).redirectOutput(java.io.File(dir, "said")).start().waitFor(); true
            })
            assertFalse(Access.turnOn(ctx))
            assertEquals("not allowed to run", listOf(126), ends)
            assertEquals(State.Refused, Handheld.state); assertFalse(Shell.ready()); assertNull(Access.rootHelper())
            assertEquals("Not available", ctx.getString(io.github.zahakj.tandem.ui.standing(Handheld.state)!!))
            assertTrue("Shizuku works instead" in ctx.getString(io.github.zahakj.tandem.ui.trouble(Handheld.state)!!))
            // Tandem tries again by itself, which doesn't show: the row doesn't go back and forth.
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1_600)); val before = lines.size
            val seen = HashSet<State>(); Shell.ready()
            val end = System.nanoTime() + 1_500_000_000; while (System.nanoTime() < end) { seen += Handheld.state; Shell.ready(); Thread.sleep(5) }
            assertEquals("tried once more", before + 1, lines.size); assertEquals(setOf(State.Refused), seen)
            // Shizuku can be chosen from there, and the handheld is asked nothing more.
            val asked = lines.size
            Access.leave(ctx, Access.Way.Shizuku)
            val until = System.nanoTime() + 3_000_000_000; while (Access.way(ctx) != Access.Way.Shizuku && System.nanoTime() < until) Thread.sleep(10)
            assertEquals(Access.Way.Shizuku, Access.way(ctx)); Shell.ready(); Thread.sleep(200)
            assertEquals(asked, lines.size)
        } finally { dir.deleteRecursively() }
    }

    /** Only the root part may not run: the rest goes on, and what needs root is told no. */
    @Test fun aRootPartThatMayNotRun() {
        maker(service { l -> if ("libaccess.so s " in l) thread { Handheld.take(2000, token(l), Stand()) }; true })
        assertTrue(Access.turnOn(ctx))
        assertNull(Access.rootHelper()); assertEquals(State.On, Handheld.state); assertTrue(Shell.ready())
    }

    /** A helper Tandem didn't ask for, or that isn't what it should be, is turned away. */
    @Test fun onlyTheHelperOfThisStartIsTaken() {
        val took = ArrayList<Pair<String, Boolean>>()
        fun offer(name: String, by: Int, token: String?, b: IBinder? = Stand()) { took += name to Handheld.take(by, token, b) }
        offer("nobody asked", 2000, "00")
        maker(service { l -> thread {
            val t = token(l)
            offer("another app", 10_123, t); offer("root for the shell's", 0, t); offer("another token", 2000, t.reversed() + "0"); offer("no token", 2000, null); offer("nothing", 2000, t, null)
            offer("the one", 2000, t); offer("a second", 2000, t)
        }; true })
        assertTrue(Access.turnOn(ctx))
        Thread.sleep(100)
        offer("the token again, later", 2000, token(lines[0]))
        assertEquals(listOf("the one"), took.filter { it.second }.map { it.first })
        assertEquals(9, took.size)
    }

    /** It couldn't confirm its rights and ended: told at once, not after the whole wait. */
    @Test fun aHelperThatKeptARightIsNotUsed() {
        Handheld.takeMs = 5_000
        maker(service { l -> thread { Handheld.failed(token(l), "Groups") }; true })
        val t = System.nanoTime()
        assertFalse(Access.turnOn(ctx)); assertEquals(State.Refused, Handheld.state)
        assertTrue(System.nanoTime() - t < 2_000_000_000)
    }

    /** One that keeps ending isn't started for ever. */
    @Test fun aHelperThatKeepsEnding() {
        val made = ArrayList<Stand>(); maker(good(made))
        Access.turnOn(ctx)
        made[0].die()
        for (i in 1..8) { Handheld.wake(ctx); Thread.sleep(200); made.last().die(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1_600)) }
        assertEquals("once by the player, four times by itself", 5, lines.size)
        assertEquals(State.Refused, Handheld.state); assertFalse(Shell.ready())
    }

    /** One that ended because nothing needed it: access is on all the while, and the next need has a new one. */
    @Test fun aHelperThatRests() {
        val made = ArrayList<Stand>(); maker(good(made)); Access.turnOn(ctx)
        val ups = java.util.concurrent.atomic.AtomicInteger(); Handheld.whenUp { ups.incrementAndGet() }; Thread.sleep(100)
        made[0].die(); Thread.sleep(200)
        assertEquals(State.On, Handheld.state); assertTrue(Shell.ready()); assertTrue(Shell.root())
        assertEquals("asking whether it could, or resting, starts nothing", 1, lines.size)
        Thread.sleep(1_500)
        // Several need it at once: they wait for the one that is started.
        val got = java.util.Collections.synchronizedList(ArrayList<IBinder?>())
        List(6) { thread { got += Access.helper()?.binder } }.forEach { it.join() }
        assertEquals(2, lines.size); assertEquals(List(6) { made[1] as IBinder? }, got.toList())
        assertEquals("nothing that waits for access to be turned on hears of it", 1, ups.get())
        assertEquals(State.On, Handheld.state)
    }

    /** It ended just as it was called, which nobody has been told: the call is made to the next one. */
    @Test fun aCallAsItGoesToRest() {
        val made = ArrayList<Going>()
        maker(service { l -> thread { val h = Going(); made += h; Handheld.take(by(l), token(l), h) }; true })
        Access.turnOn(ctx); val input = Access.service("input")!!
        Thread.sleep(1_600); made[0].over = true
        val data = Parcel.obtain(); val reply = Parcel.obtain()
        assertTrue(input.transact(7, data, reply, 0))
        assertEquals(2, lines.size); assertEquals(1, made[1].calls)
        assertTrue("and stays with that one", input.transact(7, data, reply, 0)); assertEquals(2, made[1].calls); assertEquals(2, lines.size)
    }

    private class Going : Binder() {
        @Volatile var over = false
        var calls = 0
        override fun linkToDeath(r: IBinder.DeathRecipient, flags: Int) {}
        override fun isBinderAlive() = !over
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (over) throw android.os.DeadObjectException()
            if (code == Wire.CALL) calls++
            reply?.writeNoException(); return true
        }
    }

    /** Warmed up ahead of need, and only where it is on. */
    @Test fun startedAhead() {
        val made = ArrayList<Stand>(); maker(good(made))
        Access.ahead(); Thread.sleep(200); assertEquals(0, lines.size)
        Access.turnOn(ctx); made[0].die(); Thread.sleep(1_600)
        Access.ahead(); Access.ahead(); Thread.sleep(400)
        assertEquals(2, lines.size); assertTrue(Handheld.link() != null)
        Access.choose(ctx, Access.Way.Off); Access.ahead(); Thread.sleep(200); assertEquals(2, lines.size)
    }

    /** The provider answers nobody but the shell, root and Tandem itself, even past the manifest's permission. */
    @Test fun theProviderKnowsItsCallers() {
        maker(good()); Access.turnOn(ctx)
        val p = org.robolectric.Robolectric.setupContentProvider(AccessProvider::class.java, ctx.packageName + AccessProvider.AUTHORITY)
        try {
            ShadowBinder.setCallingUid(10_123)
            assertNull(p.call(Wire.GET, Wire.SHELL, null))
            assertEquals(0, p.call(Wire.HERE, null, Wire.bundle { putString(Wire.X_TOKEN, token(lines[0])); putBinder(Wire.X_BINDER, Stand()) })!!.getInt("ok"))
            assertNull(p.call("anything", null, null))
        } finally { ShadowBinder.reset() }
        assertTrue(p.call(Wire.GET, Wire.SHELL, null)!!.getBinder(Wire.X_BINDER) != null)
    }
}
