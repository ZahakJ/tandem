package io.github.zahakj.tandem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.zahakj.tandem.ui.LaunchFx
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import java.util.concurrent.atomic.AtomicInteger

/**
 * From the press of A until the game opens or something else comes instead, where what runs is looked at first
 * ([Launcher.begin]). Until then B, leaving Tandem, or the handheld going to sleep, calls it off. It ends once, one way or the other:
 * whatever is answered after that starts nothing.
 */
class LaunchWait(ctx: Context) {
    private val app = ctx.applicationContext
    private val state = AtomicInteger(WAITS)
    private val off = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (drop(asleep = true)) LaunchFx.gone(this@LaunchWait) }
    }

    /** Done once it was called off. */
    val dropped = CompletableDeferred<Unit>()
    /** Called off as the handheld went to sleep, or Tandem was left: the home is there on waking, with nothing left to go back. */
    @Volatile var asleep = false
        private set

    /** What runs didn't answer in time, and nothing speaks for an open game: it starts without the answer. */
    @Volatile var unseen = false
    /** What the first look saw, if it worked: for when the next one fails. */
    @Volatile internal var seen: Processes.Snapshot? = null

    init {
        ContextCompat.registerReceiver(app, off, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        LaunchFx.waiting = this
    }

    /** Calls it off. False when it is over already: the game opens, or a question is there. Any thread. */
    fun drop(asleep: Boolean = false, why: String = if (asleep) "the handheld went to sleep" else "the player went back"): Boolean {
        if (!state.compareAndSet(WAITS, DROPPED)) return false
        this.asleep = asleep
        Log.i("Tandem", "Not started: $why")
        over()
        dropped.complete(Unit)
        return true
    }

    /** The last moment before the game, or what comes instead, opens: false when it was called off. Any thread. */
    fun claim(): Boolean {
        if (app.getSystemService(PowerManager::class.java)?.isInteractive == false) drop(asleep = true)
        return state.compareAndSet(WAITS, OVER).also { if (it) over() }
    }

    private fun over() {
        runCatching { app.unregisterReceiver(off) }
        LaunchFx.ended(this)
    }

    /** Runs [block], left at once when this is called off. */
    suspend fun until(block: suspend () -> Unit) = coroutineScope {
        val job = async { block() }
        select<Unit> { job.onAwait { }; dropped.onAwait { job.cancel() } }
    }

    companion object {
        private const val WAITS = 0; private const val DROPPED = 1; private const val OVER = 2

        /** Tandem is left (Home, another app): a start still waiting is off. The game itself comes to the front only after [claim]. Main thread. */
        fun left() { LaunchFx.waiting?.let { if (it.drop(asleep = true, why = "Tandem was left")) LaunchFx.gone(it) } }
    }
}
