package io.github.zahakj.tandem

import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** A question to another app or to root that may never be answered: it is waited for this long and no longer. */
object Within {
    class Late : Exception("No answer in time")

    /**
     * What [ask] gives, within [ms]; else [stop] is told to end it and [Late] is thrown. [ask] runs on a thread of its
     * own: one that nothing can wake is left behind, and so is a [stop] that hangs as well.
     */
    fun <T> run(ms: Long, stop: () -> Unit = {}, ask: () -> T): T {
        val task = FutureTask(ask)
        start("tandem-within", task)
        try { return task.get(ms, TimeUnit.MILLISECONDS) } catch (e: ExecutionException) { throw e.cause ?: e } catch (e: TimeoutException) {
            start("tandem-within-stop") { runCatching(stop) }
            throw Late()
        }
    }

    private fun start(name: String, r: Runnable) { Thread(r, name).apply { isDaemon = true }.start() }
}
