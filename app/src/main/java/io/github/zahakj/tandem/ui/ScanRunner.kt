package io.github.zahakj.tandem.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Runs library scans one at a time in [scope], which outlives every screen. A request made while a scan runs becomes
 * one more pass after it. Whoever asked may stop waiting (its screen left the composition) without stopping the scan
 * or losing a request made meanwhile.
 *
 * The scan must not run in the caller's coroutine: on a cold start with the screens swapped, the top screen starts
 * the scan and the bottom screen takes the library over two frames later, so cancelling the top screen's composition
 * would drop the scan and the pass queued behind it, leaving the bottom screen with no library.
 *
 * A pass can hang for good (a root command or another app that never answers): one that hasn't ended after [stuckMs] no
 * longer counts as running, and the next request takes its place. The time doubles each time that happens, so a
 * library that really takes that long still gets through.
 *
 * Call [request] from one thread (the main one); [scope] should run there too.
 */
class ScanRunner(
    private val scope: CoroutineScope,
    private val onScanning: (Boolean) -> Unit = {},
    private val onError: (Throwable) -> Unit = {},
    private val stuckMs: Long = 180_000,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val pass: suspend (announce: Boolean, onlyIfChanged: Boolean) -> Unit,
) {
    private var job: Job? = null
    private var again = false
    private var againAnnounce = false
    private var passAt = 0L
    private var limit = stuckMs

    /** True while a scan (or a pass queued after it) is running. */
    val running: Boolean get() = job?.isActive == true && clock() - passAt < limit

    /**
     * Starts a scan and returns it to wait on, or, with one already running, queues one more full pass after it and
     * returns null.
     */
    fun request(announce: Boolean, onlyIfChanged: Boolean): Job? {
        if (running) {
            // Something changed while scanning (a system turned off, say): scan once more when this one ends.
            again = true
            againAnnounce = againAnnounce || announce
            return null
        }
        // Still there, but stuck: what it was asked for is this pass's to do, and whatever it finds now is dropped.
        val stuck = job?.takeIf { it.isActive }
        var say = announce || stuck != null && againAnnounce
        var quiet = onlyIfChanged && stuck == null
        if (stuck != null) { limit *= 2; stuck.cancel(); onError(IllegalStateException("A scan never ended")) }
        again = false
        againAnnounce = false
        passAt = clock()
        onScanning(true)
        val started = scope.launch(start = CoroutineStart.LAZY) {
            try {
                while (true) {
                    try {
                        pass(say, quiet)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        onError(t)
                    }
                    // Replaced while it hung: the request that waits is the new one's.
                    ensureActive()
                    if (!again) break
                    say = againAnnounce
                    again = false
                    againAnnounce = false
                    quiet = false
                    passAt = clock()
                }
                limit = stuckMs
            } finally {
                if (job === coroutineContext[Job]) onScanning(false)
            }
        }
        job = started
        started.start()
        return started
    }
}
