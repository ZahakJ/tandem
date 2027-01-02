package io.github.zahakj.tandem

import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import java.util.concurrent.Executors

/**
 * Gives memory back once the home rests. Android keeps the pages a Java heap grew into for as long as its app is in
 * front, whether anything is left in them or not: after a start or a long look through the library that was tens of
 * megabytes of nothing. A collection returns them; it runs beside the app's own threads, when nobody has pressed or
 * touched anything for [QUIET_MS] and enough was handed out since the last one to be worth it. What was still loading by
 * then leaves its rubbish later: while the home rests it looks again, half as often each time. Behind a game Android does
 * this by itself.
 */
object MemoryRest {
    const val QUIET_MS = 6_000L
    /** Less than this handed out since the last time isn't worth a collection. */
    const val WORTH = 6L * 1024 * 1024
    /** The looks while it goes on resting: the first after this, then twice as long each time, up to [SELDOM_MS]. */
    const val AGAIN_MS = 15_000L
    const val SELDOM_MS = 480_000L
    /** After this long at rest the pictures kept in case they are wanted again are halved. */
    const val PICTURES_MS = 45_000L
    /** With this much in new pictures since the last collection, a pause of [PAUSE_MS] is rest enough. */
    const val MANY = 64L * 1024 * 1024
    const val PAUSE_MS = 800L

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val worker by lazy {
        Executors.newSingleThreadExecutor { r -> Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "tandem-memory-rest").apply { isDaemon = true } }
    }
    private var last = 0L
    private var halved = false
    private var waiting = false
    private var again = AGAIN_MS
    @Volatile private var after = 0L

    /** A key, a touch, a stick: the home isn't at rest. Main thread, on every event: one check waits, never one for each. */
    fun touched() {
        last = SystemClock.uptimeMillis()
        halved = false
        if (again != AGAIN_MS) { again = AGAIN_MS; main.removeCallbacks(check); waiting = false }
        checkIn(QUIET_MS)
    }

    private val pictures = java.util.concurrent.atomic.AtomicLong()
    private var pausing = false

    /**
     * A picture of [bytes] was read from its file. Pictures lie in graphics memory, which a collection of the small Java
     * heap doesn't look at: browsing fast, the ones long gone from the screen came to 100 to 250 MB before Android's own
     * next one. Any thread.
     */
    fun picture(bytes: Long) {
        val before = pictures.getAndAdd(bytes)
        if (before <= MANY && before + bytes > MANY) main.post { if (!pausing) { pausing = true; main.postDelayed(pause, PAUSE_MS) } }
    }

    private val pause: Runnable = object : Runnable {
        override fun run() {
            val left = last + PAUSE_MS - SystemClock.uptimeMillis()
            if (left > 0) { main.postDelayed(this, left); return }
            // Behind a game Android looks after it; and the collection at rest may have come first.
            if (!inFront() || pictures.get() <= MANY) { pausing = false; if (!inFront()) pictures.set(0); return }
            if (!io.github.zahakj.tandem.ui.ArtLoads.idle) { main.postDelayed(this, 200); return }
            pausing = false
            pictures.set(0)
            worker.execute { Runtime.getRuntime().gc(); after = handedOut() }
        }
    }

    /** Something big was let go: once the home rests. Any thread. */
    fun soon() { main.post { again = AGAIN_MS; main.removeCallbacks(check); waiting = false; checkIn(QUIET_MS) } }

    private fun checkIn(ms: Long) {
        if (waiting) return
        waiting = true
        main.postDelayed(check, ms)
    }

    private val check: Runnable = Runnable {
        waiting = false
        val left = last + QUIET_MS - SystemClock.uptimeMillis()
        if (left > 0) { checkIn(left); return@Runnable }
        // Behind a game nothing of Tandem's runs in its way; Android looks after an app that isn't in front.
        // Coming back to it is [touched] or [soon] again (MainActivity.onResume).
        if (!inFront()) return@Runnable
        checkIn(again)
        again = (again * 2).coerceAtMost(SELDOM_MS)
        if (!io.github.zahakj.tandem.ui.ArtLoads.idle) return@Runnable
        // The Handbook's pictures, once nobody reads it.
        if (io.github.zahakj.tandem.ui.Nav.route == io.github.zahakj.tandem.ui.Route.Home) io.github.zahakj.tandem.data.Handbook.letGo()
        // The badges of achievements, down to a page's worth; what still shows one holds it itself.
        if (io.github.zahakj.tandem.ui.Nav.route == io.github.zahakj.tandem.ui.Route.Home && !io.github.zahakj.tandem.ui.Places.open) io.github.zahakj.tandem.ui.Badges.rest()
        // The pictures of everything looked at since; the ones on the screens stay, and the last ones seen.
        if (!halved && SystemClock.uptimeMillis() - last > PICTURES_MS) {
            halved = true
            MainActivity.live?.get()?.let { a -> runCatching { coil.Coil.imageLoader(a).memoryCache?.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) } }
        }
        worker.execute {
            if (handedOut() - after <= WORTH) return@execute
            Runtime.getRuntime().gc()
            after = handedOut()
            pictures.set(0)
        }
    }

    private fun inFront(): Boolean = MainActivity.live?.get()?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) == true

    /** All the bytes the heap has handed out since the start, whatever became of them. */
    private fun handedOut(): Long = android.os.Debug.getRuntimeStat("art.gc.bytes-allocated")?.toLongOrNull() ?: 0L
}
