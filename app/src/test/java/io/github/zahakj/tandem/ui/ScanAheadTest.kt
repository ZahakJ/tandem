package io.github.zahakj.tandem.ui

import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** What the start reads ahead (LibraryScan.prefetch) is waited for once: read that never ends holds up one scan, not all. */
class ScanAheadTest {
    private fun field(name: String) = LibraryScan::class.java.getDeclaredField(name).apply { isAccessible = true }
    private fun ahead(t: FutureTask<*>?) = field("early").set(LibraryScan, t)

    @After fun nothingAhead() { ahead(null); field("awaited").set(LibraryScan, null) }

    @Test fun aReadThatNeverEndsHoldsUpOneScanAlone() = runBlocking<Unit> {
        val end = CountDownLatch(1)
        val task = FutureTask { end.await(30, TimeUnit.SECONDS); emptyList<Any>() to emptyList<Any>() }
        ahead(task)
        Thread(task).start()
        try {
            val first = launch(start = CoroutineStart.UNDISPATCHED) { LibraryScan.takeEarly() }
            // The runner gives that one up and starts another, and one more after it.
            assertNull(withTimeout(5_000) { LibraryScan.takeEarly() })
            assertNull(withTimeout(5_000) { LibraryScan.takeEarly() })
            end.countDown()
            first.join()
        } finally { end.countDown() }
    }

    /** The one given up comes back at last: what was read ahead since, and who waits for that, stay as they are. */
    @Test fun aLateReadTakesNothingFromTheNextOne() = runBlocking<Unit> {
        val end = CountDownLatch(1); val nextEnd = CountDownLatch(1)
        val late = FutureTask { end.await(30, TimeUnit.SECONDS); emptyList<Any>() to emptyList<Any>() }
        val next = FutureTask { nextEnd.await(30, TimeUnit.SECONDS); emptyList<Any>() to emptyList<Any>() }
        Thread(late).start(); Thread(next).start()
        try {
            ahead(late)
            val first = async(start = CoroutineStart.UNDISPATCHED) { LibraryScan.takeEarly() }
            assertNull(LibraryScan.takeEarly())
            ahead(next)
            val second = async(start = CoroutineStart.UNDISPATCHED) { LibraryScan.takeEarly() }
            end.countDown()
            assertNull("what came late is not used", withTimeout(5_000) { first.await() })
            assertSame("still read ahead", next, field("early").get(LibraryScan))
            assertSame("still waited for", next, field("awaited").get(LibraryScan))
            nextEnd.countDown()
            assertNotNull(withTimeout(5_000) { second.await() })
            assertNull(field("early").get(LibraryScan)); assertNull(field("awaited").get(LibraryScan))
        } finally { end.countDown(); nextEnd.countDown() }
    }

    @Test fun oneThatEndsIsTakenOnce() = runBlocking<Unit> {
        ahead(FutureTask { emptyList<Any>() to emptyList<Any>() }.apply { run() })
        assertEquals(false, LibraryScan.takeEarly()!!.third)
        assertNull(LibraryScan.takeEarly())
    }
}
