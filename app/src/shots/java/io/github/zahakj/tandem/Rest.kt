package io.github.zahakj.tandem

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher

/**
 * Time for what works beside the test (pictures read, lists sorted): about [most] ms, over as soon as nothing works any
 * more. In place of a sleep of that length after every step. While something still works or waits for its turn it may take
 * a few times as long: on a busy computer a sleep of that length was sometimes too short.
 */
internal fun rest(most: Long) {
    val end = System.nanoTime() + most * 4 * 1_000_000
    var quiet = 0
    while (quiet < 2) {
        if (System.nanoTime() >= end) return
        Thread.sleep(1)
        quiet = if (queued() || busy()) 0 else quiet + 1
    }
}

/** Work handed in that no thread has begun: its thread may still look asleep. The scheduler tells how much in its words about itself. */
private fun queued(): Boolean {
    val said = (Dispatchers.Default as ExecutorCoroutineDispatcher).executor.toString()
    return WAITING.any { it.containsMatchIn(said) }
}

// The two shared queues, and the threads' own ("[2c, 0b]").
private val WAITING = listOf(Regex("queue size = [1-9]"), Regex("workers queues = \\[[^]]*\\b[1-9]"))

private fun busy(): Boolean {
    var all = Thread.currentThread().threadGroup!!
    while (true) all = all.parent ?: break
    val list = arrayOfNulls<Thread>(all.activeCount() + 16)
    val n = all.enumerate(list)
    return (0 until n).any { i ->
        val t = list[i]!!
        (t.name.startsWith("DefaultDispatcher-worker") || t.name.startsWith("pool-") || t.name.startsWith("tandem-")) &&
            (t.state == Thread.State.RUNNABLE || t.state == Thread.State.BLOCKED)
    }
}
